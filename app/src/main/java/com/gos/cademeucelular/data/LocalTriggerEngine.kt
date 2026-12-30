package com.gos.cademeucelular.data

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

data class ParsedLocalCommand(
    val type: RemoteCommandType,
    val pin: String,
    val payloadMessage: String = "",
    val includeLocationReply: Boolean = false,
)

/**
 * Parser unificado para gatilhos diretos recebidos no aparelho via SMS offline ou notificacao
 * do WhatsApp pessoal (sem precisar de servidor/Meta).
 *
 * Exige prefixo explicito (`CadeMeuCelular` ou `CMC`) + acao + PIN de 4 a 8 digitos para
 * nunca disparar acidentalmente com conversas comuns.
 *
 * Exemplos aceitos:
 * - `CadeMeuCelular_bip_1234`
 * - `CadeMeuCelular_gps_1234`
 * - `CadeMeuCelular bip 1234`
 * - `CMC_parar_1234`
 * - `CadeMeuCelular_perdido_1234 Devolva meu celular!`
 * - `CadeMeuCelular_bloquear_1234`
 * - `CadeMeuCelular_achei_1234`
 */
object LocalTriggerParser {

    private val PREFIXES = setOf("cademeucelular", "cmc")

    private val ACTION_MAP: Map<String, Pair<RemoteCommandType, Boolean>> = mapOf(
        "bip" to (RemoteCommandType.RING_ALARM to false),
        "bipar" to (RemoteCommandType.RING_ALARM to false),
        "tocar" to (RemoteCommandType.RING_ALARM to false),
        "sirene" to (RemoteCommandType.RING_ALARM to false),
        "alarme" to (RemoteCommandType.RING_ALARM to false),
        "apitar" to (RemoteCommandType.RING_ALARM to false),
        "ring" to (RemoteCommandType.RING_ALARM to false),

        "parar" to (RemoteCommandType.STOP_ALARM to false),
        "silenciar" to (RemoteCommandType.STOP_ALARM to false),
        "silencio" to (RemoteCommandType.STOP_ALARM to false),
        "stop" to (RemoteCommandType.STOP_ALARM to false),

        "gps" to (RemoteCommandType.LOCATE_NOW to true),
        "localizar" to (RemoteCommandType.LOCATE_NOW to true),
        "onde" to (RemoteCommandType.LOCATE_NOW to true),
        "mapa" to (RemoteCommandType.LOCATE_NOW to true),
        "status" to (RemoteCommandType.LOCATE_NOW to true),
        "locate" to (RemoteCommandType.LOCATE_NOW to true),

        "perdido" to (RemoteCommandType.START_LOST_MODE to true),
        "roubo" to (RemoteCommandType.START_LOST_MODE to true),
        "roubado" to (RemoteCommandType.START_LOST_MODE to true),
        "lost" to (RemoteCommandType.START_LOST_MODE to true),

        "achei" to (RemoteCommandType.STOP_LOST_MODE to false),
        "encontrei" to (RemoteCommandType.STOP_LOST_MODE to false),
        "desativar" to (RemoteCommandType.STOP_LOST_MODE to false),

        "bloquear" to (RemoteCommandType.LOCK_NOW to false),
        "trancar" to (RemoteCommandType.LOCK_NOW to false),
        "lock" to (RemoteCommandType.LOCK_NOW to false),

        "msg" to (RemoteCommandType.SHOW_MESSAGE to false),
        "mensagem" to (RemoteCommandType.SHOW_MESSAGE to false),
        "aviso" to (RemoteCommandType.SHOW_MESSAGE to false),
        "tela" to (RemoteCommandType.SHOW_MESSAGE to false),
    )

