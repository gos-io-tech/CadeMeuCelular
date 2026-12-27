package com.gos.cademeucelular

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.gos.cademeucelular.billing.PlayBillingManager
import com.gos.cademeucelular.billing.SubscriptionBillingState
import com.gos.cademeucelular.data.AppConfig
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.DeviceInfoCollector
import com.gos.cademeucelular.data.DeviceRecord
import com.gos.cademeucelular.data.DeviceSnapshot
import com.gos.cademeucelular.data.LocalTriggerParser
import com.gos.cademeucelular.data.RemoteCommand
import com.gos.cademeucelular.data.RemoteCommandType
import com.gos.cademeucelular.data.SecurityAlert
import com.gos.cademeucelular.data.SubscriptionAccessState
import com.gos.cademeucelular.data.UserProfile
import com.gos.cademeucelular.service.AlarmController
import com.gos.cademeucelular.service.AntiTouchChargerService
import com.gos.cademeucelular.service.ClapDetectorService
import com.gos.cademeucelular.service.CommandExecutor
import com.gos.cademeucelular.service.LocationReporter
import com.gos.cademeucelular.service.LostModeTrackingService
import com.gos.cademeucelular.service.WhatsAppNotificationListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PermissionChecklist(
    val hasFineLocation: Boolean = false,
    val hasBackgroundLocation: Boolean = false,
    val hasNotifications: Boolean = false,
    val hasDeviceAdmin: Boolean = false,
    val hasSms: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val hasRecordAudio: Boolean = false,
    val hasDndAccess: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
) {
    val completedCount: Int
        get() = listOf(hasFineLocation, hasBackgroundLocation, hasNotifications, hasDeviceAdmin).count { it }
    val allGranted: Boolean
        get() = completedCount == 4
}

data class DirectTriggerState(
    val smsTriggerEnabled: Boolean = false,
    val whatsappLocalTriggerEnabled: Boolean = false,
    val hasLocalTriggerPin: Boolean = false,
    val clapDetectorEnabled: Boolean = false,
    val clapOnlyOnWifi: Boolean = false,
    val clapSensitivity: Int = 2,
    val clapFlashlightEnabled: Boolean = true,
    val isClapRunning: Boolean = false,
    val antiTouchChargerEnabled: Boolean = false,
    val antiTouchMotionEnabled: Boolean = false,
    val isAntiTouchRunning: Boolean = false,
)

