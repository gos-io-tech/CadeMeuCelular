package com.gos.cademeucelular.service

import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Controla a sirene remota/local de emergencia no canal `STREAM_ALARM` em volume maximo,
 * tocando, vibrando e (opcionalmente) piscando a lanterna mesmo no modo silencioso ou Nao Perturbe.
 */
object AlarmController {
    private const val AUTO_STOP_MS = 180_000L // 3 minutos de seguranca caso nao seja silenciado

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _isRinging = MutableStateFlow(false)
    val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var toneGenerator: ToneGenerator? = null
    @Volatile
    private var vibrator: Vibrator? = null
    @Volatile
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile
    private var previousAlarmVolume: Int = -1
    @Volatile
    private var restoreDndNone: Boolean = false
    @Volatile
    private var fallbackBeepRunnable: Runnable? = null
    @Volatile
    private var autoStopRunnable: Runnable? = null
    @Volatile
    private var torchBlinkRunnable: Runnable? = null
    @Volatile
    private var torchCameraId: String? = null
    @Volatile
    private var torchStateOn: Boolean = false

    @Synchronized
    fun startAlarm(context: Context, flashTorch: Boolean = false) {
        val appContext = context.applicationContext
        stopAlarm(appContext)

        // Se o usuario concedeu permissao de Nao Perturbe (DND) e o aparelho estava em Silencio Total,
        // libera alarmes temporariamente e restaura ao parar.
        val notifManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (notifManager != null && notifManager.isNotificationPolicyAccessGranted) {
            runCatching {
                val currentFilter = notifManager.currentInterruptionFilter
                if (currentFilter == NotificationManager.INTERRUPTION_FILTER_NONE) {
                    restoreDndNone = true
                    notifManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                }
            }
        }

        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            previousAlarmVolume = runCatching {
                audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            }.getOrDefault(-1)
            val maxVol = runCatching {
                audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            }.getOrDefault(7)
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
            }
        }

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CadeMeuCelular:AlarmWakeLock")?.apply {
                setReferenceCounted(false)
                acquire(AUTO_STOP_MS + 10_000L)
            }
        }.getOrNull()

        val startedPlayer = startMediaPlayerSiren(appContext)
        if (!startedPlayer) {
            startFallbackToneBeeps()
        }
        startContinuousVibration(appContext)

        _isRinging.value = true

        if (flashTorch) {
            startTorchBlink(appContext)
        }

        val stopTask = Runnable { stopAlarm(appContext) }
        autoStopRunnable = stopTask
        mainHandler.postDelayed(stopTask, AUTO_STOP_MS)
    }

    @Synchronized
    fun stopAlarm(context: Context? = null) {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        fallbackBeepRunnable?.let { mainHandler.removeCallbacks(it) }
        fallbackBeepRunnable = null
        stopTorchBlink(context)

        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null

        runCatching {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        }
        toneGenerator = null

        runCatching { vibrator?.cancel() }
        vibrator = null

        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null

        if (context != null) {
            val appContext = context.applicationContext
            if (previousAlarmVolume >= 0) {
                val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                runCatching {
                    audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, previousAlarmVolume, 0)
                }
                previousAlarmVolume = -1
            }
            if (restoreDndNone) {
                val notifManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (notifManager != null && notifManager.isNotificationPolicyAccessGranted) {
                    runCatching { notifManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE) }
                }
                restoreDndNone = false
            }
        }

        _isRinging.value = false
    }

    private fun startTorchBlink(context: Context) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        val camId = runCatching {
            cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return

        torchCameraId = camId
        torchStateOn = false
        val blink = object : Runnable {
            override fun run() {
                if (!_isRinging.value) return
                torchStateOn = !torchStateOn
                runCatching { cm.setTorchMode(camId, torchStateOn) }
                mainHandler.postDelayed(this, 420L)
            }
        }
        torchBlinkRunnable = blink
        mainHandler.post(blink)
    }

    private fun stopTorchBlink(context: Context?) {
        torchBlinkRunnable?.let { mainHandler.removeCallbacks(it) }
        torchBlinkRunnable = null
        val camId = torchCameraId
        if (context != null && camId != null && torchStateOn) {
            val cm = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            runCatching { cm?.setTorchMode(camId, false) }
        }
        torchStateOn = false
        torchCameraId = null
    }

    private fun startMediaPlayerSiren(context: Context): Boolean {
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return false

        return runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, alarmUri)
                isLooping = true
                setVolume(1.0f, 1.0f)
                prepare()
                start()
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)
    }

    private fun startFallbackToneBeeps() {
        val gen = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 100) }.getOrNull() ?: return
        toneGenerator = gen
        val beepLoop = object : Runnable {
            override fun run() {
                if (!_isRinging.value) return
                runCatching { gen.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 750) }
                mainHandler.postDelayed(this, 1000L)
            }
        }
        fallbackBeepRunnable = beepLoop
        mainHandler.post(beepLoop)
    }

    private fun startContinuousVibration(context: Context) {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        vibrator = vib
        val pattern = longArrayOf(0, 600, 250, 600, 250, 1000, 300)
        runCatching {
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }
}
