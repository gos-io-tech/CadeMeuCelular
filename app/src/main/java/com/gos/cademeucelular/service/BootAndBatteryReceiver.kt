package com.gos.cademeucelular.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.DeviceInfoCollector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reage a reinicializacao do aparelho (`BOOT_COMPLETED`) — retomando o Modo Perdido e detectando
 * troca de chip SIM — e a bateria critica (`BATTERY_LOW`), salvando a ultima posicao GPS antes de desligar.
 */
class BootAndBatteryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val prefs = CadePreferences(appContext)
        // Android 14+ (API 34+) proibe iniciar Foreground Service de microfone em background (BOOT_COMPLETED).
        // Em API < 34 retomamos direto; em API 34+ o servico e retomado ao abrir o app em 1o plano.
        if (action == Intent.ACTION_BOOT_COMPLETED &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            prefs.clapDetectorEnabled &&
            ClapDetectorService.hasRecordAudioPermission(appContext)
        ) {
            runCatching { ClapDetectorService.start(appContext) }
        }
        val repository = CadeRepository()
        val uid = repository.currentUid ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snapshot = DeviceInfoCollector.collect(appContext, prefs)

                when (action) {
                    Intent.ACTION_BOOT_COMPLETED -> {
                        if (prefs.isLostModeActive && prefs.hasValidLocalLicense()) {
                            LostModeTrackingService.start(appContext)
                        }

                        // Detecta possivel troca de chip SIM apos reinicio.
                        val previousSim = prefs.lastSimHash
                        if (previousSim.isNotBlank() && snapshot.simHash.isNotBlank() && previousSim != snapshot.simHash) {
                            val loc = LocationReporter.captureAndUpload(appContext, repository, prefs, source = "sim_change")
                            repository.recordSecurityAlert(
                                uid = uid,
                                deviceId = snapshot.deviceId,
                                type = "SIM_CHANGED",
                                title = "Troca de chip SIM detectada",
                                detail = "Operadora atual: ${snapshot.carrierName}. Nova assinatura de SIM detectada apos reinicio.",
                                lat = loc?.lat ?: 0.0,
                                lng = loc?.lng ?: 0.0,
                                batteryLevel = snapshot.batteryLevel,
                            )
                        }
                        if (snapshot.simHash.isNotBlank()) {
                            prefs.lastSimHash = snapshot.simHash
                        }

                        repository.syncDeviceRecord(
                            uid = uid,
                            snapshot = snapshot,
                            deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                            isLostModeOverride = prefs.isLostModeActive,
                        )
                    }

                    Intent.ACTION_BATTERY_LOW -> {
                        if (!prefs.hasValidLocalLicense()) return@launch
                        val loc = LocationReporter.captureAndUpload(appContext, repository, prefs, source = "low_battery")
                        repository.recordSecurityAlert(
                            uid = uid,
                            deviceId = snapshot.deviceId,
                            type = "LOW_BATTERY",
                            title = "Ultimo suspiro — Bateria critica (${snapshot.batteryLevel}%)",
                            detail = loc?.address?.ifBlank { "Ultima coordenada salva antes do desligamento." }
                                ?: "Bateria critica detectada.",
                            lat = loc?.lat ?: 0.0,
                            lng = loc?.lng ?: 0.0,
                            batteryLevel = snapshot.batteryLevel,
                        )
                    }
                }
            } catch (_: Throwable) {
                // Ignora falhas de rede em background
            } finally {
                pendingResult.finish()
            }
        }
    }
}
