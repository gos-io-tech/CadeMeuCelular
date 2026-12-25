package com.gos.cademeucelular.service

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.DeviceInfoCollector
import com.gos.cademeucelular.data.RemoteCommand
import com.gos.cademeucelular.data.RemoteCommandType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Recebe mensagens push High-Priority via Firebase Cloud Messaging (FCM) para acordar
 * o smartphone mesmo em standby/Doze e executar comandos remotos instantaneamente.
 */
class CadeFcmService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val repository = CadeRepository()
        val uid = repository.currentUid ?: return
        val prefs = CadePreferences(applicationContext)
        val snapshot = DeviceInfoCollector.collect(applicationContext, prefs)

        scope.launch {
            runCatching {
                repository.syncDeviceRecord(
                    uid = uid,
                    snapshot = snapshot,
                    deviceAdminEnabled = LocationReporter.isDeviceAdminActive(applicationContext),
                    fcmTokenOverride = token,
                )
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val cmdType = RemoteCommandType.fromWire(data["type"]) ?: return
        val command = RemoteCommand(
            id = data["commandId"].orEmpty(),
            uid = data["uid"].orEmpty(),
            type = cmdType,
            payloadMessage = data["payloadMessage"].orEmpty(),
            payloadPhone = data["payloadPhone"].orEmpty(),
            status = "PENDING",
            createdAtMs = System.currentTimeMillis(),
        )

        scope.launch {
            CommandExecutor.execute(applicationContext, command)
        }
    }
}
