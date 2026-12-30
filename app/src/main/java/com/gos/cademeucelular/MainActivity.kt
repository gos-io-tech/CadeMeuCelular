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
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.gos.cademeucelular.data.GalleryMediaItem
import com.gos.cademeucelular.data.ImeiHelper
import com.gos.cademeucelular.data.SmsCleanerEngine
import com.gos.cademeucelular.data.SosEmergencyEngine
import com.gos.cademeucelular.data.StorageCleanerEngine
import com.gos.cademeucelular.service.AlarmController
import com.gos.cademeucelular.service.ApkUpdateManager
import com.gos.cademeucelular.service.CadeDeviceAdminReceiver
import com.gos.cademeucelular.ui.components.CadeBrandIcon
import com.gos.cademeucelular.ui.screens.AuthScreen
import com.gos.cademeucelular.ui.screens.CleanerSubTab
import com.gos.cademeucelular.ui.screens.DashboardScreen
import com.gos.cademeucelular.ui.screens.HealthAndCleanerScreen
import com.gos.cademeucelular.ui.screens.HelpGuideDialog
import com.gos.cademeucelular.ui.screens.SosActiveDialog
import com.gos.cademeucelular.ui.screens.SubscriptionScreen
import com.gos.cademeucelular.ui.screens.VaultScreen
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgDeep
import com.gos.cademeucelular.ui.theme.BorderSubtle
import com.gos.cademeucelular.ui.theme.CadeMeuCelularTheme
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.ProGold
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary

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

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegroundChanged(inForeground = true)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        viewModel.resumeForegroundClapIfEnabled()
    }

    override fun onStop() {
        viewModel.onAppForegroundChanged(inForeground = false)
        super.onStop()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (AlarmController.handlePhysicalKey(this, keyCode)) {
            viewModel.showStatusMessage("Alarme silenciado pela tecla física.")
            return true
        }
        return super.onKeyDown(keyCode, event)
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
    var showHelpGuide by rememberSaveable { mutableStateOf(false) }
    var pendingTrashBatch by remember { mutableStateOf<List<GalleryMediaItem>>(emptyList()) }

    val openSupportPortal: () -> Unit = {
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
    }

    if (showHelpGuide) {
        HelpGuideDialog(
            isLoggedIn = state.isLoggedIn,
            onNavigateToTab = { tab -> selectedTab = tab },
            onOpenSupport = openSupportPortal,
            onDismiss = { showHelpGuide = false },
        )
    }

    var pendingPermissionSettingsFallback by remember { mutableStateOf(false) }

    val openAppPermissionSettings: (String, Boolean) -> Unit = { hint, openNotifSettings ->
        viewModel.showStatusMessage(hint)
        val settingsIntent = if (openNotifSettings) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
        }
        runCatching { activity.startActivity(settingsIntent) }.onFailure {
            runCatching {
                activity.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${activity.packageName}")
                    },
                )
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        viewModel.refreshPermissions()
        val anyGranted = results.values.any { it }
        if (anyGranted) {
            viewModel.syncDeviceNow()
        } else if (results.isNotEmpty()) {
            val permanentlyDenied = results.keys.none { perm ->
                activity.shouldShowRequestPermissionRationale(perm)
            }
            if (permanentlyDenied && pendingPermissionSettingsFallback) {
                val isNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    results.keys.contains(Manifest.permission.POST_NOTIFICATIONS)
                val isBgLoc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    results.keys.contains(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                val hint = when {
                    isNotif -> "Ative a chave 'Permitir notificações' e volte para o app."
                    isBgLoc -> "Toque em Permissões > Localização > 'Permitir o tempo todo' e volte."
                    else -> "Ative a permissão em Permissões do App e volte."
                }
                openAppPermissionSettings(hint, isNotif)
            }
        }
        pendingPermissionSettingsFallback = false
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
                inactivityDelaySec = dt.clapInactivityDelaySec,
                requiredClaps = dt.clapRequiredCount,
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
        val batch = pendingTrashBatch
        pendingTrashBatch = emptyList()
        if (batch.isNotEmpty() && result.resultCode == Activity.RESULT_OK) {
            viewModel.completeBatchTrash(batch)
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

    val sosPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        viewModel.refreshPermissions()
        val callOk = results[Manifest.permission.CALL_PHONE] == true || SosEmergencyEngine.hasCallPhonePermission(activity)
        val smsOk = results[Manifest.permission.SEND_SMS] == true || SosEmergencyEngine.hasSendSmsPermission(activity)
        val msg = when {
            callOk && smsOk -> "Permissões de Telefone e SMS liberadas para o Botão do Pânico!"
            callOk -> "Ligação direta liberada! SMS pode ser enviado via WhatsApp em 1 toque."
            smsOk -> "SMS automático liberado! Ligação abrirá no discador pronto."
            else -> "Você ainda pode usar o SOS com WhatsApp em 1 toque e discador automático."
        }
        viewModel.showStatusMessage(msg)
    }

    val launchSosPhoneCall: (String) -> Unit = { phone ->
        val (callIntent, _) = SosEmergencyEngine.buildCallIntent(activity, phone)
        runCatching { activity.startActivity(callIntent) }.onFailure {
            viewModel.showStatusMessage("Não foi possível abrir o discador para $phone.")
        }
    }

    val activeSos = state.activeSosSession
    if (activeSos != null) {
        SosActiveDialog(
            session = activeSos,
            contacts = state.sosConfig.contacts,
            isAlarmRinging = state.isAlarmRinging,
            onSendWhatsAppGroup = { message ->
                viewModel.markSosWhatsAppGroupShared()
                val intent = SosEmergencyEngine.buildWhatsAppShareIntent(activity, message)
                runCatching { activity.startActivity(intent) }.onFailure {
                    viewModel.showStatusMessage("Não foi possível abrir o WhatsApp para compartilhar.")
                }
            },
            onSendWhatsAppContact = { contact, message ->
                viewModel.markSosWhatsAppContactSent(contact.id)
                val intent = SosEmergencyEngine.buildWhatsAppDirectIntent(contact.phone, message)
                runCatching { activity.startActivity(intent) }.onFailure {
                    viewModel.showStatusMessage("Não foi possível abrir o WhatsApp para ${contact.name}.")
                }
            },
            onCallContact = launchSosPhoneCall,
            onStopSiren = viewModel::toggleTestAlarm,
            onDismiss = viewModel::dismissActiveSos,
        )
    }

    var lastBannerWasError by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val isError = !state.errorMessage.isNullOrBlank()
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            lastBannerWasError = isError
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short,
                withDismissAction = true,
            )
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
                    onOpenHelp = { showHelpGuide = true },
                )
            }
        }
        return
    }

    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = EmeraldPrimary,
        selectedTextColor = EmeraldPrimary,
        indicatorColor = EmeraldPrimary.copy(alpha = 0.16f),
        unselectedIconColor = TextSecondary,
        unselectedTextColor = TextSecondary,
    )

    val topPillLabel = when {
        state.access.isExpired -> "Expirado"
        state.access.isPass24h -> "24h • ${state.access.hoursRemaining}h"
        state.access.isFamily -> "PRO Família"
        state.access.isPaidActive -> "PRO Ativo"
        else -> "Teste • ${state.access.daysRemaining}d"
    }
    val topPillColor = when {
        state.access.isExpired -> CrimsonAlert
        state.access.isPass24h -> AmberWarn
        state.access.isPaidActive -> EmeraldPrimary
        else -> CyanAccent
    }

    Scaffold(
        containerColor = BgDeep,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CadeBrandIcon(size = 30.dp)
                            Text(
                                text = when (selectedTab) {
                                    0 -> "CadêMeuCelular"
                                    1 -> "Saúde & Limpeza"
                                    2 -> "Gatilhos & Cofre"
                                    else -> "Planos & Conta"
                                },
                                color = TextPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                maxLines = 1,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showHelpGuide = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "Ajuda e Guia de Funcionalidades",
                                tint = CyanAccent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Surface(
                            onClick = { selectedTab = 3 },
                            shape = RoundedCornerShape(999.dp),
                            color = topPillColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, topPillColor.copy(alpha = 0.4f)),
                            modifier = Modifier.padding(end = 12.dp),
                        ) {
                            Text(
                                text = topPillLabel,
                                color = topPillColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDeep),
                )
                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.55f))
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.65f))
                NavigationBar(containerColor = BgCard, tonalElevation = 0.dp) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        colors = navItemColors,
                        icon = { Icon(Icons.Default.Shield, contentDescription = "Proteção") },
                        label = { Text("Proteção", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        colors = navItemColors,
                        icon = {
                            if (!state.access.hasPremiumToolsAccess) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = ProGold,
                                            contentColor = Color(0xFF2B1902),
                                        ) {
                                            Text("PRO", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.CleaningServices, contentDescription = "Saúde e Limpeza PRO")
                                }
                            } else {
                                Icon(Icons.Default.CleaningServices, contentDescription = "Saúde e Limpeza")
                            }
                        },
                        label = { Text("Limpeza", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        colors = navItemColors,
                        icon = { Icon(Icons.Default.Fingerprint, contentDescription = "Gatilhos e Cofre") },
                        label = { Text("Gatilhos", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        colors = navItemColors,
                        icon = { Icon(Icons.Default.WorkspacePremium, contentDescription = "Planos Pix") },
                        label = { Text("Planos", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val alarmPinLocked by AlarmController.isPinRequiredToStop.collectAsState()
                if (state.isAlarmRinging) {
                    Surface(
                        color = CrimsonAlert,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (alarmPinLocked) {
                                    viewModel.showStatusMessage("Digite seu PIN secreto na tela de alerta para desarmar o Modo Não Mexa.")
                                } else {
                                    AlarmController.stopAlarm(activity)
                                    viewModel.showStatusMessage("Alarme silenciado!")
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsOff,
                                contentDescription = "Parar alarme",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (alarmPinLocked) {
                                        "ALARME ANTIFURTO ATIVO"
                                    } else {
                                        "TOQUE AQUI PARA PARAR O ALARME"
                                    },
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                )
                                Text(
                                    text = if (alarmPinLocked) {
                                        "Modo Não Mexa protegido por PIN — desarme na tela de alerta"
                                    } else {
                                        "Ou aperte Volume / Ligar, ou vire o celular de tela para baixo"
                                    },
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
                when (selectedTab) {
                0 -> DashboardScreen(
                    state = state,
                    onRequestLocation = {
                        pendingPermissionSettingsFallback = true
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                    onRequestBackgroundLocation = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            if (!state.permissions.hasFineLocation) {
                                viewModel.showStatusMessage("Primeiro libere a localização durante o uso.")
                                pendingPermissionSettingsFallback = true
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            } else {
                                pendingPermissionSettingsFallback = true
                                permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                            }
                        } else {
                            pendingPermissionSettingsFallback = true
                            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))
                        }
                    },
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pendingPermissionSettingsFallback = true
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
                    onUpdateClapPowerRules = viewModel::updateClapPowerRules,
                    onUpdateAntiTouch = viewModel::updateAntiTouch,
                    onOpenDirectTriggers = { selectedTab = 2 },
                    onOpenCleaner = { selectedTab = 1 },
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
                            viewModel.showStatusMessage("Libere 'Instalar apps desconhecidos' para atualizar o CadêMeuCelular.")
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
                    onRequestSosPermissions = {
                        sosPermissionsLauncher.launch(
                            arrayOf(
                                Manifest.permission.CALL_PHONE,
                                Manifest.permission.SEND_SMS,
                            ),
                        )
                    },
                    onAddSosContact = viewModel::addSosContact,
                    onRemoveSosContact = viewModel::removeSosContact,
                    onSetSosPrimaryContact = viewModel::setSosPrimaryContact,
                    onUpdateSosOptions = viewModel::updateSosConfigOptions,
                    onBuildSosPreview = viewModel::buildSosPreviewMessage,
                    onTriggerSosPanic = {
                        viewModel.triggerSosPanic(onCallRequested = launchSosPhoneCall)
                    },
                )

                1 -> HealthAndCleanerScreen(
                    state = state,
                    initialSubTab = if (initialSharedLink.isNotBlank()) CleanerSubTab.LINKS else CleanerSubTab.HEALTH,
                    initialLinkText = initialSharedLink,
                    onOpenSubscription = { selectedTab = 3 },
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
                    onToggleBatchTrashSinglePrompt = viewModel::setBatchTrashSinglePrompt,
                    onTrashGalleryItem = { item ->
                        if (state.batchTrashSinglePrompt) {
                            viewModel.queueGalleryItemForTrash(item)
                        } else {
                            val sender = StorageCleanerEngine.createTrashIntentSender(activity, listOf(item.uri))
                            if (sender != null) {
                                pendingTrashBatch = listOf(item)
                                trashIntentLauncher.launch(IntentSenderRequest.Builder(sender).build())
                            } else {
                                val deleted = StorageCleanerEngine.deleteLegacyMedia(activity, item.uri)
                                if (deleted) {
                                    viewModel.consumeGalleryItem(item, wasTrashed = true)
                                    viewModel.showStatusMessage("Arquivo removido! +${StorageCleanerEngine.formatBytes(item.sizeBytes)}")
                                } else {
                                    viewModel.showStatusMessage("Não foi possível mover este arquivo para a lixeira.")
                                }
                            }
                        }
                    },
                    onConfirmBatchTrash = {
                        val batch = state.pendingTrashGalleryItems
                        if (batch.isNotEmpty()) {
                            val sender = StorageCleanerEngine.createTrashIntentSender(activity, batch.map { it.uri })
                            if (sender != null) {
                                pendingTrashBatch = batch
                                trashIntentLauncher.launch(IntentSenderRequest.Builder(sender).build())
                            } else {
                                val deleted = batch.filter { StorageCleanerEngine.deleteLegacyMedia(activity, it.uri) }
                                if (deleted.isNotEmpty()) {
                                    viewModel.completeBatchTrash(deleted)
                                } else {
                                    viewModel.showStatusMessage("Não foi possível mover os itens para a lixeira.")
                                }
                            }
                        }
                    },
                    onUndoLastQueuedTrash = viewModel::undoLastQueuedTrashItem,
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
                    onOpenLauncherSettings = { launcherPkg ->
                        runCatching {
                            activity.startActivity(
                                StorageCleanerEngine.createLauncherSettingsIntent(activity, launcherPkg),
                            )
                        }
                    },
                    onGoToHomeScreen = {
                        runCatching { activity.startActivity(StorageCleanerEngine.createGoHomeIntent()) }
                    },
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
                    onSendTriggersWhatsApp = { phone, pin, smsEnabled, waEnabled ->
                        val pair = viewModel.prepareDirectTriggersBackupMessage(
                            recipientPhone = phone,
                            pinInput = pin,
                            smsEnabled = smsEnabled,
                            whatsappEnabled = waEnabled,
                        )
                        if (pair != null) {
                            val waIntent = SosEmergencyEngine.buildWhatsAppDirectIntent(pair.first, pair.second)
                            runCatching { activity.startActivity(waIntent) }.onFailure {
                                viewModel.showStatusMessage("Não foi possível abrir o WhatsApp para ${pair.first}.")
                            }
                        }
                    },
                    onSendTriggersSms = { phone, pin, smsEnabled, waEnabled ->
                        viewModel.sendDirectTriggersViaSms(
                            recipientPhone = phone,
                            pinInput = pin,
                            smsEnabled = smsEnabled,
                            whatsappEnabled = waEnabled,
                            onFallbackOpenSmsApp = { targetPhone, message ->
                                val smsUri = Uri.parse("smsto:${Uri.encode(targetPhone)}")
                                val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                                    putExtra("sms_body", message)
                                }
                                runCatching { activity.startActivity(smsIntent) }.onFailure {
                                    viewModel.showStatusMessage("Não foi possível abrir o app de SMS para $targetPhone.")
                                }
                            },
                        )
                    },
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
                    onRebindWhatsAppListener = viewModel::rebindWhatsAppListener,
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
                    onOpenSupport = openSupportPortal,
                    onSignOut = viewModel::signOut,
                    onRequestUninstallApp = {
                        viewModel.prepareUninstall { adminStillActive ->
                            val packageUri = Uri.parse("package:${activity.packageName}")
                            if (adminStillActive) {
                                // Fallback caso o OEM mantenha o administrador ativo: abre direto a tela de Admins
                                val adminSettingsOpened = runCatching {
                                    activity.startActivity(
                                        Intent().setComponent(
                                            ComponentName(
                                                "com.android.settings",
                                                "com.android.settings.DeviceAdminSettings",
                                            ),
                                        ),
                                    )
                                    true
                                }.getOrDefault(false)
                                if (!adminSettingsOpened) {
                                    runCatching {
                                        activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                    }
                                }
                            } else {
                                val deleteIntent = Intent(Intent.ACTION_DELETE, packageUri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                val launched = runCatching {
                                    activity.startActivity(deleteIntent)
                                    true
                                }.getOrDefault(false)
                                if (!launched) {
                                    runCatching {
                                        activity.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            }
            }

            // Toast/Snackbar ancorado no topo (abaixo da TopAppBar) para nunca cobrir botões de ação na base
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = if (lastBannerWasError) CrimsonAlert else BgCard,
                    contentColor = if (lastBannerWasError) Color.White else TextPrimary,
                    dismissActionContentColor = if (lastBannerWasError) Color.White else EmeraldPrimary,
                )
            }
        }
    }
}

private fun shareAppViaWhatsApp(
    activity: MainActivity,
    config: com.gos.cademeucelular.data.AppConfig,
) {
    val panelLink = config.webPanelUrl
        .ifBlank { "https://cademeucelular.vercel.app" }
        .trimEnd('/')
    // Usa sempre a rota permanente /baixar para que links antigos no WhatsApp
    // continuem entregando automaticamente a versao mais recente do APK.
    val downloadLink = "$panelLink/baixar"
    val message = buildString {
        appendLine("📱 *Cadê Meu Celular?* — Proteção Anti-Roubo + SOS + Limpeza")
        appendLine()
        appendLine("🔊 Faz o celular tocar no volume MÁXIMO mesmo no silencioso (pela Web, por SMS sem internet, pelo WhatsApp ou batendo palmas!)")
        appendLine("🆘 Botão do Pânico SOS (liga e envia localização no WhatsApp para contatos de emergência)")
        appendLine("📍 Localiza no Google Maps + Modo Perdido + Alarme de carregador com PIN")
        appendLine("🧹 Limpa Galeria, Apps esquecidos, Arquivos mortos e SMS spam + Detector de golpes")
        appendLine()
        appendLine("🎁 7 dias grátis para testar!")
        appendLine("⬇️ Baixar última versão (Android): $downloadLink")
        appendLine("🌐 Painel Web: $panelLink")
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
