package com.gos.cademeucelular

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import com.gos.cademeucelular.data.GalleryMediaItem
import com.gos.cademeucelular.data.ImeiHelper
import com.gos.cademeucelular.data.SmsCleanerEngine
import com.gos.cademeucelular.data.StorageCleanerEngine
import com.gos.cademeucelular.service.ApkUpdateManager
import com.gos.cademeucelular.service.CadeDeviceAdminReceiver
import com.gos.cademeucelular.ui.screens.AuthScreen
import com.gos.cademeucelular.ui.screens.CleanerSubTab
import com.gos.cademeucelular.ui.screens.DashboardScreen
import com.gos.cademeucelular.ui.screens.HealthAndCleanerScreen
import com.gos.cademeucelular.ui.screens.SubscriptionScreen
import com.gos.cademeucelular.ui.screens.VaultScreen
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgDeep
import com.gos.cademeucelular.ui.theme.CadeMeuCelularTheme
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    private val viewModel: CadeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sharedLink = if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        } else {
            ""
        }

        val initialTab = when {
            sharedLink.isNotBlank() -> 1
            intent?.getStringExtra("open_tab") == "subscription" -> 3
            else -> 0
        }

        setContent {
            CadeMeuCelularTheme {
                CadeAppShell(
                    activity = this,
                    viewModel = viewModel,
                    initialTab = initialTab,
                    initialSharedLink = sharedLink,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }
}

@SuppressLint("BatteryLife")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CadeAppShell(
    activity: MainActivity,
    viewModel: CadeViewModel,
    initialTab: Int,
    initialSharedLink: String,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    var pendingTrashItem by remember { mutableStateOf<GalleryMediaItem?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissions()
        viewModel.syncDeviceNow()
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissions()
        viewModel.loadGallery(state.selectedGalleryFilter)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) {
            val dt = state.directTriggers
            viewModel.updateClapDetector(
                enabled = true,
                onlyOnWifi = dt.clapOnlyOnWifi,
                sensitivity = dt.clapSensitivity,
                flashTorch = dt.clapFlashlightEnabled,
            )
        }
    }

    val adminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissions()
        viewModel.syncDeviceNow()
    }

    val trashIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val item = pendingTrashItem
        pendingTrashItem = null
        if (item != null && result.resultCode == Activity.RESULT_OK) {
            viewModel.consumeGalleryItem(item, wasTrashed = true)
            viewModel.showStatusMessage("Movido para a lixeira! +${StorageCleanerEngine.formatBytes(item.sizeBytes)}")
        }
    }

    val invoicePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) viewModel.saveInvoicePhotoFromUri(uri)
    }

    val readSmsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) {
            viewModel.scanSmsMessages()
        } else {
            viewModel.showStatusMessage("Permissao de leitura de SMS nao concedida.")
        }
    }

    var autoDetectedImei by remember { mutableStateOf("") }

    val phoneStateImeiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val detected = ImeiHelper.tryReadAutomaticImei(activity)
            if (detected != null) {
                autoDetectedImei = detected
                viewModel.showStatusMessage("IMEI lido automaticamente! Toque em Salvar no Cofre.")
            } else {
                viewModel.showStatusMessage("Android bloqueou a leitura direta. Use 'Sobre' ou '*#06#' e toque em Colar IMEI.")
            }
        } else {
            viewModel.showStatusMessage("Permissao negada. Use 'Sobre' ou '*#06#' e toque em Colar IMEI.")
        }
    }

    val defaultSmsRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissions()
        if (SmsCleanerEngine.isDefaultSmsApp(activity)) {
            viewModel.showStatusMessage("Exclusao direta ativada! Agora toque em Excluir e depois restaure seu app de SMS.")
        }
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBannerMessages()
        }
    }

    if (state.isCheckingSession) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = EmeraldPrimary)
        }
        return
    }

    if (!state.isLoggedIn) {
        Scaffold(
            containerColor = BgDeep,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (state.errorMessage != null) CrimsonAlert else BgCard,
                        contentColor = TextPrimary,
                    )
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding)) {
                AuthScreen(
                    state = state,
                    onSignIn = viewModel::signIn,
                    onSignUp = viewModel::signUp,
                    onResetPassword = viewModel::sendPasswordReset,
                )
            }
        }
        return
    }

    Scaffold(
        containerColor = BgDeep,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            0 -> "CadeMeuCelular"
                            1 -> "Saude, Limpeza & Anti-Golpe"
                            2 -> "Gatilhos & Cofre B.O."
                            else -> "Planos Pix & Conta"
                        },
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDeep),
            )
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(snackbarData = data, containerColor = BgCard, contentColor = TextPrimary)
            }
        },
        bottomBar = {
            NavigationBar(containerColor = BgCard) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Shield, contentDescription = "Protecao") },
                    label = { Text("Protecao") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.CleaningServices, contentDescription = "Saude e Limpeza") },
                    label = { Text("Limpeza") },
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Fingerprint, contentDescription = "Gatilhos e Cofre") },
                    label = { Text("Gatilhos") },
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.WorkspacePremium, contentDescription = "Plano") },
                    label = { Text("Planos") },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    state = state,
                    onRequestLocation = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                    onRequestBackgroundLocation = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                        } else {
                            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))
                        }
                    },
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        } else {
                            viewModel.refreshPermissions()
                        }
                    },
                    onRequestDeviceAdmin = {
                        val comp = ComponentName(activity, CadeDeviceAdminReceiver::class.java)
                        val adminIntent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp)
                            putExtra(
                                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                activity.getString(R.string.device_admin_desc),
                            )
                        }
                        adminLauncher.launch(adminIntent)
                    },
                    onRequestRecordAudio = {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onRequestDndAccess = {
                        runCatching {
                            activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        }
                    },
                    onRequestBatteryExemption = {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${activity.packageName}")
                        }
                        runCatching { activity.startActivity(intent) }.onFailure {
                            runCatching {
                                activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    },
                    onUpdateClapDetector = viewModel::updateClapDetector,
                    onUpdateAntiTouch = viewModel::updateAntiTouch,
                    onOpenDirectTriggers = { selectedTab = 2 },
                    onSyncNow = viewModel::syncDeviceNow,
                    onToggleAlarm = viewModel::toggleTestAlarm,
                    onToggleLostMode = viewModel::toggleLocalLostMode,
                    onOpenWebPanel = {
                        val url = state.appConfig.webPanelUrl.ifBlank { "https://cademeucelular.vercel.app" }
                        runCatching {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    onOpenSubscription = { selectedTab = 3 },
                    onInstallApkUpdate = {
                        if (!ApkUpdateManager.canRequestPackageInstalls(activity)) {
                            viewModel.showStatusMessage("Libere 'Instalar apps desconhecidos' para atualizar o CadeMeuCelular.")
                            runCatching {
                                activity.startActivity(ApkUpdateManager.createUnknownSourcesSettingsIntent(activity))
                            }
                        } else {
                            viewModel.downloadAndInstallApkUpdate()
                        }
                    },
                    onShareAppWhatsApp = {
                        shareAppViaWhatsApp(activity, state.appConfig)
                    },
                )

                1 -> HealthAndCleanerScreen(
                    state = state,
                    initialSubTab = if (initialSharedLink.isNotBlank()) CleanerSubTab.LINKS else CleanerSubTab.HEALTH,
                    initialLinkText = initialSharedLink,
                    onRefreshHealth = viewModel::refreshHealthReport,
                    onUpdateBatteryAlerts = viewModel::updateBatteryAlerts,
                    onRequestMediaPermission = {
                        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                        } else {
                            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                        mediaPermissionLauncher.launch(perms)
                    },
                    onLoadGallery = viewModel::loadGallery,
                    onTrashGalleryItem = { item ->
                        val sender = StorageCleanerEngine.createTrashIntentSender(activity, listOf(item.uri))
                        if (sender != null) {
                            pendingTrashItem = item
                            trashIntentLauncher.launch(IntentSenderRequest.Builder(sender).build())
                        } else {
                            val deleted = StorageCleanerEngine.deleteLegacyMedia(activity, item.uri)
                            if (deleted) {
                                viewModel.consumeGalleryItem(item, wasTrashed = true)
                                viewModel.showStatusMessage("Arquivo removido! +${StorageCleanerEngine.formatBytes(item.sizeBytes)}")
                            } else {
                                viewModel.showStatusMessage("Nao foi possivel mover este arquivo para a lixeira.")
                            }
                        }
                    },
                    onKeepGalleryItem = { item -> viewModel.consumeGalleryItem(item, wasTrashed = false) },
                    onOpenUsageAccessSettings = {
                        runCatching { activity.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    },
                    onLoadUnusedApps = viewModel::loadUnusedApps,
                    onUninstallApp = { pkg ->
                        viewModel.keepAppInQueue(pkg)
                        runCatching { activity.startActivity(StorageCleanerEngine.createUninstallIntent(pkg)) }
                    },
                    onKeepApp = viewModel::keepAppInQueue,
                    onOpenAllFilesSettings = {
                        runCatching { activity.startActivity(StorageCleanerEngine.createAllFilesSettingsIntent(activity)) }
                    },
                    onScanDeadFiles = viewModel::scanDeadFiles,
                    onDeleteDeadFiles = viewModel::deleteDeadFiles,
                    onRequestReadSmsPermission = {
                        readSmsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                    },
                    onRequestDefaultSmsRole = {
                        viewModel.rememberPreviousDefaultSmsPackage()
                        val intent = SmsCleanerEngine.createRequestDefaultSmsIntent(activity)
                        if (intent != null) {
                            runCatching { defaultSmsRoleLauncher.launch(intent) }.onFailure {
                                viewModel.showStatusMessage("Nao foi possivel abrir o seletor de app de SMS padrao.")
                            }
                        }
                    },
                    onRestoreDefaultSmsApp = {
                        val intent = SmsCleanerEngine.createRestoreDefaultSmsIntent(
                            context = activity,
                            previousPackage = state.previousDefaultSmsPackage,
                        )
                        runCatching { defaultSmsRoleLauncher.launch(intent) }.onFailure {
                            runCatching { activity.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                        }
                    },
                    onScanSms = viewModel::scanSmsMessages,
                    onDeleteSms = viewModel::deleteSmsMessages,
                    onOpenSmsThread = { address ->
                        runCatching { activity.startActivity(SmsCleanerEngine.createOpenSmsThreadIntent(address)) }
                    },
                    onAnalyzeLink = viewModel::analyzeSuspiciousLink,
                )

                2 -> VaultScreen(
                    state = state,
                    onSaveVault = viewModel::saveVaultInfo,
                    onSaveDirectTriggers = viewModel::saveDirectTriggers,
                    onRequestSmsPermission = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.RECEIVE_SMS,
                                Manifest.permission.SEND_SMS,
                            ),
                        )
                    },
                    onOpenNotificationAccessSettings = {
                        runCatching {
                            activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    },
                    onOpenAppDetailsSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${activity.packageName}")
                        }
                        runCatching { activity.startActivity(intent) }
                    },
                    onPickInvoicePhoto = { invoicePhotoLauncher.launch("image/*") },
                    onShareInvoicePhoto = {
                        val file = viewModel.getInvoicePhotoFile()
                        if (file != null) {
                            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "image/*"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching { activity.startActivity(Intent.createChooser(share, "Compartilhar Nota Fiscal")) }
                        }
                    },
                    onDialPhone = { phone ->
                        runCatching { activity.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
                    },
                    onOpenExternalUrl = { url ->
                        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                    onShareEmergencyKit = { text ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Ficha de Emergencia — CadeMeuCelular")
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        runCatching {
                            activity.startActivity(Intent.createChooser(shareIntent, "Compartilhar ficha de emergencia"))
                        }
                    },
                    onOpenImeiDialer = {
                        runCatching { activity.startActivity(ImeiHelper.createDialImeiIntent()) }
                    },
                    onOpenAboutPhone = {
                        runCatching { activity.startActivity(ImeiHelper.createDeviceInfoSettingsIntent()) }
                    },
                    onRequestAutoReadImei = {
                        if (ImeiHelper.hasReadPhoneStatePermission(activity)) {
                            val detected = ImeiHelper.tryReadAutomaticImei(activity)
                            if (detected != null) {
                                autoDetectedImei = detected
                                viewModel.showStatusMessage("IMEI lido automaticamente! Toque em Salvar no Cofre.")
                            } else {
                                viewModel.showStatusMessage("Nao foi possivel ler o IMEI direto. Use 'Sobre' ou '*#06#'.")
                            }
                        } else {
                            phoneStateImeiLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                        }
                    },
                    onNotify = viewModel::showStatusMessage,
                    autoDetectedImei = autoDetectedImei,
                )

                3 -> SubscriptionScreen(
                    state = state,
                    onSelectPixPlan = viewModel::createPixCharge,
                    onCheckPixPayment = viewModel::checkPixPaymentStatus,
                    onDismissPixCharge = viewModel::dismissPixCharge,
                    onOpenTicketUrl = { url ->
                        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                    onNotifyCopied = viewModel::showStatusMessage,
                    onOpenSupport = {
                        val base = state.appConfig.webPanelUrl.trim().trimEnd('/').ifBlank {
                            "https://cademeucelular.vercel.app"
                        }
                        val supportUri = Uri.parse("$base/suporte").buildUpon()
                            .appendQueryParameter("app", "cademeucelular")
                            .appendQueryParameter("nome", state.profile?.displayName.orEmpty())
                            .appendQueryParameter("contato", state.profile?.email.orEmpty())
                            .appendQueryParameter("meta", state.device?.deviceId.orEmpty())
                            .build()
                        runCatching {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, supportUri))
                        }
                    },
                    onSignOut = viewModel::signOut,
                )
            }
        }
    }
}

