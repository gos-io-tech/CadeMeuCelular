package com.gos.cademeucelular.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

/**
 * Contato de emergencia cadastrado para o Botao do Panico / SOS.
 */
data class SosContact(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String,
    val isPrimaryCall: Boolean = false,
)

/**
 * Modelos prontos de mensagem de emergencia (editaveis pelo usuario).
 */
enum class SosPresetMessage(
    val id: String,
    val label: String,
    val shortTitle: String,
    val template: String,
) {
    URGENT(
        id = "urgent",
        label = "Socorro Urgente",
        shortTitle = "Socorro",
        template = "SOCORRO! Preciso de ajuda urgente agora. Por favor, me ligue ou venha ate minha localizacao!",
    ),
    HEALTH(
        id = "health",
        label = "Mal-estar / Saude",
        shortTitle = "Saude",
        template = "Nao estou me sentindo bem e preciso de ajuda agora. Por favor, me ligue ou venha ate onde estou!",
    ),
    UNSAFE(
        id = "unsafe",
        label = "Situacao Insegura",
        shortTitle = "Inseguranca",
        template = "Estou em uma situacao insegura. Acompanhe minha localizacao em tempo real e tente falar comigo!",
    );

    companion object {
        fun fromId(id: String?): SosPresetMessage =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: URGENT
    }
}

/**
 * Configuracao persistida do Botao do Panico / SOS.
 */
data class SosConfig(
    val contacts: List<SosContact> = emptyList(),
    val selectedPresetId: String = SosPresetMessage.URGENT.id,
    val customMessage: String = "",
    val autoSendSms: Boolean = true,
    val autoCallPrimary: Boolean = true,
    val activateLostMode: Boolean = true,
    val playSiren: Boolean = false,
) {
    val activePreset: SosPresetMessage
        get() = SosPresetMessage.fromId(selectedPresetId)

    val effectiveBaseMessage: String
        get() = customMessage.trim().ifBlank { activePreset.template }

    val primaryCallContact: SosContact?
        get() = SosEmergencyEngine.primaryCallContact(contacts)
}

/**
 * Sessao ativa apos o disparo do Botao do Panico, mantendo o texto pronto para
 * envio em 1 toque no WhatsApp para todos os N contatos e acompanhamento do status.
 */
data class ActiveSosSession(
    val triggeredAtMs: Long,
    val message: String,
    val lat: Double,
    val lng: Double,
    val address: String = "",
    val batteryPercent: Int = -1,
    val smsSentCount: Int = 0,
    val smsAttemptedCount: Int = 0,
    val smsPermissionMissing: Boolean = false,
    val calledContactName: String = "",
    val calledContactPhone: String = "",
    val lostModeActivated: Boolean = false,
    val sirenActivated: Boolean = false,
    val cloudLogged: Boolean = false,
    val sentWhatsAppContactIds: Set<String> = emptySet(),
    val groupWhatsAppShared: Boolean = false,
)

/**
 * Motor do Botao do Panico / SOS:
 * - Serializacao pura (sem dependencia Android para facilitar testes JVM);
 * - Formatacao da mensagem com localizacao clicavel do Google Maps e bateria;
 * - Normalizacao de telefone brasileiro para WhatsApp (`wa.me/55...`);
 * - Envio automatico de SMS em lote para N contatos;
 * - Intents diretos de ligacao (`ACTION_CALL` / `ACTION_DIAL`) e WhatsApp.
 */
object SosEmergencyEngine {

    private const val FIELD_SEP = "|"
    private const val ESC_PIPE = "\\p"
    private const val ESC_NEWLINE = "\\n"
    private const val ESC_BACKSLASH = "\\\\"

    fun primaryCallContact(contacts: List<SosContact>): SosContact? {
        if (contacts.isEmpty()) return null
        return contacts.firstOrNull { it.isPrimaryCall } ?: contacts.first()
    }

