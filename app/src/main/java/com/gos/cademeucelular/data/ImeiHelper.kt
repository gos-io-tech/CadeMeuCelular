package com.gos.cademeucelular.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Utilitario para captura assistida e validacao matematica (algoritmo de Luhn) de IMEI.
 *
 * - Android 8 e 9 (API 26–28): leitura automatica real via TelephonyManager.getImei()
 *   quando READ_PHONE_STATE e concedida.
 * - Android 10+ (API 29+): o proprio sistema bloqueia getImei() para apps comuns;
 *   fornecemos atalhos de 1 toque (*#06# e Sobre o telefone) + colagem inteligente da
 *   area de transferencia com extracao automatica de 1 ou 2 IMEIs validos (Dual-SIM).
 */
object ImeiHelper {
    private val fifteenDigitsRegex = Regex("(?<!\\d)\\d{15}(?!\\d)")

    fun supportsAutoRead(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    fun hasReadPhoneStatePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** Valida um IMEI padrao GSMA de 15 digitos usando o algoritmo de Luhn. */
    fun isValidImeiLuhn(raw: String): Boolean {
        val digits = raw.filter { it.isDigit() }
        if (digits.length != 15) return false
        if (digits.all { it == '0' }) return false

        var sum = 0
        for (i in 0 until 14) {
            var d = digits[i] - '0'
            if (i % 2 == 1) {
                d *= 2
                if (d > 9) d = (d / 10) + (d % 10)
            }
            sum += d
        }
        val expectedCheckDigit = (10 - (sum % 10)) % 10
        val actualCheckDigit = digits[14] - '0'
        return expectedCheckDigit == actualCheckDigit
    }

    /** Extrai todos os IMEIs validos (15 digitos com Luhn OK) de um texto ou area de transferencia. */
    fun extractAllValidImeis(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val found = LinkedHashSet<String>()

        // 1. Sequencias continuas de 15 digitos
        fifteenDigitsRegex.findAll(raw).forEach { match ->
            val candidate = match.value
            if (isValidImeiLuhn(candidate)) found += candidate
        }

        // 2. Fallback: linhas formatadas com hifens/espacos (ex: 356938-03-564380-9)
        raw.lines().forEach { line ->
            val onlyDigits = line.filter { it.isDigit() }
            if (onlyDigits.length == 15 && isValidImeiLuhn(onlyDigits)) {
                found += onlyDigits
            }
        }
        return found.toList()
    }

    fun extractValidImei(raw: String): String? = extractAllValidImeis(raw).firstOrNull()

    /** Avalia o texto digitado no campo IMEI (aceita 1 ou 2 IMEIs separados por "/" ou espaco). */
    fun validateFieldText(fieldText: String): Pair<Boolean, String> {
        val trimmed = fieldText.trim()
        if (trimmed.isBlank()) return false to ""
        val valid = extractAllValidImeis(trimmed)
        return when {
            valid.size >= 2 -> true to "2 IMEIs válidos detectados (Dual-SIM • Luhn OK)"
            valid.size == 1 -> true to "IMEI válido (15 dígitos • Luhn OK)"
            else -> false to "Verifique os dígitos — um IMEI válido tem 15 dígitos (disque *#06#)."
        }
    }

    /** Le texto da area de transferencia e extrai 1 ou 2 IMEIs validos automaticamente. */
    fun readValidImeisFromClipboard(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        val text = clip.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        val valid = extractAllValidImeis(text)
        return if (valid.isEmpty()) null else valid.take(2).joinToString(" / ")
    }

    /** Tenta ler IMEI 1 (e IMEI 2 em Dual-SIM) automaticamente no Android 8 e 9. */
    @SuppressLint("MissingPermission", "HardwareIds")
    fun tryReadAutomaticImei(context: Context): String? {
        if (!hasReadPhoneStatePermission(context)) return null
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return null
        val found = LinkedHashSet<String>()
        runCatching {
            for (slot in 0..1) {
                val candidate = runCatching { tm.getImei(slot) }.getOrNull().orEmpty()
                if (isValidImeiLuhn(candidate)) found += candidate
            }
            if (found.isEmpty()) {
                val single = runCatching { tm.imei }.getOrNull().orEmpty()
                if (isValidImeiLuhn(single)) found += single
            }
        }
        return if (found.isEmpty()) null else found.take(2).joinToString(" / ")
    }

    fun createDialImeiIntent(): Intent {
        return Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode("*#06#")}"))
    }

    fun createDeviceInfoSettingsIntent(): Intent {
        return Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
    }
}
