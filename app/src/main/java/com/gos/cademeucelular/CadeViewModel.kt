package com.gos.cademeucelular

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.gos.cademeucelular.billing.PlayBillingManager
import com.gos.cademeucelular.billing.SubscriptionBillingState
import com.gos.cademeucelular.data.ActiveSosSession
import com.gos.cademeucelular.data.AppConfig
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.DeadFileItem
import com.gos.cademeucelular.data.DeviceHealthAnalyzer
import com.gos.cademeucelular.data.DeviceHealthReport
import com.gos.cademeucelular.data.DeviceInfoCollector
import com.gos.cademeucelular.data.DeviceRecord
import com.gos.cademeucelular.data.DeviceSnapshot
import com.gos.cademeucelular.data.DirectTriggerMessageFormatter
import com.gos.cademeucelular.data.GalleryFilter
import com.gos.cademeucelular.data.GalleryMediaItem
import com.gos.cademeucelular.data.InstalledAppItem
import com.gos.cademeucelular.data.LinkPhishingScanner
import com.gos.cademeucelular.data.LinkScanResult
import com.gos.cademeucelular.data.LocalTriggerParser
import com.gos.cademeucelular.data.PixChargeResult
import com.gos.cademeucelular.data.PlanTier
import com.gos.cademeucelular.data.RemoteCommand
import com.gos.cademeucelular.data.RemoteCommandType
import com.gos.cademeucelular.data.SecurityAlert
import com.gos.cademeucelular.data.SosConfig
import com.gos.cademeucelular.data.SosContact
import com.gos.cademeucelular.data.SosEmergencyEngine
import com.gos.cademeucelular.data.StorageCleanerEngine
import com.gos.cademeucelular.data.SubscriptionAccessState
import com.gos.cademeucelular.data.SmsCleanerEngine
import com.gos.cademeucelular.data.SmsScanSummary
import com.gos.cademeucelular.data.UserProfile
import com.gos.cademeucelular.service.AlarmController
import com.gos.cademeucelular.service.AntiTouchChargerService
import com.gos.cademeucelular.service.ApkUpdateInfo
import com.gos.cademeucelular.service.ApkUpdateManager
import com.gos.cademeucelular.service.CadeDeviceAdminReceiver
import com.gos.cademeucelular.service.ClapDetectorService
import com.gos.cademeucelular.service.CommandExecutor
import com.gos.cademeucelular.service.LocationReporter
import com.gos.cademeucelular.service.LostModeTrackingService
import com.gos.cademeucelular.service.WhatsAppNotificationListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream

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
    val hasMediaRead: Boolean = false,
    val hasUsageStats: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val canInstallApks: Boolean = false,
    val hasReadSms: Boolean = false,
    val isDefaultSmsApp: Boolean = false,
    val hasSendSms: Boolean = false,
    val hasCallPhone: Boolean = false,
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
    val savedLocalPin: String = "",
    val emailDirectTriggersOnSave: Boolean = true,
    val triggerBackupRecipientPhone: String = "",
    val isWhatsAppListenerConnected: Boolean = false,
    val lastWhatsAppDebugEvent: String = "",
    val clapDetectorEnabled: Boolean = false,
    val clapOnlyOnWifi: Boolean = true,
    val clapSensitivity: Int = 1,
    val clapRequiredCount: Int = 2,
    val clapFlashlightEnabled: Boolean = true,
    val clapInactivityDelaySec: Int = 60,
    val clapPauseWhileCharging: Boolean = true,
    val clapNightPauseEnabled: Boolean = true,
    val clapLowBatteryPausePercent: Int = 20,
    val clapGuardStatus: String = "",
    val isClapRunning: Boolean = false,
    val lastAlarmTriggerSummary: String = "",
    val antiTouchChargerEnabled: Boolean = false,
    val antiTouchMotionEnabled: Boolean = false,
    val isAntiTouchRunning: Boolean = false,
)

