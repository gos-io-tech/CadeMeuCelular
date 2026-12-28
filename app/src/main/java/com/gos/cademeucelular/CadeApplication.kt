package com.gos.cademeucelular

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.gos.cademeucelular.service.BatteryGuardMonitor
import com.gos.cademeucelular.service.RenewalReminderWorker
import java.util.concurrent.TimeUnit

/** Classe Application responsavel por criar canais de notificacao e agendar o lembrete diario de renovacao. */
class CadeApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        scheduleDailyRenewalCheck()
        BatteryGuardMonitor.register(this)
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val trackingChannel = NotificationChannel(
            CHANNEL_TRACKING,
            "Rastreamento Modo Perdido",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notificacao persistente enquanto o celular envia sua localizacao a cada 30 segundos."
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Alertas de Seguranca e Alarme",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notificacoes criticas de alarme remoto, tela de celular perdido e alertas de seguranca."
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }

        val alarmActiveChannel = NotificationChannel(
            CHANNEL_ALARM_ACTIVE,
            "Sirene Ativa (Tela Cheia)",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Exibe a tela cheia e o botao de 1 toque para silenciar o alarme imediatamente."
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val billingChannel = NotificationChannel(
            CHANNEL_BILLING,
            "Assinatura e Renovacao",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Lembretes diarios quando a anuidade do CadeMeuCelular estiver vencendo ou expirada."
        }

        val sensorsChannel = NotificationChannel(
            CHANNEL_SENSORS,
            "Protecao Ativa (Palmas e Nao Mexa)",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notificacao discreta enquanto Encontrar por Palmas ou Modo Nao Mexa estiverem armados."
        }

        manager.createNotificationChannel(trackingChannel)
        manager.createNotificationChannel(alertChannel)
        manager.createNotificationChannel(alarmActiveChannel)
        manager.createNotificationChannel(billingChannel)
        manager.createNotificationChannel(sensorsChannel)
    }

    private fun scheduleDailyRenewalCheck() {
        val request = PeriodicWorkRequestBuilder<RenewalReminderWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            RENEWAL_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        const val CHANNEL_TRACKING = "cmc_tracking"
        const val CHANNEL_ALERTS = "cmc_alerts"
        const val CHANNEL_ALARM_ACTIVE = "cmc_alarm_active"
        const val CHANNEL_BILLING = "cmc_billing"
        const val CHANNEL_SENSORS = "cmc_sensors"
        const val RENEWAL_WORK_NAME = "cmc_daily_renewal_check"
    }
}
