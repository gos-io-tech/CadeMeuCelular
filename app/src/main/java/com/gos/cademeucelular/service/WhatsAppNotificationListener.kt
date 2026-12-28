package com.gos.cademeucelular.service

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.LocalTriggerParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Gatilho local via notificacoes do WhatsApp / WhatsApp Business no proprio aparelho
 * (sem precisar de conta Meta Cloud API).
 *
 * Extrai texto tanto de campos classicos (`EXTRA_TEXT`, `EXTRA_BIG_TEXT`, `EXTRA_TEXT_LINES`)
 * quanto de `Notification.MessagingStyle` (`EXTRA_MESSAGES`, `EXTRA_HISTORIC_MESSAGES`) usado
 * pelas versoes modernas do WhatsApp no Android 11-16.
 */
class WhatsAppNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        Log.i(TAG, "WhatsAppNotificationListener conectado ao Android.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
        Log.w(TAG, "WhatsAppNotificationListener desconectado; solicitando rebind.")
        runCatching {
            requestRebind(ComponentName(applicationContext, WhatsAppNotificationListener::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName.orEmpty()
        if (pkg !in WHATSAPP_PACKAGES) return

        _isConnected.value = true
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        val prefs = CadePreferences(applicationContext)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val combinedText = extractAllNotificationText(extras)
        if (combinedText.isBlank()) return

        val parsed = LocalTriggerParser.parse(combinedText)
        if (parsed == null) return

        val now = System.currentTimeMillis()
        val timeLabel = formatTime(now)

        if (!prefs.whatsappLocalTriggerEnabled) {
            recordDebug(prefs, "[$timeLabel] Comando ${parsed.type.name} ignorado: chave 'WhatsApp Pessoal' está desligada.")
            return
        }
        if (!prefs.hasLocalTriggerPin) {
            recordDebug(prefs, "[$timeLabel] Comando ${parsed.type.name} ignorado: nenhum PIN configurado.")
            return
        }

        // Deduplicacao por comando/PIN/payload (evita disparar duas vezes entre resumo e notificacao filha)
        val dedupKey = "${parsed.type.name}:${parsed.pin}:${parsed.payloadMessage.lowercase(Locale.ROOT)}"
        val lastAt = recentHandled[dedupKey] ?: 0L
        if (now - lastAt < DEDUP_WINDOW_MS) return

        if (prefs.localTriggerLockedUntilMs > now) {
            recordDebug(prefs, "[$timeLabel] PIN bloqueado temporariamente por tentativas incorretas.")
            return
        }

        if (!prefs.verifyLocalTriggerPinWithRateLimit(parsed.pin, now)) {
            recordDebug(prefs, "[$timeLabel] Comando recebido, mas PIN '${parsed.pin}' não confere com o PIN salvo.")
            return
        }

        recentHandled[dedupKey] = now
        pruneOldEntries(now)

        val replyAction = findReplyAction(notification)
        recordDebug(prefs, "[$timeLabel] Comando ${parsed.type.name} aceito (${title.ifBlank { "WhatsApp" }})! Executando...")

        scope.launch {
            val replyText = LocalTriggerExecutor.execute(
                context = applicationContext,
                parsed = parsed,
                sourceChannel = "WhatsApp",
                senderHint = title,
            )
            recordDebug(prefs, "[$timeLabel] Executado: ${replyText.take(120)}")
            if (replyAction != null && replyText.isNotBlank()) {
                sendInlineNotificationReply(replyAction, replyText)
            }
        }
    }

    private fun extractAllNotificationText(extras: Bundle): String {
        val lines = mutableListOf<String>()
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let { lines.add(it) }
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let { lines.add(it) }
        extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let { lines.add(it) }

        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        textLines?.forEach { line ->
            val str = line?.toString().orEmpty()
            if (str.isNotBlank()) lines.add(str)
        }

        // MessagingStyle (padrao do WhatsApp no Android 9+): extrai cada mensagem real do Bundle
        extractMessagingStyleBundles(extras, Notification.EXTRA_HISTORIC_MESSAGES, lines)
        extractMessagingStyleBundles(extras, Notification.EXTRA_MESSAGES, lines)

        return lines.joinToString("\n").trim()
    }

    @Suppress("DEPRECATION")
    private fun extractMessagingStyleBundles(extras: Bundle, key: String, out: MutableList<String>) {
        val rawArray: Array<Parcelable>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(key, Parcelable::class.java)
        } else {
            extras.getParcelableArray(key)
        }
        rawArray?.forEach { item ->
            val bundle = item as? Bundle ?: return@forEach
            val msgText = bundle.getCharSequence("text")?.toString().orEmpty()
            if (msgText.isNotBlank()) {
                out.add(msgText)
            }
        }
    }

    private fun findReplyAction(notification: Notification): Pair<Notification.Action, RemoteInput>? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val firstInput = inputs.firstOrNull() ?: continue
            if (action.actionIntent != null) {
                return action to firstInput
            }
        }
        return null
    }

    private fun sendInlineNotificationReply(
        actionPair: Pair<Notification.Action, RemoteInput>,
        replyText: String,
    ) {
        val action = actionPair.first
        val remoteInput = actionPair.second
        runCatching {
            val replyIntent = Intent()
            val bundle = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), replyIntent, bundle)
            action.actionIntent.send(applicationContext, 0, replyIntent)
        }
    }

    private fun recordDebug(prefs: CadePreferences, message: String) {
        Log.i(TAG, message)
        prefs.lastWhatsAppTriggerDebug = message
        _lastDebugEvent.value = message
    }

    private fun formatTime(ms: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).format(Date(ms))

    private fun pruneOldEntries(nowMs: Long) {
        if (recentHandled.size <= 30) return
        recentHandled.entries.removeIf { nowMs - it.value > DEDUP_WINDOW_MS * 3 }
    }

    companion object {
        private const val TAG = "CadeWhatsAppListener"
        private val WHATSAPP_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
        )
        private const val DEDUP_WINDOW_MS = 12_000L
        private val recentHandled = ConcurrentHashMap<String, Long>()

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _lastDebugEvent = MutableStateFlow("")
        val lastDebugEvent: StateFlow<String> = _lastDebugEvent.asStateFlow()

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ).orEmpty()
            val expected = ComponentName(context, WhatsAppNotificationListener::class.java).flattenToString()
            val expectedShort = ComponentName(context, WhatsAppNotificationListener::class.java).flattenToShortString()
            return flat.split(':').any { it.equals(expected, ignoreCase = true) || it.equals(expectedShort, ignoreCase = true) }
        }

        /**
         * Solicita ao Android que reconecte o NotificationListenerService quando a permissao ja esta
         * concedida nas Configuracoes (muito comum apos atualizar/reinstalar o APK).
         */
        fun requestRebindIfEnabled(context: Context): Boolean {
            if (!isEnabled(context)) return false
            return runCatching {
                requestRebind(ComponentName(context.applicationContext, WhatsAppNotificationListener::class.java))
                true
            }.getOrDefault(false)
        }
    }
}
