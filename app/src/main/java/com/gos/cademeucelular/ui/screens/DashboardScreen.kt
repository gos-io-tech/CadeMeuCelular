package com.gos.cademeucelular.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgCardElevated
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary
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
    onUpdateClapDetector: (enabled: Boolean, onlyOnWifi: Boolean, sensitivity: Int, flashTorch: Boolean) -> Unit,
    onUpdateAntiTouch: (chargerEnabled: Boolean, motionEnabled: Boolean) -> Unit,
    onOpenDirectTriggers: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleAlarm: () -> Unit,
    onToggleLostMode: () -> Unit,
    onOpenWebPanel: () -> Unit,
    onOpenSubscription: () -> Unit,
    onInstallApkUpdate: () -> Unit,
    onShareAppWhatsApp: () -> Unit,
) {
    val isLostMode = state.device?.isLostMode == true
    val isExpired = state.access.isExpired
    val dt = state.directTriggers

    val heroAccent = when {
        isExpired -> CrimsonAlert
        isLostMode -> AmberWarn
        else -> EmeraldPrimary
    }

    val heroTitle = when {
        isExpired -> "Protecao Pausada (Licenca Expirada)"
        isLostMode -> "MODO PERDIDO ATIVO"
        state.permissions.allGranted -> "Smartphone Protegido"
        else -> "Falta concluir ${4 - state.permissions.completedCount} permissao(oes)"
    }

    val heroSubtitle = when {
        isExpired -> "Renove agora para reativar rastreio, sirene, limpeza e bloqueio remoto."
        isLostMode -> "Enviando coordenadas GPS a cada 30 segundos sempre que houver movimento."
        else -> "${state.access.planDisplayName} • ${state.access.formatValidityHeadline()}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Banner de Auto-Atualizacao Direta de APK (/config/release)
        if (state.apkUpdate.hasUpdate) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CyanAccent.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Nova versao disponivel: v${state.apkUpdate.latestVersionName}",
                        color = CyanAccent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                    )
                    if (state.apkUpdate.releaseNotes.isNotBlank()) {
                        Text(state.apkUpdate.releaseNotes, color = TextPrimary, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    val progress = state.apkDownloadProgress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            color = CyanAccent,
                            trackColor = BgCard,
                            modifier = Modifier.fillMaxWidth(),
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

        // Card principal de status + validade explicita da licenca e dos 3 planos
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = heroAccent.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (isExpired || isLostMode) Icons.Default.Warning else Icons.Default.Shield,
                        contentDescription = null,
                        tint = heroAccent,
                        modifier = Modifier.size(34.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(heroTitle, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(heroSubtitle, color = TextSecondary, fontSize = 13.sp)
                    }
                }

                // Quadro explicito de validade (destaque para validade de 24h na Acao Unica e prazos dos 3 planos)
                val cfg = state.appConfig
                val ptBr = Locale("pt", "BR")
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCard.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Licenca: ${state.access.planDisplayName}",
                                color = if (state.access.isPass24h) AmberWarn else heroAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            TextButton(onClick = onOpenSubscription) {
                                Text("Planos Pix", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            text = state.access.formatValidityHeadline(),
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Planos Pix: Acao Unica ${String.format(ptBr, "R$ %.0f", cfg.pass24hPriceBrl)} (VALIDADE 24h — ideal p/ limpeza ou uso pontual) • Individual ${String.format(ptBr, "R$ %.0f", cfg.annualPriceBrl)}/ano • Familiar ${String.format(ptBr, "R$ %.0f", cfg.familyPriceBrl)}/ano (${cfg.familyMaxAccounts} contas).",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }

                if (isExpired) {
                    Button(
                        onClick = onOpenSubscription,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Escolher Plano Pix (A partir de R$ 20 / 24h)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onOpenWebPanel,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color(0xFF042F2E),
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Painel Web", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onSyncNow,
                            enabled = !state.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Sincronizar")
                        }
                    }
                }

                // Botao direto para indicar/compartilhar o app via WhatsApp
                Button(
                    onClick = onShareAppWhatsApp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF25D366),
                        contentColor = Color(0xFF052E16),
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Compartilhar App no WhatsApp", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Resumo do aparelho & ultima localizacao
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val deviceName = state.device?.alias?.ifBlank { state.snapshot?.alias } ?: "Smartphone Android"
                val battery = state.device?.batteryLevel?.takeIf { it >= 0 } ?: state.snapshot?.batteryLevel ?: -1
                Text(deviceName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    text = "ID: ${state.device?.deviceId ?: state.snapshot?.deviceId ?: "-"} • Bateria: ${if (battery >= 0) "$battery%" else "--"}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
                val lastLoc = state.device
                if (lastLoc != null && (lastLoc.lastLat != 0.0 || lastLoc.lastLng != 0.0)) {
                    val formattedTime = if (lastLoc.lastLocationAtMs > 0L) {
                        SimpleDateFormat("dd/MM HH:mm:ss", Locale("pt", "BR")).format(Date(lastLoc.lastLocationAtMs))
                    } else {
                        "Agora"
                    }
                    Text(
                        text = "Ultima posicao ($formattedTime): ${lastLoc.lastAddress.ifBlank { "${"%.5f".format(lastLoc.lastLat)}, ${"%.5f".format(lastLoc.lastLng)}" }}",
                        color = CyanAccent,
                        fontSize = 13.sp,
                    )
                } else {
                    Text(
                        text = "Nenhuma localizacao enviada ainda. Conceda GPS e toque em Sincronizar.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
        }

        // Protecao Direta & Offline (Palmas, Modo Nao Mexa, SMS & WhatsApp Pessoal)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Protecao Direta & Offline",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )

                // Encontrar por Palmas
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
                                    text = "Encontrar por Palmas (2 palmas)",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (dt.isClapRunning) {
                                        "Ouvindo 2 palmas em segundo plano — dispara sirene e lanterna."
                                    } else {
                                        "100% offline: bata 2 palmas para localizar o celular em casa."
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
                                    )
                                },
                                label = { Text("So no Wi-Fi", fontSize = 11.sp) },
                            )
                            FilterChip(
                                selected = dt.clapFlashlightEnabled,
                                onClick = {
                                    onUpdateClapDetector(
                                        dt.clapDetectorEnabled,
                                        dt.clapOnlyOnWifi,
                                        dt.clapSensitivity,
                                        !dt.clapFlashlightEnabled,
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
                            Text("Sensibilidade:", color = TextSecondary, fontSize = 11.sp)
                            listOf(1 to "Baixa", 2 to "Media", 3 to "Alta").forEach { option ->
                                val level = option.first
                                val label = option.second
                                FilterChip(
                                    selected = dt.clapSensitivity == level,
                                    onClick = {
                                        onUpdateClapDetector(
                                            dt.clapDetectorEnabled,
                                            dt.clapOnlyOnWifi,
                                            level,
                                            dt.clapFlashlightEnabled,
                                        )
                                    },
                                    label = { Text(label, fontSize = 11.sp) },
                                )
                            }
                        }
                    }
                }

                // Modo Nao Mexa (Carregador & Movimento)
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.BatteryChargingFull,
                                contentDescription = null,
                                tint = if (dt.isAntiTouchRunning) AmberWarn else CyanAccent,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (dt.isAntiTouchRunning) "Modo Nao Mexa ARMADO" else "Modo Nao Mexa (Antifurto)",
                                    color = if (dt.isAntiTouchRunning) AmberWarn else TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Dispara sirene maxima (fura silencioso) apos 4s de carencia.",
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
                    modifier = Modifier.fillMaxWidth(),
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
                                !dt.hasLocalTriggerPin -> "Configure um PIN secreto para disparar comandos de qualquer celular."
                                dt.smsTriggerEnabled && dt.whatsappLocalTriggerEnabled -> "SMS Offline + WhatsApp Pessoal configurados."
                                dt.smsTriggerEnabled -> "SMS Offline configurado (funciona sem internet)."
                                dt.whatsappLocalTriggerEnabled -> "WhatsApp Pessoal configurado (via notificacoes)."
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

        // Checklist de Blindagem (Permissoes essenciais + reforco silencioso/bateria)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Checklist de Blindagem (${state.permissions.completedCount}/4)",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )

                PermissionRow(
                    title = "Localizacao precisa (GPS)",
                    subtitle = "Necessario para exibir no mapa e responder GPS por SMS/WhatsApp.",
                    granted = state.permissions.hasFineLocation,
                    onClick = onRequestLocation,
                )
                PermissionRow(
                    title = "Localizacao em segundo plano",
                    subtitle = "Permite rastreio no Modo Perdido com a tela bloqueada.",
                    granted = state.permissions.hasBackgroundLocation,
                    onClick = onRequestBackgroundLocation,
                )
                PermissionRow(
                    title = "Notificacoes e alerta em tela cheia",
                    subtitle = "Exibe mensagem de celular perdido e lembrete de renovacao.",
                    granted = state.permissions.hasNotifications,
                    onClick = onRequestNotifications,
                )
                PermissionRow(
                    title = "Bloqueio Remoto (Device Admin)",
                    subtitle = "Permite travar a tela e alertar em senha incorreta.",
                    granted = state.permissions.hasDeviceAdmin,
                    onClick = onRequestDeviceAdmin,
                )

                HorizontalDivider(color = BgCardElevated)
                Text(
                    text = "Reforco para Modo Silencioso e 2o Plano",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                PermissionRow(
                    title = "Furar Modo Nao Perturbe (DND)",
                    subtitle = "Garante sirene maxima mesmo em Silencio Total / Nao Perturbe.",
                    granted = state.permissions.hasDndAccess,
                    onClick = onRequestDndAccess,
                )
                PermissionRow(
                    title = "Isencao de Otimizacao de Bateria",
                    subtitle = "Evita que o Android feche Palmas, Carregador ou comandos em segundo plano.",
                    granted = state.permissions.isIgnoringBatteryOptimizations,
                    onClick = onRequestBatteryExemption,
                )
            }
        }

        // Acoes rapidas de teste
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Testes Rapidos de Seguranca", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onToggleAlarm,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (state.isAlarmRinging) "Parar Sirene" else "Testar Sirene")
                    }
                    OutlinedButton(
                        onClick = onToggleLostMode,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (isLostMode) "Sair Perdido" else "Modo Perdido")
                    }
                }
            }
        }

        // Alertas recentes
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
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
                    Text("Ultimos Eventos de Seguranca", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                if (state.alerts.isEmpty()) {
                    Text(
                        text = "Nenhum alerta critico registrado. Seu celular esta tranquilo.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                } else {
                    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR"))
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

        Spacer(Modifier.height(12.dp))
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
                Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
            }
            if (!granted) {
                TextButton(onClick = onClick) {
                    Text("Ativar", color = CyanAccent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
