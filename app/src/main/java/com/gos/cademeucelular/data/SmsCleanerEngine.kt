package com.gos.cademeucelular.data

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.core.content.ContextCompat
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class SmsJunkCategory(val label: String, val badge: String) {
    OTP_OLD("Códigos OTP antigos (>24h)", "OTP"),
    PHISHING("Possível Golpe / Link Suspeito", "Golpe"),
    PROMO_SPAM("Promoções, Operadoras & Spam", "Spam"),
    SHORTCODE_OLD("Remetentes Automáticos (>15d)", "Auto"),
    OLD_MESSAGES("Mensagens Antigas (>90d)", "Antiga"),
    OTHER("Outros SMS", "Geral"),
}

data class SmsMessageItem(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val dateMs: Long,
    val category: SmsJunkCategory,
    val reason: String,
    val isRecommendedDelete: Boolean,
)

data class SmsScanSummary(
    val totalScanned: Int = 0,
    val otpCount: Int = 0,
    val phishingCount: Int = 0,
    val promoCount: Int = 0,
    val shortcodeOldCount: Int = 0,
    val oldCount: Int = 0,
    val recommendedDeleteCount: Int = 0,
    val items: List<SmsMessageItem> = emptyList(),
    val scannedAtMs: Long = 0L,
)

/**
 * Motor de leitura, classificacao inteligente (OTP antigos, promocoes/spam, golpes SMS,
 * shortcodes e mensagens velhas) e exclusao em lote de SMS no Android.
 *
 * Observacao do Android: para executar `contentResolver.delete` na caixa de SMS, o sistema
 * exige temporariamente que o app assuma o papel `ROLE_SMS` (app de SMS padrao). Apos a
 * limpeza, o usuario pode restaurar o Google Mensagens / app original em 1 toque.
 */
object SmsCleanerEngine {
    private val otpKeywords = listOf(
        "codigo de verificacao",
        "codigo de seguranca",
        "codigo de confirmacao",
        "seu codigo",
        "codigo:",
        "codigo ",
        "verification code",
        "security code",
        "whatsapp code",
        "token",
        "otp",
        "2fa",
        "nao compartilhe",
        "nao informe este codigo",
        "pin de acesso",
        "senha temporaria",
        "codigo gov",
        "codigo pix",
    )

    private val promoSpamKeywords = listOf(
        "promocao",
        "oferta imperdivel",
        "oferta exclusiva",
        "desconto",
        "cupom",
        "cashback",
        "aproveite",
        "ganhe ",
        "sorteio",
        "bonus",
        "aposta",
        "cassino",
        "tigrinho",
        "recarga",
        "feirao",
        "serasa",
        "negocie sua divida",
        "emprestimo",
        "credito pre-aprovado",
        "credito aprovado",
        "responda sair",
        "envie sair",
        "para cancelar",
        "nao responda",
        "ultimas horas",
        "so hoje",
        "black friday",
        "fatura disponivel",
        "boleto disponivel",
        "plano controle",
        "plano pos",
        "gb de internet",
    )

    private val codeRegex = Regex("\\b\\d{4,8}\\b")
    private val urlHintRegex = Regex("(https?://|www\\.|bit\\.ly|tinyurl|cutt\\.ly|\\.xyz|\\.top|\\.click)", RegexOption.IGNORE_CASE)

    fun hasReadSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isDefaultSmsApp(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
    }

    fun getCurrentDefaultSmsPackage(context: Context): String? {
        return runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
    }

