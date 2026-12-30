package com.gos.cademeucelular.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gos.cademeucelular.CadeApplication
import com.gos.cademeucelular.R
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.ui.LostAlertActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Detector puro (testavel em unit tests) de gesto "Virar o celular para silenciar o alarme".
 *
 * - Aguarda uma carencia inicial (`graceMs = 1200ms`) para nao desligar no exato instante do disparo.
 * - Identifica a posicao inicial (tela para cima, em pe ou tela para baixo) e silencia assim que o
 *   usuario vira o aparelho para o lado oposto e mantem por `holdMs = 250ms` (evitando falsos cortes
 *   causados pela propria vibracao da sirene).
 */
class AlarmFlipDetector(
    private val startedAtMs: Long,
    private val graceMs: Long = 1_200L,
    private val holdMs: Long = 250L,
) {
    private enum class InitialFace { UNKNOWN, FACE_UP_OR_UPRIGHT, FACE_DOWN }

    private var initialFace: InitialFace = InitialFace.UNKNOWN
    private var invertedSinceMs: Long = 0L

    fun onAccelerometerZ(z: Float, nowMs: Long): Boolean {
        // Captura a orientacao inicial nos primeiros instantes do alarme
        if (initialFace == InitialFace.UNKNOWN) {
            initialFace = if (z <= -5.5f) InitialFace.FACE_DOWN else InitialFace.FACE_UP_OR_UPRIGHT
        }

        if (nowMs - startedAtMs < graceMs) {
            invertedSinceMs = 0L
            return false
        }

        val isFlippedToOpposite = when (initialFace) {
            InitialFace.FACE_DOWN -> z >= 6.5f
            InitialFace.FACE_UP_OR_UPRIGHT, InitialFace.UNKNOWN -> z <= -6.5f
        }

        if (isFlippedToOpposite) {
            if (invertedSinceMs == 0L) {
                invertedSinceMs = nowMs
                return false
            }
            return (nowMs - invertedSinceMs) >= holdMs
        } else {
            invertedSinceMs = 0L
            return false
        }
    }
}

/**
 * Controla a sirene remota/local de emergencia no canal `STREAM_ALARM` em volume maximo,
 * tocando, vibrando e (opcionalmente) piscando a lanterna mesmo no modo silencioso ou Nao Perturbe.
 *
 * Para tornar o silenciamento instantaneo e intuitivo para qualquer usuario (quando nao ha bloqueio
 * antifurto por PIN):
 * - Exibe notificacao de tela cheia com botao gigante "PARAR ALARME" (funciona com tela bloqueada).
 * - Para ao pressionar qualquer tecla fisica (Volume +, Volume -, Ligar/Desligar, Camera, Midia).
 * - Para ao virar o celular de tela para baixo (ou virar ao contrario).
 */
object AlarmController {
    private const val AUTO_STOP_MS = 180_000L // 3 minutos de seguranca caso nao seja silenciado
    private const val HARDWARE_STOP_GRACE_MS = 1_200L
    private const val ACTIVE_ALARM_NOTIFICATION_ID = 4209
    private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _isRinging = MutableStateFlow(false)
    val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

    private val _isPinRequiredToStop = MutableStateFlow(false)
    val isPinRequiredToStop: StateFlow<Boolean> = _isPinRequiredToStop.asStateFlow()

    private val _lastTriggerSummary = MutableStateFlow("")
    val lastTriggerSummary: StateFlow<String> = _lastTriggerSummary.asStateFlow()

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
    @Volatile
    private var alarmStartedAtMs: Long = 0L

    @Volatile
    private var sensorManager: SensorManager? = null
    @Volatile
    private var flipSensorListener: SensorEventListener? = null
    @Volatile
    private var hardwareStopReceiver: BroadcastReceiver? = null
    @Volatile
    private var registeredAppContext: Context? = null

    @Synchronized
    fun startAlarm(
        context: Context,
        flashTorch: Boolean = false,
        requirePinToStop: Boolean = false,
        alertTitle: String = if (requirePinToStop) "ALARME ANTIFURTO ATIVO" else "ALARME TOCANDO — CadêMeuCelular",
        alertMessage: String = if (requirePinToStop) {
            "Digite seu PIN secreto na tela para desarmar."
        } else {
            "Toque em PARAR ALARME, aperte o volume ou vire o celular para silenciar."
        },
        callbackPhone: String = "",
        launchFullScreenUi: Boolean = true,
    ) {
        val appContext = context.applicationContext
        stopAlarm(appContext)

        alarmStartedAtMs = System.currentTimeMillis()
        _isPinRequiredToStop.value = requirePinToStop
        val timeLabel = runCatching {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(alarmStartedAtMs))
        }.getOrDefault("")
        val cleanTitle = alertTitle.trim().take(60)
        val summary = if (timeLabel.isNotBlank()) "$cleanTitle ($timeLabel)" else cleanTitle
        _lastTriggerSummary.value = summary
        runCatching { CadePreferences(appContext).lastAlarmTriggerSummary = summary }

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

        // Notificacao de alta prioridade com Full-Screen Intent + botao 1-toque "PARAR ALARME"
        postActiveAlarmNotification(
            appContext = appContext,
            title = alertTitle,
            message = alertMessage,
            callbackPhone = callbackPhone,
            requirePinToStop = requirePinToStop,
            launchFullScreenUi = launchFullScreenUi,
        )

