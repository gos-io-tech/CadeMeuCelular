package com.gos.cademeucelular.data

import android.content.Context
import androidx.core.content.edit

/** Armazena preferencias locais essenciais para boot, modo perdido, verificacao de SIM e lembrete diario. */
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
        }
    }
}
