package com.gos.cademeucelular.data

import java.net.URI
import java.util.Locale

enum class LinkRiskLevel(val label: String) {
    SAFE("Aparentemente Seguro"),
    CAUTION("Atencao — Verifique Antes"),
    DANGER("Provavel Golpe / Phishing"),
}

data class LinkScanResult(
    val extractedUrl: String,
    val host: String,
    val riskLevel: LinkRiskLevel,
    val riskScore: Int,
    val reasons: List<String>,
)

/**
 * Detector de Links Suspeitos / Golpes (WhatsApp e SMS) 100% instantaneo offline
 * com heuristicas especificas para golpes comuns no Brasil (Pix, bancos, Gov.br, Correios, APK malicioso).
 */
object LinkPhishingScanner {

    private val URL_REGEX = Regex("""(?i)\b((?:https?://|www\.)[^\s<>"]+)""")

    private val SUSPICIOUS_TLDS = setOf(
        "xyz", "top", "click", "tk", "ml", "ga", "cf", "gq", "buzz", "work",
        "rest", "loan", "vip", "icu", "cfd", "sbs", "monster", "cam", "cyou",
    )

    private val SHORTENERS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "rb.gy",
        "shorturl.at", "encurtador.com.br", "tiny.cc", "ow.ly", "rebrand.ly",
    )

    /** Mapa de marca sensivel -> dominios oficiais permitidos. */
    private val OFFICIAL_BRAND_DOMAINS: Map<String, Set<String>> = mapOf(
        "nubank" to setOf("nubank.com.br", "nu.com.br"),
        "itau" to setOf("itau.com.br", "itaucard.com.br"),
        "bradesco" to setOf("bradesco.com.br", "banco.bradesco"),
        "santander" to setOf("santander.com.br"),
        "caixa" to setOf("caixa.gov.br"),
        "bb" to setOf("bb.com.br"),
        "bancodobrasil" to setOf("bb.com.br"),
        "inter" to setOf("bancointer.com.br", "inter.co"),
        "mercadopago" to setOf("mercadopago.com.br", "mercadopago.com"),
        "mercadolivre" to setOf("mercadolivre.com.br", "mercadolibre.com"),
        "correios" to setOf("correios.com.br"),
        "govbr" to setOf("gov.br"),
        "receitafederal" to setOf("gov.br", "receita.fazenda.gov.br"),
        "serasa" to setOf("serasa.com.br", "serasaexperian.com.br"),
        "detran" to setOf("gov.br"),
        "whatsapp" to setOf("whatsapp.com", "wa.me"),
    )

    private val URGENCY_KEYWORDS = listOf(
        "resgate", "pix", "premio", "bloqueado", "suspenso", "atualize",
        "taxa", "alfandega", "encomenda", "restituicao", "indennizacao",
        "indenizacao", "desbloqueio", "verificacao", "senh", "cpf",
    )

    fun extractFirstUrl(rawText: String): String {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return ""
        val match = URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
        val candidate = match.ifBlank { trimmed }.trimEnd('.', ',', ')', ']', ';', '!', '?')
        return if (candidate.startsWith("http://", ignoreCase = true) ||
            candidate.startsWith("https://", ignoreCase = true)
        ) {
            candidate
        } else if (candidate.contains(".") && !candidate.contains(" ")) {
            "https://$candidate"
        } else {
            ""
        }
    }

    fun analyze(rawInput: String): LinkScanResult? {
        val url = extractFirstUrl(rawInput)
        if (url.isBlank()) return null

        val uri = runCatching { URI(url) }.getOrNull() ?: return LinkScanResult(
            extractedUrl = url,
            host = "",
            riskLevel = LinkRiskLevel.DANGER,
            riskScore = 80,
            reasons = listOf("Formato de link invalido ou ofuscado."),
        )

        val host = (uri.host ?: "").lowercase(Locale.ROOT).removePrefix("www.")
        if (host.isBlank()) {
            return LinkScanResult(
                extractedUrl = url,
                host = "",
                riskLevel = LinkRiskLevel.DANGER,
                riskScore = 85,
                reasons = listOf("Dominio ausente ou malformado."),
            )
        }

        var score = 0
        val reasons = mutableListOf<String>()
        val lowerUrl = url.lowercase(Locale.ROOT)

        // 1. Truque de `@` na URL (ex: https://itau.com.br@golpe.xyz)
        if (!uri.userInfo.isNullOrBlank()) {
            score += 65
            reasons += "Usa '@' para disfarcar o destino real do link (tecnica classica de phishing)."
        }

        // 2. Endereco IP direto em vez de dominio
        if (host.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))) {
            score += 60
            reasons += "Aponta diretamente para um endereco IP ($host) em vez de um site oficial."
        }

        // 3. Punycode / caracteres homografos (xn--)
        if (host.contains("xn--")) {
            score += 55
            reasons += "Usa caracteres internacionais ocultos (Punycode) para imitar outro dominio."
        }

        // 4. Download direto de APK por link
        if (lowerUrl.contains(".apk")) {
            score += 50
            reasons += "Link aponta para download direto de arquivo .APK — alto risco de malware bancario."
        }

        // 5. Imitacao de marca / banco / governo fora do dominio oficial
        val hostCompact = host.replace("-", "").replace(".", "")
        for ((brand, officialSet) in OFFICIAL_BRAND_DOMAINS) {
            if (brand.length >= 4 && (host.contains(brand) || hostCompact.contains(brand) || lowerUrl.contains(brand))) {
                val isOfficial = officialSet.any { official -> host == official || host.endsWith(".$official") }
                if (!isOfficial) {
                    score += 60
                    reasons += "Menciona '$brand', mas o dominio '$host' NAO pertence ao site oficial (${officialSet.first()})."
                    break
                }
            }
        }

        // 6. TLD muito usado em golpes
        val tld = host.substringAfterLast('.', "")
        if (tld in SUSPICIOUS_TLDS) {
            score += 35
            reasons += "Terminacao de dominio '.$tld' muito associada a paginas temporarias de golpe."
        }

        // 7. Encurtador de link (oculta destino final)
        if (SHORTENERS.any { host == it || host.endsWith(".$it") }) {
            score += 30
            reasons += "Link encurtado ($host) esconde o endereco verdadeiro — nao informe senhas nem Pix."
        }

        // 8. HTTP sem criptografia
        if (uri.scheme.equals("http", ignoreCase = true)) {
            score += 20
            reasons += "Conexao insegura (HTTP sem cadeado HTTPS)."
        }

        // 9. Subdominios excessivos ou muitos hifens
        val dotCount = host.count { it == '.' }
        if (dotCount >= 4 || host.count { it == '-' } >= 3) {
            score += 25
            reasons += "Estrutura de dominio incomum ($host), tipica de paginas clonadas."
        }

        // 10. Palavras de urgencia / isca no texto ou caminho da URL
        val lowerAll = "${rawInput.lowercase(Locale.ROOT)} $lowerUrl"
        val matchedKeywords = URGENCY_KEYWORDS.filter { lowerAll.contains(it) }
        if (matchedKeywords.isNotEmpty() && score > 0) {
            score += 15
            reasons += "Contem termos comuns em golpes (${matchedKeywords.take(3).joinToString(", ")})."
        }

        val clamped = score.coerceIn(0, 100)
        val level = when {
            clamped >= 55 -> LinkRiskLevel.DANGER
            clamped >= 25 -> LinkRiskLevel.CAUTION
            else -> LinkRiskLevel.SAFE
        }

        if (reasons.isEmpty()) {
            reasons += "Nenhum sinal classico de phishing detectado em '$host'. Mesmo assim, nunca digite senhas bancarias fora do app oficial."
        }

        return LinkScanResult(
            extractedUrl = url,
            host = host,
            riskLevel = level,
            riskScore = clamped,
            reasons = reasons,
        )
    }
}
