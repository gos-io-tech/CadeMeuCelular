package com.gos.cademeucelular.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Os 3 planos oficiais de monetizacao direta (Pix / Mercado Pago). */
enum class PlanTier(
    val wireId: String,
    val displayTitle: String,
    val shortTitle: String,
    val validityBadge: String,
    val durationHours: Long,
    val maxAccounts: Int,
    val defaultPriceBrl: Double,
) {
    PASS_24H(
        wireId = "pass_24h",
        displayTitle = "Ação Única (24 horas)",
        shortTitle = "Ação Única 24h",
        validityBadge = "VALIDADE DE 24 HORAS",
        durationHours = 24L,
        maxAccounts = 1,
        defaultPriceBrl = 20.0,
    ),
    INDIVIDUAL(
        wireId = "individual",
        displayTitle = "Individual (1 Ano)",
        shortTitle = "Individual Anual",
        validityBadge = "VALIDADE DE 1 ANO • 1 CONTA",
        durationHours = 365L * 24L,
        maxAccounts = 1,
        defaultPriceBrl = 50.0,
    ),
    FAMILY(
        wireId = "family",
        displayTitle = "Familiar (3 Contas • 1 Ano)",
        shortTitle = "Familiar (3 contas)",
        validityBadge = "VALIDADE DE 1 ANO • ATÉ 3 CONTAS",
        durationHours = 365L * 24L,
        maxAccounts = 3,
        defaultPriceBrl = 70.0,
    ),
    ;

    companion object {
        fun fromWire(raw: String?): PlanTier? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "pass_24h", "24h", "single", "unica", "acao_unica" -> PASS_24H
            "individual", "annual", "anual" -> INDIVIDUAL
            "family", "familiar" -> FAMILY
            else -> null
        }
    }
}

/** Configuracao global dinamica gerenciada pelo Hub Admin no Firestore (`config/app` + `config/release`). */
data class AppConfig(
    val pass24hPriceBrl: Double = 20.0,
    val annualPriceBrl: Double = 50.0,
    val familyPriceBrl: Double = 70.0,
    val familyMaxAccounts: Int = 3,
    val trialDays: Int = 7,
    val pixKey: String = "",
    val pixMerchantName: String = "GOS APPS",
    val pixMerchantCity: String = "PASSOS",
    val playProductIdAnnual: String = "cmc_annual_5000",
    val playProductIdFamily: String = "cmc_family_7000",
    val minVersionCode: Int = 1,
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.0.0",
    val apkDownloadUrl: String = "",
    val releaseNotes: String = "",
    val mandatoryUpdate: Boolean = false,
    val webPanelUrl: String = "https://cademeucelular.vercel.app",
    val supportWhatsApp: String = "",
    val botWhatsApp: String = "",
)

/** Cobranca Pix / Mercado Pago ativa em tela para o usuario pagar e liberar o plano. */
data class PixChargeResult(
    val paymentId: String,
    val planTier: PlanTier,
    val amountBrl: Double,
    val validityLabel: String,
    val qrCode: String,
    val ticketUrl: String = "",
    val provider: String = "mercadopago",
    val status: String = "pending",
    val message: String = "",
)

/** Perfil do usuario autenticado armazenado em `users/{uid}`. */
data class UserProfile(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val trustedContactName: String = "",
    val trustedContactPhone: String = "",
    val whatsappEnabled: Boolean = false,
    val whatsappPhones: List<String> = emptyList(),
    val whatsappPinConfigured: Boolean = false,
    val subscriptionStatus: String = "trial",
    val planType: String = "trial",
    val trialEndsAtMs: Long = 0L,
    val paidUntilMs: Long = 0L,
    val createdAtMs: Long = 0L,
)

