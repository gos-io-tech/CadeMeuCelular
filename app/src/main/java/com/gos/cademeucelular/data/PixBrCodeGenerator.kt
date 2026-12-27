package com.gos.cademeucelular.data

import java.text.Normalizer
import java.util.Locale

/**
 * Gerador padrao EMVCo / Banco Central do Brasil de Pix Copia e Cola (BR Code) com CRC16-CCITT.
 * Usado como fallback direto quando a chave Pix esta configurada sem token do Mercado Pago.
 */
object PixBrCodeGenerator {

    fun generate(
        pixKey: String,
        merchantName: String,
        merchantCity: String,
        amountBrl: Double,
        txId: String = "CADEMEUCELULAR",
        description: String = "",
    ): String {
        val cleanKey = pixKey.trim()
        if (cleanKey.isEmpty()) return ""

        val cleanName = sanitizeAscii(merchantName.ifBlank { "GOS APPS" }, maxLen = 25)
        val cleanCity = sanitizeAscii(merchantCity.ifBlank { "PASSOS" }, maxLen = 15)
        val cleanTxId = sanitizeAlphaNum(txId.ifBlank { "CMC" }, maxLen = 25)
        val cleanDesc = sanitizeAscii(description, maxLen = 40)

        val gui = tlv("00", "br.gov.bcb.pix")
        val keyTlv = tlv("01", cleanKey)
        val descTlv = if (cleanDesc.isNotEmpty()) tlv("02", cleanDesc) else ""
        val merchantAccount = tlv("26", gui + keyTlv + descTlv)

        val amountStr = String.format(Locale.US, "%.2f", amountBrl.coerceAtLeast(0.01))
        val additionalData = tlv("62", tlv("05", cleanTxId))

        val payloadWithoutCrc = buildString {
            append(tlv("00", "01")) // Payload Format Indicator
            append(merchantAccount)
            append(tlv("52", "0000")) // Merchant Category Code
            append(tlv("53", "986")) // BRL
            append(tlv("54", amountStr))
            append(tlv("58", "BR"))
            append(tlv("59", cleanName))
            append(tlv("60", cleanCity))
            append(additionalData)
            append("6304")
        }

        val crc = crc16Ccitt(payloadWithoutCrc.toByteArray(Charsets.UTF_8))
        return payloadWithoutCrc + String.format(Locale.US, "%04X", crc)
    }

    private fun tlv(id: String, value: String): String {
        val len = value.toByteArray(Charsets.UTF_8).size
        return id + String.format(Locale.US, "%02d", len) + value
    }

    private fun sanitizeAscii(input: String, maxLen: Int): String {
        val normalized = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^A-Za-z0-9 .\\-/]"), "")
            .trim()
        return normalized.take(maxLen).uppercase(Locale.ROOT)
    }

    private fun sanitizeAlphaNum(input: String, maxLen: Int): String {
        val clean = input.trim().replace(Regex("[^A-Za-z0-9]"), "")
        return clean.ifEmpty { "CMC" }.take(maxLen).uppercase(Locale.ROOT)
    }

    fun crc16Ccitt(bytes: ByteArray): Int {
        var crc = 0xFFFF
        for (b in bytes) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc and 0xFFFF
    }
}