    private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]")

    private val HEADER_REGEX = Regex(
        pattern = """(?i)(?:^|[\s\n:;•\-—*`~"'(\[])(cademeucelular|cmc)[\s_:\-/]+([a-zA-ZÀ-ÿ]+)[\s_:\-/]+(\d{4,8})(?:[\s_:\-/]+(.+))?$""",
    )

    fun isValidPin(pin: String): Boolean = pin.trim().matches(Regex("^\\d{4,8}$"))

    fun hashPin(salt: String, pin: String): String {
        val cleanSalt = salt.trim()
        val cleanPin = pin.trim()
        if (cleanSalt.isEmpty() || !isValidPin(cleanPin)) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$cleanSalt:$cleanPin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(salt: String, pin: String, storedHash: String): Boolean {
        if (storedHash.length != 64) return false
        val computed = hashPin(salt, pin)
        if (computed.length != 64) return false
        val expected = storedHash.lowercase(Locale.ROOT)
        var diff = 0
        for (i in 0 until 64) {
            diff = diff or (computed[i].code xor expected[i].code)
        }
        return diff == 0
    }

    fun parse(rawText: String?): ParsedLocalCommand? {
        val cleanedText = sanitizeNotificationText(rawText)
        if (cleanedText.length < 10) return null

        // Procura por linha (da mais recente para a mais antiga) para suportar notificacoes agrupadas do WhatsApp
        val lines = cleanedText.lines()
            .map { it.trim().trim('*', '~', '`', '"', '\'') }
            .filter { it.isNotEmpty() }
        for (line in lines.asReversed()) {
            val match = HEADER_REGEX.find(line) ?: continue
            val prefix = normalizeWord(match.groupValues[1])
            if (prefix !in PREFIXES) continue

            val verb = normalizeWord(match.groupValues[2])
            val actionPair = ACTION_MAP[verb] ?: continue
            val pin = match.groupValues[3].trim()
            if (!isValidPin(pin)) continue

            val extraMessage = match.groupValues.getOrNull(4)?.trim()?.trim('*', '~', '`').orEmpty().take(240)
            if (actionPair.first == RemoteCommandType.SHOW_MESSAGE && extraMessage.isBlank()) {
                continue
            }

            return ParsedLocalCommand(
                type = actionPair.first,
                pin = pin,
                payloadMessage = extraMessage,
                includeLocationReply = actionPair.second,
            )
        }
        return null
    }

    private fun sanitizeNotificationText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(INVISIBLE_CHARS_REGEX, "")
            .replace('\u00A0', ' ')
            .trim()
    }

    private fun normalizeWord(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        return normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .trim()
            .lowercase(Locale.ROOT)
    }
}

/**
 * Detector leve e deterministico de padrao de palmas (2 ou 3 impulsos curtos seguidos).
 *
 * Blindagem anti-falso-positivo (moto, transito, vento, bolso):
 * - Exige pico agudo acima do ruido de fundo (`maxAbs` e `crestRatio`);
 * - Exige energia de alta frequencia (`highFreqRatio` via filtro passa-alta) e
 *   taxa de cruzamento por zero (`zeroCrossingRate`) compativeis com palma humana (1-4 kHz),
 *   rejeitando sons graves como escapamento de moto, motor, vento e batida no bolso;
 * - Rejeita disparos quando o ruido continuo do ambiente (`noiseFloor`) indica rua/transito intenso.
 */