data class CadeUiState(
    val isCheckingSession: Boolean = true,
    val isBusy: Boolean = false,
    val isLoggedIn: Boolean = false,
    val appConfig: AppConfig = AppConfig(),
    val apkUpdate: ApkUpdateInfo = ApkUpdateInfo(),
    val apkDownloadProgress: Int? = null,
    val profile: UserProfile? = null,
    val access: SubscriptionAccessState = SubscriptionAccessState.evaluate(null),
    val snapshot: DeviceSnapshot? = null,
    val device: DeviceRecord? = null,
    val alerts: List<SecurityAlert> = emptyList(),
    val permissions: PermissionChecklist = PermissionChecklist(),
    val directTriggers: DirectTriggerState = DirectTriggerState(),
    val hasInvoicePhoto: Boolean = false,
    val batteryAlertTargetPercent: Int = 0,
    val batteryOverheatAlertEnabled: Boolean = true,
    val healthReport: DeviceHealthReport = DeviceHealthReport(),
    val isCleanerBusy: Boolean = false,
    val selectedGalleryFilter: GalleryFilter = GalleryFilter.ALL,
    val galleryItems: List<GalleryMediaItem> = emptyList(),
    val batchTrashSinglePrompt: Boolean = true,
    val pendingTrashGalleryItems: List<GalleryMediaItem> = emptyList(),
    val totalBytesFreedSession: Long = 0L,
    val unusedApps: List<InstalledAppItem> = emptyList(),
    val deadFiles: List<DeadFileItem> = emptyList(),
    val smsScan: SmsScanSummary = SmsScanSummary(),
    val previousDefaultSmsPackage: String? = null,
    val totalSmsDeletedSession: Int = 0,
    val lastLinkScan: LinkScanResult? = null,
    val billing: SubscriptionBillingState = SubscriptionBillingState(),
    val activePixCharge: PixChargeResult? = null,
    val sosConfig: SosConfig = SosConfig(),
    val isSosTriggering: Boolean = false,
    val activeSosSession: ActiveSosSession? = null,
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
    private var activeRealtimeUid: String? = null
    private var activeRealtimeDeviceId: String? = null
    private var isActivityForeground: Boolean = true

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
            AlarmController.lastTriggerSummary.collect { summary ->
                if (summary.isNotBlank()) {
                    _uiState.update {
                        it.copy(directTriggers = it.directTriggers.copy(lastAlarmTriggerSummary = summary))
                    }
                }
            }
        }
        viewModelScope.launch {
            ClapDetectorService.isRunning.collect { running ->
                _uiState.update { it.copy(directTriggers = it.directTriggers.copy(isClapRunning = running)) }
            }
        }
        viewModelScope.launch {
            ClapDetectorService.guardStatus.collect { statusText ->
                _uiState.update { it.copy(directTriggers = it.directTriggers.copy(clapGuardStatus = statusText)) }
            }
        }
        viewModelScope.launch {
            AntiTouchChargerService.isRunning.collect { running ->
                _uiState.update { it.copy(directTriggers = it.directTriggers.copy(isAntiTouchRunning = running)) }
            }
        }
        viewModelScope.launch {
            WhatsAppNotificationListener.isConnected.collect { connected ->
                _uiState.update {
                    it.copy(directTriggers = it.directTriggers.copy(isWhatsAppListenerConnected = connected))
                }
            }
        }
        viewModelScope.launch {
            WhatsAppNotificationListener.lastDebugEvent.collect { debugMsg ->
                if (debugMsg.isNotBlank()) {
                    _uiState.update {
                        it.copy(directTriggers = it.directTriggers.copy(lastWhatsAppDebugEvent = debugMsg))
                    }
                }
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
            val updateInfo = ApkUpdateManager.evaluate(config)
            _uiState.update { it.copy(appConfig = config, apkUpdate = updateInfo) }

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
        val hasMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        val hasUsage = StorageCleanerEngine.hasUsageStatsPermission(appContext)
        val hasAllFiles = StorageCleanerEngine.hasAllFilesAccess()
        val canInstall = ApkUpdateManager.canRequestPackageInstalls(appContext)
        val hasReadSms = SmsCleanerEngine.hasReadSmsPermission(appContext)
        val isDefaultSms = SmsCleanerEngine.isDefaultSmsApp(appContext)
        val hasCallPhone = SosEmergencyEngine.hasCallPhonePermission(appContext)
        val invoiceFileExists = prefs.invoicePhotoPath.isNotBlank() && File(prefs.invoicePhotoPath).exists()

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
                    hasMediaRead = hasMedia,
                    hasUsageStats = hasUsage,
                    hasAllFilesAccess = hasAllFiles,
                    canInstallApks = canInstall,
                    hasReadSms = hasReadSms,
                    isDefaultSmsApp = isDefaultSms,
                    hasSendSms = hasSendSms,
                    hasCallPhone = hasCallPhone,
                ),
                hasInvoicePhoto = invoiceFileExists,
                batteryAlertTargetPercent = prefs.batteryAlertTargetPercent,
                batteryOverheatAlertEnabled = prefs.batteryOverheatAlertEnabled,
                sosConfig = prefs.loadSosConfig(),
            )
        }
        if (hasNotifAccess && prefs.whatsappLocalTriggerEnabled && !WhatsAppNotificationListener.isConnected.value) {
            WhatsAppNotificationListener.requestRebindIfEnabled(appContext)
        }
        refreshDirectTriggerState()
    }

    private fun refreshDirectTriggerState() {
        val latestDebug = WhatsAppNotificationListener.lastDebugEvent.value
            .ifBlank { prefs.lastWhatsAppTriggerDebug }
        _uiState.update {
            it.copy(
                directTriggers = DirectTriggerState(
                    smsTriggerEnabled = prefs.smsTriggerEnabled,
                    whatsappLocalTriggerEnabled = prefs.whatsappLocalTriggerEnabled,
                    hasLocalTriggerPin = prefs.hasLocalTriggerPin,
                    savedLocalPin = prefs.localTriggerPinDisplay,
                    emailDirectTriggersOnSave = prefs.emailDirectTriggersOnSave,
                    triggerBackupRecipientPhone = prefs.triggerBackupRecipientPhone,
                    isWhatsAppListenerConnected = WhatsAppNotificationListener.isConnected.value,
                    lastWhatsAppDebugEvent = latestDebug,
                    clapDetectorEnabled = prefs.clapDetectorEnabled,
                    clapOnlyOnWifi = prefs.clapOnlyOnWifi,
                    clapSensitivity = prefs.clapSensitivity,
                    clapRequiredCount = prefs.clapRequiredCount,
                    clapFlashlightEnabled = prefs.clapFlashlightEnabled,
                    clapInactivityDelaySec = prefs.clapInactivityDelaySec,
                    clapPauseWhileCharging = prefs.clapPauseWhileCharging,
                    clapNightPauseEnabled = prefs.clapNightPauseEnabled,
                    clapLowBatteryPausePercent = prefs.clapLowBatteryPausePercent,
                    clapGuardStatus = ClapDetectorService.guardStatus.value,
                    isClapRunning = ClapDetectorService.isRunning.value,
                    lastAlarmTriggerSummary = AlarmController.lastTriggerSummary.value
                        .ifBlank { prefs.lastAlarmTriggerSummary },
                    antiTouchChargerEnabled = prefs.antiTouchChargerEnabled,
                    antiTouchMotionEnabled = prefs.antiTouchMotionEnabled,
                    isAntiTouchRunning = AntiTouchChargerService.isRunning.value,
                ),
            )
        }
    }

    fun rebindWhatsAppListener() {
        if (!WhatsAppNotificationListener.isEnabled(appContext)) {
            _uiState.update {
                it.copy(errorMessage = "Ative primeiro o 'Acesso a notificações' nas Configurações do Android.")
            }
            return
        }
        val requested = WhatsAppNotificationListener.requestRebindIfEnabled(appContext)
        refreshPermissions()
        _uiState.update {
            it.copy(
                statusMessage = if (requested) {
                    "Reconexão do ouvinte WhatsApp solicitada ao Android! Se continuar desconectado, desative e ative a chave em Acesso a Notificações."
                } else {
                    "Não foi possível reconectar automaticamente. Desative e ative novamente em Acesso a Notificações."
                },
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
                val panelUrl = _uiState.value.appConfig.webPanelUrl
                viewModelScope.launch {
                    val emailSent = repository.sendWelcomeRescueEmail(
                        webPanelUrl = panelUrl,
                        displayName = profile.displayName,
                    )
                    if (emailSent) {
                        _uiState.update {
                            it.copy(
                                statusMessage = "Conta criada! Enviamos seu Kit de Resgate (link do painel web) para ${profile.email}.",
                            )
                        }
                    }
                }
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

        // Pre-popula o primeiro contato SOS com o Contato Anjo cadastrado, se a lista SOS ainda estiver vazia.
        val currentSos = prefs.loadSosConfig()
        val seededSos = if (
            currentSos.contacts.isEmpty() &&
            SosEmergencyEngine.digitsOnly(profile.trustedContactPhone).length >= 8
        ) {
            val seedContact = SosContact(
                name = profile.trustedContactName.trim().ifBlank { "Contato de Confiança" },
                phone = profile.trustedContactPhone.trim(),
                isPrimaryCall = true,
            )
            currentSos.copy(contacts = listOf(seedContact)).also { prefs.saveSosConfig(it) }
        } else {
            currentSos
        }

        _uiState.update {
            it.copy(
                isCheckingSession = false,
                isBusy = false,
                isLoggedIn = true,
                profile = profile,
                access = access,
                snapshot = snapshot,
                device = device,
                sosConfig = seededSos,
                errorMessage = null,
            )
        }
        activeRealtimeUid = profile.uid
        activeRealtimeDeviceId = snapshot.deviceId
        if (isActivityForeground) {
            attachRealtimeListeners(profile.uid, snapshot.deviceId)
        }

        if (access.hasActiveProtection && LocationReporter.hasLocationPermission(appContext)) {
            runCatching {
                LocationReporter.captureAndUpload(appContext, repository, prefs, source = "startup")
            }
        }
    }

    /**
     * Pausa os 4 listeners em tempo real do Firestore quando a tela vai para background/standby
     * (evitando keep-alives gRPC e despertares de radio em segundo plano) e reanexa ao retornar.
     * Em segundo plano/Doze, comandos remotos continuam chegando instantaneamente via FCM High-Priority.
     */
    fun onAppForegroundChanged(inForeground: Boolean) {
        isActivityForeground = inForeground
        if (inForeground) {
            val uid = activeRealtimeUid
            val deviceId = activeRealtimeDeviceId
            if (uid != null && deviceId != null && profileListener == null) {
                attachRealtimeListeners(uid, deviceId)
            }
        } else {
            detachListeners()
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
        emailOnSave: Boolean = prefs.emailDirectTriggersOnSave,
        backupPhone: String = prefs.triggerBackupRecipientPhone,
    ) {
        val cleanPin = newPin.trim()
        if (cleanPin.isNotEmpty() && !LocalTriggerParser.isValidPin(cleanPin)) {
            _uiState.update { it.copy(errorMessage = "O PIN deve ter entre 4 e 8 digitos numericos.") }
            return
        }
        val willHavePin = cleanPin.isNotEmpty() || prefs.hasLocalTriggerPin
        if ((smsEnabled || whatsappLocalEnabled) && !willHavePin) {
            _uiState.update { it.copy(errorMessage = "Defina um PIN (4 a 8 digitos) para ativar os gatilhos diretos.") }
            return
        }
        if (cleanPin.isNotEmpty()) {
            prefs.setLocalTriggerPin(cleanPin)
        }
        prefs.smsTriggerEnabled = smsEnabled
        prefs.whatsappLocalTriggerEnabled = whatsappLocalEnabled
        prefs.emailDirectTriggersOnSave = emailOnSave
        prefs.triggerBackupRecipientPhone = backupPhone.trim()
        if (whatsappLocalEnabled) {
            WhatsAppNotificationListener.requestRebindIfEnabled(appContext)
        }
        refreshPermissions()

        val effectivePin = cleanPin.ifBlank { prefs.localTriggerPinDisplay }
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

        if (emailOnSave && LocalTriggerParser.isValidPin(effectivePin)) {
            val profile = _uiState.value.profile
            val panelUrl = _uiState.value.appConfig.webPanelUrl
            viewModelScope.launch {
                val sent = repository.sendDirectTriggersEmail(
                    webPanelUrl = panelUrl,
                    displayName = profile?.displayName.orEmpty(),
                    pin = effectivePin,
                    smsEnabled = smsEnabled,
                    whatsappEnabled = whatsappLocalEnabled,
                )
                if (sent && !profile?.email.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            statusMessage = "Gatilhos salvos e cópia com seus comandos enviada para ${profile?.email}!",
                        )
                    }
                }
            }
        }
    }

    fun prepareDirectTriggersBackupMessage(
        recipientPhone: String,
        pinInput: String,
        smsEnabled: Boolean,
        whatsappEnabled: Boolean,
    ): Pair<String, String>? {
        val cleanPhone = recipientPhone.trim()
        if (SosEmergencyEngine.digitsOnly(cleanPhone).length < 8) {
            _uiState.update {
                it.copy(errorMessage = "Informe um número de telefone com DDD (ex: 35 99999-9999) para enviar os gatilhos.")
            }
            return null
        }
        val effectivePin = pinInput.trim().ifBlank { prefs.localTriggerPinDisplay }
        if (!LocalTriggerParser.isValidPin(effectivePin)) {
            _uiState.update {
                it.copy(errorMessage = "Digite ou salve um PIN válido (4 a 8 dígitos) antes de enviar os gatilhos.")
            }
            return null
        }
        prefs.triggerBackupRecipientPhone = cleanPhone
        refreshDirectTriggerState()

        val state = _uiState.value
        val deviceLabel = state.device?.alias.orEmpty().ifBlank { state.snapshot?.model.orEmpty() }
        val message = DirectTriggerMessageFormatter.buildBackupCommandsText(
            pin = effectivePin,
            deviceLabel = deviceLabel,
            smsEnabled = smsEnabled,
            whatsappEnabled = whatsappEnabled,
            webPanelUrl = state.appConfig.webPanelUrl,
        )
        return cleanPhone to message
    }

    fun sendDirectTriggersViaSms(
        recipientPhone: String,
        pinInput: String,
        smsEnabled: Boolean,
        whatsappEnabled: Boolean,
        onFallbackOpenSmsApp: (phone: String, message: String) -> Unit,
    ) {
        val pair = prepareDirectTriggersBackupMessage(recipientPhone, pinInput, smsEnabled, whatsappEnabled) ?: return
        val phone = pair.first
        val message = pair.second

        if (SosEmergencyEngine.hasSendSmsPermission(appContext)) {
            viewModelScope.launch {
                val sent = withContext(Dispatchers.IO) {
                    SosEmergencyEngine.sendSosSmsToAll(
                        context = appContext,
                        contacts = listOf(SosContact(name = "Backup Gatilhos", phone = phone)),
                        message = message,
                    )
                }
                if (sent > 0) {
                    _uiState.update {
                        it.copy(statusMessage = "Comandos de gatilho enviados por SMS para $phone!")
                    }
                } else {
                    onFallbackOpenSmsApp(phone, message)
                }
            }
        } else {
            onFallbackOpenSmsApp(phone, message)
        }
    }

    fun updateClapDetector(
        enabled: Boolean,
        onlyOnWifi: Boolean = prefs.clapOnlyOnWifi,
        sensitivity: Int = prefs.clapSensitivity,
        flashTorch: Boolean = prefs.clapFlashlightEnabled,
        inactivityDelaySec: Int = prefs.clapInactivityDelaySec,
        requiredClaps: Int = prefs.clapRequiredCount,
    ) {
        if (enabled && !ClapDetectorService.hasRecordAudioPermission(appContext)) {
            _uiState.update { it.copy(errorMessage = "Conceda permissao de microfone para ativar Encontrar por Palmas.") }
            return
        }
        prefs.clapDetectorEnabled = enabled
        prefs.clapOnlyOnWifi = onlyOnWifi
        prefs.clapSensitivity = sensitivity.coerceIn(0, 2)
        prefs.clapRequiredCount = requiredClaps.coerceIn(2, 3)
        prefs.clapFlashlightEnabled = flashTorch
        prefs.clapInactivityDelaySec = inactivityDelaySec.coerceIn(0, 600)

        if (enabled) {
            ClapDetectorService.start(appContext)
            val delayHint = if (prefs.clapInactivityDelaySec > 0) {
                "Ele arma após tela apagar, fora do bolso e ${prefs.clapInactivityDelaySec}s imóvel."
            } else {
                "Ele arma após tela apagar e fora do bolso."
            }
            _uiState.update {
                it.copy(
                    statusMessage = "Encontrar por Palmas (${prefs.clapRequiredCount} palmas) ativo! $delayHint",
                    errorMessage = null,
                )
            }
        } else {
            ClapDetectorService.stop(appContext)
            _uiState.update { it.copy(statusMessage = "Encontrar por Palmas desativado.", errorMessage = null) }
        }
        refreshDirectTriggerState()
    }

    fun updateClapPowerRules(
        pauseWhileCharging: Boolean = prefs.clapPauseWhileCharging,
        nightPauseEnabled: Boolean = prefs.clapNightPauseEnabled,
        lowBatteryPausePercent: Int = prefs.clapLowBatteryPausePercent,
    ) {
        prefs.clapPauseWhileCharging = pauseWhileCharging
        prefs.clapNightPauseEnabled = nightPauseEnabled
        prefs.clapLowBatteryPausePercent = lowBatteryPausePercent.coerceIn(0, 50)
        if (prefs.clapDetectorEnabled && ClapDetectorService.isRunning.value) {
            ClapDetectorService.start(appContext)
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
            _uiState.update { it.copy(statusMessage = "Sirene silenciada.") }
        } else {
            AlarmController.startAlarm(
                context = appContext,
                flashTorch = true,
                requirePinToStop = false,
                alertTitle = "Sirene de Teste — CadêMeuCelular",
                alertMessage = "Toque em PARAR ALARME, aperte qualquer botão de volume ou vire o celular para silenciar.",
                launchFullScreenUi = false,
            )
            _uiState.update {
                it.copy(statusMessage = "Sirene ativa! Para parar: toque no banner vermelho, aperte Volume ou vire o celular.")
            }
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

    // --- Botao do Panico / SOS (liberado no Teste Gratis + todos os planos ativos) ---

    fun addSosContact(name: String, phone: String, isPrimaryCall: Boolean = false) {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Informe o nome do contato de emergencia.") }
            return
        }
        if (SosEmergencyEngine.digitsOnly(cleanPhone).length < 8) {
            _uiState.update { it.copy(errorMessage = "Informe um numero de telefone com DDD (ex: 11 99999-9999).") }
            return
        }
        val current = prefs.loadSosConfig()
        val newContact = SosContact(
            name = cleanName,
            phone = cleanPhone,
            isPrimaryCall = isPrimaryCall || current.contacts.isEmpty(),
        )
        val updatedContacts = if (newContact.isPrimaryCall) {
            current.contacts.map { it.copy(isPrimaryCall = false) } + newContact
        } else {
            current.contacts + newContact
        }
        val updated = current.copy(contacts = SosEmergencyEngine.normalizeContacts(updatedContacts))
        prefs.saveSosConfig(updated)
        _uiState.update {
            it.copy(
                sosConfig = updated,
                statusMessage = "Contato SOS \"${newContact.name}\" adicionado!",
                errorMessage = null,
            )
        }
    }

    fun removeSosContact(contactId: String) {
        val current = prefs.loadSosConfig()
        val remaining = SosEmergencyEngine.normalizeContacts(current.contacts.filterNot { it.id == contactId })
        val updated = current.copy(contacts = remaining)
        prefs.saveSosConfig(updated)
        _uiState.update {
            it.copy(
                sosConfig = updated,
                statusMessage = "Contato removido da lista SOS.",
                errorMessage = null,
            )
        }
    }

    fun setSosPrimaryContact(contactId: String) {
        val current = prefs.loadSosConfig()
        val updatedList = current.contacts.map { it.copy(isPrimaryCall = it.id == contactId) }
        val updated = current.copy(contacts = SosEmergencyEngine.normalizeContacts(updatedList))
        prefs.saveSosConfig(updated)
        val primaryName = updated.primaryCallContact?.name.orEmpty()
        _uiState.update {
            it.copy(
                sosConfig = updated,
                statusMessage = if (primaryName.isNotBlank()) {
                    "$primaryName definido como ligacao principal do SOS."
                } else {
                    "Contato principal atualizado."
                },
                errorMessage = null,
            )
        }
    }

    fun updateSosConfigOptions(
        presetId: String,
        customMessage: String,
        autoSendSms: Boolean,
        autoCallPrimary: Boolean,
        activateLostMode: Boolean,
        playSiren: Boolean,
    ) {
        val current = prefs.loadSosConfig()
        val updated = current.copy(
            selectedPresetId = presetId,
            customMessage = customMessage.trim().take(280),
            autoSendSms = autoSendSms,
            autoCallPrimary = autoCallPrimary,
            activateLostMode = activateLostMode,
            playSiren = playSiren,
        )
        prefs.saveSosConfig(updated)
        _uiState.update {
            it.copy(
                sosConfig = updated,
                statusMessage = "Configuracoes do Botao do Panico salvas!",
                errorMessage = null,
            )
        }
    }

    fun buildSosPreviewMessage(): String {
        val state = _uiState.value
        val device = state.device
        val snapshot = state.snapshot
        return SosEmergencyEngine.buildEmergencyMessage(
            baseMessage = state.sosConfig.effectiveBaseMessage,
            senderName = state.profile?.displayName.orEmpty(),
            lat = device?.lastLat ?: 0.0,
            lng = device?.lastLng ?: 0.0,
            address = device?.lastAddress.orEmpty(),
            batteryPercent = snapshot?.batteryLevel ?: -1,
        )
    }

    fun triggerSosPanic(onCallRequested: (String) -> Unit) {
        val state = _uiState.value
        if (!state.access.hasActiveProtection) {
            _uiState.update {
                it.copy(errorMessage = "Assinatura expirada. Renove para acionar o Botao do Panico SOS.")
            }
            return
        }
        val config = prefs.loadSosConfig()
        if (config.contacts.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Cadastre ao menos 1 contato de emergencia antes de acionar o SOS.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSosTriggering = true, errorMessage = null, statusMessage = null) }

            val snapshot = DeviceInfoCollector.collect(appContext, prefs)
            val fallbackDevice = _uiState.value.device

            // Tenta obter GPS atual com timeout curto (4.5s) para nunca travar em emergencia.
            val freshLocation = withTimeoutOrNull(4500L) {
                runCatching { LocationReporter.fetchCurrentLocation(appContext) }.getOrNull()
            }

            var finalLat = freshLocation?.latitude ?: (fallbackDevice?.lastLat ?: 0.0)
            var finalLng = freshLocation?.longitude ?: (fallbackDevice?.lastLng ?: 0.0)
            var finalAddress = fallbackDevice?.lastAddress.orEmpty()

            val uid = repository.currentUid
            if (uid != null && freshLocation != null) {
                val uploaded = withTimeoutOrNull(3000L) {
                    runCatching {
                        LocationReporter.uploadKnownLocation(
                            context = appContext,
                            repository = repository,
                            prefs = prefs,
                            uid = uid,
                            location = freshLocation,
                            source = "sos_panic",
                        )
                    }.getOrNull()
                }
                if (uploaded != null) {
                    finalLat = uploaded.lat
                    finalLng = uploaded.lng
                    if (uploaded.address.isNotBlank()) finalAddress = uploaded.address
                }
            }

            val emergencyText = SosEmergencyEngine.buildEmergencyMessage(
                baseMessage = config.effectiveBaseMessage,
                senderName = _uiState.value.profile?.displayName.orEmpty(),
                lat = finalLat,
                lng = finalLng,
                address = finalAddress,
                batteryPercent = snapshot.batteryLevel,
            )

            // 1) Envio automatico de SMS para todos os N contatos (se habilitado e autorizado)
            val hasSmsPerm = SosEmergencyEngine.hasSendSmsPermission(appContext)
            val smsSentCount = if (config.autoSendSms && hasSmsPerm) {
                withContext(Dispatchers.IO) {
                    SosEmergencyEngine.sendSosSmsToAll(appContext, config.contacts, emergencyText)
                }
            } else {
                0
            }

            // 2) Modo Perdido (GPS continuo a cada 30s) se configurado
            var lostModeActivated = false
            if (config.activateLostMode && uid != null) {
                val primaryPhone = config.primaryCallContact?.phone.orEmpty()
                runCatching {
                    CommandExecutor.execute(
                        context = appContext,
                        command = RemoteCommand(
                            id = "",
                            uid = uid,
                            type = RemoteCommandType.START_LOST_MODE,
                            payloadMessage = config.effectiveBaseMessage,
                            payloadPhone = primaryPhone,
                        ),
                        repository = repository,
                    )
                    lostModeActivated = true
                }
            }

            // 3) Sirene opcional (por padrao silencioso para discricao em situacoes inseguras)
            var sirenActivated = false
            if (config.playSiren) {
                AlarmController.startAlarm(
                    context = appContext,
                    flashTorch = true,
                    requirePinToStop = false,
                    alertTitle = "ALARME SOS ATIVO",
                    alertMessage = "Pedido de ajuda SOS disparado. Toque em PARAR ALARME, aperte Volume ou vire o celular para silenciar.",
                    launchFullScreenUi = false,
                )
                sirenActivated = true
            }

            // 4) Auditoria critica no Firestore / Painel Web
            var cloudLogged = false
            if (uid != null) {
                val names = config.contacts.joinToString(", ") { it.name }.take(140)
                cloudLogged = runCatching {
                    repository.recordSecurityAlert(
                        uid = uid,
                        deviceId = snapshot.deviceId,
                        type = "SOS_PANIC",
                        title = "ALERTA SOS ACIONADO",
                        detail = "Contatos: $names | SMS enviados: $smsSentCount/${config.contacts.size}",
                        lat = finalLat,
                        lng = finalLng,
                        batteryLevel = snapshot.batteryLevel,
                    )
                    true
                }.getOrDefault(false)
            }

            val primary = config.primaryCallContact
            val session = ActiveSosSession(
                triggeredAtMs = System.currentTimeMillis(),
                message = emergencyText,
                lat = finalLat,
                lng = finalLng,
                address = finalAddress,
                batteryPercent = snapshot.batteryLevel,
                smsSentCount = smsSentCount,
                smsAttemptedCount = if (config.autoSendSms) config.contacts.size else 0,
                smsPermissionMissing = config.autoSendSms && !hasSmsPerm,
                calledContactName = primary?.name.orEmpty(),
                calledContactPhone = primary?.phone.orEmpty(),
                lostModeActivated = lostModeActivated,
                sirenActivated = sirenActivated,
                cloudLogged = cloudLogged,
            )

            _uiState.update {
                it.copy(
                    isSosTriggering = false,
                    activeSosSession = session,
                    statusMessage = "SOS acionado! SMS enviados: $smsSentCount/${config.contacts.size}. Envie no WhatsApp com 1 toque.",
                )
            }

            // 5) Ligacao automatica para o contato principal
            if (config.autoCallPrimary && primary != null) {
                onCallRequested(primary.phone)
            }
        }
    }

    fun markSosWhatsAppContactSent(contactId: String) {
        _uiState.update { state ->
            val session = state.activeSosSession ?: return@update state
            state.copy(
                activeSosSession = session.copy(
                    sentWhatsAppContactIds = session.sentWhatsAppContactIds + contactId,
                ),
            )
        }
    }

    fun markSosWhatsAppGroupShared() {
        _uiState.update { state ->
            val session = state.activeSosSession ?: return@update state
            state.copy(
                activeSosSession = session.copy(groupWhatsAppShared = true),
            )
        }
    }

    fun dismissActiveSos() {
        _uiState.update { it.copy(activeSosSession = null) }
    }

    fun createPixCharge(planTier: PlanTier) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                repository.createPixCharge(
                    webPanelUrl = _uiState.value.appConfig.webPanelUrl,
                    planTier = planTier,
                    config = _uiState.value.appConfig,
                )
            }.onSuccess { charge ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activePixCharge = charge,
                        statusMessage = "Pix gerado para ${planTier.displayTitle} (${planTier.validityBadge}).",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Erro ao gerar cobranca Pix.",
                    )
                }
            }
        }
    }

    fun checkPixPaymentStatus() {
        val charge = _uiState.value.activePixCharge ?: return
        if (charge.paymentId.startsWith("local_")) {
            _uiState.update {
                it.copy(statusMessage = "Para Pix local, envie o comprovante no Suporte GOS para ativacao rapida.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                repository.checkPixChargeStatus(_uiState.value.appConfig.webPanelUrl, charge.paymentId)
            }.onSuccess { result ->
                val paid = result.first
                if (paid) {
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
                            activePixCharge = null,
                            statusMessage = "Pagamento Pix confirmado! ${charge.planTier.displayTitle} ativado.",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Pagamento ainda pendente (${result.second}). Assim que compensar, toque novamente.",
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Erro ao verificar pagamento Pix.")
                }
            }
        }
    }

    fun dismissPixCharge() {
        _uiState.update { it.copy(activePixCharge = null) }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message, errorMessage = null) }
    }

    // --- Foto da Nota Fiscal (Kit Pos-Roubo) ---

    fun saveInvoicePhotoFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val dest = File(appContext.filesDir, "nota_fiscal_vault.jpg")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(dest).use { output -> input.copyTo(output) }
                    } ?: error("Nao foi possivel ler a imagem selecionada.")
                    prefs.invoicePhotoPath = dest.absolutePath
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(hasInvoicePhoto = true, statusMessage = "Foto da Nota Fiscal salva no cofre do aparelho!")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Erro ao salvar foto da Nota Fiscal.") }
            }
        }
    }

    fun getInvoicePhotoFile(): File? {
        val path = prefs.invoicePhotoPath
        if (path.isBlank()) return null
        val file = File(path)
        return if (file.exists()) file else null
    }

    // --- Controle de acesso aos recursos PRO (bloqueados no teste gratis; liberados em qualquer plano pago) ---

    private fun requirePremiumToolsAccess(featureLabel: String, showError: Boolean = true): Boolean {
        val access = _uiState.value.access
        if (access.hasPremiumToolsAccess) return true
        if (showError) {
            val msg = if (access.isTrial) {
                "$featureLabel é exclusivo dos planos Pix. No teste grátis apenas Encontrar Celular está liberado (ative a partir de R$ 20 / 24h)."
            } else {
                "Sua licença expirou. Ative um plano Pix para liberar $featureLabel."
            }
            _uiState.update { it.copy(errorMessage = msg) }
        }
        return false
    }

    // --- Alerta de Carga (80%/100%) e Superaquecimento ---

    fun updateBatteryAlerts(targetPercent: Int, overheatEnabled: Boolean) {
        if (!requirePremiumToolsAccess("Alertas de Bateria")) return
        prefs.batteryAlertTargetPercent = targetPercent
        prefs.batteryOverheatAlertEnabled = overheatEnabled
        _uiState.update {
            it.copy(
                batteryAlertTargetPercent = targetPercent,
                batteryOverheatAlertEnabled = overheatEnabled,
                statusMessage = when (targetPercent) {
                    80 -> "Alerta de bateria em 80% ativado (ajuda a preservar a vida útil)."
                    100 -> "Alerta de carga completa (100%) ativado."
                    else -> "Alerta de porcentagem de carga desligado."
                },
            )
        }
    }

    // --- Auto-Atualizacao Direta de APK (/config/release) ---

    fun downloadAndInstallApkUpdate() {
        val info = _uiState.value.apkUpdate
        if (!info.hasUpdate || info.apkUrl.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(apkDownloadProgress = 0, errorMessage = null) }
            runCatching {
                val file = ApkUpdateManager.downloadApk(
                    context = appContext,
                    apkUrl = info.apkUrl,
                    versionName = info.latestVersionName,
                ) { pct ->
                    _uiState.update { it.copy(apkDownloadProgress = pct) }
                }
                ApkUpdateManager.launchInstallIntent(appContext, file)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        apkDownloadProgress = null,
                        statusMessage = "Download concluído! Confirme a instalação da versão ${info.latestVersionName}.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        apkDownloadProgress = null,
                        errorMessage = err.message ?: "Erro ao baixar atualização APK.",
                    )
                }
            }
        }
    }

    // --- Raio-X / Saude, Galeria Tinder, Apps Tinder, Limpeza Profunda & Detector de Golpes ---

    fun refreshHealthReport() {
        if (!requirePremiumToolsAccess("Raio-X da Saúde", showError = false)) return
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) { DeviceHealthAnalyzer.analyze(appContext) }
            _uiState.update { it.copy(healthReport = report) }
        }
    }

    fun loadGallery(filter: GalleryFilter) {
        if (!requirePremiumToolsAccess("Limpa Galeria")) return
        viewModelScope.launch {
            _uiState.update { it.copy(selectedGalleryFilter = filter, isCleanerBusy = true) }
            val queuedIds = _uiState.value.pendingTrashGalleryItems.mapTo(hashSetOf()) { it.id }
            val items = StorageCleanerEngine.loadGalleryItems(appContext, filter)
                .filterNot { it.id in queuedIds }
            _uiState.update { it.copy(galleryItems = items, isCleanerBusy = false) }
        }
    }

    fun setBatchTrashSinglePrompt(enabled: Boolean) {
        _uiState.update { it.copy(batchTrashSinglePrompt = enabled) }
    }

    fun queueGalleryItemForTrash(item: GalleryMediaItem) {
        _uiState.update { state ->
            val alreadyQueued = state.pendingTrashGalleryItems.any { it.id == item.id }
            state.copy(
                galleryItems = state.galleryItems.filterNot { it.id == item.id },
                pendingTrashGalleryItems = if (alreadyQueued) {
                    state.pendingTrashGalleryItems
                } else {
                    state.pendingTrashGalleryItems + item
                },
            )
        }
    }

    fun undoLastQueuedTrashItem() {
        _uiState.update { state ->
            val last = state.pendingTrashGalleryItems.lastOrNull() ?: return@update state
            state.copy(
                pendingTrashGalleryItems = state.pendingTrashGalleryItems.dropLast(1),
                galleryItems = listOf(last) + state.galleryItems.filterNot { it.id == last.id },
            )
        }
    }

    fun completeBatchTrash(trashedItems: List<GalleryMediaItem>) {
        if (trashedItems.isEmpty()) return
        val trashedIds = trashedItems.mapTo(hashSetOf()) { it.id }
        val freedBytes = trashedItems.sumOf { it.sizeBytes }
        _uiState.update { state ->
            state.copy(
                galleryItems = state.galleryItems.filterNot { it.id in trashedIds },
                pendingTrashGalleryItems = state.pendingTrashGalleryItems.filterNot { it.id in trashedIds },
                totalBytesFreedSession = state.totalBytesFreedSession + freedBytes,
                statusMessage = "${trashedItems.size} item(ns) movido(s) para a lixeira! +${StorageCleanerEngine.formatBytes(freedBytes)}",
            )
        }
    }

    fun consumeGalleryItem(item: GalleryMediaItem, wasTrashed: Boolean) {
        _uiState.update { state ->
            state.copy(
                galleryItems = state.galleryItems.filterNot { it.id == item.id },
                pendingTrashGalleryItems = state.pendingTrashGalleryItems.filterNot { it.id == item.id },
                totalBytesFreedSession = if (wasTrashed) state.totalBytesFreedSession + item.sizeBytes else state.totalBytesFreedSession,
            )
        }
    }

    fun loadUnusedApps() {
        if (!requirePremiumToolsAccess("Desinstalador de Apps")) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCleanerBusy = true) }
            val list = StorageCleanerEngine.loadUnusedUserApps(appContext)
            _uiState.update { it.copy(unusedApps = list, isCleanerBusy = false) }
        }
    }

    fun keepAppInQueue(packageName: String) {
        _uiState.update { state ->
            state.copy(unusedApps = state.unusedApps.filterNot { it.packageName == packageName })
        }
    }

    fun scanDeadFiles() {
        if (!requirePremiumToolsAccess("Limpeza Profunda")) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCleanerBusy = true, errorMessage = null) }
            val files = StorageCleanerEngine.scanDeadFiles()
            val totalSize = files.sumOf { it.sizeBytes }
            _uiState.update {
                it.copy(
                    deadFiles = files,
                    isCleanerBusy = false,
                    statusMessage = if (files.isEmpty()) {
                        "Nenhum arquivo morto encontrado — armazenamento limpo!"
                    } else {
                        "Encontrados ${files.size} itens (${StorageCleanerEngine.formatBytes(totalSize)})."
                    },
                )
            }
        }
    }

    fun deleteDeadFiles(paths: List<String>) {
        if (!requirePremiumToolsAccess("Limpeza Profunda")) return
        if (paths.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCleanerBusy = true) }
            val result = StorageCleanerEngine.deleteDeadFiles(paths)
            val remaining = StorageCleanerEngine.scanDeadFiles()
            _uiState.update { state ->
                state.copy(
                    deadFiles = remaining,
                    isCleanerBusy = false,
                    totalBytesFreedSession = state.totalBytesFreedSession + result.second,
                    statusMessage = "Limpeza concluída! ${result.first} item(ns) removido(s) — ${StorageCleanerEngine.formatBytes(result.second)} liberados.",
                )
            }
            refreshHealthReport()
        }
    }

    fun analyzeSuspiciousLink(rawText: String) {
        if (!requirePremiumToolsAccess("Detector Anti-Golpe")) return
        val result = LinkPhishingScanner.analyze(rawText)
        if (result == null) {
            _uiState.update { it.copy(errorMessage = "Nenhum link válido encontrado no texto colado.") }
            return
        }
        _uiState.update { it.copy(lastLinkScan = result, errorMessage = null) }
    }

    fun rememberPreviousDefaultSmsPackage() {
        val current = SmsCleanerEngine.getCurrentDefaultSmsPackage(appContext)
        if (!current.isNullOrBlank() && current != appContext.packageName) {
            _uiState.update { it.copy(previousDefaultSmsPackage = current) }
        }
    }

    fun scanSmsMessages() {
        if (!requirePremiumToolsAccess("Limpar SMS")) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCleanerBusy = true, errorMessage = null) }
            val summary = withContext(Dispatchers.IO) { SmsCleanerEngine.scanSms(appContext) }
            _uiState.update {
                it.copy(
                    smsScan = summary,
                    isCleanerBusy = false,
                    statusMessage = when {
                        !SmsCleanerEngine.hasReadSmsPermission(appContext) ->
                            "Conceda permissão de leitura de SMS para analisar sua caixa de mensagens."
                        summary.totalScanned == 0 ->
                            "Nenhum SMS encontrado na caixa de mensagens."
                        summary.recommendedDeleteCount == 0 ->
                            "${summary.totalScanned} SMS analisados — nenhum lixo/spam encontrado!"
                        else ->
                            "${summary.recommendedDeleteCount} SMS dispensáveis encontrados de ${summary.totalScanned} analisados."
                    },
                )
            }
        }
    }

    fun deleteSmsMessages(ids: List<Long>) {
        if (!requirePremiumToolsAccess("Limpar SMS")) return
        if (ids.isEmpty()) return
        if (!SmsCleanerEngine.isDefaultSmsApp(appContext)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Ative o modo 'SMS temporário' acima para que o Android libere a exclusão direta das mensagens.",
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCleanerBusy = true, errorMessage = null) }
            val deletedCount = withContext(Dispatchers.IO) {
                SmsCleanerEngine.deleteSmsMessages(appContext, ids)
            }
            val refreshed = withContext(Dispatchers.IO) { SmsCleanerEngine.scanSms(appContext) }
            _uiState.update { state ->
                state.copy(
                    smsScan = refreshed,
                    isCleanerBusy = false,
                    totalSmsDeletedSession = state.totalSmsDeletedSession + deletedCount,
                    statusMessage = if (deletedCount > 0) {
                        "$deletedCount SMS excluído(s)! Quando terminar, toque em 'Restaurar app de SMS padrão'."
                    } else {
                        "Nenhum SMS pôde ser excluído. Verifique se o CadeMeuCelular está como app de SMS temporário."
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
        activeRealtimeUid = null
        activeRealtimeDeviceId = null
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
                statusMessage = "Você saiu da sua conta.",
                errorMessage = null,
            )
        }
    }

    /**
     * Retoma o detector de palmas em primeiro plano (necessario no Android 14+, que bloqueia
     * FGS de microfone iniciado por BOOT_COMPLETED em segundo plano).
     */
    fun resumeForegroundClapIfEnabled() {
        if (prefs.clapDetectorEnabled &&
            !ClapDetectorService.isRunning.value &&
            ClapDetectorService.hasRecordAudioPermission(appContext)
        ) {
            ClapDetectorService.start(appContext)
            refreshDirectTriggerState()
        }
    }

    /**
     * Prepara a desinstalacao limpa do CadêMeuCelular:
     * 1. Silencia e encerra servicos de protecao ativos.
     * 2. Remove o Administrador do Dispositivo (principal bloqueador do Android na desinstalacao).
     * 3. Aguarda o sistema confirmar a remocao antes de disparar o dialogo oficial de desinstalacao.
     */
    fun prepareUninstall(onReadyToUninstall: (adminStillActive: Boolean) -> Unit) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    statusMessage = "Desativando proteção de Administrador para liberar a desinstalação...",
                    errorMessage = null,
                )
            }

            runCatching { AlarmController.stopAlarm(appContext) }
            runCatching { ClapDetectorService.stop(appContext) }
            runCatching { AntiTouchChargerService.stop(appContext) }
            runCatching { LostModeTrackingService.stop(appContext) }
            prefs.clapDetectorEnabled = false
            prefs.antiTouchChargerEnabled = false
            prefs.antiTouchMotionEnabled = false
            prefs.isLostModeActive = false

            val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            val adminComponent = ComponentName(appContext, CadeDeviceAdminReceiver::class.java)
            val wasAdmin = runCatching { dpm?.isAdminActive(adminComponent) == true }.getOrDefault(false)
            if (wasAdmin && dpm != null) {
                runCatching { dpm.removeActiveAdmin(adminComponent) }
                // Aguarda o DevicePolicyService/PackageManager concluir a desativacao assincrona
                repeat(15) {
                    val stillActive = runCatching { dpm.isAdminActive(adminComponent) }.getOrDefault(false)
                    if (!stillActive) return@repeat
                    delay(120L)
                }
                delay(250L)
            }

            val stillActive = LocationReporter.isDeviceAdminActive(appContext)
            refreshPermissions()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (stillActive) {
                        "Desative 'CadêMeuCelular' em Apps do administrador e tente desinstalar novamente."
                    } else {
                        "Proteção desativada. Confirme a desinstalação na tela do Android."
                    },
                )
            }
            onReadyToUninstall(stillActive)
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
