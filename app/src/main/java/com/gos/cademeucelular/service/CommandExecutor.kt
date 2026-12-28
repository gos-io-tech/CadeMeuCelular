package com.gos.cademeucelular.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.gos.cademeucelular.CadeApplication
import com.gos.cademeucelular.R
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.DeviceInfoCollector
import com.gos.cademeucelular.data.RemoteCommand
import com.gos.cademeucelular.data.RemoteCommandType
import com.gos.cademeucelular.data.SubscriptionAccessState
import com.gos.cademeucelular.ui.LostAlertActivity
import java.util.Collections

/**
 * Executa comandos remotos enviados pelo painel Web PWA (via FCM ou listener Firestore),
 * validando licenca ativa e gravando confirmacao (`ACK` -> `DONE`/`FAILED`) e alertas.
 */
object CommandExecutor {
    private const val ALERT_NOTIFICATION_ID = 4201
    private val inFlightCommands: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    suspend fun execute(
        context: Context,
        command: RemoteCommand,
        repository: CadeRepository = CadeRepository(),
    ) {
        val appContext = context.applicationContext
        val uid = repository.currentUid ?: return
        if (command.id.isNotBlank() && !inFlightCommands.add(command.id)) return

        val prefs = CadePreferences(appContext)
        val snapshot = DeviceInfoCollector.collect(appContext, prefs)

        try {
            // Valida assinatura no Firestore (com fallback local caso esteja com rede instavel).
            val profile = runCatching {
                repository.loadOrBootstrapUserProfile(uid, repository.currentEmail)
            }.getOrNull()
            val access = if (profile != null) {
                SubscriptionAccessState.evaluate(profile).also { state ->
                    prefs.subscriptionStatus = when {
                        state.isPaidActive -> "active"
                        state.isTrial -> "trial"
                        else -> "expired"
                    }
                    prefs.subscriptionExpiresAtMs = state.expiresAtMs
                }
            } else {
                null
            }

            val isAllowed = access?.hasActiveProtection ?: prefs.hasValidLocalLicense()
            if (!isAllowed && command.type != RemoteCommandType.STOP_ALARM && command.type != RemoteCommandType.STOP_LOST_MODE) {
                if (command.id.isNotBlank()) {
                    runCatching {
                        repository.updateCommandStatus(
                            uid = uid,
                            deviceId = snapshot.deviceId,
                            commandId = command.id,
                            newStatus = "FAILED",
                            resultNote = "Assinatura expirada. Renove no app CadeMeuCelular para reativar comandos.",
                        )
                    }
                }
                return
            }

            if (command.id.isNotBlank()) {
                runCatching {
                    repository.updateCommandStatus(uid, snapshot.deviceId, command.id, "ACK", "Executando...")
                }
            }

            val resultNote = when (command.type) {
                RemoteCommandType.RING_ALARM -> {
                    val msg = command.payloadMessage.ifBlank {
                        prefs.lostMessage.ifBlank { "ATENÇÃO: Alarme remoto acionado! Toque em PARAR ALARME, aperte o volume ou vire o celular." }
                    }
                    val phone = command.payloadPhone.ifBlank { prefs.lostCallbackPhone }
                    prefs.lostMessage = msg
                    prefs.lostCallbackPhone = phone
                    AlarmController.startAlarm(
                        context = appContext,
                        flashTorch = true,
                        requirePinToStop = false,
                        alertTitle = "SIRENE REMOTA — CadêMeuCelular",
                        alertMessage = msg,
                        callbackPhone = phone,
                        launchFullScreenUi = true,
                    )
                    repository.syncDeviceRecord(
                        uid = uid,
                        snapshot = snapshot,
                        deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                        isAlarmActiveOverride = true,
                        lostMessageOverride = msg,
                        lostCallbackPhoneOverride = phone,
                    )
                    repository.recordSecurityAlert(
                        uid = uid,
                        deviceId = snapshot.deviceId,
                        type = "ALARM_TRIGGERED",
                        title = "Sirene remota acionada",
                        detail = "Alarme sonoro no volume maximo disparado pelo painel web.",
                        batteryLevel = snapshot.batteryLevel,
                    )
                    "Sirene tocando em volume maximo."
                }

                RemoteCommandType.STOP_ALARM -> {
                    AlarmController.stopAlarm(appContext)
                    cancelAlertNotification(appContext)
                    repository.syncDeviceRecord(
                        uid = uid,
                        snapshot = snapshot,
                        deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                        isAlarmActiveOverride = false,
                    )
                    "Sirene silenciada."
                }

                RemoteCommandType.LOCATE_NOW -> {
                    val reported = LocationReporter.captureAndUpload(
                        context = appContext,
                        repository = repository,
                        prefs = prefs,
                        source = "manual",
                    )
                    if (reported != null) {
                        "Posicao atualizada (${"%.5f".format(reported.lat)}, ${"%.5f".format(reported.lng)})."
                    } else {
                        error("Sem permissao de GPS ou sinal indisponivel no momento.")
                    }
                }

                RemoteCommandType.START_LOST_MODE -> {
                    val msg = command.payloadMessage.ifBlank {
                        prefs.lostMessage.ifBlank { "Celular em Modo Perdido. Por favor, entre em contato com o dono." }
                    }
                    val phone = command.payloadPhone.ifBlank { prefs.lostCallbackPhone }
                    prefs.isLostModeActive = true
                    prefs.lostMessage = msg
                    prefs.lostCallbackPhone = phone

                    LostModeTrackingService.start(appContext)
                    showLostFullScreenAlert(appContext, msg, phone, alarmActive = AlarmController.isRinging.value)

                    repository.syncDeviceRecord(
                        uid = uid,
                        snapshot = snapshot,
                        deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                        isLostModeOverride = true,
                        lostMessageOverride = msg,
                        lostCallbackPhoneOverride = phone,
                    )
                    repository.recordSecurityAlert(
                        uid = uid,
                        deviceId = snapshot.deviceId,
                        type = "LOST_MODE_ON",
                        title = "Modo Perdido ativado",
                        detail = "Rastreamento continuo a cada 30 segundos em movimento iniciado.",
                        batteryLevel = snapshot.batteryLevel,
                    )
                    "Modo Perdido ativado (GPS a cada 30s)."
                }

                RemoteCommandType.STOP_LOST_MODE -> {
                    prefs.isLostModeActive = false
                    LostModeTrackingService.stop(appContext)
                    AlarmController.stopAlarm(appContext)
                    cancelAlertNotification(appContext)
                    repository.syncDeviceRecord(
                        uid = uid,
                        snapshot = snapshot,
                        deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                        isLostModeOverride = false,
                        isAlarmActiveOverride = false,
                    )
                    repository.recordSecurityAlert(
                        uid = uid,
                        deviceId = snapshot.deviceId,
                        type = "LOST_MODE_OFF",
                        title = "Modo Perdido encerrado",
                        detail = "Rastreamento continuo interrompido pelo proprietario.",
                        batteryLevel = snapshot.batteryLevel,
                    )
                    "Modo Perdido desativado."
                }

                RemoteCommandType.SHOW_MESSAGE -> {
                    val msg = command.payloadMessage.ifBlank {
                        "Este celular pertence a um usuario do CadeMeuCelular. Por favor, devolva ao dono."
                    }
                    val phone = command.payloadPhone.ifBlank { prefs.lostCallbackPhone }
                    prefs.lostMessage = msg
                    prefs.lostCallbackPhone = phone
                    showLostFullScreenAlert(appContext, msg, phone, alarmActive = AlarmController.isRinging.value)
                    repository.syncDeviceRecord(
                        uid = uid,
                        snapshot = snapshot,
                        deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                        lostMessageOverride = msg,
                        lostCallbackPhoneOverride = phone,
                    )
                    "Mensagem exibida na tela do celular."
                }

                RemoteCommandType.LOCK_NOW -> {
                    val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                    if (dpm != null && LocationReporter.isDeviceAdminActive(appContext)) {
                        dpm.lockNow()
                        repository.recordSecurityAlert(
                            uid = uid,
                            deviceId = snapshot.deviceId,
                            type = "LOCKED_REMOTE",
                            title = "Tela bloqueada remotamente",
                            detail = "Bloqueio imediato executado via Administrador do Dispositivo.",
                            batteryLevel = snapshot.batteryLevel,
                        )
                        "Tela bloqueada imediatamente."
                    } else {
                        error("Administrador do Dispositivo nao ativado no celular.")
                    }
                }
            }

            if (command.id.isNotBlank()) {
                runCatching {
                    repository.updateCommandStatus(uid, snapshot.deviceId, command.id, "DONE", resultNote)
                }
            }
        } catch (t: Throwable) {
            if (command.id.isNotBlank()) {
                runCatching {
                    repository.updateCommandStatus(
                        uid = uid,
                        deviceId = snapshot.deviceId,
                        commandId = command.id,
                        newStatus = "FAILED",
                        resultNote = t.message.orEmpty().ifBlank { "Erro ao executar comando." },
                    )
                }
            }
        } finally {
            if (command.id.isNotBlank()) {
                inFlightCommands.remove(command.id)
            }
        }
    }

    private fun showLostFullScreenAlert(
        context: Context,
        message: String,
        callbackPhone: String,
        alarmActive: Boolean,
    ) {
        val alertIntent = LostAlertActivity.createIntent(
            context = context,
            message = message,
            callbackPhone = callbackPhone,
            alarmActive = alarmActive,
        )

        val fullScreenPending = PendingIntent.getActivity(
            context,
            ALERT_NOTIFICATION_ID,
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CadeApplication.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("CELULAR PERDIDO — CadeMeuCelular")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .setAutoCancel(!alarmActive)
            .setOngoing(alarmActive)
            .build()

        val nm = context.getSystemService(NotificationManager::class.java)
        runCatching { nm?.notify(ALERT_NOTIFICATION_ID, notification) }
        runCatching { context.startActivity(alertIntent) }
    }

    private fun cancelAlertNotification(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        runCatching { nm?.cancel(ALERT_NOTIFICATION_ID) }
    }
}