    fun createRequestDefaultSmsIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS)) {
                rm.createRequestRoleIntent(RoleManager.ROLE_SMS)
            } else {
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            }
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            }
        }
    }

    fun createRestoreDefaultSmsIntent(context: Context, previousPackage: String?): Intent {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !previousPackage.isNullOrBlank() && previousPackage != context.packageName) {
            return Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, previousPackage)
            }
        }
        return Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    }

    fun createOpenSmsThreadIntent(address: String): Intent {
        val clean = address.trim()
        return Intent(Intent.ACTION_VIEW, Uri.parse("smsto:${Uri.encode(clean)}"))
    }

    /** Classifica um SMS de forma deterministica (testavel em unit tests). */
    fun classifySms(
        address: String,
        body: String,
        dateMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<SmsJunkCategory, String> {
        val normalizedBody = normalize(body)
        val ageMs = (nowMs - dateMs).coerceAtLeast(0L)
        val ageHours = TimeUnit.MILLISECONDS.toHours(ageMs)
        val ageDays = TimeUnit.MILLISECONDS.toDays(ageMs)
        val digitsAddress = address.filter { it.isDigit() }
        val isShortcode = digitsAddress.length in 3..6 && address.trim().all { it.isDigit() || it == '-' || it == ' ' }

        // 1. Links suspeitos / golpes via LinkPhishingScanner
        if (urlHintRegex.containsMatchIn(body)) {
            val scan = LinkPhishingScanner.analyze(body)
            if (scan != null && (scan.riskLevel == LinkRiskLevel.DANGER || scan.riskLevel == LinkRiskLevel.CAUTION)) {
                return SmsJunkCategory.PHISHING to (scan.reasons.firstOrNull() ?: "Link suspeito detectado no SMS")
            }
        }

        // 2. Codigos OTP / verificacao com mais de 24h (nao apaga codigos recentes!)
        val hasOtpKeyword = otpKeywords.any { normalizedBody.contains(it) }
        val hasNumericCode = codeRegex.containsMatchIn(body)
        if (hasOtpKeyword && hasNumericCode && ageHours >= 24L) {
            return SmsJunkCategory.OTP_OLD to "Código de verificação expirado há ${if (ageDays >= 1) "${ageDays}d" else "${ageHours}h"}"
        }

        // 3. Promocoes, operadoras, apostas, cobrancas e spam de marketing
        val matchedPromo = promoSpamKeywords.firstOrNull { normalizedBody.contains(it) }
        if (matchedPromo != null) {
            return SmsJunkCategory.PROMO_SPAM to "Mensagem promocional/spam (\"$matchedPromo\")"
        }

        // 4. Shortcodes automaticos (ex: 28041, 4004, 30130) com mais de 15 dias
        if (isShortcode && ageDays >= 15L) {
            return SmsJunkCategory.SHORTCODE_OLD to "SMS automático de remetente curto (${ageDays} dias)"
        }

        // 5. Mensagens muito antigas (> 90 dias)
        if (ageDays >= 90L) {
            return SmsJunkCategory.OLD_MESSAGES to "Mensagem antiga (${ageDays} dias)"
        }

        return SmsJunkCategory.OTHER to "SMS recente / pessoal"
    }

    fun scanSms(
        context: Context,
        maxMessages: Int = 600,
    ): SmsScanSummary {
        if (!hasReadSmsPermission(context)) {
            return SmsScanSummary(scannedAtMs = System.currentTimeMillis())
        }

        val now = System.currentTimeMillis()
        val items = mutableListOf<SmsMessageItem>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
        )

        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

                while (cursor.moveToNext() && items.size < maxMessages) {
                    val id = cursor.getLong(idIdx)
                    val threadId = cursor.getLong(threadIdx)
                    val address = cursor.getString(addrIdx).orEmpty().ifBlank { "Desconhecido" }
                    val body = cursor.getString(bodyIdx).orEmpty()
                    val dateMs = cursor.getLong(dateIdx)
                    val (category, reason) = classifySms(address, body, dateMs, now)

                    items += SmsMessageItem(
                        id = id,
                        threadId = threadId,
                        address = address,
                        body = body,
                        dateMs = dateMs,
                        category = category,
                        reason = reason,
                        isRecommendedDelete = category != SmsJunkCategory.OTHER,
                    )
                }
            }
        }

        return SmsScanSummary(
            totalScanned = items.size,
            otpCount = items.count { it.category == SmsJunkCategory.OTP_OLD },
            phishingCount = items.count { it.category == SmsJunkCategory.PHISHING },
            promoCount = items.count { it.category == SmsJunkCategory.PROMO_SPAM },
            shortcodeOldCount = items.count { it.category == SmsJunkCategory.SHORTCODE_OLD },
            oldCount = items.count { it.category == SmsJunkCategory.OLD_MESSAGES },
            recommendedDeleteCount = items.count { it.isRecommendedDelete },
            items = items,
            scannedAtMs = now,
        )
    }

    /**
     * Exclui os SMS selecionados em lotes seguros.
     * Requer que `isDefaultSmsApp(context) == true`.
     */
    fun deleteSmsMessages(context: Context, ids: Collection<Long>): Int {
        if (ids.isEmpty() || !isDefaultSmsApp(context)) return 0
        var totalDeleted = 0
        val chunks = ids.distinct().chunked(50)
        for (chunk in chunks) {
            val placeholders = chunk.joinToString(",")
            val where = "${Telephony.Sms._ID} IN ($placeholders)"
            val deleted = runCatching {
                context.contentResolver.delete(Telephony.Sms.CONTENT_URI, where, null)
            }.getOrDefault(0)
            totalDeleted += deleted
        }
        return totalDeleted
    }

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
    }
}
