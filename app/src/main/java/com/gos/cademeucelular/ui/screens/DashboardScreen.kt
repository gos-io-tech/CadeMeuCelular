package com.gos.cademeucelular.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.ui.components.CadeBrandIcon
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgCardElevated
import com.gos.cademeucelular.ui.theme.BorderSubtle
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.ProGold
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary
import com.gos.cademeucelular.ui.theme.WhatsAppGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    state: CadeUiState,
    onRequestLocation: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onRequestRecordAudio: () -> Unit,
    onRequestDndAccess: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onUpdateClapDetector: (
        enabled: Boolean,
        onlyOnWifi: Boolean,
        sensitivity: Int,
        flashTorch: Boolean,
        inactivityDelaySec: Int,
        requiredClaps: Int,
    ) -> Unit,
    onUpdateClapPowerRules: (
        pauseWhileCharging: Boolean,
        nightPauseEnabled: Boolean,
        lowBatteryPausePercent: Int,
    ) -> Unit,
    onUpdateAntiTouch: (chargerEnabled: Boolean, motionEnabled: Boolean) -> Unit,
    onOpenDirectTriggers: () -> Unit,
    onOpenCleaner: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleAlarm: () -> Unit,
    onToggleLostMode: () -> Unit,
    onOpenWebPanel: () -> Unit,
    onOpenSubscription: () -> Unit,
    onInstallApkUpdate: () -> Unit,
    onShareAppWhatsApp: () -> Unit,
    onRequestSosPermissions: () -> Unit,
    onAddSosContact: (name: String, phone: String, isPrimary: Boolean) -> Unit,
    onRemoveSosContact: (id: String) -> Unit,
    onSetSosPrimaryContact: (id: String) -> Unit,
    onUpdateSosOptions: (
        presetId: String,
        customMessage: String,
        autoSendSms: Boolean,
        autoCallPrimary: Boolean,
        activateLostMode: Boolean,
        playSiren: Boolean,
    ) -> Unit,
    onBuildSosPreview: () -> String,
    onTriggerSosPanic: () -> Unit,
) {
    val isLostMode = state.device?.isLostMode == true
    val isExpired = state.access.isExpired
    val dt = state.directTriggers
    val ptBr = Locale("pt", "BR")

    var checklistExpanded by rememberSaveable(state.permissions.allGranted) {
        mutableStateOf(!state.permissions.allGranted)
    }
    var clapOptionsExpanded by rememberSaveable { mutableStateOf(false) }
    var showPermissionWizard by rememberSaveable { mutableStateOf(false) }
    var showSosConfigDialog by rememberSaveable { mutableStateOf(false) }
    var showSosCountdownDialog by rememberSaveable { mutableStateOf(false) }

    if (showPermissionWizard) {
        PermissionWizardDialog(
            state = state,
            onRequestLocation = onRequestLocation,
            onRequestBackgroundLocation = onRequestBackgroundLocation,
            onRequestNotifications = onRequestNotifications,
            onRequestDeviceAdmin = onRequestDeviceAdmin,
            onDismiss = { showPermissionWizard = false },
        )
    }

    if (showSosConfigDialog) {
        SosConfigDialog(
            config = state.sosConfig,
            permissions = state.permissions,
            previewMessage = onBuildSosPreview(),
            onAddContact = onAddSosContact,
            onRemoveContact = onRemoveSosContact,
            onSetPrimaryContact = onSetSosPrimaryContact,
            onSaveOptions = onUpdateSosOptions,
            onRequestSosPermissions = onRequestSosPermissions,
            onDismiss = { showSosConfigDialog = false },
        )
    }

    if (showSosCountdownDialog) {
        SosCountdownDialog(
            config = state.sosConfig,
            onConfirmTrigger = {
                showSosCountdownDialog = false
                onTriggerSosPanic()
            },
            onCancel = { showSosCountdownDialog = false },
        )
    }

    val heroAccent = when {
        isExpired -> CrimsonAlert
        isLostMode -> AmberWarn
        else -> EmeraldPrimary
    }

    val heroTitle = when {
        isExpired -> "Proteção Pausada"
        isLostMode -> "MODO PERDIDO ATIVO"
        state.permissions.allGranted -> "Smartphone Protegido"
        else -> "Falta ativar ${4 - state.permissions.completedCount} permissão(ões)"
    }

    val heroSubtitle = when {
        isExpired -> "Sua licença expirou. Ative um plano Pix para voltar a rastrear e proteger."
        isLostMode -> "Enviando GPS em tempo real a cada 30s sempre que houver movimento."
        state.access.isTrial -> "Encontrar Celular + Botão do Pânico SOS liberados no teste grátis."
        else -> "Proteção total ativa: Encontrar Celular + SOS + Ferramentas PRO."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Banner de Auto-Atualização Direta de APK (/config/release)
        if (state.apkUpdate.hasUpdate) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CyanAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Nova versão disponível: v${state.apkUpdate.latestVersionName}",
                        color = CyanAccent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                    )
                    if (state.apkUpdate.releaseNotes.isNotBlank()) {
                        Text(state.apkUpdate.releaseNotes, color = TextPrimary, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    val progress = state.apkDownloadProgress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            color = CyanAccent,
                            trackColor = BgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp)),
                        )
                        Text("Baixando APK oficial... $progress%", color = TextSecondary, fontSize = 11.sp)
                    } else {
                        Button(
                            onClick = onInstallApkUpdate,
                            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color(0xFF042F2E)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Baixar e Atualizar Agora", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 2. Hero Card de Proteção & Validade da Licença
        val needsPermissions = !isExpired && !state.permissions.allGranted

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, heroAccent.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            heroAccent.copy(alpha = 0.20f),
                            BgCard,
                        ),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (needsPermissions) {
                                Modifier.clickable { showPermissionWizard = true }
                            } else {
                                Modifier
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (isExpired || isLostMode || needsPermissions) {
                        Surface(
                            shape = CircleShape,
                            color = (if (needsPermissions && !isLostMode) AmberWarn else heroAccent).copy(alpha = 0.18f),
                            border = BorderStroke(
                                1.dp,
                                (if (needsPermissions && !isLostMode) AmberWarn else heroAccent).copy(alpha = 0.45f),
                            ),
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (needsPermissions && !isLostMode) AmberWarn else heroAccent,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    } else {
                        CadeBrandIcon(size = 52.dp)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(heroTitle, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text(heroSubtitle, color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }

                if (needsPermissions) {
                    Button(
                        onClick = { showPermissionWizard = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberWarn,
                            contentColor = Color(0xFF2B1902),
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "Ativar permissões passo a passo (${state.permissions.completedCount}/4)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                        )
                    }
                }

                // Faixa limpa de validade + atalho de planos
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCard.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = state.access.planDisplayName,
                                color = if (state.access.isPass24h) AmberWarn else heroAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = state.access.formatValidityHeadline(),
                                color = TextPrimary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        TextButton(onClick = onOpenSubscription) {
                            Text(
                                text = if (state.access.hasPremiumToolsAccess) "Ver Plano" else "Liberar PRO",
                                color = if (state.access.hasPremiumToolsAccess) CyanAccent else ProGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (isExpired) {
                    Button(
                        onClick = onOpenSubscription,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(
                            text = "Reativar via Pix (a partir de ${String.format(ptBr, "R$ %.0f", state.appConfig.pass24hPriceBrl)} / 24h)",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // 2.5 Botão do Pânico / SOS (disponível no Teste Grátis + todos os planos ativos)
        if (!isExpired) {
            val sosContacts = state.sosConfig.contacts
            val primaryContact = state.sosConfig.primaryCallContact
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
                border = BorderStroke(1.2.dp, CrimsonAlert.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                CrimsonAlert.copy(alpha = 0.22f),
                                BgCard,
                            ),
                        ),
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = CrimsonAlert.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f)),
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Call,
                                        contentDescription = null,
                                        tint = CrimsonAlert,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Botão do Pânico • SOS",
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    text = if (sosContacts.isEmpty()) {
                                        "Cadastre seus contatos de emergência"
                                    } else {
                                        "Liga p/ ${primaryContact?.name ?: sosContacts.first().name} • ${sosContacts.size} contato(s) WhatsApp/SMS"
                                    },
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = (if (sosContacts.isEmpty()) AmberWarn else EmeraldPrimary).copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                (if (sosContacts.isEmpty()) AmberWarn else EmeraldPrimary).copy(alpha = 0.45f),
                            ),
                        ) {
                            Text(
                                text = if (sosContacts.isEmpty()) "CONFIGURAR" else "PRONTO",
                                color = if (sosContacts.isEmpty()) AmberWarn else EmeraldPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (sosContacts.isEmpty()) {
                                    showSosConfigDialog = true
                                } else {
                                    showSosCountdownDialog = true
                                }
                            },
                            enabled = !state.isSosTriggering,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CrimsonAlert,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.45f)
                                .height(50.dp),
                        ) {
                            if (state.isSosTriggering) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(8.dp))
                                Text("Enviando SOS...", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            } else {
                                Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("SOS • PEDIR AJUDA", fontWeight = FontWeight.Black, fontSize = 13.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = { showSosConfigDialog = true },
                            border = BorderStroke(1.dp, BorderSubtle),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(0.85f)
                                .height(50.dp),
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = "Contatos",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 3. Grade 2x2 de Ações Rápidas (Encontrar Celular)
        if (!isExpired) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Ações Rápidas • Encontrar Celular",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 2.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickActionTile(
                        title = "Abrir no Site",
                        subtitle = "Rastrear em outro PC/celular",
                        icon = Icons.Default.OpenInBrowser,
                        accent = EmeraldPrimary,
                        onClick = onOpenWebPanel,
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        title = if (state.isBusy) "Atualizando..." else "Atualizar Local",
                        subtitle = "Salvar posição agora",
                        icon = Icons.Default.Refresh,
                        accent = CyanAccent,
                        enabled = !state.isBusy,
                        onClick = onSyncNow,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickActionTile(
                        title = if (state.isAlarmRinging) "PARAR SIRENE" else "Tocar Sirene",
                        subtitle = if (state.isAlarmRinging) "Toque, aperte Vol. ou vire" else "Testar som máx. + flash",
                        icon = Icons.Default.VolumeUp,
                        accent = if (state.isAlarmRinging) CrimsonAlert else AmberWarn,
                        highlighted = state.isAlarmRinging,
                        onClick = onToggleAlarm,
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        title = if (isLostMode) "Sair Perdido" else "Modo Perdido",
                        subtitle = if (isLostMode) "Rastreio 30s ativo" else "GPS contínuo + tela",
                        icon = Icons.Default.GpsFixed,
                        accent = if (isLostMode) CrimsonAlert else CyanAccent,
                        highlighted = isLostMode,
                        onClick = onToggleLostMode,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = "💡 Para desligar o alarme fácil: toque no banner vermelho, aperte qualquer botão de Volume/Ligar ou vire o celular de tela para baixo.",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        // 4. Card de Telemetria do Aparelho & Última Localização
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val deviceName = state.device?.alias?.ifBlank { state.snapshot?.alias } ?: "Smartphone Android"
                val battery = state.device?.batteryLevel?.takeIf { it >= 0 } ?: state.snapshot?.batteryLevel ?: -1
                val batteryColor = when {
                    battery < 0 -> TextSecondary
                    battery <= 20 -> CrimsonAlert
                    battery <= 45 -> AmberWarn
                    else -> EmeraldPrimary
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BgCardElevated,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = deviceName,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val carrierLabel = state.device?.carrierName?.ifBlank { state.snapshot?.carrierName }.orEmpty()
                            Text(
                                text = if (carrierLabel.isNotBlank()) "Aparelho conectado • $carrierLabel" else "Aparelho conectado e pronto",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = batteryColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, batteryColor.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = if (battery >= 0) "$battery%" else "--%",
                            color = batteryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                val lastLoc = state.device
                if (lastLoc != null && (lastLoc.lastLat != 0.0 || lastLoc.lastLng != 0.0)) {
                    val formattedTime = if (lastLoc.lastLocationAtMs > 0L) {
                        SimpleDateFormat("dd/MM 'às' HH:mm", ptBr).format(Date(lastLoc.lastLocationAtMs))
                    } else {
                        "Agora"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BgCardElevated,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Última posição ($formattedTime): ${lastLoc.lastAddress.ifBlank { "${"%.5f".format(lastLoc.lastLat)}, ${"%.5f".format(lastLoc.lastLng)}" }}",
                            color = CyanAccent,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                } else {
                    Text(
                        text = "Nenhuma localização enviada ainda. Libere o GPS e toque em Sincronizar.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        // 5. Card Promocional PRO durante o Teste Grátis (explica claramente o bloqueio e atrai upgrade)
        if (!state.access.hasPremiumToolsAccess) {
            val cfg = state.appConfig
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ProGold.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, ProGold.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenCleaner),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ProGold.copy(alpha = 0.16f),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = ProGold, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Suíte PRO: Limpeza, Raio-X & Anti-Golpe",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                text = "No teste grátis, Encontrar Celular e Botão SOS estão liberados.",
                                color = ProGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Text(
                        text = "Desbloqueie Raio-X da Saúde, Limpa Galeria Tinder, Desinstalador de Apps, Arquivos Mortos, Limpar SMS Spam e Detector de Golpes a partir de ${String.format(ptBr, "R$ %.0f", cfg.pass24hPriceBrl)} (24h) ou ${String.format(ptBr, "R$ %.0f", cfg.annualPriceBrl)}/ano.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onOpenSubscription,
                            colors = ButtonDefaults.buttonColors(containerColor = ProGold, contentColor = Color(0xFF2B1902)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Liberar com Pix", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Surface(
                            onClick = onOpenCleaner,
                            shape = RoundedCornerShape(12.dp),
                            color = BgCardElevated,
                            border = BorderStroke(1.dp, BorderSubtle),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.CleaningServices, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                                Text("Ver Recursos", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // 6. Proteção Direta & Offline (Palmas, Modo Não Mexa, SMS & WhatsApp Pessoal)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Proteção Direta & Offline",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    Text(
                        text = "Incluído no Teste",
                        color = EmeraldPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                // Encontrar por Palmas (com ajustes recolhíveis para reduzir poluição visual)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = if (dt.isClapRunning) EmeraldPrimary else CyanAccent,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Encontrar por Palmas",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (dt.isClapRunning) {
                                        dt.clapGuardStatus.ifBlank {
                                            if (dt.clapInactivityDelaySec > 0) {
                                                "Ativo: arma fora do bolso, tela apagada e ${dt.clapInactivityDelaySec}s imóvel."
                                            } else {
                                                "Ativo: arma fora do bolso e tela apagada."
                                            }
                                        }
                                    } else {
                                        "Offline: bloqueia bolso, rua/moto e exige ${dt.clapInactivityDelaySec}s parado."
                                    },
                                    color = if (dt.isClapRunning) EmeraldPrimary else TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                            Switch(
                                checked = dt.clapDetectorEnabled && dt.isClapRunning,
                                onCheckedChange = { wantOn ->
                                    if (wantOn && !state.permissions.hasRecordAudio) {
                                        onRequestRecordAudio()
                                    } else {
                                        onUpdateClapDetector(
                                            wantOn,
                                            dt.clapOnlyOnWifi,
                                            dt.clapSensitivity,
                                            dt.clapFlashlightEnabled,
                                            dt.clapInactivityDelaySec,
                                            dt.clapRequiredCount,
                                        )
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF042F2E),
                                    checkedTrackColor = EmeraldPrimary,
                                ),
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { clapOptionsExpanded = !clapOptionsExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val sensLabel = when (dt.clapSensitivity) {
                                0 -> "Baixa"
                                2 -> "Alta"
                                else -> "Média"
                            }
                            val delayLabel = when (dt.clapInactivityDelaySec) {
                                0 -> "4s parado"
                                120 -> "2 min"
                                else -> "${dt.clapInactivityDelaySec}s"
                            }
                            Text(
                                text = "${dt.clapRequiredCount} palmas • $sensLabel • $delayLabel • ${if (dt.clapOnlyOnWifi) "Só Wi-Fi" else "Sempre"}",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = if (clapOptionsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Ajustes de palmas",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        AnimatedVisibility(visible = clapOptionsExpanded || dt.isClapRunning) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FilterChip(
                                        selected = dt.clapOnlyOnWifi,
                                        onClick = {
                                            onUpdateClapDetector(
                                                dt.clapDetectorEnabled,
                                                !dt.clapOnlyOnWifi,
                                                dt.clapSensitivity,
                                                dt.clapFlashlightEnabled,
                                                dt.clapInactivityDelaySec,
                                                dt.clapRequiredCount,
                                            )
                                        },
                                        label = { Text("Só no Wi-Fi", fontSize = 11.sp) },
                                    )
                                    FilterChip(
                                        selected = dt.clapFlashlightEnabled,
                                        onClick = {
                                            onUpdateClapDetector(
                                                dt.clapDetectorEnabled,
                                                dt.clapOnlyOnWifi,
                                                dt.clapSensitivity,
                                                !dt.clapFlashlightEnabled,
                                                dt.clapInactivityDelaySec,
                                                dt.clapRequiredCount,
                                            )
                                        },
                                        label = { Text("Piscar Lanterna", fontSize = 11.sp) },
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("Palmas:", color = TextSecondary, fontSize = 11.sp)
                                    listOf(2 to "2 palmas", 3 to "3 palmas (anti-ruído)").forEach { option ->
                                        FilterChip(
                                            selected = dt.clapRequiredCount == option.first,
                                            onClick = {
                                                onUpdateClapDetector(
                                                    dt.clapDetectorEnabled,
                                                    dt.clapOnlyOnWifi,
                                                    dt.clapSensitivity,
                                                    dt.clapFlashlightEnabled,
                                                    dt.clapInactivityDelaySec,
                                                    option.first,
                                                )
                                            },
                                            label = { Text(option.second, fontSize = 11.sp) },
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("Sensibilidade:", color = TextSecondary, fontSize = 11.sp)
                                    listOf(0 to "Baixa", 1 to "Média", 2 to "Alta").forEach { option ->
                                        FilterChip(
                                            selected = dt.clapSensitivity == option.first,
                                            onClick = {
                                                onUpdateClapDetector(
                                                    dt.clapDetectorEnabled,
                                                    dt.clapOnlyOnWifi,
                                                    option.first,
                                                    dt.clapFlashlightEnabled,
                                                    dt.clapInactivityDelaySec,
                                                    dt.clapRequiredCount,
                                                )
                                            },
                                            label = { Text(option.second, fontSize = 11.sp) },
                                        )
                                    }
                                }

                                Text(
                                    text = "Carência (tela apagada + fora do bolso + imóvel):",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        0 to "4s",
                                        30 to "30s",
                                        60 to "60s",
                                        120 to "2 min",
                                    ).forEach { option ->
                                        FilterChip(
                                            selected = dt.clapInactivityDelaySec == option.first,
                                            onClick = {
                                                onUpdateClapDetector(
                                                    dt.clapDetectorEnabled,
                                                    dt.clapOnlyOnWifi,
                                                    dt.clapSensitivity,
                                                    dt.clapFlashlightEnabled,
                                                    option.first,
                                                    dt.clapRequiredCount,
                                                )
                                            },
                                            label = { Text(option.second, fontSize = 11.sp) },
                                        )
                                    }
                                }

                                Text(
                                    text = "Economia automática de bateria (desliga microfone e sensores):",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FilterChip(
                                        selected = dt.clapPauseWhileCharging,
                                        onClick = {
                                            onUpdateClapPowerRules(
                                                !dt.clapPauseWhileCharging,
                                                dt.clapNightPauseEnabled,
                                                dt.clapLowBatteryPausePercent,
                                            )
                                        },
                                        label = { Text("Pausar na tomada", fontSize = 11.sp) },
                                    )
                                    FilterChip(
                                        selected = dt.clapNightPauseEnabled,
                                        onClick = {
                                            onUpdateClapPowerRules(
                                                dt.clapPauseWhileCharging,
                                                !dt.clapNightPauseEnabled,
                                                dt.clapLowBatteryPausePercent,
                                            )
                                        },
                                        label = { Text("Pausa 23h–07h", fontSize = 11.sp) },
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val lowBatOn = dt.clapLowBatteryPausePercent > 0
                                    FilterChip(
                                        selected = lowBatOn,
                                        onClick = {
                                            onUpdateClapPowerRules(
                                                dt.clapPauseWhileCharging,
                                                dt.clapNightPauseEnabled,
                                                if (lowBatOn) 0 else 20,
                                            )
                                        },
                                        label = { Text("Pausar se bateria ≤ 20%", fontSize = 11.sp) },
                                    )
                                }

                                Text(
                                    text = "Proteções ativas: bloqueio de bolso (proximidade), filtro de frequência anti-moto/trânsito, áudio eco 8 kHz (4x menos CPU) e pausa com tela ligada.",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                )
                            }
                        }

                        if (dt.lastAlarmTriggerSummary.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = BgCard,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Último alarme disparado: ${dt.lastAlarmTriggerSummary}",
                                    color = CyanAccent,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                // Modo Não Mexa (Carregador & Movimento)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.BatteryChargingFull,
                                contentDescription = null,
                                tint = if (dt.isAntiTouchRunning) AmberWarn else CyanAccent,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (dt.isAntiTouchRunning) "Modo Não Mexa ARMADO" else "Modo Não Mexa (Antifurto)",
                                    color = if (dt.isAntiTouchRunning) AmberWarn else TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Dispara sirene máxima (com PIN) após 4s de carência.",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Alarme ao tirar do carregador", color = TextPrimary, fontSize = 13.sp)
                            Switch(
                                checked = dt.antiTouchChargerEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateAntiTouch(checked, dt.antiTouchMotionEnabled)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF042F2E),
                                    checkedTrackColor = AmberWarn,
                                ),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Alarme se moverem o celular", color = TextPrimary, fontSize = 13.sp)
                            Switch(
                                checked = dt.antiTouchMotionEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateAntiTouch(dt.antiTouchChargerEnabled, checked)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF042F2E),
                                    checkedTrackColor = AmberWarn,
                                ),
                            )
                        }
                    }
                }

                // Atalho SMS Offline & WhatsApp Pessoal
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDirectTriggers),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val anyMsgActive = (dt.smsTriggerEnabled && state.permissions.hasSms) ||
                            (dt.whatsappLocalTriggerEnabled && state.permissions.hasNotificationAccess)
                        Icon(
                            imageVector = Icons.Default.Sms,
                            contentDescription = null,
                            tint = if (anyMsgActive && dt.hasLocalTriggerPin) EmeraldPrimary else AmberWarn,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SMS Offline & WhatsApp Pessoal",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            val statusText = when {
                                !dt.hasLocalTriggerPin -> "Configure seu PIN secreto para acionar de qualquer celular."
                                dt.smsTriggerEnabled && dt.whatsappLocalTriggerEnabled -> "SMS Offline + WhatsApp Pessoal ativos."
                                dt.smsTriggerEnabled -> "SMS Offline ativo (funciona sem internet)."
                                dt.whatsappLocalTriggerEnabled -> "WhatsApp Pessoal ativo (via notificações)."
                                else -> "PIN salvo, mas gatilhos desligados. Toque para ativar."
                            }
                            Text(statusText, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                        TextButton(onClick = onOpenDirectTriggers) {
                            Text("Configurar", color = CyanAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 7. Checklist de Blindagem (com barra de progresso e auto-recolhimento quando 4/4 completo)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(
                1.dp,
                if (state.permissions.allGranted) EmeraldPrimary.copy(alpha = 0.35f) else BorderSubtle,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { checklistExpanded = !checklistExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (state.permissions.allGranted) {
                                "Blindagem Essencial Completa (4/4)"
                            } else {
                                "Checklist de Blindagem (${state.permissions.completedCount}/4)"
                            },
                            color = if (state.permissions.allGranted) EmeraldPrimary else TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Text(
                            text = if (checklistExpanded) {
                                "Toque para recolher"
                            } else {
                                "Permissões essenciais prontas • Toque para revisar ou ativar reforços"
                            },
                            color = TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    Icon(
                        imageVector = if (checklistExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Expandir checklist",
                        tint = TextSecondary,
                    )
                }

                LinearProgressIndicator(
                    progress = { state.permissions.completedCount / 4f },
                    color = if (state.permissions.allGranted) EmeraldPrimary else AmberWarn,
                    trackColor = BgCardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                )

                AnimatedVisibility(visible = checklistExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Spacer(Modifier.height(2.dp))
                        PermissionRow(
                            title = "Localização precisa (GPS)",
                            subtitle = "Necessário para exibir no mapa e responder GPS por SMS/WhatsApp.",
                            granted = state.permissions.hasFineLocation,
                            onClick = onRequestLocation,
                        )
                        PermissionRow(
                            title = "Localização em segundo plano",
                            subtitle = "Permite rastreio no Modo Perdido com a tela bloqueada.",
                            granted = state.permissions.hasBackgroundLocation,
                            onClick = onRequestBackgroundLocation,
                        )
                        PermissionRow(
                            title = "Notificações e alerta em tela cheia",
                            subtitle = "Exibe mensagem de celular perdido e alertas de segurança.",
                            granted = state.permissions.hasNotifications,
                            onClick = onRequestNotifications,
                        )
                        PermissionRow(
                            title = "Bloqueio Remoto (Device Admin)",
                            subtitle = "Permite travar a tela e alertar em tentativas de senha incorreta.",
                            granted = state.permissions.hasDeviceAdmin,
                            onClick = onRequestDeviceAdmin,
                        )

                        HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "Reforço para Modo Silencioso e 2º Plano",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )

                        PermissionRow(
                            title = "Furar Modo Não Perturbe (DND)",
                            subtitle = "Garante sirene máxima mesmo em Silêncio Total / Não Perturbe.",
                            granted = state.permissions.hasDndAccess,
                            onClick = onRequestDndAccess,
                        )
                        PermissionRow(
                            title = "Isenção de Otimização de Bateria",
                            subtitle = "Evita que o Android feche Palmas, Carregador ou comandos em 2º plano.",
                            granted = state.permissions.isIgnoringBatteryOptimizations,
                            onClick = onRequestBatteryExemption,
                        )
                    }
                }
            }
        }

        // 8. Card de Compartilhamento WhatsApp (limpo e convidativo)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = WhatsAppGreen.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, WhatsAppGreen.copy(alpha = 0.30f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Proteja sua família também",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                    Text(
                        text = "Indique o CadêMeuCelular no WhatsApp — 7 dias grátis para testar.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                Button(
                    onClick = onShareAppWhatsApp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhatsAppGreen,
                        contentColor = Color(0xFF052E16),
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Indicar", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // 9. Últimos Eventos de Segurança
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                    Text("Últimos Eventos de Segurança", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                if (state.alerts.isEmpty()) {
                    Text(
                        text = "Nenhum alerta crítico registrado. Seu celular está tranquilo.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                } else {
                    val fmt = SimpleDateFormat("dd/MM HH:mm", ptBr)
                    state.alerts.take(5).forEach { alert ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BgCardElevated,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(alert.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    if (alert.createdAtMs > 0L) {
                                        Text(fmt.format(Date(alert.createdAtMs)), color = TextSecondary, fontSize = 11.sp)
                                    }
                                }
                                if (alert.detail.isNotBlank()) {
                                    Text(alert.detail, color = TextSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) accent.copy(alpha = 0.16f) else BgCard,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) accent.copy(alpha = 0.65f) else BorderSubtle,
        ),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = BgCardElevated,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.AdminPanelSettings,
                contentDescription = null,
                tint = if (granted) EmeraldPrimary else AmberWarn,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
            }
            if (!granted) {
                TextButton(onClick = onClick) {
                    Text("Ativar", color = CyanAccent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private data class PermissionWizardStep(
    val shortLabel: String,
    val title: String,
    val description: String,
    val guideSteps: List<String>,
    val actionLabel: String,
    val icon: ImageVector,
    val granted: Boolean,
    val onAction: () -> Unit,
)

@Composable
private fun PermissionWizardDialog(
    state: CadeUiState,
    onRequestLocation: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val perms = state.permissions
    val steps = listOf(
        PermissionWizardStep(
            shortLabel = "GPS",
            title = "1. Localização Precisa (GPS)",
            description = "Necessária para localizar o celular no mapa e responder comandos de GPS.",
            guideSteps = listOf(
                "Toque em \"Permitir GPS\" abaixo.",
                "Na janela do Android, escolha \"Durante o uso do app\".",
            ),
            actionLabel = "Permitir GPS",
            icon = Icons.Default.GpsFixed,
            granted = perms.hasFineLocation,
            onAction = onRequestLocation,
        ),
        PermissionWizardStep(
            shortLabel = "2º Plano",
            title = "2. GPS em Segundo Plano",
            description = "Permite rastrear no Modo Perdido mesmo com a tela bloqueada.",
            guideSteps = if (!perms.hasFineLocation) {
                listOf(
                    "Primeiro ative o passo 1 (Localização GPS).",
                    "Depois volte aqui para liberar o rastreio em segundo plano.",
                )
            } else {
                listOf(
                    "Toque em \"Abrir Localização\" abaixo.",
                    "Na tela de Configurações do app, toque em Permissões → Localização.",
                    "Selecione \"Permitir o tempo todo\".",
                    "Volte para o CadêMeuCelular para continuar.",
                )
            },
            actionLabel = if (perms.hasFineLocation) "Abrir Localização" else "Ativar GPS Primeiro",
            icon = Icons.Default.Shield,
            granted = perms.hasBackgroundLocation,
            onAction = if (perms.hasFineLocation) onRequestBackgroundLocation else onRequestLocation,
        ),
        PermissionWizardStep(
            shortLabel = "Alertas",
            title = "3. Notificações e Alerta",
            description = "Exibe a mensagem de celular perdido e alertas críticos de segurança.",
            guideSteps = listOf(
                "Toque em \"Permitir Notificações\" abaixo.",
                "Toque em \"Permitir\" ou ative a chave de notificações e volte ao app.",
            ),
            actionLabel = "Permitir Notificações",
            icon = Icons.Default.NotificationsActive,
            granted = perms.hasNotifications,
            onAction = onRequestNotifications,
        ),
        PermissionWizardStep(
            shortLabel = "Bloqueio",
            title = "4. Bloqueio Remoto (Admin)",
            description = "Permite travar a tela à distância e detectar tentativas de senha errada.",
            guideSteps = listOf(
                "Toque em \"Ativar Bloqueio Remoto\" abaixo.",
                "Na tela do sistema Android, role até o fim e toque em \"Ativar\".",
            ),
            actionLabel = "Ativar Bloqueio Remoto",
            icon = Icons.Default.Lock,
            granted = perms.hasDeviceAdmin,
            onAction = onRequestDeviceAdmin,
        ),
    )

    val initialIndex = steps.indexOfFirst { !it.granted }.coerceAtLeast(0)
    var stepIndex by rememberSaveable { mutableIntStateOf(initialIndex) }

    LaunchedEffect(
        perms.hasFineLocation,
        perms.hasBackgroundLocation,
        perms.hasNotifications,
        perms.hasDeviceAdmin,
    ) {
        if (stepIndex in steps.indices && steps[stepIndex].granted) {
            val nextPending = steps.indexOfFirst { !it.granted }
            if (nextPending >= 0) {
                stepIndex = nextPending
            }
        }
    }

    val safeIndex = stepIndex.coerceIn(0, steps.lastIndex)
    val currentStep = steps[safeIndex]

    val nextOtherPendingIndex = ((safeIndex + 1) until steps.size)
        .firstOrNull { !steps[it].granted }
        ?: (0 until safeIndex).firstOrNull { !steps[it].granted }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgCard,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (perms.allGranted) {
                            "Blindagem Completa!"
                        } else {
                            "Assistente de Permissões"
                        },
                        color = if (perms.allGranted) EmeraldPrimary else TextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = (if (perms.allGranted) EmeraldPrimary else AmberWarn).copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "${perms.completedCount}/4",
                            color = if (perms.allGranted) EmeraldPrimary else AmberWarn,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }

                // Barra interativa com os 4 passos (permite pular ou revisar qualquer passo)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    steps.forEachIndexed { idx, step ->
                        val isSelected = idx == safeIndex && !perms.allGranted
                        val pillColor = when {
                            step.granted -> EmeraldPrimary
                            isSelected -> AmberWarn
                            else -> BorderSubtle
                        }
                        Surface(
                            onClick = { stepIndex = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = pillColor.copy(alpha = if (isSelected) 0.22f else 0.12f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = pillColor.copy(alpha = if (isSelected || step.granted) 0.75f else 0.45f),
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (step.granted) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                } else {
                                    Text(
                                        text = "${idx + 1}",
                                        color = if (isSelected) AmberWarn else TextSecondary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                    )
                                }
                                Text(
                                    text = step.shortLabel,
                                    color = when {
                                        step.granted -> EmeraldPrimary
                                        isSelected -> TextPrimary
                                        else -> TextSecondary
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        text = {
            if (perms.allGranted) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = "Todas as 4 permissões essenciais estão ativas. Seu celular já está blindado para rastreio, alertas e bloqueio remoto.",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = (if (currentStep.granted) EmeraldPrimary else AmberWarn).copy(alpha = 0.16f),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (currentStep.granted) Icons.Default.CheckCircle else currentStep.icon,
                                    contentDescription = null,
                                    tint = if (currentStep.granted) EmeraldPrimary else AmberWarn,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = currentStep.title,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                text = if (currentStep.granted) "Já está ativa!" else "Pendente",
                                color = if (currentStep.granted) EmeraldPrimary else AmberWarn,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                            )
                        }
                    }

                    Text(
                        text = currentStep.description,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )

                    if (!currentStep.granted) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BgCardElevated,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Como ativar este passo:",
                                    color = CyanAccent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                                currentStep.guideSteps.forEachIndexed { idx, line ->
                                    Text(
                                        text = "${idx + 1}. $line",
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (perms.allGranted) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color(0xFF042F2E),
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Concluir", fontWeight = FontWeight.ExtraBold)
                }
            } else if (currentStep.granted && nextOtherPendingIndex != null) {
                Button(
                    onClick = { stepIndex = nextOtherPendingIndex },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color(0xFF042F2E),
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Próximo Passo", fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Button(
                    onClick = currentStep.onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberWarn,
                        contentColor = Color(0xFF2B1902),
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(currentStep.actionLabel, fontWeight = FontWeight.ExtraBold)
                }
            }
        },
        dismissButton = {
            if (!perms.allGranted) {
                if (nextOtherPendingIndex != null) {
                    TextButton(onClick = { stepIndex = nextOtherPendingIndex }) {
                        Text("Pular por enquanto", color = CyanAccent, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text("Fechar", color = TextSecondary)
                    }
                }
            }
        },
    )
}