        // Quando nao e alarme antifurto protegido por PIN, habilita parada facil por:
        // 1) Virar o celular (acelerometro)
        // 2) Qualquer botao fisico (Volume + / Volume - / Ligar-Desligar)
        if (!requirePinToStop) {
            registerEasyStopHardwareTriggers(appContext)
        }

        val stopTask = Runnable { stopAlarm(appContext) }
        autoStopRunnable = stopTask
        mainHandler.postDelayed(stopTask, AUTO_STOP_MS)
    }

    /**
     * Silencia o alarme ao pressionar qualquer tecla fisica (Volume +, Volume -, Ligar, Camera,
     * Midia, Voltar, etc.) quando o modo PIN antifurto nao estiver ativo.
     * Retorna `true` se o evento foi consumido para silenciar o alarme.
     */
    fun handlePhysicalKey(context: Context, keyCode: Int): Boolean {
        if (!_isRinging.value || _isPinRequiredToStop.value) return false
        val isSupportedKey = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_FOCUS,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_BACK,
            -> true
            else -> false
        }
        if (!isSupportedKey) return false
        stopAlarm(context.applicationContext)
        return true
    }

    @Synchronized
    fun stopAlarm(context: Context? = null) {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        fallbackBeepRunnable?.let { mainHandler.removeCallbacks(it) }
        fallbackBeepRunnable = null
        unregisterEasyStopHardwareTriggers()
        stopTorchBlink(context)

        val notifCtx = context?.applicationContext ?: registeredAppContext
        if (notifCtx != null) {
            val nm = notifCtx.getSystemService(NotificationManager::class.java)
            runCatching { nm?.cancel(ACTIVE_ALARM_NOTIFICATION_ID) }
        }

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

        if (notifCtx != null) {
            if (previousAlarmVolume >= 0) {
                val audioManager = notifCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                runCatching {
                    audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, previousAlarmVolume, 0)
                }
                previousAlarmVolume = -1
            }
            if (restoreDndNone) {
                val notifManager = notifCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (notifManager != null && notifManager.isNotificationPolicyAccessGranted) {
                    runCatching { notifManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE) }
                }
                restoreDndNone = false
            }
        }

        _isPinRequiredToStop.value = false
        _isRinging.value = false
    }

    private fun registerEasyStopHardwareTriggers(appContext: Context) {
        registeredAppContext = appContext
        val detector = AlarmFlipDetector(startedAtMs = alarmStartedAtMs, graceMs = HARDWARE_STOP_GRACE_MS)

        // 1. Sensor de virar o celular (funciona mesmo com tela bloqueada/apagada)
        val sm = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm != null && accel != null) {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
                    if (!_isRinging.value || _isPinRequiredToStop.value) return
                    if (detector.onAccelerometerZ(event.values[2], System.currentTimeMillis())) {
                        mainHandler.post { stopAlarm(appContext) }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager = sm
            flipSensorListener = listener
            runCatching {
                sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            }
        }

        // 2. Teclas fisicas em segundo plano / tela bloqueada (Volume +/- e Botao Ligar-Desligar)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (!_isRinging.value || _isPinRequiredToStop.value) return
                val elapsed = System.currentTimeMillis() - alarmStartedAtMs
                if (elapsed < HARDWARE_STOP_GRACE_MS) return
                when (intent?.action) {
                    ACTION_VOLUME_CHANGED,
                    Intent.ACTION_SCREEN_OFF,
                    -> stopAlarm(appContext)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_VOLUME_CHANGED)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        hardwareStopReceiver = receiver
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
        }
    }

    private fun unregisterEasyStopHardwareTriggers() {
        val listener = flipSensorListener
        if (listener != null) {
            runCatching { sensorManager?.unregisterListener(listener) }
        }
        flipSensorListener = null
        sensorManager = null

        val receiver = hardwareStopReceiver
        val ctx = registeredAppContext
        if (receiver != null && ctx != null) {
            runCatching { ctx.unregisterReceiver(receiver) }
        }
        hardwareStopReceiver = null
    }

    private fun postActiveAlarmNotification(
        appContext: Context,
        title: String,
        message: String,
        callbackPhone: String,
        requirePinToStop: Boolean,
        launchFullScreenUi: Boolean,
    ) {
        registeredAppContext = appContext
        val alertIntent = LostAlertActivity.createIntent(
            context = appContext,
            message = message,
            callbackPhone = callbackPhone,
            alarmActive = true,
            requirePin = requirePinToStop,
        )

        val fullScreenPending = PendingIntent.getActivity(
            appContext,
            ACTIVE_ALARM_NOTIFICATION_ID,
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(appContext, CadeApplication.CHANNEL_ALARM_ACTIVE)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenPending)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)

        if (launchFullScreenUi) {
            builder.setFullScreenIntent(fullScreenPending, true)
        }

        if (!requirePinToStop) {
            val stopPending = PendingIntent.getBroadcast(
                appContext,
                ACTIVE_ALARM_NOTIFICATION_ID + 1,
                Intent(appContext, AlarmStopReceiver::class.java).apply {
                    action = AlarmStopReceiver.ACTION_STOP_ALARM
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "PARAR ALARME AGORA", stopPending)
        }

        val nm = appContext.getSystemService(NotificationManager::class.java)
        runCatching { nm?.notify(ACTIVE_ALARM_NOTIFICATION_ID, builder.build()) }

        if (launchFullScreenUi) {
            runCatching { appContext.startActivity(alertIntent) }
        }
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
