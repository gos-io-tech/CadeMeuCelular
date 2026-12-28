package com.gos.cademeucelular.service

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gos.cademeucelular.CadeApplication
import com.gos.cademeucelular.MainActivity
import com.gos.cademeucelular.R
import com.gos.cademeucelular.data.CadePreferences

/**
 * Monitor leve de saude da bateria:
 * - Alerta de carga ideal (80% para preservar vida util ou 100% carga completa)
 * - Alerta de superaquecimento (>= 43.0°C)
 */
object BatteryGuardMonitor {
    private const val NOTIF_CHARGE_ID = 4401
    private const val NOTIF_HEAT_ID = 4402
    private const val COOLDOWN_MS = 25 * 60 * 1000L
    private const val OVERHEAT_TENTHS_C = 430 // 43.0°C

    @Volatile
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
            evaluateBatteryIntent(context.applicationContext, intent)
        }
    }

    fun register(context: Context) {
        if (registered) return
        val appContext = context.applicationContext
        runCatching {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(receiver, filter)
            }
            registered = true
        }
    }

    fun evaluateBatteryIntent(appContext: Context, intent: Intent, nowMs: Long = System.currentTimeMillis()) {
        val prefs = CadePreferences(appContext)
        // Alertas de bateria/temperatura sao exclusivos de planos pagos (bloqueados durante o teste gratis)
        if (prefs.subscriptionStatus != "active" || prefs.subscriptionExpiresAtMs <= nowMs) return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) (level * 100) / scale else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)

        // 1. Alerta de carga alvo (80% ou 100%)
        val target = prefs.batteryAlertTargetPercent
        if (target > 0 && isCharging && pct >= target && nowMs - prefs.lastBatteryChargeAlertAtMs > COOLDOWN_MS) {
            prefs.lastBatteryChargeAlertAtMs = nowMs
            val title = if (target == 80) {
                "Bateria chegou em $pct% — hora de tirar da tomada!"
            } else {
                "Carga completa ($pct%) — desconecte o carregador"
            }
            val body = if (target == 80) {
                "Carregar ate 80% ajuda a dobrar a vida util da bateria do seu smartphone."
            } else {
                "Seu celular ja atingiu 100%. Desconectar evita aquecimento desnecessario."
            }
            postNotification(appContext, NOTIF_CHARGE_ID, title, body)
        }

        // 2. Alerta de superaquecimento (>= 43.0°C)
        if (prefs.batteryOverheatAlertEnabled &&
            tempTenths >= OVERHEAT_TENTHS_C &&
            nowMs - prefs.lastBatteryHeatAlertAtMs > COOLDOWN_MS
        ) {
            prefs.lastBatteryHeatAlertAtMs = nowMs
            val tempC = tempTenths / 10.0
            postNotification(
                appContext,
                NOTIF_HEAT_ID,
                "Alerta de superaquecimento (${"%.1f".format(tempC)}°C)",
                "A bateria esta muito quente. Feche apps pesados e evite usar enquanto carrega.",
            )
        }
    }

    private fun postNotification(context: Context, notifId: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CadeApplication.CHANNEL_SENSORS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(notifId, notification) }
    }
}
