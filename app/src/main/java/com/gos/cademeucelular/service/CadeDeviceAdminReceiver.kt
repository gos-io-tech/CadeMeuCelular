package com.gos.cademeucelular.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.DeviceInfoCollector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Administrador do Dispositivo (apenas `force-lock` e `watch-login`, sem `wipe-data`):
 * permite bloqueio imediato remoto e registra alerta de seguranca + GPS em tentativas de senha incorreta.
 */
class CadeDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        syncAdminFlag(context.applicationContext, enabled = true)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        syncAdminFlag(context.applicationContext, enabled = false)
    }

    override fun onPasswordFailed(context: Context, intent: Intent, user: UserHandle) {
        super.onPasswordFailed(context, intent, user)
        recordFailedUnlock(context.applicationContext)
    }

    @Deprecated("Deprecated in Android API, mantido para compatibilidade abaixo do Android 8.")
    override fun onPasswordFailed(context: Context, intent: Intent) {
        super.onPasswordFailed(context, intent)
        recordFailedUnlock(context.applicationContext)
    }

    private fun syncAdminFlag(appContext: Context, enabled: Boolean) {
        val repository = CadeRepository()
        val uid = repository.currentUid ?: return
        val prefs = CadePreferences(appContext)
        val snapshot = DeviceInfoCollector.collect(appContext, prefs)
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                repository.syncDeviceRecord(
                    uid = uid,
                    snapshot = snapshot,
                    deviceAdminEnabled = enabled,
                )
            }
        }
    }

    private fun recordFailedUnlock(appContext: Context) {
        val prefs = CadePreferences(appContext)
        if (!prefs.hasValidLocalLicense()) return
        val repository = CadeRepository()
        val uid = repository.currentUid ?: return
        val snapshot = DeviceInfoCollector.collect(appContext, prefs)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val loc = LocationReporter.fetchCurrentLocation(appContext)
                repository.recordSecurityAlert(
                    uid = uid,
                    deviceId = snapshot.deviceId,
                    type = "FAILED_UNLOCK",
                    title = "Tentativa de desbloqueio invalida",
                    detail = "Alguem errou a senha/PIN da tela de bloqueio.",
                    lat = loc?.latitude ?: 0.0,
                    lng = loc?.longitude ?: 0.0,
                    batteryLevel = snapshot.batteryLevel,
                )
            } catch (_: Throwable) {
                // Evita crash em receiver caso esteja offline
            } finally {
                pendingResult.finish()
            }
        }
    }
}
