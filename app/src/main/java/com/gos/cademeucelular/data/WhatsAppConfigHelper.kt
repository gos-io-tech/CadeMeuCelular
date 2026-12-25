package com.gos.cademeucelular.data

import java.security.MessageDigest

/**
 * Utilitarios de normalizacao de telefone e hash de PIN para comandos via WhatsApp Cloud API.
 * Espelha exatamente as funcoes de `web/lib/whatsapp.js` para garantir paridade entre app e webhook.
 */
object WhatsAppConfigHelper {
    private val PIN_REGEX = Regex("^\\d{4,8}$")

    /**
     * Normaliza numero para formato E.164 apenas digitos (ex.: "5511999998888").
     * Numeros brasileiros com 10 ou 11 digitos recebem automaticamente o DDI 55.
     */
    fun normalizePhone(raw: String): String {
        var digits = raw.filter { it.isDigit() }
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
        }
        if (digits.length == 10 || digits.length == 11) {
            digits = "55$digits"
        }
        return if (digits.length in 10..15) digits else ""
    }

    /** Valida PIN numerico de 4 a 8 digitos. */
    fun isValidPin(pin: String): Boolean = PIN_REGEX.matches(pin.trim())

    /** Calcula SHA-256 hex (64 chars) de `"$uid:$pin"` (identico ao backend Vercel). */
    fun hashPin(uid: String, pin: String): String {
        val cleanUid = uid.trim()
        val cleanPin = pin.trim()
        if (cleanUid.isBlank() || !isValidPin(cleanPin)) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$cleanUid:$cleanPin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** Monta link oficial `wa.me` para abrir o bot do CadeMeuCelular com a mensagem `ajuda`. */
    fun buildBotChatUrl(botOrSupportWhatsApp: String): String? {
        val digits = normalizePhone(botOrSupportWhatsApp)
        if (digits.isBlank()) return null
        return "https://wa.me/$digits?text=ajuda"
    }
}