class ClapPatternDetector(
    private val requiredClaps: Int = 2,
    private val minIntervalMs: Long = 200L,
    private val maxIntervalMs: Long = 950L,
    private val sensitivityLevel: Int = 1, // 0 = baixa, 1 = media, 2 = alta
) {
    private var noiseFloor: Double = 900.0
    private var inPeak: Boolean = false
    private var peakStartMs: Long = 0L
    private var peakMaxHighFreqRatio: Double = 0.0
    private var peakMaxZcr: Double = 0.0
    private var lastClapMs: Long = 0L
    private var clapCount: Int = 0

    private val peakThresholdMultiplier: Double
        get() = when (sensitivityLevel) {
            0 -> 4.4
            2 -> 2.6
            else -> 3.3
        }

    private val minAbsolutePeak: Double
        get() = when (sensitivityLevel) {
            0 -> 13500.0
            2 -> 6800.0
            else -> 9500.0
        }

    private val minCrestRatio: Double
        get() = when (sensitivityLevel) {
            0 -> 2.3
            2 -> 1.8
            else -> 2.0
        }

    private val minHighFreqRatio: Double
        get() = when (sensitivityLevel) {
            0 -> 0.34
            2 -> 0.24
            else -> 0.28
        }

    private val minZeroCrossingRate: Double
        get() = when (sensitivityLevel) {
            0 -> 0.12
            2 -> 0.08
            else -> 0.10
        }

    private val maxAmbientNoiseFloor: Double
        get() = when (sensitivityLevel) {
            0 -> 2400.0
            2 -> 4200.0
            else -> 3200.0
        }

    /**
     * Alimenta uma janela de audio (~40-60ms) com amplitude de pico (`maxAbs`), RMS (`rms`),
     * razao de alta frequencia (`highFreqRatio` = hpRms / rms) e taxa de cruzamento por zero (`zeroCrossingRate`).
     * Retorna `true` no exato instante em que a sequencia de palmas e completada.
     */
    fun feedWindow(
        maxAbs: Double,
        rms: Double,
        nowMs: Long,
        highFreqRatio: Double = 0.55,
        zeroCrossingRate: Double = 0.22,
    ): Boolean {
        // Reseta contagem se passou tempo demais desde a ultima palma
        if (clapCount > 0 && nowMs - lastClapMs > maxIntervalMs) {
            clapCount = 0
        }

        // Ambiente muito barulhento (transito, moto, musica alta): nao dispara
        if (noiseFloor > maxAmbientNoiseFloor && !inPeak) {
            noiseFloor = (noiseFloor * 0.90 + rms.coerceAtLeast(300.0) * 0.10).coerceIn(300.0, 12000.0)
            clapCount = 0
            return false
        }

        val threshold = maxOf(minAbsolutePeak, noiseFloor * peakThresholdMultiplier)
        val crestRatio = if (rms > 1.0) maxAbs / rms else 0.0

        val isLoudImpulse = maxAbs >= threshold && crestRatio >= minCrestRatio

        if (isLoudImpulse) {
            if (!inPeak) {
                inPeak = true
                peakStartMs = nowMs
                peakMaxHighFreqRatio = highFreqRatio
                peakMaxZcr = zeroCrossingRate
            } else {
                if (highFreqRatio > peakMaxHighFreqRatio) peakMaxHighFreqRatio = highFreqRatio
                if (zeroCrossingRate > peakMaxZcr) peakMaxZcr = zeroCrossingRate
                if (nowMs - peakStartMs > 240L) {
                    // Som sustentado (grito, motor, musica, TV) -> nao e palma
                    clapCount = 0
                }
            }
            return false
        }

        // Atualiza piso de ruido lentamente apenas quando nao esta em pico
        noiseFloor = (noiseFloor * 0.90 + rms.coerceAtLeast(300.0) * 0.10).coerceIn(300.0, 12000.0)

        if (inPeak) {
            val peakDuration = nowMs - peakStartMs
            val spectralValid = peakMaxHighFreqRatio >= minHighFreqRatio &&
                peakMaxZcr >= minZeroCrossingRate
            inPeak = false
            peakMaxHighFreqRatio = 0.0
            peakMaxZcr = 0.0

            if (peakDuration in 1L..220L && spectralValid) {
                val delta = nowMs - lastClapMs
                if (clapCount == 0 || delta in minIntervalMs..maxIntervalMs) {
                    clapCount += 1
                    lastClapMs = nowMs
                    if (clapCount >= requiredClaps.coerceIn(2, 3)) {
                        clapCount = 0
                        lastClapMs = nowMs
                        return true
                    }
                } else if (delta > maxIntervalMs) {
                    clapCount = 1
                    lastClapMs = nowMs
                }
            }
        }

        return false
    }

    fun reset() {
        inPeak = false
        peakStartMs = 0L
        peakMaxHighFreqRatio = 0.0
        peakMaxZcr = 0.0
        lastClapMs = 0L
        clapCount = 0
    }
}

/**
 * Politica anti-falso-positivo para o Modo Palmas (100% deterministica e testavel em JVM):
 * - Exige tela apagada (`screenInteractive == false`);
 * - Bloqueia imediatamente se o sensor de proximidade indicar bolso/bolsa (`inPocketOrCovered == true`);
 * - Exige tempo continuo de inatividade de tela E inatividade de movimento (padrao 60s,
 *   e veto minimo de 4s de movimento mesmo se a carencia for configurada para 0s);
 * - Veta qualquer pico sonoro que ocorra junto com impacto fisico ou passo detectado.
 */
