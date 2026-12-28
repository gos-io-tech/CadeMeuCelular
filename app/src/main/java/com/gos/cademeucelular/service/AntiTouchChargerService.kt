package com.gos.cademeucelular.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gos.cademeucelular.CadeApplication
import com.gos.cademeucelular.MainActivity
import com.gos.cademeucelular.R
import com.gos.cademeucelular.data.CadePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Servico "Nao Mexa no Meu Celular" (Alarme de Carregador e/ou Movimento).
 *
 * Ideal para carregar o celular em aeroportos, academia, trabalho ou faculdade:
 * apos 4 segundos de armacao, dispara a sirene no volume maximo se alguem puxar o carregador
 * ou mover o aparelho da mesa.
 */
class AntiTouchChargerService : Service(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var armedAtMs: Long = 0L
    private var lastBaselineMag: Float = 9.81f
    private var consecutiveMotionHits: Int = 0
    private var powerReceiverRegistered: Boolean = false

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_POWER_DISCONNECTED) return
            val prefs = CadePreferences(applicationContext)
            if (!prefs.antiTouchChargerEnabled) return
            triggerAlert("Alerta: o carregador foi desconectado sem autorizacao!")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val prefs = CadePreferences(applicationContext)
            prefs.antiTouchChargerEnabled = false
            prefs.antiTouchMotionEnabled = false
            stopSelf()
            return START_NOT_STICKY
        }

        val prefs = CadePreferences(applicationContext)
        if (!prefs.antiTouchChargerEnabled && !prefs.antiTouchMotionEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(prefs.antiTouchChargerEnabled, prefs.antiTouchMotionEnabled)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        armedAtMs = System.currentTimeMillis() + ARMING_GRACE_MS
        consecutiveMotionHits = 0
        registerMonitors(prefs)
        _isRunning.value = true
        return START_STICKY
    }

    private fun registerMonitors(prefs: CadePreferences) {
        if (prefs.antiTouchChargerEnabled && !powerReceiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                powerReceiver,
                IntentFilter(Intent.ACTION_POWER_DISCONNECTED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            powerReceiverRegistered = true
        }

        sensorManager?.unregisterListener(this)
        if (prefs.antiTouchMotionEnabled) {
            val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            sensorManager = sm
            val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (accel != null) {
                sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        if (AlarmController.isRinging.value) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val mag = sqrt(x * x + y * y + z * z)

        val now = System.currentTimeMillis()
        if (now < armedAtMs) {
            lastBaselineMag = lastBaselineMag * 0.8f + mag * 0.2f
            consecutiveMotionHits = 0
            return
        }

        val delta = abs(mag - lastBaselineMag)
        if (delta > MOTION_THRESHOLD_MS2) {
            consecutiveMotionHits += 1
            if (consecutiveMotionHits >= 3) {
                consecutiveMotionHits = 0
                triggerAlert("Alerta: movimento detectado no modo Nao Mexa!")
            }
        } else {
            consecutiveMotionHits = 0
            lastBaselineMag = lastBaselineMag * 0.95f + mag * 0.05f
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun triggerAlert(reason: String) {
        if (AlarmController.isRinging.value) return
        val prefs = CadePreferences(applicationContext)
        val requirePin = prefs.hasLocalTriggerPin
        AlarmController.startAlarm(
            context = applicationContext,
            flashTorch = true,
            requirePinToStop = requirePin,
            alertTitle = if (requirePin) "ALARME ANTIFURTO — Modo Não Mexa" else "ALERTA — Modo Não Mexa",
            alertMessage = reason,
            callbackPhone = prefs.lostCallbackPhone,
            launchFullScreenUi = true,
        )
    }

    override fun onDestroy() {
        if (powerReceiverRegistered) {
            runCatching { unregisterReceiver(powerReceiver) }
            powerReceiverRegistered = false
        }
        sensorManager?.unregisterListener(this)
        sensorManager = null
        _isRunning.value = false
        super.onDestroy()
    }

    private fun buildNotification(charger: Boolean, motion: Boolean): Notification {
        val modes = listOfNotNull(
            if (charger) "Carregador" else null,
            if (motion) "Movimento" else null,
        ).joinToString(" + ")

        val openIntent = PendingIntent.getActivity(
            this,
            311,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            312,
            Intent(this, AntiTouchChargerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CadeApplication.CHANNEL_SENSORS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Modo Nao Mexa ativo ($modes)")
            .setContentText("A sirene disparara se desconectarem ou moverem o celular.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Desarmar", stopIntent)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 4302
        private const val ACTION_STOP = "com.gos.cademeucelular.action.STOP_ANTITOUCH"
        private const val ARMING_GRACE_MS = 4_000L
        private const val MOTION_THRESHOLD_MS2 = 2.3f

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, AntiTouchChargerService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AntiTouchChargerService::class.java))
        }
    }
}
