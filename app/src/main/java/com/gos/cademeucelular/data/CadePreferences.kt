package com.gos.cademeucelular.data

import android.content.Context
import androidx.core.content.edit
import java.util.UUID

/**
 * Armazena preferencias locais essenciais para boot, modo perdido, verificacao de SIM,
 * gatilhos diretos offline (SMS, WhatsApp local, Palmas, Carregador) e lembrete diario.
 */
class CadePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("cademeucelular_prefs", Context.MODE_PRIVATE)

    var deviceId: String
        get() = prefs.getString("device_id", "") ?: ""
        set(value) { prefs.edit { putString("device_id", value) } }

    var lastSimHash: String
        get() = prefs.getString("last_sim_hash", "") ?: ""
        set(value) { prefs.edit { putString("last_sim_hash", value) } }

    var isLostModeActive: Boolean
        get() = prefs.getBoolean("lost_mode_active", false)
        set(value) { prefs.edit { putBoolean("lost_mode_active", value) } }

    var lostMessage: String
        get() = prefs.getString("lost_message", "") ?: ""
        set(value) { prefs.edit { putString("lost_message", value) } }

    var lostCallbackPhone: String
        get() = prefs.getString("lost_callback_phone", "") ?: ""
        set(value) { prefs.edit { putString("lost_callback_phone", value) } }

    var subscriptionStatus: String
        get() = prefs.getString("sub_status", "trial") ?: "trial"
        set(value) { prefs.edit { putString("sub_status", value) } }

    var subscriptionExpiresAtMs: Long
        get() = prefs.getLong("sub_expires_at", 0L)
        set(value) { prefs.edit { putLong("sub_expires_at", value) } }

    var annualPriceBrl: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong("annual_price_brl", java.lang.Double.doubleToRawLongBits(49.90)),
        )
        set(value) { prefs.edit { putLong("annual_price_brl", java.lang.Double.doubleToRawLongBits(value)) } }

    var webPanelUrl: String
        get() = prefs.getString("web_panel_url", "https://cademeucelular.vercel.app") ?: "https://cademeucelular.vercel.app"
        set(value) { prefs.edit { putString("web_panel_url", value.trim().trimEnd('/')) } }

    // --- Gatilhos Diretos (APK fora da Play Store: sem Meta Cloud API) ---

    var smsTriggerEnabled: Boolean
        get() = prefs.getBoolean("sms_trigger_enabled", false)
        set(value) { prefs.edit { putBoolean("sms_trigger_enabled", value) } }

    var whatsappLocalTriggerEnabled: Boolean
        get() = prefs.getBoolean("wa_local_trigger_enabled", false)
        set(value) { prefs.edit { putBoolean("wa_local_trigger_enabled", value) } }

    var localTriggerPinSalt: String
        get() {
            val existing = prefs.getString("local_trigger_pin_salt", "").orEmpty()
            if (existing.isNotBlank()) return existing
            val created = UUID.randomUUID().toString()
            prefs.edit { putString("local_trigger_pin_salt", created) }
            return created
        }
        set(value) { prefs.edit { putString("local_trigger_pin_salt", value) } }

    var localTriggerPinHash: String
        get() = prefs.getString("local_trigger_pin_hash", "") ?: ""
        set(value) { prefs.edit { putString("local_trigger_pin_hash", value) } }

    /** PIN em texto claro armazenado apenas localmente para exibir as frases reais de comando na UI. */
    var localTriggerPinDisplay: String
        get() = prefs.getString("local_trigger_pin_display", "") ?: ""
        set(value) { prefs.edit { putString("local_trigger_pin_display", value.trim()) } }

    var lastWhatsAppTriggerDebug: String
        get() = prefs.getString("last_wa_trigger_debug", "") ?: ""
        set(value) { prefs.edit { putString("last_wa_trigger_debug", value.take(220)) } }

    var emailDirectTriggersOnSave: Boolean
        get() = prefs.getBoolean("email_direct_triggers_on_save", true)
        set(value) { prefs.edit { putBoolean("email_direct_triggers_on_save", value) } }

    var triggerBackupRecipientPhone: String
        get() = prefs.getString("trigger_backup_recipient_phone", "") ?: ""
        set(value) { prefs.edit { putString("trigger_backup_recipient_phone", value.trim().take(30)) } }

    val hasLocalTriggerPin: Boolean
        get() = localTriggerPinHash.length == 64

    var localTriggerFailedAttempts: Int
        get() = prefs.getInt("local_trigger_failed_attempts", 0)
        set(value) { prefs.edit { putInt("local_trigger_failed_attempts", value) } }

    var localTriggerLockedUntilMs: Long
        get() = prefs.getLong("local_trigger_locked_until_ms", 0L)
        set(value) { prefs.edit { putLong("local_trigger_locked_until_ms", value) } }

    // --- Encontrar por Palmas (100% offline) ---

    var clapDetectorEnabled: Boolean
        get() = prefs.getBoolean("clap_detector_enabled", false)
        set(value) { prefs.edit { putBoolean("clap_detector_enabled", value) } }

    /** Padrao true: pausa automaticamente fora do Wi-Fi (rua/transito), economizando bateria e evitando falsos positivos. */
    var clapOnlyOnWifi: Boolean
        get() = prefs.getBoolean("clap_only_on_wifi", true)
        set(value) { prefs.edit { putBoolean("clap_only_on_wifi", value) } }

    var clapSensitivity: Int
        get() = prefs.getInt("clap_sensitivity", 1).coerceIn(0, 2)
        set(value) { prefs.edit { putInt("clap_sensitivity", value.coerceIn(0, 2)) } }

    /** Quantidade de palmas seguidas exigidas (2 ou 3). */
    var clapRequiredCount: Int
        get() = prefs.getInt("clap_required_count", 2).coerceIn(2, 3)
        set(value) { prefs.edit { putInt("clap_required_count", value.coerceIn(2, 3)) } }

    var clapFlashlightEnabled: Boolean
        get() = prefs.getBoolean("clap_flashlight_enabled", true)
        set(value) { prefs.edit { putBoolean("clap_flashlight_enabled", value) } }

    /** Segundos de inatividade (tela apagada + aparelho imovel) antes de armar o Modo Palmas. */
    var clapInactivityDelaySec: Int
        get() = prefs.getInt("clap_inactivity_delay_sec", 60).coerceIn(0, 600)
        set(value) { prefs.edit { putInt("clap_inactivity_delay_sec", value.coerceIn(0, 600)) } }

    /** Pausa automaticamente o Modo Palmas enquanto o celular estiver plugado no carregador. */
    var clapPauseWhileCharging: Boolean
        get() = prefs.getBoolean("clap_pause_while_charging", true)
        set(value) { prefs.edit { putBoolean("clap_pause_while_charging", value) } }

    /** Pausa automaticamente o Modo Palmas durante a madrugada (23h as 07h) para zerar drenagem noturna. */
    var clapNightPauseEnabled: Boolean
        get() = prefs.getBoolean("clap_night_pause_enabled", true)
        set(value) { prefs.edit { putBoolean("clap_night_pause_enabled", value) } }

    /** Pausa automaticamente o Modo Palmas quando a bateria atingir este percentual (0 = desativado, padrao = 20%). */
    var clapLowBatteryPausePercent: Int
        get() = prefs.getInt("clap_low_battery_pause_pct", 20).coerceIn(0, 50)
        set(value) { prefs.edit { putInt("clap_low_battery_pause_pct", value.coerceIn(0, 50)) } }

    /** Resumo do ultimo disparo do alarme (ex.: "Palmas • 19:12") para diagnostico facil pelo usuario. */
    var lastAlarmTriggerSummary: String
        get() = prefs.getString("last_alarm_trigger_summary", "").orEmpty()
        set(value) { prefs.edit { putString("last_alarm_trigger_summary", value) } }

    // --- Alarme "Nao Mexa" (Carregador / Movimento) ---

    var antiTouchChargerEnabled: Boolean
        get() = prefs.getBoolean("anti_touch_charger_enabled", false)
        set(value) { prefs.edit { putBoolean("anti_touch_charger_enabled", value) } }

    var antiTouchMotionEnabled: Boolean
        get() = prefs.getBoolean("anti_touch_motion_enabled", false)
        set(value) { prefs.edit { putBoolean("anti_touch_motion_enabled", value) } }

    // --- Kit Pos-Roubo (Foto da Nota Fiscal) & Alerta de Bateria (80%/100% / Superaquecimento) ---

    var invoicePhotoPath: String
        get() = prefs.getString("invoice_photo_path", "").orEmpty()
        set(value) { prefs.edit { putString("invoice_photo_path", value) } }

    /** 0 = desativado, 80 = alerta em 80% (preserva vida util), 100 = alerta em carga completa. */
    var batteryAlertTargetPercent: Int
        get() = prefs.getInt("battery_alert_target_pct", 0)
        set(value) { prefs.edit { putInt("battery_alert_target_pct", value) } }

    var batteryOverheatAlertEnabled: Boolean
        get() = prefs.getBoolean("battery_overheat_alert_enabled", true)
        set(value) { prefs.edit { putBoolean("battery_overheat_alert_enabled", value) } }

    var lastBatteryChargeAlertAtMs: Long
        get() = prefs.getLong("last_battery_charge_alert_ms", 0L)
        set(value) { prefs.edit { putLong("last_battery_charge_alert_ms", value) } }

    var lastBatteryHeatAlertAtMs: Long
        get() = prefs.getLong("last_battery_heat_alert_ms", 0L)
        set(value) { prefs.edit { putLong("last_battery_heat_alert_ms", value) } }

    // --- Botao do Panico / SOS (Emergencia com N contatos, SMS, WhatsApp, Ligacao e GPS) ---

    var sosContactsSerialized: String
        get() = prefs.getString("sos_contacts_serialized", "").orEmpty()
        set(value) { prefs.edit { putString("sos_contacts_serialized", value) } }

    var sosPresetId: String
        get() = prefs.getString("sos_preset_id", SosPresetMessage.URGENT.id) ?: SosPresetMessage.URGENT.id
        set(value) { prefs.edit { putString("sos_preset_id", value) } }

    var sosCustomMessage: String
        get() = prefs.getString("sos_custom_message", "").orEmpty()
        set(value) { prefs.edit { putString("sos_custom_message", value) } }

    var sosAutoSendSms: Boolean
        get() = prefs.getBoolean("sos_auto_send_sms", true)
        set(value) { prefs.edit { putBoolean("sos_auto_send_sms", value) } }

    var sosAutoCallPrimary: Boolean
        get() = prefs.getBoolean("sos_auto_call_primary", true)
        set(value) { prefs.edit { putBoolean("sos_auto_call_primary", value) } }

    var sosActivateLostMode: Boolean
        get() = prefs.getBoolean("sos_activate_lost_mode", true)
        set(value) { prefs.edit { putBoolean("sos_activate_lost_mode", value) } }

    var sosPlaySiren: Boolean
        get() = prefs.getBoolean("sos_play_siren", false)
        set(value) { prefs.edit { putBoolean("sos_play_siren", value) } }

    fun loadSosConfig(): SosConfig = SosConfig(
        contacts = SosEmergencyEngine.deserializeContacts(sosContactsSerialized),
        selectedPresetId = sosPresetId,
        customMessage = sosCustomMessage,
        autoSendSms = sosAutoSendSms,
        autoCallPrimary = sosAutoCallPrimary,
        activateLostMode = sosActivateLostMode,
        playSiren = sosPlaySiren,
    )

    fun saveSosConfig(config: SosConfig) {
        val normalizedContacts = SosEmergencyEngine.normalizeContacts(config.contacts)
        prefs.edit {
            putString("sos_contacts_serialized", SosEmergencyEngine.serializeContacts(normalizedContacts))
            putString("sos_preset_id", config.selectedPresetId)
            putString("sos_custom_message", config.customMessage.trim().take(280))
            putBoolean("sos_auto_send_sms", config.autoSendSms)
            putBoolean("sos_auto_call_primary", config.autoCallPrimary)
            putBoolean("sos_activate_lost_mode", config.activateLostMode)
            putBoolean("sos_play_siren", config.playSiren)
        }
    }

    fun setLocalTriggerPin(rawPin: String): Boolean {
        val clean = rawPin.trim()
        if (!LocalTriggerParser.isValidPin(clean)) return false
        val salt = localTriggerPinSalt
        localTriggerPinHash = LocalTriggerParser.hashPin(salt, clean)
        localTriggerPinDisplay = clean
        resetLocalTriggerRateLimit()
        return true
    }

    fun verifyLocalTriggerPinWithRateLimit(rawPin: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!hasLocalTriggerPin) return false
        if (localTriggerLockedUntilMs > nowMs) return false

        val ok = LocalTriggerParser.verifyPin(localTriggerPinSalt, rawPin, localTriggerPinHash)
        if (ok) {
            resetLocalTriggerRateLimit()
            return true
        }

        val attempts = localTriggerFailedAttempts + 1
        localTriggerFailedAttempts = attempts
        if (attempts >= MAX_PIN_ATTEMPTS) {
            localTriggerLockedUntilMs = nowMs + LOCKOUT_DURATION_MS
            localTriggerFailedAttempts = 0
        }
        return false
    }

    fun resetLocalTriggerRateLimit() {
        localTriggerFailedAttempts = 0
        localTriggerLockedUntilMs = 0L
    }

    /** Verifica localmente (inclusive offline/em background) se a assinatura ou teste ainda estao vigentes. */
    fun hasValidLocalLicense(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (subscriptionStatus == "expired") return false
        return subscriptionExpiresAtMs > nowMs
    }

    fun clearOnLogout() {
        prefs.edit {
            remove("lost_mode_active")
            remove("lost_message")
            remove("lost_callback_phone")
            remove("sub_status")
            remove("sub_expires_at")
            remove("clap_detector_enabled")
            remove("anti_touch_charger_enabled")
            remove("anti_touch_motion_enabled")
        }
    }

    companion object {
        private const val MAX_PIN_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 15 * 60 * 1000L
    }
}