class ClapGuardPolicy(
    inactivityDelayMs: Long = 60_000L,
    private val impactVetoWindowMs: Long = 2_000L,
    private val minMotionSilenceMs: Long = 4_000L,
) {
    var inactivityDelayMs: Long = inactivityDelayMs.coerceAtLeast(0L)
        private set

    var screenInteractive: Boolean = true
        private set
    var inPocketOrCovered: Boolean = false
        private set
    var lastScreenOffAtMs: Long = 0L
        private set
    var lastMovementAtMs: Long = 0L
        private set
    var lastImpactAtMs: Long = Long.MIN_VALUE / 2
        private set

    fun initialize(isScreenInteractive: Boolean, nowMs: Long) {
        screenInteractive = isScreenInteractive
        lastScreenOffAtMs = nowMs
        lastMovementAtMs = nowMs
    }

    fun updateInactivityDelayMs(delayMs: Long) {
        inactivityDelayMs = delayMs.coerceAtLeast(0L)
    }

    fun onScreenStateChanged(isInteractive: Boolean, nowMs: Long) {
        screenInteractive = isInteractive
        if (!isInteractive) {
            lastScreenOffAtMs = nowMs
        } else {
            lastMovementAtMs = nowMs
        }
    }

    fun onProximityChanged(isNear: Boolean, nowMs: Long) {
        inPocketOrCovered = isNear
        if (isNear) {
            lastMovementAtMs = nowMs
            lastImpactAtMs = nowMs
        } else {
            // Ao tirar do bolso, reinicia a janela de repouso antes de armar
            lastMovementAtMs = nowMs
        }
    }

    fun onMovementDetected(nowMs: Long, isSharpImpact: Boolean = false) {
        lastMovementAtMs = nowMs
        if (isSharpImpact) {
            lastImpactAtMs = nowMs
        }
    }

    fun onStepDetected(nowMs: Long) {
        lastMovementAtMs = nowMs
        lastImpactAtMs = nowMs
    }

    fun onPhysicalImpact(nowMs: Long) {
        lastImpactAtMs = nowMs
        lastMovementAtMs = nowMs
    }

    /** Tempo restante em segundos ate armar (0 = pronto/armado se a tela estiver desligada e fora do bolso). */
    fun remainingCooldownSec(nowMs: Long): Int {
        if (screenInteractive) return (inactivityDelayMs / 1000L).toInt()
        if (inPocketOrCovered) return (maxOf(inactivityDelayMs, minMotionSilenceMs) / 1000L).toInt()
        val effectiveDelay = if (inactivityDelayMs <= 0L) minMotionSilenceMs else maxOf(inactivityDelayMs, minMotionSilenceMs)
        val refTime = if (inactivityDelayMs <= 0L) lastMovementAtMs else maxOf(lastScreenOffAtMs, lastMovementAtMs)
        val elapsed = (nowMs - refTime).coerceAtLeast(0L)
        val remaining = (effectiveDelay - elapsed).coerceAtLeast(0L)
        return ((remaining + 999L) / 1000L).toInt()
    }

    fun isArmed(nowMs: Long): Boolean {
        if (screenInteractive) return false
        if (inPocketOrCovered) return false
        if ((nowMs - lastMovementAtMs) < minMotionSilenceMs) return false
        if (inactivityDelayMs <= 0L) return true
        val refTime = maxOf(lastScreenOffAtMs, lastMovementAtMs)
        return (nowMs - refTime) >= inactivityDelayMs
    }

    fun isImpactVetoActive(nowMs: Long): Boolean {
        return (nowMs - lastImpactAtMs) in 0L..impactVetoWindowMs
    }

    fun canTriggerClap(nowMs: Long): Boolean {
        return isArmed(nowMs) && !isImpactVetoActive(nowMs)
    }
}

enum class ClapPowerPauseReason {
    NONE,
    CHARGING,
    NIGHT_HOURS,
    LOW_BATTERY,
}

/**
 * Politica de economia de bateria para o Modo Palmas (100% deterministica e testavel em JVM):
 * - Pausa enquanto estiver no carregador (o usuario ja sabe onde o aparelho esta);
 * - Pausa abaixo de um limite seguro de bateria (padrao 20%) para preservar GPS/WhatsApp/SMS;
 * - Pausa automaticamente na madrugada (padrao 23h as 07h) para zerar drenagem durante o sono.
 */
