package com.gos.cademeucelular.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.LocalTriggerParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Recebe comandos via SMS 100% offline (funciona sem Wi-Fi e sem dados moveis).
 *
 * Exemplo enviado de qualquer celular de amigo para o numero do aparelho perdido:
 * - `CadeMeuCelular_bip_1234` -> dispara sirene no volume maximo mesmo no silencioso
 * - `CadeMeuCelular_gps_1234` -> responde o SMS com o link do Google Maps e bateria
 * - `CadeMeuCelular_perdido_1234` -> ativa Modo Perdido + sirene + responde GPS
 */
class SmsCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val appContext = context.applicationContext
        val prefs = CadePreferences(appContext)
        if (!prefs.smsTriggerEnabled || !prefs.hasLocalTriggerPin) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Reagrupa SMS multipart pelo remetente
        val groupedBySender = LinkedHashMap<String, StringBuilder>()
        for (sms in messages) {
            val sender = sms.originatingAddress.orEmpty().trim()
            val body = sms.messageBody.orEmpty()
            if (body.isBlank()) continue
            groupedBySender.getOrPut(sender) { StringBuilder() }.append(body)
        }

        for ((sender, bodyBuilder) in groupedBySender) {
            val parsed = LocalTriggerParser.parse(bodyBuilder.toString()) ?: continue

            val pinOk = prefs.verifyLocalTriggerPinWithRateLimit(parsed.pin)
            if (!pinOk) {
                continue
            }

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val reply = LocalTriggerExecutor.execute(
                        context = appContext,
                        parsed = parsed,
                        sourceChannel = "SMS",
                        senderHint = sender,
                    )
                    if (sender.isNotBlank() && reply.isNotBlank()) {
                        sendSmsReplyIfPermitted(appContext, sender, reply)
                    }
                } catch (_: Throwable) {
                    // Evita crash em background
                } finally {
                    pendingResult.finish()
                }
            }
            break
        }
    }

    private fun sendSmsReplyIfPermitted(context: Context, destination: String, text: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: return

            val parts = smsManager.divideMessage(text)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(destination, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(destination, null, text, null, null)
            }
        }
    }
}
