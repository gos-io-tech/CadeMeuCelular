package com.gos.cademeucelular.data

import java.util.concurrent.TimeUnit

/** Configuracao global dinamica gerenciada pelo Hub Admin no Firestore (`config/app`). */
data class AppConfig(
    val annualPriceBrl: Double = 49.90,
    val familyPriceBrl: Double = 89.90,
    val trialDays: Int = 7,
    val playProductIdAnnual: String = "cmc_annual_4990",
    val playProductIdFamily: String = "cmc_family_8990",
    val minVersionCode: Int = 1,
    val latestVersionName: String = "1.0.0",
    val webPanelUrl: String = "https://cademeucelular.vercel.app",
    val supportWhatsApp: String = "",
    val botWhatsApp: String = "",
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

/** Situacao computada da licenca (teste de 7 dias, assinatura anual ativa ou expirada). */
data class SubscriptionAccessState(
    val hasActiveProtection: Boolean,
    val isTrial: Boolean,
    val isPaidActive: Boolean,
    val isExpired: Boolean,
    val expiresAtMs: Long,
    val daysRemaining: Int,
) {
    companion object {
        /** Calcula o acesso atual a partir do perfil e do relogio informado (facilita testes unitarios). */
        fun evaluate(profile: UserProfile?, nowMs: Long = System.currentTimeMillis()): SubscriptionAccessState {
            if (profile == null) {
                return SubscriptionAccessState(
                    hasActiveProtection = false,
                    isTrial = false,
                    isPaidActive = false,
                    isExpired = true,
                    expiresAtMs = 0L,
                    daysRemaining = 0,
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
            val daysLeft = if (remainingMs == 0L) 0 else ((remainingMs + TimeUnit.DAYS.toMillis(1) - 1) / TimeUnit.DAYS.toMillis(1)).toInt()
            return SubscriptionAccessState(
                hasActiveProtection = paidValid || trialValid,
                isTrial = trialValid,
                isPaidActive = paidValid,
                isExpired = !paidValid && !trialValid,
                expiresAtMs = effectiveExpiry,
                daysRemaining = daysLeft,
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