object ClapPowerSchedulePolicy {
    const val DEFAULT_NIGHT_START_HOUR = 23
    const val DEFAULT_NIGHT_END_HOUR = 7

    fun isWithinNightWindow(
        hourOfDay: Int,
        startHour: Int = DEFAULT_NIGHT_START_HOUR,
        endHour: Int = DEFAULT_NIGHT_END_HOUR,
    ): Boolean {
        val h = hourOfDay.coerceIn(0, 23)
        return if (startHour <= endHour) {
            h in startHour until endHour
        } else {
            h >= startHour || h < endHour
        }
    }

    fun evaluatePauseReason(
        isCharging: Boolean,
        batteryPercent: Int,
        hourOfDay: Int,
        pauseWhileCharging: Boolean,
        nightPauseEnabled: Boolean,
        lowBatteryThresholdPercent: Int,
        nightStartHour: Int = DEFAULT_NIGHT_START_HOUR,
        nightEndHour: Int = DEFAULT_NIGHT_END_HOUR,
    ): ClapPowerPauseReason {
        if (pauseWhileCharging && isCharging) return ClapPowerPauseReason.CHARGING
        if (lowBatteryThresholdPercent > 0 && batteryPercent in 0..lowBatteryThresholdPercent) {
            return ClapPowerPauseReason.LOW_BATTERY
        }
        if (nightPauseEnabled && isWithinNightWindow(hourOfDay, nightStartHour, nightEndHour)) {
            return ClapPowerPauseReason.NIGHT_HOURS
        }
        return ClapPowerPauseReason.NONE
    }

    /** Calcula quantos ms faltam para encerrar a pausa noturna (ex.: 07:00), limitando despertares da CPU. */
    fun millisUntilNightWindowEnds(
        hourOfDay: Int,
        minuteOfHour: Int,
        nightEndHour: Int = DEFAULT_NIGHT_END_HOUR,
    ): Long {
        val nowMinutes = hourOfDay.coerceIn(0, 23) * 60 + minuteOfHour.coerceIn(0, 59)
        val endMinutes = nightEndHour.coerceIn(0, 23) * 60
        val diffMinutes = if (endMinutes > nowMinutes) {
            endMinutes - nowMinutes
        } else {
            (24 * 60 - nowMinutes) + endMinutes
        }.coerceAtLeast(1)
        return diffMinutes * 60_000L
    }
}

object DirectTriggerMessageFormatter {
    /**
     * Monta o texto amigavel com as frases reais de comando para enviar por WhatsApp ou SMS
     * para um familiar ou numero de confianca.
     */
    fun buildBackupCommandsText(
        pin: String,
        deviceLabel: String = "",
        smsEnabled: Boolean = true,
        whatsappEnabled: Boolean = true,
        webPanelUrl: String = "https://cademeucelular.vercel.app",
    ): String {
        val cleanPin = pin.trim().ifBlank { "SEUPIN" }
        val channels = buildList {
            if (whatsappEnabled) add("WhatsApp")
            if (smsEnabled) add("SMS")
        }.joinToString(" ou ").ifBlank { "WhatsApp ou SMS" }
        val devPart = if (deviceLabel.isNotBlank()) " (${deviceLabel.trim()})" else ""

        return buildString {
            appendLine("🔐 Comandos do meu CadêMeuCelular$devPart")
            appendLine("Guarde esta mensagem! Se eu perder o celular, envie por $channels para o meu número:")
            appendLine()
            appendLine("🔊 Tocar sirene máxima: CadeMeuCelular_bip_$cleanPin")
            appendLine("📍 Ver localização GPS: CadeMeuCelular_gps_$cleanPin")
            appendLine("🚨 Modo Perdido: CadeMeuCelular_perdido_$cleanPin")
            appendLine("🔇 Parar sirene: CadeMeuCelular_parar_$cleanPin")
            appendLine("🔒 Travar tela: CadeMeuCelular_bloquear_$cleanPin")
            appendLine("✅ Encerrar Modo Perdido: CadeMeuCelular_achei_$cleanPin")
            if (webPanelUrl.isNotBlank()) {
                appendLine()
                append("🌐 Painel Web: ${webPanelUrl.trim().trimEnd('/')}")
            }
        }
    }
}
