package com.gos.cademeucelular.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import com.gos.cademeucelular.BuildConfig
import java.security.MessageDigest
import java.util.UUID

/** Snapshot seguro de identificacao do smartphone compativel com Android 8..16 e Google Play Policy. */
data class DeviceSnapshot(
    val deviceId: String,
    val alias: String,
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val appVersion: String,
    val carrierName: String,
    val simHash: String,
    val batteryLevel: Int,
    val isCharging: Boolean,
)

/** Coleta identificadores permitidos pelo Android moderno (sem APIs privilegiadas de IMEI/MAC bloqueadas). */
object DeviceInfoCollector {

    @SuppressLint("HardwareIds")
    fun collect(context: Context, prefs: CadePreferences): DeviceSnapshot {
        val rawAndroidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()

        val stableDeviceId = prefs.deviceId.ifBlank {
            val seed = if (rawAndroidId.isNotBlank()) "aid:$rawAndroidId" else "inst:${UUID.randomUUID()}"
            sha256Short(seed).also { prefs.deviceId = it }
        }

        val manufacturer = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() }.take(60)
        val model = Build.MODEL.orEmpty().trim().take(80)
        val alias = listOf(manufacturer, model)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Android Smartphone" }
            .take(60)

        val telephony = runCatching {
            context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        }.getOrNull()

        val carrierName = runCatching {
            telephony?.simOperatorName?.takeIf { it.isNotBlank() }
                ?: telephony?.networkOperatorName?.takeIf { it.isNotBlank() }
                ?: "Sem chip / Wi-Fi"
        }.getOrDefault("Sem chip / Wi-Fi").take(60)

        val simFingerprintRaw = runCatching {
            listOf(
                telephony?.simOperator.orEmpty(),
                telephony?.simOperatorName.orEmpty(),
                telephony?.simCountryIso.orEmpty(),
                telephony?.simState?.toString().orEmpty(),
            ).joinToString("|")
        }.getOrDefault("")
        val simHash = if (simFingerprintRaw.replace("|", "").isNotBlank()) {
            sha256Short("sim:$simFingerprintRaw")
        } else {
            ""
        }

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        return DeviceSnapshot(
            deviceId = stableDeviceId,
            alias = alias,
            manufacturer = manufacturer,
            model = model,
            androidVersion = "Android ${Build.VERSION.RELEASE ?: ""}".trim().take(30),
            sdkInt = Build.VERSION.SDK_INT.coerceIn(26, 99),
            appVersion = BuildConfig.VERSION_NAME.take(30),
            carrierName = carrierName,
            simHash = simHash,
            batteryLevel = batteryPct,
            isCharging = isCharging,
        )
    }

    fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
