package com.gos.cademeucelular.service

import android.app.admin.DevicePolicyManager
import android.content.Context
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.DeviceInfoCollector
import com.gos.cademeucelular.data.ParsedLocalCommand
import com.gos.cademeucelular.data.RemoteCommandType
import com.gos.cademeucelular.ui.LostAlertActivity
import java.util.Locale

/**
 * Executa comandos disparados localmente no aparelho (SMS offline ou notificacao do WhatsApp
 * pessoal), funcionando inclusive sem internet (sirene, bloqueio e GPS direto do hardware) e
 * sincronizando em nuvem quando houver conexao.
 */
object LocalTriggerExecutor {

    suspend fun execute(
        context: Context,
        parsed: ParsedLocalCommand,
        sourceChannel: String, // "SMS" ou "WhatsApp"
        senderHint: String = "",
    ): String {
        val appContext = context.applicationContext
        val prefs = CadePreferences(appContext)
        val repository = CadeRepository()
        val uid = repository.currentUid
        val snapshot = DeviceInfoCollector.collect(appContext, prefs)

        val allowWhenExpired = parsed.type == RemoteCommandType.STOP_ALARM ||
            parsed.type == RemoteCommandType.STOP_LOST_MODE

        if (!allowWhenExpired && uid != null && !prefs.hasValidLocalLicense()) {
            return "CadeMeuCelular: assinatura expirada. Renove no app para reativar comandos."
        }

        val batteryTxt = if (snapshot.batteryLevel >= 0) "${snapshot.batteryLevel}%" else "--"
        val deviceLabel = snapshot.alias.ifBlank { snapshot.model }.ifBlank { "Celular" }

        val reply = when (parsed.type) {
            RemoteCommandType.RING_ALARM -> {
                val msg = parsed.payloadMessage.ifBlank {
                    prefs.lostMessage.ifBlank {
                        "Alarme acionado via $sourceChannel! Toque em PARAR ALARME, aperte o volume ou vire o celular."
                    }
                }
                prefs.lostMessage = msg
                AlarmController.startAlarm(
                    context = appContext,
                    flashTorch = true,
                    requirePinToStop = false,
                    alertTitle = "ALARME ACIONADO ($sourceChannel)",
                    alertMessage = msg,
                    callbackPhone = prefs.lostCallbackPhone,
                    launchFullScreenUi = true,
                )
                syncBestEffort(
                    appContext = appContext,
                    repository = repository,
                    prefs = prefs,
                    uid = uid,
                    alarmOverride = true,
                    alertType = "LOCAL_TRIGGER_ALARM",
                    alertTitle = "Sirene acionada via $sourceChannel",
                    alertDetail = buildSenderDetail(sourceChannel, senderHint),
                )
                "CadeMeuCelular ($deviceLabel): Sirene tocando no volume maximo! Bateria: $batteryTxt."
            }

            RemoteCommandType.STOP_ALARM -> {
                AlarmController.stopAlarm(appContext)
                syncBestEffort(
                    appContext = appContext,
                    repository = repository,
                    prefs = prefs,
                    uid = uid,
                    alarmOverride = false,
                )
                "CadeMeuCelular ($deviceLabel): Sirene silenciada."
            }

            RemoteCommandType.LOCATE_NOW -> {
                val loc = LocationReporter.fetchCurrentLocation(appContext)
                if (loc != null) {
                    val latStr = String.format(Locale.US, "%.6f", loc.latitude)
                    val lngStr = String.format(Locale.US, "%.6f", loc.longitude)
                    val accStr = if (loc.accuracy > 0f) " (±${loc.accuracy.toInt()}m)" else ""
                    if (uid != null) {
                        runCatching {
                            LocationReporter.uploadKnownLocation(
                                context = appContext,
                                repository = repository,
                                prefs = prefs,
                                uid = uid,
                                location = loc,
                                source = sourceChannel.lowercase(Locale.ROOT),
                            )
                        }
                    }
                    "CadeMeuCelular ($deviceLabel) Bat:$batteryTxt$accStr https://maps.google.com/?q=$latStr,$lngStr"
                } else {
                    "CadeMeuCelular ($deviceLabel) Bat:$batteryTxt — GPS indisponivel agora. Painel: ${prefs.webPanelUrl}"
                }
            }

            RemoteCommandType.START_LOST_MODE -> {
                val msg = parsed.payloadMessage.ifBlank {
                    prefs.lostMessage.ifBlank { "Celular em Modo Perdido. Por favor, devolva ao proprietario." }
                }
                prefs.isLostModeActive = true
                prefs.lostMessage = msg
                LostModeTrackingService.start(appContext)
                AlarmController.startAlarm(
                    context = appContext,
                    flashTorch = true,
                    requirePinToStop = false,
                    alertTitle = "MODO PERDIDO ATIVO ($sourceChannel)",
                    alertMessage = msg,
                    callbackPhone = prefs.lostCallbackPhone,
                    launchFullScreenUi = true,
                )

                val loc = LocationReporter.fetchCurrentLocation(appContext)
                val mapPart = if (loc != null) {
                    val latStr = String.format(Locale.US, "%.6f", loc.latitude)
                    val lngStr = String.format(Locale.US, "%.6f", loc.longitude)
                    " https://maps.google.com/?q=$latStr,$lngStr"
                } else {
                    ""
                }

                syncBestEffort(
                    appContext = appContext,
                    repository = repository,
                    prefs = prefs,
                    uid = uid,
                    lostModeOverride = true,
                    alarmOverride = true,
                    alertType = "LOCAL_TRIGGER_LOST",
                    alertTitle = "Modo Perdido via $sourceChannel",
                    alertDetail = buildSenderDetail(sourceChannel, senderHint),
                )
                "CadeMeuCelular ($deviceLabel): Modo Perdido + Sirene ATIVOS! Bat:$batteryTxt$mapPart"
            }

            RemoteCommandType.STOP_LOST_MODE -> {
                prefs.isLostModeActive = false
                LostModeTrackingService.stop(appContext)
                AlarmController.stopAlarm(appContext)
                syncBestEffort(
                    appContext = appContext,
                    repository = repository,
                    prefs = prefs,
                    uid = uid,
                    lostModeOverride = false,
                    alarmOverride = false,
                )
                "CadeMeuCelular ($deviceLabel): Modo Perdido e sirene desativados."
            }

            RemoteCommandType.LOCK_NOW -> {
                val locked = if (LocationReporter.isDeviceAdminActive(appContext)) {
                    val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                    runCatching {
                        dpm?.lockNow()
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
                syncBestEffort(
                    appContext = appContext,
                    repository = repository,
                    prefs = prefs,
                    uid = uid,
                    alertType = "LOCAL_TRIGGER_LOCK",
                    alertTitle = "Bloqueio via $sourceChannel",
                    alertDetail = buildSenderDetail(sourceChannel, senderHint),
                )
                if (locked) {
                    "CadeMeuCelular ($deviceLabel): Tela bloqueada imediatamente! Bat:$batteryTxt."
                } else {
                    "CadeMeuCelular ($deviceLabel): Ative o Device Admin no app para permitir bloqueio remoto."
                }
            }

            RemoteCommandType.SHOW_MESSAGE -> {
                val msg = parsed.payloadMessage.ifBlank {
                    "Celular perdido. Por favor, entre em contato com o dono."
                }
                prefs.lostMessage = msg
                launchLostScreen(appContext, msg, prefs.lostCallbackPhone, alarmActive = AlarmController.isRinging.value)
                "CadeMeuCelular ($deviceLabel): Mensagem exibida na tela."
            }
        }

        return reply
    }

    private fun launchLostScreen(
        context: Context,
        message: String,
        callbackPhone: String,
        alarmActive: Boolean,
    ) {
        val intent = LostAlertActivity.createIntent(
            context = context,
            message = message,
            callbackPhone = callbackPhone,
            alarmActive = alarmActive,
        )
        runCatching { context.startActivity(intent) }
    }

    private fun buildSenderDetail(channel: String, senderHint: String): String {
        val clean = senderHint.trim().take(60)
        return if (clean.isNotBlank()) "Gatilho direto ($channel) enviado por $clean." else "Gatilho direto ($channel)."
    }

    private suspend fun syncBestEffort(
        appContext: Context,
        repository: CadeRepository,
        prefs: CadePreferences,
        uid: String?,
        lostModeOverride: Boolean? = null,
        alarmOverride: Boolean? = null,
        alertType: String? = null,
        alertTitle: String? = null,
        alertDetail: String? = null,
    ) {
        if (uid.isNullOrBlank()) return
        runCatching {
            val snapshot = DeviceInfoCollector.collect(appContext, prefs)
            repository.syncDeviceRecord(
                uid = uid,
                snapshot = snapshot,
                deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                isLostModeOverride = lostModeOverride,
                isAlarmActiveOverride = alarmOverride,
            )
            if (!alertType.isNullOrBlank() && !alertTitle.isNullOrBlank()) {
                repository.recordSecurityAlert(
                    uid = uid,
                    deviceId = snapshot.deviceId,
                    type = alertType,
                    title = alertTitle,
                    detail = alertDetail.orEmpty(),
                    batteryLevel = snapshot.batteryLevel,
                )
            }
        }
    }
}
