package com.gos.cademeucelular

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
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
import com.gos.cademeucelular.data.RemoteCommand
import com.gos.cademeucelular.data.RemoteCommandType
import com.gos.cademeucelular.data.SecurityAlert
import com.gos.cademeucelular.data.SubscriptionAccessState
import com.gos.cademeucelular.data.UserProfile
import com.gos.cademeucelular.service.AlarmController
import com.gos.cademeucelular.service.CommandExecutor
import com.gos.cademeucelular.service.LocationReporter
import com.gos.cademeucelular.service.LostModeTrackingService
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
) {
    val completedCount: Int
        get() = listOf(hasFineLocation, hasBackgroundLocation, hasNotifications, hasDeviceAdmin).count { it }
    val allGranted: Boolean
        get() = completedCount == 4
}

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
        viewModelScope.launch {
            AlarmController.isRinging.collect { ringing ->
                _uiState.update { it.copy(isAlarmRinging = ringing) }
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
        _uiState.update {
            it.copy(
                permissions = PermissionChecklist(
                    hasFineLocation = fine,
                    hasBackgroundLocation = background,
                    hasNotifications = notif,
                    hasDeviceAdmin = admin,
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

    fun saveWhatsAppConfig(
        enabled: Boolean,
        primaryPhone: String,
        secondaryPhone: String,
        pin: String,
    ) {
        val uid = repository.currentUid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                repository.updateWhatsAppSettings(
                    uid = uid,
                    enabled = enabled,
                    rawPhones = listOf(primaryPhone, secondaryPhone),
                    newPin = pin,
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = if (enabled) {
                            "Comandos por WhatsApp ativados com sucesso!"
                        } else {
                            "Configuracao de WhatsApp salva (desativado)."
                        },
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Erro ao salvar configuracao do WhatsApp.")
                }
            }
        }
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
            AlarmController.startAlarm(appContext)
            _uiState.update { it.copy(statusMessage = "Sirene tocando no volume maximo (toque novamente para parar).") }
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
