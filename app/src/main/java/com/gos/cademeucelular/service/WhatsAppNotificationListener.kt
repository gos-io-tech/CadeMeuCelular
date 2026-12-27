package com.gos.cademeucelular.service

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.LocalTriggerParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Gatilho local via notificacoes do WhatsApp / WhatsApp Business no proprio aparelho
 * (sem precisar de conta Meta Cloud API).
 *
 * Quando um amigo envia uma mensagem para o WhatsApp pessoal do aparelho contendo o comando
 * com prefixo e PIN (ex.: `CadeMeuCelular_bip_1234` ou `CadeMeuCelular_gps_1234`), o servico
 * dispara a sirene no volume maximo (mesmo no silencioso) e tenta responder automaticamente
 * com a localizacao GPS usando o botao "Responder" da propria notificacao do WhatsApp.
 */
class WhatsAppNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName.orEmpty()
        if (pkg !in WHATSAPP_PACKAGES) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val prefs = CadePreferences(applicationContext)
        if (!prefs.whatsappLocalTriggerEnabled || !prefs.hasLocalTriggerPin) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val combinedText = buildString {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.let { appendLine(it) }
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.let { appendLine(it) }
            val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            if (textLines != null) {
                textLines.forEach { appendLine(it) }
            }
        }.trim()

        if (combinedText.isBlank()) return

        val parsed = LocalTriggerParser.parse(combinedText) ?: return

        // Deduplicacao para evitar disparos repetidos quando o WhatsApp atualiza a mesma notificacao
        val dedupKey = "${sbn.key}:${parsed.type.name}:${parsed.pin}:${combinedText.hashCode()}"
        val now = System.currentTimeMillis()
        val lastAt = recentHandled[dedupKey] ?: 0L
        if (now - lastAt < DEDUP_WINDOW_MS) return
        recentHandled[dedupKey] = now
        pruneOldEntries(now)

        if (!prefs.verifyLocalTriggerPinWithRateLimit(parsed.pin, now)) {
            return
        }

        val replyAction = findReplyAction(notification)
        scope.launch {
            val replyText = LocalTriggerExecutor.execute(
                context = applicationContext,
                parsed = parsed,
                sourceChannel = "WhatsApp",
                senderHint = title,
            )
            if (replyAction != null && replyText.isNotBlank()) {
                sendInlineNotificationReply(replyAction, replyText)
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

    private fun pruneOldEntries(nowMs: Long) {
        if (recentHandled.size <= 30) return
        recentHandled.entries.removeIf { nowMs - it.value > DEDUP_WINDOW_MS * 3 }
    }

    companion object {
        private val WHATSAPP_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
        )
        private const val DEDUP_WINDOW_MS = 12_000L
        private val recentHandled = ConcurrentHashMap<String, Long>()

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ).orEmpty()
            val expected = ComponentName(context, WhatsAppNotificationListener::class.java).flattenToString()
            val expectedShort = ComponentName(context, WhatsAppNotificationListener::class.java).flattenToShortString()
            return flat.split(':').any { it.equals(expected, ignoreCase = true) || it.equals(expectedShort, ignoreCase = true) }
        }
    }
}