private fun shareAppViaWhatsApp(
    activity: MainActivity,
    config: com.gos.cademeucelular.data.AppConfig,
) {
    val downloadLink = config.apkDownloadUrl.ifBlank {
        config.webPanelUrl.ifBlank { "https://cademeucelular.vercel.app" }
    }
    val panelLink = config.webPanelUrl.ifBlank { "https://cademeucelular.vercel.app" }
    val message = buildString {
        appendLine("📱 *Cadê Meu Celular?* — Proteção Anti-Roubo + Limpeza Inteligente")
        appendLine()
        appendLine("🔊 Faz o celular tocar no volume MÁXIMO mesmo no silencioso (pela Web, por SMS sem internet, pelo WhatsApp ou batendo palmas!)")
        appendLine("📍 Localiza no Google Maps + Modo Perdido + Alarme de carregador com PIN")
        appendLine("🧹 Limpa Galeria, Apps esquecidos, Arquivos mortos e SMS spam + Detector de golpes")
        appendLine()
        appendLine("🎁 7 dias grátis para testar!")
        appendLine("🔗 Baixar / Acessar: $downloadLink")
        if (downloadLink != panelLink) {
            appendLine("🌐 Painel Web: $panelLink")
        }
    }

    val waPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
    for (pkg in waPackages) {
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            `package` = pkg
            putExtra(Intent.EXTRA_TEXT, message)
        }
        if (waIntent.resolveActivity(activity.packageManager) != null) {
            runCatching {
                activity.startActivity(waIntent)
                return
            }
        }
    }

    // Fallback 1: link wa.me (abre WhatsApp se instalado ou WhatsApp Web)
    val waMeUri = Uri.parse("https://wa.me/").buildUpon()
        .appendQueryParameter("text", message)
        .build()
    val openedWaMe = runCatching {
        activity.startActivity(Intent(Intent.ACTION_VIEW, waMeUri))
        true
    }.getOrDefault(false)

    if (!openedWaMe) {
        // Fallback 2: chooser padrao do Android
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Cadê Meu Celular? — App Anti-Roubo e Limpeza")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        runCatching {
            activity.startActivity(Intent.createChooser(share, "Compartilhar Cadê Meu Celular?"))
        }
    }
}
