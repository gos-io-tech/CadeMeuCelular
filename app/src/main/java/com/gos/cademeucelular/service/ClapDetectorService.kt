package com.gos.cademeucelular.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gos.cademeucelular.CadeApplication
import com.gos.cademeucelular.MainActivity
import com.gos.cademeucelular.R
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.ClapGuardPolicy
import com.gos.cademeucelular.data.ClapPatternDetector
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
 * Protecao anti-falso-positivo:
 * - Exige tela apagada e tempo continuo de inatividade de tela + movimento (padrao 60s)
 *   antes de abrir o microfone e armar a deteccao;
 * - Qualquer movimento ou impacto no acelerometro (ex.: pousar o celular no balcao)
 *   reinicia o temporizador e veta picos acusticos simultaneos;
 * - Enquanto o aparelho esta em uso (tela ligada ou em movimento), o microfone fica fechado,
 *   economizando bateria e eliminando falsos positivos.
 */
class ClapDetectorService : Service(), SensorEventListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var listenJob: Job? = null

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var screenReceiverRegistered: Boolean = false

    private val policyLock = Any()
    private val guardPolicy = ClapGuardPolicy(inactivityDelayMs = 60_000L)

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val now = System.currentTimeMillis()
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> synchronized(policyLock) {
                    guardPolicy.onScreenStateChanged(isInteractive = false, nowMs = now)
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> synchronized(policyLock) {
                    guardPolicy.onScreenStateChanged(isInteractive = true, nowMs = now)
                }
            }
        }
    }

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

        val prefs = CadePreferences(applicationContext)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isInteractiveNow = pm?.isInteractive ?: true
        synchronized(policyLock) {
            guardPolicy.updateInactivityDelayMs(prefs.clapInactivityDelaySec * 1000L)
            guardPolicy.initialize(isScreenInteractive = isInteractiveNow, nowMs = System.currentTimeMillis())
        }

        registerMotionAndScreenObservers()

        val initialSub = buildInitialStatusText(prefs.clapInactivityDelaySec, isInteractiveNow)
        _guardStatus.value = initialSub
        val notification = buildNotification(initialSub)
        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)

        if (!startedForeground) {
            // Android 14+ bloqueia FGS de microfone iniciado em background (ex.: apos boot ou reinicio).
            // Encerra sem crashar; o servico e retomado automaticamente ao abrir o app em 1o plano.
            unregisterMotionAndScreenObservers()
            _isRunning.value = false
            _guardStatus.value = "Abra o app para reativar a escuta de palmas."
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        startListeningLoop()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            START_NOT_STICKY
        } else {
            START_STICKY
        }
    }

    override fun onDestroy() {
        listenJob?.cancel()
        listenJob = null
        unregisterMotionAndScreenObservers()
        scope.cancel()
        _isRunning.value = false
        _guardStatus.value = ""
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt(x * x + y * y + z * z)
        val linearDelta = abs(magnitude - SensorManager.GRAVITY_EARTH)

        if (linearDelta >= IMPACT_DELTA_THRESHOLD) {
            synchronized(policyLock) {
                guardPolicy.onPhysicalImpact(System.currentTimeMillis())
            }
        } else if (linearDelta >= MOVEMENT_DELTA_THRESHOLD) {
            synchronized(policyLock) {
                guardPolicy.onMovementDetected(System.currentTimeMillis(), isSharpImpact = false)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun registerMotionAndScreenObservers() {
        if (!screenReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(
                this,
                screenReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenReceiverRegistered = true
        }
        if (sensorManager == null) {
            val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            sensorManager = sm
            accelerometer = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            accelerometer?.let { sensor ->
                sm?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }

    private fun unregisterMotionAndScreenObservers() {
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        runCatching { sensorManager?.unregisterListener(this) }
        sensorManager = null
        accelerometer = null
    }

    @SuppressLint("MissingPermission")
    private fun startListeningLoop() {
        listenJob?.cancel()
        listenJob = scope.launch {
            val prefs = CadePreferences(applicationContext)
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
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
            var lastNotifText = ""

            while (isActive) {
                val nowLoop = System.currentTimeMillis()
                val delaySec = prefs.clapInactivityDelaySec
                val isInteractive = pm?.isInteractive ?: false

                val (armed, remainingSec) = synchronized(policyLock) {
                    guardPolicy.updateInactivityDelayMs(delaySec * 1000L)
                    if (guardPolicy.screenInteractive != isInteractive) {
                        guardPolicy.onScreenStateChanged(isInteractive, nowLoop)
                    }
                    guardPolicy.isArmed(nowLoop) to guardPolicy.remainingCooldownSec(nowLoop)
                }

                if (AlarmController.isRinging.value) {
                    detector.reset()
                    updateStatusIfChanged("Sirene tocando agora", lastNotifText).also { lastNotifText = it }
                    delay(1000L)
                    continue
                }
                if (prefs.clapOnlyOnWifi && !isOnWifi(applicationContext)) {
                    detector.reset()
                    updateStatusIfChanged("Pausado (aguardando Wi-Fi)", lastNotifText).also { lastNotifText = it }
                    delay(5000L)
                    continue
                }
                if (!armed) {
                    detector.reset()
                    val statusMsg = if (isInteractive) {
                        if (delaySec > 0) {
                            "Em espera: arma após tela apagar e ${delaySec}s imóvel"
                        } else {
                            "Em espera: arma assim que a tela apagar"
                        }
                    } else {
                        "Aguardando repouso (${remainingSec}s sem movimento)..."
                    }
                    updateStatusIfChanged(statusMsg, lastNotifText).also { lastNotifText = it }
                    delay(1000L)
                    continue
                }

                if (prefs.clapSensitivity != lastSensitivity) {
                    lastSensitivity = prefs.clapSensitivity
                    detector = ClapPatternDetector(requiredClaps = 2, sensitivityLevel = lastSensitivity)
                }

                updateStatusIfChanged("Armado — bata 2 palmas para fazer tocar", lastNotifText).also { lastNotifText = it }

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
                    var checkTick = 0
                    while (isActive && !AlarmController.isRinging.value) {
                        checkTick++
                        val now = System.currentTimeMillis()
                        if (checkTick >= 10) { // ~0.5s
                            checkTick = 0
                            val screenNow = pm?.isInteractive ?: false
                            val stillArmed = synchronized(policyLock) {
                                guardPolicy.updateInactivityDelayMs(prefs.clapInactivityDelaySec * 1000L)
                                if (guardPolicy.screenInteractive != screenNow) {
                                    guardPolicy.onScreenStateChanged(screenNow, now)
                                }
                                guardPolicy.isArmed(now)
                            }
                            if (!stillArmed) {
                                detector.reset()
                                break
                            }
                            if (prefs.clapOnlyOnWifi && !isOnWifi(applicationContext)) {
                                detector.reset()
                                break
                            }
                            if (prefs.clapSensitivity != lastSensitivity) break
                        }

                        val read = recorder.read(buffer, 0, buffer.size)
                        if (read <= 0) {
                            delay(50L)
                            continue
                        }

                        // Se houve impacto fisico no aparelho (ex: batida na mesa/balcao), descarta o pico acustico
                        val vetoedByImpact = synchronized(policyLock) {
                            guardPolicy.isImpactVetoActive(now)
                        }
                        if (vetoedByImpact) {
                            detector.reset()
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

                        if (now - lastTriggerAtMs > 6000L && detector.feedWindow(maxAbs, rms, now)) {
                            val canFire = synchronized(policyLock) { guardPolicy.canTriggerClap(now) }
                            if (canFire) {
                                lastTriggerAtMs = now
                                detector.reset()
                                triggerClapAlarm(prefs)
                                break
                            } else {
                                detector.reset()
                            }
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

    private fun updateStatusIfChanged(newText: String, previousText: String): String {
        _guardStatus.value = newText
        if (newText == previousText) return previousText
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching { nm?.notify(NOTIFICATION_ID, buildNotification(newText)) }
        return newText
    }

    private fun buildInitialStatusText(delaySec: Int, isInteractiveNow: Boolean): String = when {
        isInteractiveNow && delaySec > 0 -> "Em espera: arma após tela apagar e ${delaySec}s imóvel"
        isInteractiveNow -> "Em espera: arma assim que a tela apagar"
        delaySec > 0 -> "Aguardando repouso (${delaySec}s sem movimento)..."
        else -> "Armado — bata 2 palmas para fazer tocar"
    }

    private fun triggerClapAlarm(prefs: CadePreferences) {
        AlarmController.startAlarm(
            context = applicationContext,
            flashTorch = prefs.clapFlashlightEnabled,
            requirePinToStop = false,
            alertTitle = "ESTOU AQUI! (Palmas detectadas)",
            alertMessage = "Toque em PARAR ALARME, aperte qualquer botão de volume ou vire o celular para silenciar.",
            callbackPhone = prefs.lostCallbackPhone,
            launchFullScreenUi = true,
        )
    }

    private fun buildNotification(contentText: String): Notification {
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
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Encontrar por Palmas ativo")
            .setContentText(contentText)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Desativar", stopIntent)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 4301
        private const val ACTION_STOP = "com.gos.cademeucelular.action.STOP_CLAP"
        private const val MOVEMENT_DELTA_THRESHOLD = 0.55f // m/s^2 alem da gravidade
        private const val IMPACT_DELTA_THRESHOLD = 1.35f // impacto seco (mesa/balcao)

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _guardStatus = MutableStateFlow("")
        val guardStatus: StateFlow<String> = _guardStatus.asStateFlow()

        fun hasRecordAudioPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

        fun isOnWifi(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }

        fun start(context: Context): Boolean {
            val intent = Intent(context, ClapDetectorService::class.java)
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ClapDetectorService::class.java)) }
        }
    }
}