/** Situacao computada da licenca (teste, Acao Unica 24h, Individual 1 ano, Familiar 3 contas ou expirada). */
data class SubscriptionAccessState(
    val hasActiveProtection: Boolean,
    val isTrial: Boolean,
    val isPaidActive: Boolean,
    val isExpired: Boolean,
    val expiresAtMs: Long,
    val daysRemaining: Int,
    val isPass24h: Boolean = false,
    val isFamily: Boolean = false,
    val planType: String = "trial",
    val hoursRemaining: Long = daysRemaining * 24L,
    val minutesRemaining: Long = daysRemaining * 24L * 60L,
) {
    /** Encontrar Celular (Painel Web, Sirene, GPS, SMS, WhatsApp, Palmas, Nao Mexa e Cofre B.O.) — liberado no teste e planos pagos. */
    val hasFinderAccess: Boolean
        get() = hasActiveProtection

    /** Ferramentas PRO (Raio-X, Galeria, Apps, Arquivos Mortos, Limpar SMS, Anti-Golpe e Alertas de Bateria) — exclusivo planos pagos. */
    val hasPremiumToolsAccess: Boolean
        get() = isPaidActive

    val planDisplayName: String
        get() = when {
            isExpired -> "Licença Expirada"
            isTrial -> "Teste Grátis (7 dias)"
            isPass24h -> "Ação Única — Validade 24h"
            isFamily -> "Plano Familiar (3 contas • Anual)"
            isPaidActive -> "Plano Individual (Anual)"
            else -> "Licença Expirada"
        }

    fun formatExpiryDateTime(): String {
        if (expiresAtMs <= 0L) return "--/--/----"
        val pattern = if (isPass24h || (hasActiveProtection && hoursRemaining < 48L)) {
            "dd/MM/yyyy 'às' HH:mm"
        } else {
            "dd/MM/yyyy"
        }
        return SimpleDateFormat(pattern, Locale("pt", "BR")).format(Date(expiresAtMs))
    }

    fun formatValidityHeadline(): String {
        if (isExpired) {
            return "Expirada — escolha Ação Única (24h • R$ 20), Individual (R$ 50/ano) ou Familiar (3 contas • R$ 70/ano)."
        }
        val expiryStr = formatExpiryDateTime()
        return when {
            isPass24h || hoursRemaining < 48L -> {
                val mins = (minutesRemaining % 60L).coerceAtLeast(0L)
                "Validade restante: ${hoursRemaining}h ${mins}min (expira em $expiryStr)"
            }
            isTrial -> "Teste grátis (Encontrar Celular): $daysRemaining dia(s) restante(s) (até $expiryStr)"
            else -> "Validade ativa: $daysRemaining dia(s) restante(s) (até $expiryStr)"
        }
    }

    companion object {
        /** Calcula o acesso atual a partir do perfil e do relogio informado (facilita testes unitarios). */
        fun evaluate(profile: UserProfile?, nowMs: Long = System.currentTimeMillis()): SubscriptionAccessState {
            if (profile == null) {
                return SubscriptionAccessState(
                    hasActiveProtection = false,
                    isTrial = false,
                    isPaidActive = false,
                    isPass24h = false,
                    isFamily = false,
                    isExpired = true,
                    planType = "expired",
                    expiresAtMs = 0L,
                    daysRemaining = 0,
                    hoursRemaining = 0L,
                    minutesRemaining = 0L,
                )
            }
            val paidValid = profile.subscriptionStatus == "active" && profile.paidUntilMs > nowMs
            val trialValid = !paidValid && profile.trialEndsAtMs > nowMs && profile.subscriptionStatus != "expired"
            val effectiveExpiry = when {
                paidValid -> profile.paidUntilMs
                trialValid -> profile.trialEndsAtMs
                else -> maxOf(profile.paidUntilMs, profile.trialEndsAtMs)
            }
            val remainingMs = (effectiveExpiry - nowMs).coerceAtLeast(0L)
            val daysLeft = if (remainingMs == 0L) {
                0
            } else {
                ((remainingMs + TimeUnit.DAYS.toMillis(1) - 1) / TimeUnit.DAYS.toMillis(1)).toInt()
            }
            val hoursLeft = TimeUnit.MILLISECONDS.toHours(remainingMs)
            val minsLeft = TimeUnit.MILLISECONDS.toMinutes(remainingMs)
            val tier = PlanTier.fromWire(profile.planType)
            val isPass = paidValid && tier == PlanTier.PASS_24H
            val isFam = paidValid && tier == PlanTier.FAMILY

            return SubscriptionAccessState(
                hasActiveProtection = paidValid || trialValid,
                isTrial = trialValid,
                isPaidActive = paidValid,
                isPass24h = isPass,
                isFamily = isFam,
                isExpired = !paidValid && !trialValid,
                planType = when {
                    paidValid -> tier?.wireId ?: profile.planType.ifBlank { "individual" }
                    trialValid -> "trial"
                    else -> "expired"
                },
                expiresAtMs = effectiveExpiry,
                daysRemaining = daysLeft,
                hoursRemaining = hoursLeft,
                minutesRemaining = minsLeft,
            )
        }
    }
}

/** Registro completo do smartphone protegido em `users/{uid}/devices/{deviceId}`. */
data class DeviceRecord(
    val deviceId: String = "",
    val uid: String = "",
    val alias: String = "",
    val manufacturer: String = "",
    val model: String = "",
    val androidVersion: String = "",
    val sdkInt: Int = 26,
    val appVersion: String = "1.0.0",
    val carrierName: String = "",
    val simHash: String = "",
    val imeiManual: String = "",
    val invoiceNote: String = "",
    val fcmToken: String = "",
    val batteryLevel: Int = -1,
    val isCharging: Boolean = false,
    val isLostMode: Boolean = false,
    val isAlarmActive: Boolean = false,
    val lostMessage: String = "",
    val lostCallbackPhone: String = "",
    val lastLat: Double = 0.0,
    val lastLng: Double = 0.0,
    val lastAccuracy: Double = 0.0,
    val lastAddress: String = "",
    val lastLocationAtMs: Long = 0L,
    val lastSeenAtMs: Long = 0L,
    val deviceAdminEnabled: Boolean = false,
    val createdAtMs: Long = 0L,
)

/** Comandos remotos suportados entre a pagina Web PWA e o smartphone Android. */
enum class RemoteCommandType(val wireName: String) {
    RING_ALARM("RING_ALARM"),
    STOP_ALARM("STOP_ALARM"),
    LOCATE_NOW("LOCATE_NOW"),
    START_LOST_MODE("START_LOST_MODE"),
    STOP_LOST_MODE("STOP_LOST_MODE"),
    SHOW_MESSAGE("SHOW_MESSAGE"),
    LOCK_NOW("LOCK_NOW"),
    ;

    companion object {
        fun fromWire(raw: String?): RemoteCommandType? =
            entries.firstOrNull { it.wireName.equals(raw, ignoreCase = true) }
    }
}

/** Documento de comando remoto em `users/{uid}/devices/{deviceId}/commands/{cmdId}`. */
data class RemoteCommand(
    val id: String = "",
    val uid: String = "",
    val type: RemoteCommandType = RemoteCommandType.LOCATE_NOW,
    val payloadMessage: String = "",
    val payloadPhone: String = "",
    val status: String = "PENDING",
    val resultNote: String = "",
    val createdAtMs: Long = 0L,
)

/** Evento de seguranca gravado em `users/{uid}/devices/{deviceId}/alerts/{alertId}`. */
data class SecurityAlert(
    val id: String = "",
    val type: String = "",
    val title: String = "",
    val detail: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val batteryLevel: Int = -1,
    val createdAtMs: Long = 0L,
)
