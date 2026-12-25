package com.gos.cademeucelular

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.gos.cademeucelular.service.CadeDeviceAdminReceiver
import com.gos.cademeucelular.ui.screens.AuthScreen
import com.gos.cademeucelular.ui.screens.DashboardScreen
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

        val initialTab = if (intent?.getStringExtra("open_tab") == "subscription") 2 else 0

        setContent {
            CadeMeuCelularTheme {
                CadeAppShell(
                    activity = this,
                    viewModel = viewModel,
                    initialTab = initialTab,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CadeAppShell(
    activity: MainActivity,
    viewModel: CadeViewModel,
    initialTab: Int,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissions()
        viewModel.syncDeviceNow()
    }

    val adminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissions()
        viewModel.syncDeviceNow()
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
                            1 -> "Cofre & Identidade"
                            else -> "Assinatura & Conta"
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
                    icon = { Icon(Icons.Default.Fingerprint, contentDescription = "Cofre") },
                    label = { Text("Cofre B.O.") },
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.WorkspacePremium, contentDescription = "Plano") },
                    label = { Text("Plano") },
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
                    onSyncNow = viewModel::syncDeviceNow,
                    onToggleAlarm = viewModel::toggleTestAlarm,
                    onToggleLostMode = viewModel::toggleLocalLostMode,
                    onOpenWebPanel = {
                        val url = state.appConfig.webPanelUrl.ifBlank { "https://cademeucelular.vercel.app" }
                        runCatching {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    onOpenSubscription = { selectedTab = 2 },
                )

                1 -> VaultScreen(
                    state = state,
                    onSaveVault = viewModel::saveVaultInfo,
                    onSaveWhatsApp = viewModel::saveWhatsAppConfig,
                    onOpenWhatsAppBot = { url ->
                        runCatching {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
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
                )

                2 -> SubscriptionScreen(
                    state = state,
                    onSubscribeIndividual = { viewModel.launchSubscription(activity, isFamily = false) },
                    onSubscribeFamily = { viewModel.launchSubscription(activity, isFamily = true) },
                    onRestore = viewModel::restoreSubscriptions,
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
