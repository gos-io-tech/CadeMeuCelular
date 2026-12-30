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
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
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
import com.gos.cademeucelular.data.ClapPowerPauseReason
import com.gos.cademeucelular.data.ClapPowerSchedulePolicy
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Servico em primeiro plano "Encontrar por Palmas" (100% offline).
 *
 * Blindagem anti-falso-positivo e economia de bateria em standby:
 * - Quando a tela esta ligada ou o aparelho esta fora do Wi-Fi (com "So no Wi-Fi" ativo),
 *   microfone e sensores ficam 100% DESLIGADOS e o loop dorme em espera passiva por eventos;
 * - Com tela apagada, monitora Proximidade (bloqueia imediatamente no bolso/bolsa),
 *   Acelerometro 3D (detecta giro, balanco e impacto) e Detector de Passos (caminhada);
 * - So abre o microfone apos repouso continuo (padrao 60s, ou minimo 4s sem movimento);
 * - Aplica filtro passa-alta + Zero-Crossing Rate + controle de ruido ambiente para
 *   aceitar palmas humanas (1-4 kHz) e rejeitar motos, vento, transito e bolso.
 */
class ClapDetectorService : Service(), SensorEventListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var listenJob: Job? = null
    private val wakeSignal = Channel<Unit>(capacity = Channel.CONFLATED)

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var proximitySensor: Sensor? = null
    private var stepDetectorSensor: Sensor? = null
    private var proximitySensorActive: Boolean = false
    private var motionSensorsActive: Boolean = false

    private var screenReceiverRegistered: Boolean = false
    private var networkCallbackRegistered: Boolean = false
    private var connectivityManager: ConnectivityManager? = null

    private var hasLastAccel: Boolean = false
    private var lastAccelX: Float = 0f
    private var lastAccelY: Float = 0f
    private var lastAccelZ: Float = 0f

    private val policyLock = Any()
    private val guardPolicy = ClapGuardPolicy(inactivityDelayMs = 60_000L)

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val now = System.currentTimeMillis()
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    synchronized(policyLock) {
                        guardPolicy.onScreenStateChanged(isInteractive = false, nowMs = now)
                    }
                    signalLoop()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    synchronized(policyLock) {
                        guardPolicy.onScreenStateChanged(isInteractive = true, nowMs = now)
                    }
                    unregisterSensors()
                    signalLoop()
                }
                Intent.ACTION_POWER_CONNECTED,
                Intent.ACTION_POWER_DISCONNECTED,
                Intent.ACTION_BATTERY_LOW,
                Intent.ACTION_BATTERY_OKAY -> {
                    signalLoop()
                }
            }
        }
    }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            signalLoop()
        }

        override fun onLost(network: Network) {
            signalLoop()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            signalLoop()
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
        val pm = getSystemService(POWER_SERVICE) as? PowerManager
        val isInteractiveNow = pm?.isInteractive ?: true
        synchronized(policyLock) {
            guardPolicy.updateInactivityDelayMs(prefs.clapInactivityDelaySec * 1000L)
            if (!_isRunning.value) {
                guardPolicy.initialize(isScreenInteractive = isInteractiveNow, nowMs = System.currentTimeMillis())
            } else {
                if (guardPolicy.screenInteractive != isInteractiveNow) {
                    guardPolicy.onScreenStateChanged(isInteractiveNow, System.currentTimeMillis())
                }
            }
        }

        registerSystemObservers()

        val initialSub = buildInitialStatusText(
            prefs = prefs,
            isInteractiveNow = isInteractiveNow,
            onWifiNow = isOnWifi(applicationContext),
        )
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
            unregisterAllObservers()
            _isRunning.value = false
            _guardStatus.value = "Abra o app para reativar a escuta de palmas."
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        if (listenJob == null || listenJob?.isActive != true) {
            startListeningLoop()
        } else {
            signalLoop()
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            START_NOT_STICKY
        } else {
            START_STICKY
        }
    }

    override fun onDestroy() {
        listenJob?.cancel()
        listenJob = null
        wakeSignal.close()
        unregisterAllObservers()
        scope.cancel()
        _isRunning.value = false
        _guardStatus.value = ""
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val now = System.currentTimeMillis()
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange.coerceAtLeast(1f)
                val nearThreshold = minOf(maxRange, 3f)
                val isNear = event.values[0] < nearThreshold
                val changed = synchronized(policyLock) {
                    val prev = guardPolicy.inPocketOrCovered
                    guardPolicy.onProximityChanged(isNear, now)
                    prev != isNear
                }
                if (changed) signalLoop()
            }

            Sensor.TYPE_STEP_DETECTOR -> {
                synchronized(policyLock) {
                    guardPolicy.onStepDetected(now)
                }
                signalLoop()
            }

            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val magnitude = sqrt((x * x) + (y * y) + (z * z))
                val linearDelta = abs(magnitude - SensorManager.GRAVITY_EARTH)

                val vectorDelta = if (hasLastAccel) {
                    val dx = x - lastAccelX
                    val dy = y - lastAccelY
                    val dz = z - lastAccelZ
                    sqrt((dx * dx) + (dy * dy) + (dz * dz))
                } else {
                    0f
                }
                lastAccelX = x
                lastAccelY = y
                lastAccelZ = z
                hasLastAccel = true

                if (linearDelta >= IMPACT_DELTA_THRESHOLD || vectorDelta >= IMPACT_VECTOR_DELTA_THRESHOLD) {
                    synchronized(policyLock) {
                        guardPolicy.onPhysicalImpact(now)
                    }
                } else if (linearDelta >= MOVEMENT_DELTA_THRESHOLD || vectorDelta >= MOVEMENT_VECTOR_DELTA_THRESHOLD) {
                    synchronized(policyLock) {
                        guardPolicy.onMovementDetected(now, isSharpImpact = false)
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun signalLoop() {
        wakeSignal.trySend(Unit)
    }

    private fun registerSystemObservers() {
        if (!screenReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_BATTERY_LOW)
                addAction(Intent.ACTION_BATTERY_OKAY)
            }
            ContextCompat.registerReceiver(
                this,
                screenReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenReceiverRegistered = true
        }
        if (!networkCallbackRegistered) {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager
            connectivityManager = cm
            if (cm != null) {
                val req = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build()
                runCatching {
                    cm.registerNetworkCallback(req, wifiCallback)
                    networkCallbackRegistered = true
                }
            }
        }
    }

    private fun ensureSensorsRegistered(includeMotion: Boolean) {
        val sm = sensorManager ?: (getSystemService(SENSOR_SERVICE) as? SensorManager)?.also {
            sensorManager = it
        } ?: return

        if (!proximitySensorActive) {
            proximitySensor = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)
            proximitySensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            proximitySensorActive = true
        }

        if (includeMotion && !motionSensorsActive) {
            hasLastAccel = false
            accelerometer = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            stepDetectorSensor = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
            accelerometer?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            stepDetectorSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            motionSensorsActive = true
        } else if (!includeMotion && motionSensorsActive) {
            unregisterMotionSensorsOnly()
        }
    }

    private fun unregisterMotionSensorsOnly() {
        if (!motionSensorsActive) return
        val sm = sensorManager
        if (sm != null) {
            accelerometer?.let { runCatching { sm.unregisterListener(this, it) } }
            stepDetectorSensor?.let { runCatching { sm.unregisterListener(this, it) } }
        }
        motionSensorsActive = false
        hasLastAccel = false
    }

    private fun unregisterSensors() {
        if (!proximitySensorActive && !motionSensorsActive) return
        runCatching { sensorManager?.unregisterListener(this) }
        proximitySensorActive = false
        motionSensorsActive = false
        hasLastAccel = false
        synchronized(policyLock) {
            // Reseta estado de proximidade ao desligar sensores para nao manter leitura obsoleta
            if (guardPolicy.inPocketOrCovered) {
                guardPolicy.onProximityChanged(isNear = false, nowMs = System.currentTimeMillis())
            }
        }
    }

    private fun unregisterAllObservers() {
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        if (networkCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(wifiCallback) }
            networkCallbackRegistered = false
        }
        unregisterSensors()
        sensorManager = null
        accelerometer = null
        proximitySensor = null
        stepDetectorSensor = null
        connectivityManager = null
    }

    @SuppressLint("MissingPermission")
    private fun startListeningLoop() {
        listenJob?.cancel()
        listenJob = scope.launch {
            val prefs = CadePreferences(applicationContext)
            val pm = getSystemService(POWER_SERVICE) as? PowerManager
            // 8 kHz (Nyquist 4 kHz) cobre toda a faixa de palmas (1-3.5 kHz) com metade da CPU
            // e blocos de 200ms fatiados em 4 sub-janelas de 50ms reduzem 4x os wakeups da thread.
            val sampleRate = 8000
            val subWindowSamples = 400 // 50ms por sub-janela
            val subWindowsPerRead = 4
            val readChunkSamples = subWindowSamples * subWindowsPerRead // 200ms por leitura
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(readChunkSamples * 4)

            val buffer = ShortArray(readChunkSamples)
            var lastSensitivity = prefs.clapSensitivity
            var lastRequiredClaps = prefs.clapRequiredCount
            var detector = ClapPatternDetector(
                requiredClaps = lastRequiredClaps,
                sensitivityLevel = lastSensitivity,
            )
            var lastTriggerAtMs = 0L
            var lastNotifText = ""

            while (isActive) {
                val nowLoop = System.currentTimeMillis()
                val delaySec = prefs.clapInactivityDelaySec
                val onlyOnWifi = prefs.clapOnlyOnWifi
                val requiredClaps = prefs.clapRequiredCount
                val isInteractive = pm?.isInteractive ?: false

                if (AlarmController.isRinging.value) {
                    detector.reset()
                    unregisterSensors()
                    lastNotifText = updateStatusIfChanged("Sirene tocando agora", lastNotifText)
                    withTimeoutOrNull(1_500L) { wakeSignal.receive() }
                    continue
                }

                // 0) Economia inteligente: carregador, bateria baixa (<= 20%) ou madrugada (23h-07h)
                val powerPause = evaluateCurrentPowerPause(prefs)
                val powerPauseResult: Pair<String, Long>? = when (powerPause) {
                    ClapPowerPauseReason.NONE -> null
                    ClapPowerPauseReason.CHARGING ->
                        "Pausado no carregador (economia de bateria)" to 300_000L
                    ClapPowerPauseReason.LOW_BATTERY ->
                        "Pausado (bateria ≤ ${prefs.clapLowBatteryPausePercent}% — preservando GPS)" to 180_000L
                    ClapPowerPauseReason.NIGHT_HOURS -> {
                        val cal = Calendar.getInstance()
                        val untilEnd = ClapPowerSchedulePolicy.millisUntilNightWindowEnds(
                            hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                            minuteOfHour = cal.get(Calendar.MINUTE),
                        ).coerceAtMost(15 * 60_000L)
                        "Pausa noturna (23h–07h — economia de bateria)" to untilEnd
                    }
                }
                if (powerPauseResult != null) {
                    detector.reset()
                    unregisterSensors()
                    lastNotifText = updateStatusIfChanged(powerPauseResult.first, lastNotifText)
                    withTimeoutOrNull(powerPauseResult.second) { wakeSignal.receive() }
                    continue
                }

                // 1) Fora do Wi-Fi (rua/transito): desliga sensores e microfone e dorme ate conectar Wi-Fi
                if (onlyOnWifi && !isOnWifi(applicationContext)) {
                    detector.reset()
                    unregisterSensors()
                    lastNotifText = updateStatusIfChanged(
                        "Pausado na rua (aguardando Wi-Fi)",
                        lastNotifText,
                    )
                    withTimeoutOrNull(60_000L) { wakeSignal.receive() }
                    continue
                }

                // 2) Tela ligada: celular em uso -> desliga sensores e dorme passivamente ate SCREEN_OFF
                if (isInteractive) {
                    detector.reset()
                    synchronized(policyLock) {
                        guardPolicy.updateInactivityDelayMs(delaySec * 1000L)
                        if (!guardPolicy.screenInteractive) {
                            guardPolicy.onScreenStateChanged(isInteractive = true, nowMs = nowLoop)
                        }
                    }
                    unregisterSensors()
                    val statusMsg = if (delaySec > 0) {
                        "Em espera: arma após tela apagar e ${delaySec}s imóvel"
                    } else {
                        "Em espera: arma assim que a tela apagar e parar"
                    }
                    lastNotifText = updateStatusIfChanged(statusMsg, lastNotifText)
                    withTimeoutOrNull(60_000L) { wakeSignal.receive() }
                    continue
                }

                // 3) Tela apagada + Wi-Fi elegivel: avalia bolso e repouso
                val (armed, inPocket, remainingSec) = synchronized(policyLock) {
                    guardPolicy.updateInactivityDelayMs(delaySec * 1000L)
                    if (guardPolicy.screenInteractive) {
                        guardPolicy.onScreenStateChanged(isInteractive = false, nowMs = nowLoop)
                    }
                    Triple(
                        guardPolicy.isArmed(nowLoop),
                        guardPolicy.inPocketOrCovered,
                        guardPolicy.remainingCooldownSec(nowLoop),
                    )
                }

                // 4) No bolso / bolsa / coberto: desliga acelerometro/passos e mantem so proximidade
                if (inPocket) {
                    detector.reset()
                    ensureSensorsRegistered(includeMotion = false)
                    lastNotifText = updateStatusIfChanged(
                        "Pausado (no bolso ou coberto)",
                        lastNotifText,
                    )
                    withTimeoutOrNull(30_000L) { wakeSignal.receive() }
                    continue
                }

                ensureSensorsRegistered(includeMotion = true)

                // 5) Aguardando repouso continuo (sem movimento nem passos)
                if (!armed) {
                    detector.reset()
                    val uiMsg = "Aguardando repouso (${remainingSec}s sem movimento)..."
                    _guardStatus.value = uiMsg
                    // Evita spammar Binder IPC na notificacao a cada segundo (atualiza a cada ~15s)
                    val coarseBucket = ((remainingSec + 14) / 15) * 15
                    val notifMsg = "Aguardando repouso (~${coarseBucket}s sem movimento)..."
                    if (notifMsg != lastNotifText) {
                        lastNotifText = updateStatusIfChanged(notifMsg, lastNotifText)
                        _guardStatus.value = uiMsg
                    }
                    val sleepMs = if (remainingSec > 5) 2_000L else 1_000L
                    withTimeoutOrNull(sleepMs) { wakeSignal.receive() }
                    continue
                }

                if (prefs.clapSensitivity != lastSensitivity || requiredClaps != lastRequiredClaps) {
                    lastSensitivity = prefs.clapSensitivity
                    lastRequiredClaps = requiredClaps
                    detector = ClapPatternDetector(
                        requiredClaps = lastRequiredClaps,
                        sensitivityLevel = lastSensitivity,
                    )
                }

                lastNotifText = updateStatusIfChanged(
                    "Armado — bata $lastRequiredClaps palmas para fazer tocar",
                    lastNotifText,
                )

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
                    delay(3_000L)
                    continue
                }

                try {
                    recorder.startRecording()
                    var checkTick = 0
                    var powerCheckTick = 0
                    while (isActive && !AlarmController.isRinging.value) {
                        checkTick++
                        powerCheckTick++
                        val now = System.currentTimeMillis()
                        if (checkTick >= 2) { // ~400ms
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
                            if (prefs.clapSensitivity != lastSensitivity ||
                                prefs.clapRequiredCount != lastRequiredClaps
                            ) {
                                break
                            }
                        }
                        if (powerCheckTick >= 15) { // ~3s
                            powerCheckTick = 0
                            if (evaluateCurrentPowerPause(prefs) != ClapPowerPauseReason.NONE) {
                                detector.reset()
                                break
                            }
                        }

                        val read = recorder.read(buffer, 0, buffer.size)
                        if (read <= 0) {
                            delay(50L)
                            continue
                        }

                        // Descarta pico acustico se houve impacto, passo ou se entrou no bolso
                        val vetoed = synchronized(policyLock) {
                            guardPolicy.inPocketOrCovered || guardPolicy.isImpactVetoActive(now)
                        }
                        if (vetoed) {
                            detector.reset()
                            if (synchronized(policyLock) { guardPolicy.inPocketOrCovered }) break
                            continue
                        }

                        val sliceCount = (read / subWindowSamples).coerceAtLeast(1)
                        var triggered = false
                        for (sliceIdx in 0 until sliceCount) {
                            val start = sliceIdx * subWindowSamples
                            val end = minOf(start + subWindowSamples, read)
                            val count = end - start
                            if (count < 8) continue

                            var maxAbs = 0.0
                            var sumSquares = 0.0
                            var hpSumSquares = 0.0
                            var zeroCrossings = 0
                            var prev = buffer[start].toDouble()
                            for (i in start until end) {
                                val cur = buffer[i].toDouble()
                                val av = abs(cur)
                                if (av > maxAbs) maxAbs = av
                                sumSquares += cur * cur
                                if (i > start) {
                                    val diff = (cur - prev) * 0.5
                                    hpSumSquares += diff * diff
                                    if ((cur >= 0.0 && prev < 0.0) || (cur < 0.0 && prev >= 0.0)) {
                                        zeroCrossings++
                                    }
                                    prev = cur
                                }
                            }
                            val rms = sqrt(sumSquares / count)
                            val hpRms = sqrt(hpSumSquares / count)
                            val highFreqRatio = if (rms > 1.0) hpRms / rms else 0.0
                            val zcr = zeroCrossings.toDouble() / (count - 1).coerceAtLeast(1)
                            val sliceNowMs = now - ((sliceCount - 1 - sliceIdx) * 50L)

                            if (sliceNowMs - lastTriggerAtMs > 6_000L &&
                                detector.feedWindow(maxAbs, rms, sliceNowMs, highFreqRatio, zcr)
                            ) {
                                val canFire = synchronized(policyLock) { guardPolicy.canTriggerClap(sliceNowMs) }
                                if (canFire) {
                                    lastTriggerAtMs = sliceNowMs
                                    detector.reset()
                                    triggerClapAlarm(prefs)
                                    triggered = true
                                    break
                                } else {
                                    detector.reset()
                                }
                            }
                        }
                        if (triggered) break
                    }
                } catch (_: Throwable) {
                    delay(1_500L)
                } finally {
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                }
            }
        }
    }

    private fun readBatteryState(): Pair<Boolean, Int> {
        val intent = runCatching {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return false to 100
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) ((level * 100) / scale).coerceIn(0, 100) else 100
        return isCharging to pct
    }

    private fun evaluateCurrentPowerPause(prefs: CadePreferences): ClapPowerPauseReason {
        val (isCharging, batteryPct) = readBatteryState()
        val hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return ClapPowerSchedulePolicy.evaluatePauseReason(
            isCharging = isCharging,
            batteryPercent = batteryPct,
            hourOfDay = hourOfDay,
            pauseWhileCharging = prefs.clapPauseWhileCharging,
            nightPauseEnabled = prefs.clapNightPauseEnabled,
            lowBatteryThresholdPercent = prefs.clapLowBatteryPausePercent,
        )
    }

    private fun updateStatusIfChanged(
        newText: String,
        previousText: String,
    ): String {
        _guardStatus.value = newText
        if (newText == previousText) return previousText
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
        runCatching { nm?.notify(NOTIFICATION_ID, buildNotification(newText)) }
        return newText
    }

    private fun buildInitialStatusText(
        prefs: CadePreferences,
        isInteractiveNow: Boolean,
        onWifiNow: Boolean,
    ): String {
        val delaySec = prefs.clapInactivityDelaySec
        val onlyOnWifi = prefs.clapOnlyOnWifi
        val requiredClaps = prefs.clapRequiredCount
        return when (evaluateCurrentPowerPause(prefs)) {
            ClapPowerPauseReason.CHARGING -> "Pausado no carregador (economia de bateria)"
            ClapPowerPauseReason.LOW_BATTERY ->
                "Pausado (bateria ≤ ${prefs.clapLowBatteryPausePercent}% — preservando GPS)"
            ClapPowerPauseReason.NIGHT_HOURS -> "Pausa noturna (23h–07h — economia de bateria)"
            ClapPowerPauseReason.NONE -> when {
                onlyOnWifi && !onWifiNow -> "Pausado na rua (aguardando Wi-Fi)"
                isInteractiveNow && delaySec > 0 -> "Em espera: arma após tela apagar e ${delaySec}s imóvel"
                isInteractiveNow -> "Em espera: arma assim que a tela apagar e parar"
                delaySec > 0 -> "Aguardando repouso (${delaySec}s sem movimento)..."
                else -> "Armado — bata $requiredClaps palmas para fazer tocar"
            }
        }
    }

    private fun triggerClapAlarm(prefs: CadePreferences) {
        val count = prefs.clapRequiredCount
        AlarmController.startAlarm(
            context = applicationContext,
            flashTorch = prefs.clapFlashlightEnabled,
            requirePinToStop = false,
            alertTitle = "ESTOU AQUI! ($count palmas detectadas)",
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
        private const val MOVEMENT_DELTA_THRESHOLD = 0.50f // m/s^2 alem da gravidade
        private const val MOVEMENT_VECTOR_DELTA_THRESHOLD = 0.45f // mudanca 3D (giro/balanco no bolso)
        private const val IMPACT_DELTA_THRESHOLD = 1.35f // impacto seco (mesa/balcao)
        private const val IMPACT_VECTOR_DELTA_THRESHOLD = 2.20f // impacto/movimento brusco 3D

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _guardStatus = MutableStateFlow("")
        val guardStatus: StateFlow<String> = _guardStatus.asStateFlow()

        fun hasRecordAudioPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

        fun isOnWifi(context: Context): Boolean {
            val cm = context.getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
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
