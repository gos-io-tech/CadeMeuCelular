package com.gos.cademeucelular.service

import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.provider.Telephony
import com.gos.cademeucelular.MainActivity

/**
 * Componentes minimos exigidos pelo Android (`RoleManager.ROLE_SMS`) para permitir
 * que o CadeMeuCelular assuma temporariamente o papel de app de SMS padrao durante
 * a exclusao em lote de SMS spam/OTP e restaure o app original em seguida.
 */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages.firstOrNull()?.originatingAddress.orEmpty()
        val body = buildString {
            messages.forEach { append(it.messageBody.orEmpty()) }
        }
        val timestamp = messages.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()

        // Persiste o SMS na caixa de entrada para nenhum SMS ser perdido durante a limpeza
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, sender)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.READ, 0)
            }
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
        }
    }
}

class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        // Stub obrigatorio para elegibilidade ao ROLE_SMS
    }
}

class SmsComposeStubActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
            )
        }
        finish()
    }
}

class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
