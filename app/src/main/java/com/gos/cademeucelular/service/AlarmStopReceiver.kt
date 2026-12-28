package com.gos.cademeucelular.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receiver acionado pelo botao "PARAR ALARME" diretamente na notificacao de tela cheia/bloqueio.
 * Respeita o bloqueio por PIN quando o alarme foi disparado pelo Modo Nao Mexa antifurto.
 */
class AlarmStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_STOP_ALARM) return
        if (AlarmController.isPinRequiredToStop.value) return
        AlarmController.stopAlarm(context.applicationContext)
    }

    companion object {
        const val ACTION_STOP_ALARM = "com.gos.cademeucelular.action.STOP_ALARM_NOW"
    }
}
