package com.gos.cademeucelular.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gos.cademeucelular.CadeApplication
import com.gos.cademeucelular.MainActivity
import com.gos.cademeucelular.R
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.ClapPatternDetector
import com.gos.cademeucelular.ui.LostAlertActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Servico em primeiro plano "Achei em Casa por Palmas" (100% offline).
 *
 * Escuta picos curtos no microfone via [AudioRecord] e [ClapPatternDetector]. Ao detectar 2 palmas
 * seguidas, dispara a sirene no volume maximo (mesmo no silencioso) e pisca a lanterna.
 * Opcionalmente escuta apenas quando conectado ao Wi-Fi para economizar bateria fora de casa.
 */
class ClapDetectorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var listenJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            CadePreferences(applicationContext).clapDetectorEnabled = false
            stopSelf()
            return START_NOT_STICKY
        }

        if (!hasRecordAudioPermission(applicationContext)) {
            CadePreferences(applicationContext).clapDetectorEnabled = false
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        _isRunning.value = true
        startListeningLoop()
        return START_STICKY
    }

    override fun onDestroy() {
        listenJob?.cancel()
        listenJob = null
        scope.cancel()
        _isRunning.value = false
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun startListeningLoop() {
        listenJob?.cancel()
        listenJob = scope.launch {
            val prefs = CadePreferences(applicationContext)
            val sampleRate = 16000
            val windowSamples = 800 // 50ms por janela
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(windowSamples * 4)

            val buffer = ShortArray(windowSamples)
            var detector = ClapPatternDetector(requiredClaps = 2, sensitivityLevel = prefs.clapSensitivity)
            var lastSensitivity = prefs.clapSensitivity
            var lastTriggerAtMs = 0L

            while (isActive) {
                if (AlarmController.isRinging.value) {
                    detector.reset()
                    delay(1000L)
                    continue
                }
                if (prefs.clapOnlyOnWifi && !isOnWifi(applicationContext)) {
                    detector.reset()
                    delay(5000L)
                    continue
                }
                if (prefs.clapSensitivity != lastSensitivity) {
                    lastSensitivity = prefs.clapSensitivity
                    detector = ClapPatternDetector(requiredClaps = 2, sensitivityLevel = lastSensitivity)
                }

                val recorder = runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf,
                    )
                }.getOrNull()

                if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                    runCatching { recorder?.release() }
                    delay(3000L)
                    continue
                }

                try {
                    recorder.startRecording()
                    var wifiCheckTick = 0
                    while (isActive && !AlarmController.isRinging.value) {
                        wifiCheckTick++
                        if (wifiCheckTick >= 60) { // ~3s
                            wifiCheckTick = 0
                            if (prefs.clapOnlyOnWifi && !isOnWifi(applicationContext)) break
                            if (prefs.clapSensitivity != lastSensitivity) break
                        }

                        val read = recorder.read(buffer, 0, buffer.size)
                        if (read <= 0) {
                            delay(50L)
                            continue
                        }

                        var maxAbs = 0.0
                        var sumSquares = 0.0
                        for (i in 0 until read) {
                            val v = abs(buffer[i].toDouble())
                            if (v > maxAbs) maxAbs = v
                            sumSquares += v * v
                        }
                        val rms = sqrt(sumSquares / read)
                        val now = System.currentTimeMillis()

                        if (now - lastTriggerAtMs > 6000L && detector.feedWindow(maxAbs, rms, now)) {
                            lastTriggerAtMs = now
                            detector.reset()
                            triggerClapAlarm(prefs)
                            break
                        }
                    }
                } catch (_: Throwable) {
                    delay(1500L)
                } finally {
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                }
            }
        }
    }

    private fun triggerClapAlarm(prefs: CadePreferences) {
        AlarmController.startAlarm(applicationContext, flashTorch = prefs.clapFlashlightEnabled)
        val alertIntent = LostAlertActivity.createIntent(
            context = applicationContext,
            message = "Palmas detectadas! Estou aqui — toque em Silenciar Alarme para parar.",
            callbackPhone = prefs.lostCallbackPhone,
            alarmActive = true,
        )
        runCatching { startActivity(alertIntent) }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            301,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            302,
            Intent(this, ClapDetectorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CadeApplication.CHANNEL_SENSORS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Encontrar por Palmas ativo")
            .setContentText("Bata 2 palmas para fazer o celular tocar e piscar a lanterna.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Desativar", stopIntent)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 4301
        private const val ACTION_STOP = "com.gos.cademeucelular.action.STOP_CLAP"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun hasRecordAudioPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

        fun isOnWifi(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }

        fun start(context: Context) {
            val intent = Intent(context, ClapDetectorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ClapDetectorService::class.java))
        }
    }
}