data class CadeUiState(
    val isCheckingSession: Boolean = true,
    val isBusy: Boolean = false,
    val isLoggedIn: Boolean = false,
    val appConfig: AppConfig = AppConfig(),
    val profile: UserProfile? = null,
    val access: SubscriptionAccessState = SubscriptionAccessState.evaluate(null),
    val snapshot: DeviceSnapshot? = null,
    val device: DeviceRecord? = null,
    val alerts: List<SecurityAlert> = emptyList(),
    val permissions: PermissionChecklist = PermissionChecklist(),
    val directTriggers: DirectTriggerState = DirectTriggerState(),
    val billing: SubscriptionBillingState = SubscriptionBillingState(),
    val isAlarmRinging: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class CadeViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefs = CadePreferences(appContext)
    private val repository = CadeRepository()

    private val _uiState = MutableStateFlow(CadeUiState())
    val uiState: StateFlow<CadeUiState> = _uiState.asStateFlow()

    private var profileListener: ListenerRegistration? = null
    private var deviceListener: ListenerRegistration? = null
    private var alertsListener: ListenerRegistration? = null
    private var commandsListener: ListenerRegistration? = null

    private val billingManager = PlayBillingManager(
        context = appContext,
        onSubscriptionReadyToVerify = { productId, orderId, token, onVerified, onFailed ->
            verifyPurchaseOnBackend(productId, orderId, token, onVerified, onFailed)
        },
        onStatusMessage = { msg ->
            _uiState.update { it.copy(statusMessage = msg) }
        },
    )

    init {
        refreshPermissions()
        refreshDirectTriggerState()
        viewModelScope.launch {
            AlarmController.isRinging.collect { ringing ->
                _uiState.update { it.copy(isAlarmRinging = ringing) }
            }
        }
        viewModelScope.launch {
            ClapDetectorService.isRunning.collect { running ->
                _uiState.update { it.copy(directTriggers = it.directTriggers.copy(isClapRunning = running)) }
            }
        }
        viewModelScope.launch {
            AntiTouchChargerService.isRunning.collect { running ->
                _uiState.update { it.copy(directTriggers = it.directTriggers.copy(isAntiTouchRunning = running)) }
            }
        }
        viewModelScope.launch {
            billingManager.state.collect { bState ->
                _uiState.update { it.copy(billing = bState) }
            }
        }
        bootstrapSession()
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            val config = repository.fetchAppConfig()
            prefs.annualPriceBrl = config.annualPriceBrl
            prefs.webPanelUrl = config.webPanelUrl
            _uiState.update { it.copy(appConfig = config) }

            billingManager.connectAndQuery(
                listOf(config.playProductIdAnnual, config.playProductIdFamily),
            )

            val uid = repository.currentUid
            if (uid != null) {
                runCatching {
                    val profile = repository.loadOrBootstrapUserProfile(uid, repository.currentEmail)
                    onAuthenticated(profile)
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCheckingSession = false,
                            errorMessage = err.message ?: "Erro ao restaurar sessao.",
                        )
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        isLoggedIn = false,
                        snapshot = DeviceInfoCollector.collect(appContext, prefs),
                    )
                }
            }
        }
    }

    fun refreshPermissions() {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val background = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            fine
        }
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val admin = LocationReporter.isDeviceAdminActive(appContext)
        val hasReceiveSms = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECEIVE_SMS) ==
            PackageManager.PERMISSION_GRANTED
        val hasSendSms = ContextCompat.checkSelfPermission(appContext, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED
        val hasNotifAccess = WhatsAppNotificationListener.isEnabled(appContext)
        val hasAudio = ClapDetectorService.hasRecordAudioPermission(appContext)
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val hasDnd = nm?.isNotificationPolicyAccessGranted == true
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(appContext.packageName) == true

        _uiState.update {
            it.copy(
                permissions = PermissionChecklist(
                    hasFineLocation = fine,
                    hasBackgroundLocation = background,
                    hasNotifications = notif,
                    hasDeviceAdmin = admin,
                    hasSms = hasReceiveSms && hasSendSms,
                    hasNotificationAccess = hasNotifAccess,
                    hasRecordAudio = hasAudio,
                    hasDndAccess = hasDnd,
                    isIgnoringBatteryOptimizations = ignoringBattery,
                ),
            )
        }
        refreshDirectTriggerState()
    }

    private fun refreshDirectTriggerState() {
        _uiState.update {
            it.copy(
                directTriggers = DirectTriggerState(
                    smsTriggerEnabled = prefs.smsTriggerEnabled,
                    whatsappLocalTriggerEnabled = prefs.whatsappLocalTriggerEnabled,
                    hasLocalTriggerPin = prefs.hasLocalTriggerPin,
                    clapDetectorEnabled = prefs.clapDetectorEnabled,
                    clapOnlyOnWifi = prefs.clapOnlyOnWifi,
                    clapSensitivity = prefs.clapSensitivity,
                    clapFlashlightEnabled = prefs.clapFlashlightEnabled,
                    isClapRunning = ClapDetectorService.isRunning.value,
                    antiTouchChargerEnabled = prefs.antiTouchChargerEnabled,
                    antiTouchMotionEnabled = prefs.antiTouchMotionEnabled,
                    isAntiTouchRunning = AntiTouchChargerService.isRunning.value,
                ),
            )
        }
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || !email.contains("@") || password.length < 6) {
            _uiState.update { it.copy(errorMessage = "Informe um e-mail valido e senha com pelo menos 6 caracteres.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val profile = repository.signIn(email, password)
                onAuthenticated(profile)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = humanizeAuthError(err),
                    )
                }
            }
        }
    }

    fun signUp(
        email: String,
        password: String,
        displayName: String,
        trustedName: String,
        trustedPhone: String,
    ) {
        if (email.isBlank() || !email.contains("@")) {
            _uiState.update { it.copy(errorMessage = "Informe um e-mail valido.") }
            return
        }
        if (password.length < 6) {
            _uiState.update { it.copy(errorMessage = "A senha deve ter no minimo 6 caracteres.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val profile = repository.signUp(
                    email = email,
                    password = password,
                    displayName = displayName,
                    trustedName = trustedName,
                    trustedPhone = trustedPhone,
                    trialDays = _uiState.value.appConfig.trialDays,
                )
                onAuthenticated(profile)
                _uiState.update {
                    it.copy(statusMessage = "Conta criada! Voce ganhou ${_uiState.value.appConfig.trialDays} dias gratis de protecao.")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = humanizeAuthError(err),
                    )
                }
            }
        }
    }

    fun sendPasswordReset(email: String) {
        if (email.isBlank() || !email.contains("@")) {
            _uiState.update { it.copy(errorMessage = "Digite seu e-mail para receber o link de recuperacao.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                repository.sendPasswordReset(email)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "E-mail de redefinicao enviado para ${email.trim().lowercase()}.",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = humanizeAuthError(err)) }
            }
        }
    }

    private suspend fun onAuthenticated(profile: UserProfile) {
        val snapshot = DeviceInfoCollector.collect(appContext, prefs)
        if (prefs.lastSimHash.isBlank() && snapshot.simHash.isNotBlank()) {
            prefs.lastSimHash = snapshot.simHash
        }
        val access = SubscriptionAccessState.evaluate(profile)
        syncLocalLicenseCache(access)

        val device = runCatching {
            repository.syncDeviceRecord(
                uid = profile.uid,
                snapshot = snapshot,
                deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
            )
        }.getOrNull()

        _uiState.update {
            it.copy(
                isCheckingSession = false,
                isBusy = false,
                isLoggedIn = true,
                profile = profile,
                access = access,
                snapshot = snapshot,
                device = device,
                errorMessage = null,
            )
        }
        attachRealtimeListeners(profile.uid, snapshot.deviceId)

        if (access.hasActiveProtection && LocationReporter.hasLocationPermission(appContext)) {
            runCatching {
                LocationReporter.captureAndUpload(appContext, repository, prefs, source = "startup")
            }
        }
    }

    private fun attachRealtimeListeners(uid: String, deviceId: String) {
        detachListeners()
        profileListener = repository.observeUserProfile(uid) { updatedProfile ->
            val access = SubscriptionAccessState.evaluate(updatedProfile)
            syncLocalLicenseCache(access)
            _uiState.update { it.copy(profile = updatedProfile, access = access) }
        }
        deviceListener = repository.observeDevice(uid, deviceId) { updatedDevice ->
            _uiState.update { it.copy(device = updatedDevice) }
        }
        alertsListener = repository.observeRecentAlerts(uid, deviceId) { list ->
            _uiState.update { it.copy(alerts = list) }
        }
        commandsListener = repository.observePendingCommands(uid, deviceId) { pendingList ->
            pendingList.forEach { cmd ->
                viewModelScope.launch {
                    CommandExecutor.execute(appContext, cmd, repository)
                }
            }
        }
    }

    private fun detachListeners() {
        profileListener?.remove()
        deviceListener?.remove()
        alertsListener?.remove()
        commandsListener?.remove()
        profileListener = null
        deviceListener = null
        alertsListener = null
        commandsListener = null
    }

    private fun syncLocalLicenseCache(access: SubscriptionAccessState) {
        prefs.subscriptionStatus = when {
            access.isPaidActive -> "active"
            access.isTrial -> "trial"
            else -> "expired"
        }
        prefs.subscriptionExpiresAtMs = access.expiresAtMs
    }

    fun syncDeviceNow() {
        val uid = repository.currentUid ?: return
        viewModelScope.launch {
            refreshPermissions()
            val snapshot = DeviceInfoCollector.collect(appContext, prefs)
            _uiState.update { it.copy(isBusy = true, snapshot = snapshot, errorMessage = null) }
            runCatching {
                val updated = repository.syncDeviceRecord(
                    uid = uid,
                    snapshot = snapshot,
                    deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                )
                if (_uiState.value.access.hasActiveProtection && LocationReporter.hasLocationPermission(appContext)) {
                    LocationReporter.captureAndUpload(appContext, repository, prefs, source = "manual")
                }
                updated
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        device = updated,
                        statusMessage = "Dispositivo e posicao sincronizados com a nuvem.",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Erro ao sincronizar.") }
            }
        }
    }

    fun saveVaultInfo(
        alias: String,
        imeiManual: String,
        invoiceNote: String,
        trustedName: String,
        trustedPhone: String,
    ) {
        val uid = repository.currentUid ?: return
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val snapshot = DeviceInfoCollector.collect(appContext, prefs)
            runCatching {
                repository.syncDeviceRecord(
                    uid = uid,
                    snapshot = snapshot,
                    deviceAdminEnabled = LocationReporter.isDeviceAdminActive(appContext),
                    aliasOverride = alias.trim().ifBlank { snapshot.alias },
                    imeiManualOverride = imeiManual.trim(),
                    invoiceNoteOverride = invoiceNote.trim(),
                )
                repository.updateTrustedContact(
                    uid = uid,
                    displayName = profile.displayName,
                    trustedName = trustedName,
                    trustedPhone = trustedPhone,
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Cofre de seguranca e contato Anjo salvos com sucesso!")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Erro ao salvar cofre.") }
            }
        }
    }

    fun saveDirectTriggers(
        smsEnabled: Boolean,
        whatsappLocalEnabled: Boolean,
        newPin: String,
    ) {
        val cleanPin = newPin.trim()
        if (cleanPin.isNotEmpty() && !LocalTriggerParser.isValidPin(cleanPin)) {
            _uiState.update { it.copy(errorMessage = "O PIN deve ter entre 4 e 8 digitos numericos.") }
            return
        }
        val willHavePin = cleanPin.isNotEmpty() || prefs.hasLocalTriggerPin
        if ((smsEnabled || whatsappLocalEnabled) && !willHavePin) {
            _uiState.update { it.copy(errorMessage = "Defina um PIN secreto (4 a 8 digitos) para ativar os gatilhos diretos.") }
            return
        }
        if (cleanPin.isNotEmpty()) {
            prefs.setLocalTriggerPin(cleanPin)
        }
        prefs.smsTriggerEnabled = smsEnabled
        prefs.whatsappLocalTriggerEnabled = whatsappLocalEnabled
        refreshPermissions()

        val perms = _uiState.value.permissions
        val hint = buildString {
            append("Gatilhos diretos salvos!")
            if (smsEnabled && !perms.hasSms) {
                append(" Falta liberar permissao de SMS.")
            }
            if (whatsappLocalEnabled && !perms.hasNotificationAccess) {
                append(" Falta liberar Acesso a Notificacoes para WhatsApp.")
            }
        }
        _uiState.update { it.copy(statusMessage = hint, errorMessage = null) }
    }

    fun updateClapDetector(
        enabled: Boolean,
        onlyOnWifi: Boolean = prefs.clapOnlyOnWifi,
        sensitivity: Int = prefs.clapSensitivity,
        flashTorch: Boolean = prefs.clapFlashlightEnabled,
    ) {
        if (enabled && !ClapDetectorService.hasRecordAudioPermission(appContext)) {
            _uiState.update { it.copy(errorMessage = "Conceda permissao de microfone para ativar Encontrar por Palmas.") }
            return
        }
        prefs.clapDetectorEnabled = enabled
        prefs.clapOnlyOnWifi = onlyOnWifi
        prefs.clapSensitivity = sensitivity.coerceIn(1, 3)
        prefs.clapFlashlightEnabled = flashTorch

        if (enabled) {
            ClapDetectorService.start(appContext)
            _uiState.update {
                it.copy(
                    statusMessage = "Encontrar por Palmas ativo! Bata 2 palmas para fazer o celular tocar.",
                    errorMessage = null,
                )
            }
        } else {
            ClapDetectorService.stop(appContext)
            _uiState.update { it.copy(statusMessage = "Encontrar por Palmas desativado.", errorMessage = null) }
        }
        refreshDirectTriggerState()
    }

    fun updateAntiTouch(
        chargerEnabled: Boolean,
        motionEnabled: Boolean,
    ) {
        prefs.antiTouchChargerEnabled = chargerEnabled
        prefs.antiTouchMotionEnabled = motionEnabled

        if (chargerEnabled || motionEnabled) {
            AntiTouchChargerService.start(appContext)
            _uiState.update {
                it.copy(
                    statusMessage = "Modo Nao Mexa armado! Voce tem 4 segundos para deixar o aparelho parado.",
                    errorMessage = null,
                )
            }
        } else {
            AntiTouchChargerService.stop(appContext)
            _uiState.update { it.copy(statusMessage = "Modo Nao Mexa desarmado.", errorMessage = null) }
        }
        refreshDirectTriggerState()
    }

    fun toggleTestAlarm() {
        if (!_uiState.value.access.hasActiveProtection && !AlarmController.isRinging.value) {
            _uiState.update { it.copy(errorMessage = "Assinatura expirada. Renove para usar os recursos de protecao.") }
            return
        }
        if (AlarmController.isRinging.value) {
            AlarmController.stopAlarm(appContext)
            _uiState.update { it.copy(statusMessage = "Sirene de teste silenciada.") }
        } else {
            AlarmController.startAlarm(appContext, flashTorch = true)
            _uiState.update { it.copy(statusMessage = "Sirene + lanterna ativas no volume maximo (toque novamente para parar).") }
        }
    }

    fun toggleLocalLostMode() {
        val uid = repository.currentUid ?: return
        val currentlyLost = _uiState.value.device?.isLostMode == true || prefs.isLostModeActive
        viewModelScope.launch {
            val cmdType = if (currentlyLost) RemoteCommandType.STOP_LOST_MODE else RemoteCommandType.START_LOST_MODE
            CommandExecutor.execute(
                context = appContext,
                command = RemoteCommand(
                    id = "",
                    uid = uid,
                    type = cmdType,
                    payloadMessage = _uiState.value.device?.lostMessage.orEmpty(),
                    payloadPhone = _uiState.value.profile?.trustedContactPhone.orEmpty(),
                ),
                repository = repository,
            )
            _uiState.update {
                it.copy(
                    statusMessage = if (currentlyLost) {
                        "Modo Perdido encerrado."
                    } else {
                        "Modo Perdido ativo: enviando GPS a cada 30s em movimento."
                    },
                )
            }
        }
    }

    fun launchSubscription(activity: Activity, isFamily: Boolean) {
        val cfg = _uiState.value.appConfig
        val sku = if (isFamily) cfg.playProductIdFamily else cfg.playProductIdAnnual
        billingManager.launchSubscriptionFlow(
            activity = activity,
            productId = sku,
            obfuscatedUid = repository.currentUid,
        )
    }

    fun restoreSubscriptions() {
        _uiState.update { it.copy(statusMessage = "Consultando assinaturas ativas no Google Play...") }
        billingManager.restoreSubscriptions()
    }

    private fun verifyPurchaseOnBackend(
        productId: String,
        orderId: String,
        purchaseToken: String,
        onVerified: () -> Unit,
        onFailed: () -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                repository.verifyPlaySubscriptionOnServer(
                    webPanelUrl = _uiState.value.appConfig.webPanelUrl,
                    productId = productId,
                    orderId = orderId,
                    purchaseToken = purchaseToken,
                )
            }.onSuccess {
                onVerified()
                val uid = repository.currentUid
                if (uid != null) {
                    runCatching { repository.loadOrBootstrapUserProfile(uid, repository.currentEmail) }
                        .onSuccess { updated ->
                            val access = SubscriptionAccessState.evaluate(updated)
                            syncLocalLicenseCache(access)
                            _uiState.update { it.copy(profile = updated, access = access) }
                        }
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Assinatura anual validada! Protecao liberada por 1 ano.",
                    )
                }
            }.onFailure { err ->
                onFailed()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Nao foi possivel validar a assinatura agora.",
                    )
                }
            }
        }
    }

    fun signOut() {
        detachListeners()
        AlarmController.stopAlarm(appContext)
        LostModeTrackingService.stop(appContext)
        AntiTouchChargerService.stop(appContext)
        prefs.clearOnLogout()
        repository.signOut()
        _uiState.update {
            it.copy(
                isLoggedIn = false,
                profile = null,
                device = null,
                alerts = emptyList(),
                access = SubscriptionAccessState.evaluate(null),
                statusMessage = "Voce saiu da sua conta.",
                errorMessage = null,
            )
        }
    }

    fun clearBannerMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun humanizeAuthError(err: Throwable): String {
        val msg = err.message.orEmpty()
        return when {
            msg.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ||
                msg.contains("wrong-password", ignoreCase = true) ||
                msg.contains("invalid-credential", ignoreCase = true) ->
                "E-mail ou senha incorretos."
            msg.contains("email-already-in-use", ignoreCase = true) ->
                "Este e-mail ja possui cadastro. Tente fazer login."
            msg.contains("network", ignoreCase = true) ->
                "Sem conexao com a internet. Verifique Wi-Fi ou dados moveis."
            msg.contains("badly formatted", ignoreCase = true) ->
                "Formato de e-mail invalido."
            else -> msg.ifBlank { "Erro inesperado de autenticacao." }
        }
    }

    override fun onCleared() {
        detachListeners()
        billingManager.endConnection()
        super.onCleared()
    }
}