    /**
     * Garante exatamente um contato marcado como ligacao principal quando a lista nao esta vazia.
     */
    fun normalizeContacts(contacts: List<SosContact>): List<SosContact> {
        val cleaned = contacts
            .map {
                it.copy(
                    id = it.id.trim().ifBlank { UUID.randomUUID().toString() },
                    name = it.name.trim().take(60),
                    phone = it.phone.trim().take(28),
                )
            }
            .filter { it.name.isNotBlank() && digitsOnly(it.phone).length >= 8 }
        if (cleaned.isEmpty()) return emptyList()
        val primaryIdx = cleaned.indexOfFirst { it.isPrimaryCall }.let { if (it >= 0) it else 0 }
        return cleaned.mapIndexed { idx, item -> item.copy(isPrimaryCall = idx == primaryIdx) }
    }

    fun serializeContacts(contacts: List<SosContact>): String {
        val normalized = normalizeContacts(contacts)
        if (normalized.isEmpty()) return ""
        return normalized.joinToString("\n") { c ->
            listOf(
                escapeField(c.id),
                escapeField(c.name),
                escapeField(c.phone),
                if (c.isPrimaryCall) "1" else "0",
            ).joinToString(FIELD_SEP)
        }
    }

    fun deserializeContacts(raw: String?): List<SosContact> {
        if (raw.isNullOrBlank()) return emptyList()
        val parsed = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(FIELD_SEP)
                if (parts.size < 4) return@mapNotNull null
                val id = unescapeField(parts[0]).ifBlank { UUID.randomUUID().toString() }
                val name = unescapeField(parts[1])
                val phone = unescapeField(parts[2])
                val isPrimary = parts[3] == "1"
                if (name.isBlank() || digitsOnly(phone).length < 8) return@mapNotNull null
                SosContact(id = id, name = name, phone = phone, isPrimaryCall = isPrimary)
            }
            .toList()
        return normalizeContacts(parsed)
    }

    private fun escapeField(value: String): String =
        value
            .replace("\\", ESC_BACKSLASH)
            .replace("|", ESC_PIPE)
            .replace("\r", "")
            .replace("\n", ESC_NEWLINE)

    private fun unescapeField(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    'p' -> {
                        out.append('|')
                        i += 2
                    }
                    'n' -> {
                        out.append('\n')
                        i += 2
                    }
                    '\\' -> {
                        out.append('\\')
                        i += 2
                    }
                    else -> {
                        out.append(ch)
                        i += 1
                    }
                }
            } else {
                out.append(ch)
                i += 1
            }
        }
        return out.toString()
    }

    fun digitsOnly(rawPhone: String): String = rawPhone.filter { it.isDigit() }

    /**
     * Normaliza numero de telefone para uso no link `https://wa.me/<digitos>`:
     * - Remove mascara, espacos e zeros a esquerda;
     * - Adiciona DDI `55` automaticamente para numeros brasileiros com 10 ou 11 digitos.
     */
    fun normalizeWhatsAppDigits(rawPhone: String): String {
        var digits = digitsOnly(rawPhone)
        while (digits.startsWith("0") && digits.length > 11) {
            digits = digits.drop(1)
        }
        if (digits.startsWith("0") && digits.length in 11..12) {
            digits = digits.drop(1)
        }
        if (digits.length in 10..11 && !digits.startsWith("55")) {
            digits = "55$digits"
        }
        return digits
    }

    fun hasValidCoordinates(lat: Double, lng: Double): Boolean {
        if (!lat.isFinite() || !lng.isFinite()) return false
        if (lat == 0.0 && lng == 0.0) return false
        return lat in -90.0..90.0 && lng in -180.0..180.0
    }

    /**
     * Monta o texto completo de emergencia com mensagem escolhida, nome do remetente,
     * link clicavel do Google Maps, endereco aproximado (quando disponivel) e nivel de bateria.
     */
    fun buildEmergencyMessage(
        baseMessage: String,
        senderName: String = "",
        lat: Double = 0.0,
        lng: Double = 0.0,
        address: String = "",
        batteryPercent: Int = -1,
    ): String = buildString {
        val header = if (senderName.isNotBlank()) {
            "🚨 ALERTA SOS — ${senderName.trim()}"
        } else {
            "🚨 ALERTA SOS — CadeMeuCelular"
        }
        append(header)
        append("\n\n")
        append(baseMessage.trim().ifBlank { SosPresetMessage.URGENT.template })

        if (hasValidCoordinates(lat, lng)) {
            val latStr = String.format(Locale.US, "%.6f", lat)
            val lngStr = String.format(Locale.US, "%.6f", lng)
            append("\n\n📍 Minha localizacao:\nhttps://maps.google.com/?q=$latStr,$lngStr")
            if (address.isNotBlank()) {
                append("\nRef.: ${address.trim()}")
            }
        } else {
            append("\n\n📍 Localizacao GPS indisponivel no momento (tente me ligar).")
        }

        if (batteryPercent in 0..100) {
            append("\n🔋 Bateria: $batteryPercent%")
        }
    }

    fun hasSendSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCallPhonePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Envia SMS automatico (com suporte a mensagens multipartes longas) para todos os N contatos.
     * Retorna quantos envios foram aceitos pela pilha de telefonia.
     */
    @Suppress("DEPRECATION")
    fun sendSosSmsToAll(
        context: Context,
        contacts: List<SosContact>,
        message: String,
    ): Int {
        if (!hasSendSmsPermission(context) || contacts.isEmpty()) return 0
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        } ?: return 0

        var sentCount = 0
        contacts.forEach { contact ->
            val cleanNumber = contact.phone.trim()
            if (digitsOnly(cleanNumber).length < 8) return@forEach
            val ok = runCatching {
                val parts = smsManager.divideMessage(message)
                if (parts.size > 1) {
                    smsManager.sendMultipartTextMessage(cleanNumber, null, parts, null, null)
                } else {
                    smsManager.sendTextMessage(cleanNumber, null, message, null, null)
                }
                true
            }.getOrDefault(false)
            if (ok) sentCount++
        }
        return sentCount
    }

    /**
     * Abre conversa direta no WhatsApp com o contato especifico e a mensagem SOS + mapa preenchida.
     */
    fun buildWhatsAppDirectIntent(phone: String, message: String): Intent {
        val waDigits = normalizeWhatsAppDigits(phone)
        val encoded = URLEncoder.encode(message, "UTF-8")
        val uri = Uri.parse("https://wa.me/$waDigits?text=$encoded")
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Abre o seletor do WhatsApp para enviar a mensagem SOS para um grupo da familia ou varios contatos.
     * Se o WhatsApp nao estiver instalado, abre o seletor padrao de compartilhamento do Android.
     */
    fun buildWhatsAppShareIntent(context: Context, message: String): Intent {
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
        }
        val pm = context.packageManager
        if (waIntent.resolveActivity(pm) != null) {
            return waIntent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        val waBusiness = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp.w4b")
        }
        if (waBusiness.resolveActivity(pm) != null) {
            return waBusiness.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        val generic = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        return Intent.createChooser(generic, "Enviar alerta SOS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Cria Intent de ligacao direta (`ACTION_CALL`) se a permissao `CALL_PHONE` estiver concedida;
     * caso contrario usa `ACTION_DIAL` (abre o discador ja preenchido com o numero).
     * Retorna Pair(Intent, isDirectCall).
     */
    fun buildCallIntent(context: Context, phone: String): Pair<Intent, Boolean> {
        val clean = phone.trim().replace(" ", "")
        val uri = Uri.parse("tel:${Uri.encode(clean)}")
        val direct = hasCallPhonePermission(context)
        val action = if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return intent to direct
    }
}
