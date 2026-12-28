package com.gos.cademeucelular.ui.screens

import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderDelete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.data.AppUninstallRecommendation
import com.gos.cademeucelular.data.DeviceHealthAnalyzer
import com.gos.cademeucelular.data.GalleryFilter
import com.gos.cademeucelular.data.GalleryMediaItem
import com.gos.cademeucelular.data.InstalledAppItem
import com.gos.cademeucelular.data.LinkRiskLevel
import com.gos.cademeucelular.data.SmsJunkCategory
import com.gos.cademeucelular.data.StorageCleanerEngine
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class CleanerSubTab(val label: String) {
    HEALTH("Raio-X"),
    GALLERY("Galeria"),
    APPS("Apps"),
    FILES("Arquivos"),
    SMS("Limpar SMS"),
    LINKS("Anti-Golpe"),
}

@Composable
fun HealthAndCleanerScreen(
    state: CadeUiState,
    initialSubTab: CleanerSubTab = CleanerSubTab.HEALTH,
    initialLinkText: String = "",
    onOpenSubscription: () -> Unit,
    onRefreshHealth: () -> Unit,
    onUpdateBatteryAlerts: (targetPercent: Int, overheatEnabled: Boolean) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onLoadGallery: (GalleryFilter) -> Unit,
    onToggleBatchTrashSinglePrompt: (Boolean) -> Unit,
    onTrashGalleryItem: (GalleryMediaItem) -> Unit,
    onConfirmBatchTrash: () -> Unit,
    onUndoLastQueuedTrash: () -> Unit,
    onKeepGalleryItem: (GalleryMediaItem) -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onLoadUnusedApps: () -> Unit,
    onUninstallApp: (String) -> Unit,
    onKeepApp: (String) -> Unit,
    onOpenLauncherSettings: (String) -> Unit,
    onGoToHomeScreen: () -> Unit,
    onOpenAllFilesSettings: () -> Unit,
    onScanDeadFiles: () -> Unit,
    onDeleteDeadFiles: (List<String>) -> Unit,
    onRequestReadSmsPermission: () -> Unit,
    onRequestDefaultSmsRole: () -> Unit,
    onRestoreDefaultSmsApp: () -> Unit,
    onScanSms: () -> Unit,
    onDeleteSms: (List<Long>) -> Unit,
    onOpenSmsThread: (String) -> Unit,
    onAnalyzeLink: (String) -> Unit,
) {
    if (!state.access.hasPremiumToolsAccess) {
        ProToolsLockedView(
            state = state,
            sharedLinkText = initialLinkText,
            onOpenSubscription = onOpenSubscription,
        )
        return
    }

    var activeSubTab by remember(initialSubTab) { mutableStateOf(initialSubTab) }
    var linkText by remember(initialLinkText) { mutableStateOf(initialLinkText) }

    LaunchedEffect(initialLinkText, state.access.hasPremiumToolsAccess) {
        if (state.access.hasPremiumToolsAccess && initialLinkText.isNotBlank()) {
            activeSubTab = CleanerSubTab.LINKS
            linkText = initialLinkText
            onAnalyzeLink(initialLinkText)
        }
    }

    LaunchedEffect(activeSubTab, state.access.hasPremiumToolsAccess) {
        if (!state.access.hasPremiumToolsAccess) return@LaunchedEffect
        when (activeSubTab) {
            CleanerSubTab.HEALTH -> onRefreshHealth()
            CleanerSubTab.GALLERY -> if (state.permissions.hasMediaRead && state.galleryItems.isEmpty()) {
                onLoadGallery(state.selectedGalleryFilter)
            }
            CleanerSubTab.APPS -> if (state.unusedApps.isEmpty()) onLoadUnusedApps()
            CleanerSubTab.FILES -> if (state.permissions.hasAllFilesAccess && state.deadFiles.isEmpty()) {
                onScanDeadFiles()
            }
            CleanerSubTab.SMS -> if (state.permissions.hasReadSms && state.smsScan.scannedAtMs == 0L) {
                onScanSms()
            }
            CleanerSubTab.LINKS -> Unit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Chips de navegacao entre as 6 ferramentas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CleanerSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeSubTab == tab,
                    onClick = { activeSubTab = tab },
                    label = { Text(tab.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (activeSubTab) {
                CleanerSubTab.HEALTH -> HealthTabContent(
                    state = state,
                    onRefresh = onRefreshHealth,
                    onUpdateBatteryAlerts = onUpdateBatteryAlerts,
                )
                CleanerSubTab.GALLERY -> GalleryTinderTabContent(
                    state = state,
                    onRequestMediaPermission = onRequestMediaPermission,
                    onSelectFilter = onLoadGallery,
                    onToggleBatchTrashSinglePrompt = onToggleBatchTrashSinglePrompt,
                    onTrash = onTrashGalleryItem,
                    onConfirmBatchTrash = onConfirmBatchTrash,
                    onUndoLastQueuedTrash = onUndoLastQueuedTrash,
                    onKeep = onKeepGalleryItem,
                )
                CleanerSubTab.APPS -> AppsTinderTabContent(
                    state = state,
                    onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                    onReload = onLoadUnusedApps,
                    onUninstall = onUninstallApp,
                    onKeep = onKeepApp,
                    onOpenLauncherSettings = onOpenLauncherSettings,
                    onGoToHomeScreen = onGoToHomeScreen,
                )
                CleanerSubTab.FILES -> DeepFilesTabContent(
                    state = state,
                    onOpenAllFilesSettings = onOpenAllFilesSettings,
                    onScan = onScanDeadFiles,
                    onDeleteSelected = onDeleteDeadFiles,
                )
                CleanerSubTab.SMS -> SmsCleanerTabContent(
                    state = state,
                    onRequestReadSmsPermission = onRequestReadSmsPermission,
                    onRequestDefaultSmsRole = onRequestDefaultSmsRole,
                    onRestoreDefaultSmsApp = onRestoreDefaultSmsApp,
                    onScan = onScanSms,
                    onDeleteSelected = onDeleteSms,
                    onOpenSmsThread = onOpenSmsThread,
                )
                CleanerSubTab.LINKS -> LinkScannerTabContent(
                    state = state,
                    linkText = linkText,
                    onLinkTextChange = { linkText = it },
                    onAnalyze = { onAnalyzeLink(linkText) },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HealthTabContent(
    state: CadeUiState,
    onRefresh: () -> Unit,
    onUpdateBatteryAlerts: (Int, Boolean) -> Unit,
) {
    val report = state.healthReport
    val scoreColor = when {
        report.score >= 80 -> EmeraldPrimary
        report.score >= 60 -> CyanAccent
        report.score >= 40 -> AmberWarn
        else -> CrimsonAlert
    }

    // Card Score 0-100 ("Esta na hora de trocar?")
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scoreColor.copy(alpha = 0.14f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = scoreColor, modifier = Modifier.size(34.dp))
                    Column {
                        Text(report.verdictTitle.ifBlank { "Raio-X do Celular" }, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(report.verdictSubtitle, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                }
                OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
            LinearProgressIndicator(
                progress = { (report.score / 100f).coerceIn(0f, 1f) },
                color = scoreColor,
                trackColor = BgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
        }
    }

    // Metricas reais
    Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Metricas Reais do Aparelho", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            MetricRow(
                label = "Armazenamento",
                value = "${report.storageUsedPercent}% usado (${String.format(Locale("pt", "BR"), "%.1f", report.storageFreeGb)} GB livres de ${String.format(Locale("pt", "BR"), "%.0f", report.storageTotalGb)} GB)",
                progress = report.storageUsedPercent / 100f,
                accent = if (report.storageUsedPercent >= 85) CrimsonAlert else EmeraldPrimary,
            )
            MetricRow(
                label = "Memoria RAM",
                value = "${report.ramUsedPercent}% em uso (${report.ramAvailMb} MB livres de ${String.format(Locale("pt", "BR"), "%.1f", report.ramTotalGb)} GB)",
                progress = report.ramUsedPercent / 100f,
                accent = if (report.ramUsedPercent >= 85) AmberWarn else CyanAccent,
            )
            MetricRow(
                label = "Bateria",
                value = "${report.batteryLevel}% • ${String.format(Locale("pt", "BR"), "%.1f", report.batteryTempC)}°C • Saude: ${report.batteryHealthLabel}",
                progress = (report.batteryLevel.coerceAtLeast(0)) / 100f,
                accent = if (report.batteryHealthOk && report.batteryTempC < 42.0) EmeraldPrimary else CrimsonAlert,
            )
            Text(
                text = "Sistema: ${report.androidVersionLabel}\nPatch de seguranca: ${report.securityPatch} (${report.securityPatchAgeMonths} meses)\nSensores: ${report.sensorSummary}",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        }
    }

    // Recomendacoes
    if (report.recommendations.isNotEmpty()) {
        Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Diagnostico & Acoes Recomendadas", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                report.recommendations.forEach { rec ->
                    Text("• $rec", color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }
    }

    // Alerta de Carga (80%/100%) e Superaquecimento (#14)
    Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.BatteryAlert, contentDescription = null, tint = AmberWarn)
                Text("Preservacao de Bateria (Carga & Calor)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text("Avisar para desconectar do carregador em:", color = TextSecondary, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Desligado", 80 to "80% (Ideal)", 100 to "100%").forEach { opt ->
                    FilterChip(
                        selected = state.batteryAlertTargetPercent == opt.first,
                        onClick = { onUpdateBatteryAlerts(opt.first, state.batteryOverheatAlertEnabled) },
                        label = { Text(opt.second, fontSize = 12.sp) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Alertar superaquecimento (≥ 43°C)", color = TextPrimary, fontSize = 13.sp)
                Switch(
                    checked = state.batteryOverheatAlertEnabled,
                    onCheckedChange = { onUpdateBatteryAlerts(state.batteryAlertTargetPercent, it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF042F2E),
                        checkedTrackColor = EmeraldPrimary,
                    ),
                )
            }
        }
    }

    // Checklist de Troca Segura
    Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Checklist de Troca Segura de Celular", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            DeviceHealthAnalyzer.SAFE_TRADE_IN_CHECKLIST.forEachIndexed { idx, step ->
                Text("${idx + 1}. $step", color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String, progress: Float, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(value, color = TextSecondary, fontSize = 11.sp)
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = accent,
            trackColor = BgCardElevated,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
    }
}

@Composable
private fun GalleryTinderTabContent(
    state: CadeUiState,
    onRequestMediaPermission: () -> Unit,
    onSelectFilter: (GalleryFilter) -> Unit,
    onToggleBatchTrashSinglePrompt: (Boolean) -> Unit,
    onTrash: (GalleryMediaItem) -> Unit,
    onConfirmBatchTrash: () -> Unit,
    onUndoLastQueuedTrash: () -> Unit,
    onKeep: (GalleryMediaItem) -> Unit,
) {
    val queuedItems = state.pendingTrashGalleryItems
    val queuedBytes = queuedItems.sumOf { it.sizeBytes }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BgCard,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = CyanAccent)
                    Text("Limpa Galeria estilo Tinder", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text(
                    text = "Liberado: ${StorageCleanerEngine.formatBytes(state.totalBytesFreedSession)}",
                    color = EmeraldPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Text(
                text = "Deslize para a ESQUERDA para enviar à lixeira ou para a DIREITA para manter.",
                color = TextSecondary,
                fontSize = 12.sp,
            )

            if (!state.permissions.hasMediaRead) {
                Button(
                    onClick = onRequestMediaPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color(0xFF042F2E)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Liberar Acesso a Fotos e Vídeos", fontWeight = FontWeight.Bold)
                }
                return@Column
            }

            // Checkbox para perguntar apenas 1 única vez por sessão (exclusão em lote para a lixeira)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BgCardElevated,
                border = BorderStroke(
                    1.dp,
                    if (state.batchTrashSinglePrompt) EmeraldPrimary.copy(alpha = 0.4f) else BorderSubtle,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Checkbox(
                        checked = state.batchTrashSinglePrompt,
                        onCheckedChange = onToggleBatchTrashSinglePrompt,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Perguntar uma única vez por sessão (em lote)",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (state.batchTrashSinglePrompt) {
                                "Deslize várias fotos sem interrupção e confirme todas juntas no final."
                            } else {
                                "Modo imediato: o Android pede confirmação a cada item excluído."
                            },
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                        )
                    }
                }
            }

            // Barra de confirmação em lote quando há itens na fila da lixeira
            if (queuedItems.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CrimsonAlert.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${queuedItems.size} item(ns) na fila da lixeira",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                            Text(
                                text = StorageCleanerEngine.formatBytes(queuedBytes),
                                color = AmberWarn,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onUndoLastQueuedTrash,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Desfazer", fontSize = 12.sp)
                            }
                            Button(
                                onClick = onConfirmBatchTrash,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonAlert,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = "Mover ${queuedItems.size} p/ Lixeira",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GalleryFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.selectedGalleryFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label, fontSize = 11.sp) },
                    )
                }
            }

            val currentItem = state.galleryItems.firstOrNull()
            if (state.isCleanerBusy) {
                Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = EmeraldPrimary)
                }
            } else if (currentItem == null) {
                Text(
                    text = if (queuedItems.isNotEmpty()) {
                        "Revisão concluída! Toque em 'Mover ${queuedItems.size} p/ Lixeira' acima para confirmar todos de uma única vez."
                    } else {
                        "Nenhum item restante neste filtro! Toque em outro filtro ou recarregue."
                    },
                    color = EmeraldPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                OutlinedButton(onClick = { onSelectFilter(state.selectedGalleryFilter) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Recarregar Galeria")
                }
            } else {
                SwipeableGalleryCard(
                    item = currentItem,
                    remainingCount = state.galleryItems.size,
                    onTrash = { onTrash(currentItem) },
                    onKeep = { onKeep(currentItem) },
                )
            }
        }
    }
}

@Composable
private fun SwipeableGalleryCard(
    item: GalleryMediaItem,
    remainingCount: Int,
    onTrash: () -> Unit,
    onKeep: () -> Unit,
) {
    val context = LocalContext.current
    var dragOffsetX by remember(item.id) { mutableFloatStateOf(0f) }
    val animatedX by animateFloatAsState(targetValue = dragOffsetX, label = "gallerySwipe")

    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = item.uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(item.uri, Size(640, 640), null)
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Thumbnails.getThumbnail(
                        context.contentResolver,
                        item.id,
                        MediaStore.Images.Thumbnails.MINI_KIND,
                        null,
                    )
                }
            }.getOrNull()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCardElevated,
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(animatedX.roundToInt(), 0) }
                .graphicsLayer { rotationZ = (animatedX / 45f).coerceIn(-12f, 12f) }
                .pointerInput(item.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                dragOffsetX < -160f -> onTrash()
                                dragOffsetX > 160f -> onKeep()
                            }
                            dragOffsetX = 0f
                        },
                        onDragCancel = { dragOffsetX = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragOffsetX += dragAmount },
                    )
                },
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .background(Color(0xFF0F172A)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = bitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    if (dragOffsetX < -50f) {
                        Surface(
                            color = CrimsonAlert.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                        ) {
                            Text("LIXEIRA", color = Color.White, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    } else if (dragOffsetX > 50f) {
                        Surface(
                            color = EmeraldPrimary.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                        ) {
                            Text("MANTER", color = Color(0xFF042F2E), fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                }
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.displayName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${if (item.isVideo) "Video" else "Foto"} • ${StorageCleanerEngine.formatBytes(item.sizeBytes)} • Restam $remainingCount",
                        color = CyanAccent,
                        fontSize = 12.sp,
                    )
                    if (item.relativePath.isNotBlank()) {
                        Text(item.relativePath, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onTrash,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Lixeira", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onKeep,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color(0xFF042F2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Manter", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AppsTinderTabContent(
    state: CadeUiState,
    onOpenUsageAccessSettings: () -> Unit,
    onReload: () -> Unit,
    onUninstall: (String) -> Unit,
    onKeep: (String) -> Unit,
    onOpenLauncherSettings: (String) -> Unit,
    onGoToHomeScreen: () -> Unit,
) {
    val context = LocalContext.current
    val launcherGuide = remember { StorageCleanerEngine.detectActiveLauncher(context) }

    // 0 = Seguros, 1 = Todos, 2 = Atenção / Essenciais
    var selectedFilter by remember { mutableIntStateOf(0) }
    var confirmSensitiveApp by remember { mutableStateOf<InstalledAppItem?>(null) }
    var showRealignDialog by remember { mutableStateOf(false) }
    var uninstalledCountSession by remember { mutableIntStateOf(0) }

    val triggerUninstall: (String) -> Unit = { pkg ->
        uninstalledCountSession += 1
        onUninstall(pkg)
    }

    if (showRealignDialog) {
        AlertDialog(
            onDismissRequest = { showRealignDialog = false },
            containerColor = BgCard,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = launcherGuide.tipTitle,
                        color = CyanAccent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = "Launcher detectado: ${launcherGuide.launcherName}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    launcherGuide.steps.forEachIndexed { idx, step ->
                        Text(
                            text = "${idx + 1}. $step",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = BgCardElevated,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Por segurança do Android, apenas o Launcher do aparelho pode mover ícones da Tela Inicial.",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRealignDialog = false
                        onOpenLauncherSettings(launcherGuide.launcherPackage)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanAccent,
                        contentColor = Color(0xFF042F2E),
                    ),
                ) {
                    Text("Abrir Configurações do Launcher", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRealignDialog = false
                        onGoToHomeScreen()
                    },
                ) {
                    Icon(Icons.Default.Home, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Ir para Tela Inicial", color = EmeraldPrimary, fontSize = 12.sp)
                }
            },
        )
    }

    val safeApps = state.unusedApps.filter { it.recommendation == AppUninstallRecommendation.SAFE }
    val sensitiveApps = state.unusedApps.filter { it.recommendation != AppUninstallRecommendation.SAFE }
    val filteredApps = when (selectedFilter) {
        0 -> safeApps
        2 -> sensitiveApps
        else -> state.unusedApps
    }

    val pendingDialogApp = confirmSensitiveApp
    if (pendingDialogApp != null) {
        val isBlocked = pendingDialogApp.recommendation == AppUninstallRecommendation.DO_NOT_UNINSTALL
        AlertDialog(
            onDismissRequest = { confirmSensitiveApp = null },
            containerColor = BgCard,
            title = {
                Text(
                    text = if (isBlocked) "Não recomendamos desinstalar" else "Atenção antes de desinstalar",
                    color = if (isBlocked) CrimsonAlert else AmberWarn,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = pendingDialogApp.appName,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    Text(
                        text = pendingDialogApp.recommendationReason,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmSensitiveApp = null
                        onKeep(pendingDialogApp.packageName)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color(0xFF042F2E),
                    ),
                ) {
                    Text("Manter App", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val pkg = pendingDialogApp.packageName
                        confirmSensitiveApp = null
                        triggerUninstall(pkg)
                    },
                ) {
                    Text("Desinstalar mesmo assim", color = CrimsonAlert, fontSize = 12.sp)
                }
            },
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BgCard,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Apps, contentDescription = null, tint = AmberWarn)
                    Text("Desinstalador estilo Tinder", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                OutlinedButton(onClick = onReload, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }

            Text(
                text = "Cada app recebe uma análise automática para evitar remover apps essenciais, bancos ou autenticadores 2FA.",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )

            // Filtros por nível de recomendação
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedFilter == 0,
                    onClick = { selectedFilter = 0 },
                    label = { Text("Seguros (${safeApps.size})", fontSize = 11.sp) },
                )
                FilterChip(
                    selected = selectedFilter == 1,
                    onClick = { selectedFilter = 1 },
                    label = { Text("Todos (${state.unusedApps.size})", fontSize = 11.sp) },
                )
                FilterChip(
                    selected = selectedFilter == 2,
                    onClick = { selectedFilter = 2 },
                    label = { Text("Atenção / Essenciais (${sensitiveApps.size})", fontSize = 11.sp) },
                )
            }

            if (!state.permissions.hasUsageStats) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmberWarn.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Libere Acesso de Uso para ordenar automaticamente pelos apps há mais meses sem abrir.",
                            color = TextPrimary,
                            fontSize = 12.sp,
                        )
                        OutlinedButton(onClick = onOpenUsageAccessSettings, modifier = Modifier.fillMaxWidth()) {
                            Text("Liberar Acesso de Uso")
                        }
                    }
                }
            }

            val topApp = filteredApps.firstOrNull()
            if (state.isCleanerBusy) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = EmeraldPrimary)
                }
            } else if (topApp == null) {
                Text(
                    text = if (selectedFilter == 0 && sensitiveApps.isNotEmpty()) {
                        "Nenhum app 100% dispensável restante! Os ${sensitiveApps.size} app(s) restante(s) são essenciais ou requerem atenção."
                    } else {
                        "Todos os apps desta fila foram revisados!"
                    },
                    color = EmeraldPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                val recColor = when (topApp.recommendation) {
                    AppUninstallRecommendation.SAFE -> EmeraldPrimary
                    AppUninstallRecommendation.CAUTION -> AmberWarn
                    AppUninstallRecommendation.DO_NOT_UNINSTALL -> CrimsonAlert
                }
                val recIcon = when (topApp.recommendation) {
                    AppUninstallRecommendation.SAFE -> Icons.Default.CheckCircle
                    AppUninstallRecommendation.CAUTION -> Icons.Default.Warning
                    AppUninstallRecommendation.DO_NOT_UNINSTALL -> Icons.Default.Security
                }
                val requestUninstall: () -> Unit = {
                    if (topApp.recommendation == AppUninstallRecommendation.SAFE) {
                        triggerUninstall(topApp.packageName)
                    } else {
                        confirmSensitiveApp = topApp
                    }
                }

                var dragX by remember(topApp.packageName) { mutableFloatStateOf(0f) }
                val animX by animateFloatAsState(targetValue = dragX, label = "appSwipe")

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = BgCardElevated,
                    border = BorderStroke(1.dp, recColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(animX.roundToInt(), 0) }
                        .graphicsLayer { rotationZ = (animX / 45f).coerceIn(-10f, 10f) }
                        .pointerInput(topApp.packageName) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    when {
                                        dragX < -150f -> requestUninstall()
                                        dragX > 150f -> onKeep(topApp.packageName)
                                    }
                                    dragX = 0f
                                },
                                onDragCancel = { dragX = 0f },
                                onHorizontalDrag = { _, d -> dragX += d },
                            )
                        },
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Selo de recomendação de segurança
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = recColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, recColor.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(recIcon, contentDescription = null, tint = recColor, modifier = Modifier.size(14.dp))
                                Text(
                                    text = topApp.recommendation.badge,
                                    color = recColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }

                        Text(topApp.appName, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text(topApp.packageName, color = TextSecondary, fontSize = 11.sp)

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = recColor.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = topApp.recommendationReason,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }

                        val usageBadge = when {
                            !state.permissions.hasUsageStats -> "Tempo sem uso: ative Acesso de Uso"
                            topApp.daysSinceLastUse >= 900 -> "Não aberto nos últimos 6 meses"
                            topApp.daysSinceLastUse == 0 -> "Aberto hoje"
                            else -> "Sem abrir há ${topApp.daysSinceLastUse} dia(s)"
                        }
                        Text(
                            text = "$usageBadge • APK: ${StorageCleanerEngine.formatBytes(topApp.apkSizeBytes)}",
                            color = CyanAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text("Fila restante neste filtro: ${filteredApps.size} app(s)", color = TextSecondary, fontSize = 11.sp)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (topApp.recommendation == AppUninstallRecommendation.DO_NOT_UNINSTALL) {
                        OutlinedButton(
                            onClick = requestUninstall,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Remover...", color = CrimsonAlert, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = requestUninstall,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (topApp.recommendation == AppUninstallRecommendation.CAUTION) AmberWarn else CrimsonAlert,
                                contentColor = if (topApp.recommendation == AppUninstallRecommendation.CAUTION) Color(0xFF2B1902) else Color.White,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Desinstalar", fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = { onKeep(topApp.packageName) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color(0xFF042F2E)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Manter", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Botão dedicado para realinhar ícones / fechar buracos deixados na Tela Inicial
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (uninstalledCountSession > 0) CyanAccent.copy(alpha = 0.14f) else BgCardElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (uninstalledCountSession > 0) CyanAccent.copy(alpha = 0.5f) else BorderSubtle,
                ),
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
                        imageVector = Icons.Default.GridView,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (uninstalledCountSession > 0) {
                                "Realinhar Tela Inicial ($uninstalledCountSession removido(s))"
                            } else {
                                "Realinhar Ícones da Tela Inicial"
                            },
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Feche espaços vazios deixados por apps desinstalados (${launcherGuide.launcherName}).",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    TextButton(onClick = { showRealignDialog = true }) {
                        Text("Organizar", color = CyanAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeepFilesTabContent(
    state: CadeUiState,
    onOpenAllFilesSettings: () -> Unit,
    onScan: () -> Unit,
    onDeleteSelected: (List<String>) -> Unit,
) {
    val selectedPaths = remember { mutableStateListOf<String>() }
    LaunchedEffect(state.deadFiles) {
        selectedPaths.clear()
        selectedPaths.addAll(state.deadFiles.map { it.path })
    }

    Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.FolderDelete, contentDescription = null, tint = EmeraldPrimary)
                Text("Limpeza Profunda de Arquivos Mortos", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text(
                text = "Encontra APKs antigos em Download, arquivos duplicados, pastas vazias e midias enviadas/backups antigos do WhatsApp.",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )

            if (!state.permissions.hasAllFilesAccess) {
                Button(
                    onClick = onOpenAllFilesSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color(0xFF042F2E)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Liberar Acesso a Todos os Arquivos", fontWeight = FontWeight.Bold)
                }
                return@Column
            }

            OutlinedButton(
                onClick = onScan,
                enabled = !state.isCleanerBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (state.isCleanerBusy) "Varrendo armazenamento..." else "Fazer Varredura Profunda")
            }

            if (state.deadFiles.isEmpty()) {
                Text(
                    text = "Nenhum arquivo morto encontrado ainda. Toque em Fazer Varredura Profunda.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            } else {
                val selectedBytes = state.deadFiles.filter { it.path in selectedPaths }.sumOf { it.sizeBytes }
                Button(
                    onClick = { onDeleteSelected(selectedPaths.toList()) },
                    enabled = selectedPaths.isNotEmpty() && !state.isCleanerBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Limpar ${selectedPaths.size} item(ns) (${StorageCleanerEngine.formatBytes(selectedBytes)})", fontWeight = FontWeight.Bold)
                }

                state.deadFiles.take(40).forEach { item ->
                    val checked = item.path in selectedPaths
                    Surface(shape = RoundedCornerShape(12.dp), color = BgCardElevated, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) selectedPaths.add(item.path) else selectedPaths.remove(item.path)
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.category.label} • ${StorageCleanerEngine.formatBytes(item.sizeBytes)}", color = TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkScannerTabContent(
    state: CadeUiState,
    linkText: String,
    onLinkTextChange: (String) -> Unit,
    onAnalyze: () -> Unit,
) {
    Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Security, contentDescription = null, tint = CyanAccent)
                Text("Detector de Links Suspeitos / Golpes", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text(
                text = "Cole uma mensagem ou link recebido no WhatsApp/SMS — ou use Compartilhar > CadeMeuCelular — para verificar golpes de Pix, bancos falsos, Gov.br e APKs maliciosos.",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )

            OutlinedTextField(
                value = linkText,
                onValueChange = onLinkTextChange,
                label = { Text("Cole o link ou mensagem suspeita") },
                placeholder = { Text("Ex: https://correios-taxa-pix.xyz/pagar") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = onAnalyze,
                enabled = linkText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color(0xFF042F2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Analisar Link Agora", fontWeight = FontWeight.Bold)
            }

            val res = state.lastLinkScan
            if (res != null) {
                val color = when (res.riskLevel) {
                    LinkRiskLevel.SAFE -> EmeraldPrimary
                    LinkRiskLevel.CAUTION -> AmberWarn
                    LinkRiskLevel.DANGER -> CrimsonAlert
                }
                Surface(shape = RoundedCornerShape(14.dp), color = color.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = if (res.riskLevel == LinkRiskLevel.SAFE) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = color,
                            )
                            Text("${res.riskLevel.label} (Risco: ${res.riskScore}/100)", color = color, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        }
                        if (res.host.isNotBlank()) {
                            Text("Dominio real: ${res.host}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        res.reasons.forEach { r ->
                            Text("• $r", color = TextPrimary, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmsCleanerTabContent(
    state: CadeUiState,
    onRequestReadSmsPermission: () -> Unit,
    onRequestDefaultSmsRole: () -> Unit,
    onRestoreDefaultSmsApp: () -> Unit,
    onScan: () -> Unit,
    onDeleteSelected: (List<Long>) -> Unit,
    onOpenSmsThread: (String) -> Unit,
) {
    val scan = state.smsScan
    var selectedCategory by remember { mutableStateOf<SmsJunkCategory?>(null) } // null = Recomendados
    var showAll by remember { mutableStateOf(false) }

    val filteredItems = remember(scan.items, selectedCategory, showAll) {
        when {
            selectedCategory != null -> scan.items.filter { it.category == selectedCategory }
            showAll -> scan.items
            else -> scan.items.filter { it.isRecommendedDelete }
        }
    }

    val selectedIds = remember(scan.scannedAtMs) {
        mutableStateListOf<Long>().apply {
            addAll(scan.items.filter { it.isRecommendedDelete }.map { it.id })
        }
    }

    val fmt = remember { SimpleDateFormat("dd/MM/yy HH:mm", Locale("pt", "BR")) }

    Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Sms, contentDescription = null, tint = CyanAccent)
                    Text("Limpador de Mensagens SMS", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                if (state.totalSmsDeletedSession > 0) {
                    Text(
                        text = "-${state.totalSmsDeletedSession} SMS",
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                    )
                }
            }

            Text(
                text = "Detecta automaticamente códigos OTP vencidos (>24h), promoções/operadoras, links suspeitos de golpe, remetentes curtos e SMS antigos (>90 dias) para limpar sua caixa em lote.",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )

            if (!state.permissions.hasReadSms) {
                Button(
                    onClick = onRequestReadSmsPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color(0xFF042F2E)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Liberar Leitura de SMS", fontWeight = FontWeight.Bold)
                }
                return@Column
            }

            // Status do papel temporario de SMS (exigido pelo Android para apagar SMS em lote)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (state.permissions.isDefaultSmsApp) EmeraldPrimary.copy(alpha = 0.16f) else AmberWarn.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.permissions.isDefaultSmsApp) {
                        Text(
                            text = "Exclusão direta ativada (SMS temporário)",
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = "Você já pode apagar os SMS selecionados em 1 toque. Ao terminar a limpeza, restaure seu app de Mensagens padrão.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                        OutlinedButton(
                            onClick = onRestoreDefaultSmsApp,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Restaurar App de SMS Padrão", color = CyanAccent, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Text(
                            text = "Para apagar SMS direto por aqui:",
                            color = AmberWarn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = "O Android só libera exclusão de SMS para o app de SMS padrão. Ative temporariamente, limpe tudo em 1 toque e depois restaure o Google Mensagens.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                        Button(
                            onClick = onRequestDefaultSmsRole,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberWarn, contentColor = Color(0xFF1F1300)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Ativar Exclusão Direta (SMS Temporário)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onScan,
                    enabled = !state.isCleanerBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color(0xFF042F2E)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (state.isCleanerBusy) "Analisando..." else "Analisar SMS", fontWeight = FontWeight.Bold)
                }
                if (selectedIds.isNotEmpty()) {
                    Button(
                        onClick = { onDeleteSelected(selectedIds.toList()) },
                        enabled = !state.isCleanerBusy && state.permissions.isDefaultSmsApp,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Excluir (${selectedIds.size})", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (scan.totalScanned > 0) {
                Text(
                    text = "${scan.totalScanned} SMS lidos • ${scan.recommendedDeleteCount} dispensáveis (OTP: ${scan.otpCount} • Spam: ${scan.promoCount} • Golpe: ${scan.phishingCount} • Auto: ${scan.shortcodeOldCount} • Antigos: ${scan.oldCount})",
                    color = CyanAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                // Filtros por categoria
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedCategory == null && !showAll,
                        onClick = {
                            selectedCategory = null
                            showAll = false
                        },
                        label = { Text("Dispensáveis (${scan.recommendedDeleteCount})", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = selectedCategory == SmsJunkCategory.OTP_OLD,
                        onClick = { selectedCategory = SmsJunkCategory.OTP_OLD },
                        label = { Text("OTP (${scan.otpCount})", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = selectedCategory == SmsJunkCategory.PROMO_SPAM,
                        onClick = { selectedCategory = SmsJunkCategory.PROMO_SPAM },
                        label = { Text("Spam (${scan.promoCount})", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = selectedCategory == SmsJunkCategory.PHISHING,
                        onClick = { selectedCategory = SmsJunkCategory.PHISHING },
                        label = { Text("Golpe (${scan.phishingCount})", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = selectedCategory == SmsJunkCategory.OLD_MESSAGES,
                        onClick = { selectedCategory = SmsJunkCategory.OLD_MESSAGES },
                        label = { Text("Antigos (${scan.oldCount})", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = selectedCategory == null && showAll,
                        onClick = {
                            selectedCategory = null
                            showAll = true
                        },
                        label = { Text("Todos (${scan.totalScanned})", fontSize = 11.sp) },
                    )
                }

                // Selecionar / Desmarcar todos do filtro atual
                if (filteredItems.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                filteredItems.forEach { if (it.id !in selectedIds) selectedIds.add(it.id) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Marcar filtro (${filteredItems.size})", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { selectedIds.clear() },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Desmarcar todos", fontSize = 11.sp)
                        }
                    }
                }

                if (filteredItems.isEmpty()) {
                    Text(
                        text = "Nenhuma mensagem nesta categoria — sua caixa de SMS está limpa!",
                        color = EmeraldPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    filteredItems.take(60).forEach { item ->
                        val checked = item.id in selectedIds
                        val badgeColor = when (item.category) {
                            SmsJunkCategory.PHISHING -> CrimsonAlert
                            SmsJunkCategory.PROMO_SPAM -> AmberWarn
                            SmsJunkCategory.OTP_OLD -> CyanAccent
                            SmsJunkCategory.SHORTCODE_OLD, SmsJunkCategory.OLD_MESSAGES -> TextSecondary
                            SmsJunkCategory.OTHER -> EmeraldPrimary
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BgCardElevated,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) {
                                            if (item.id !in selectedIds) selectedIds.add(item.id)
                                        } else {
                                            selectedIds.remove(item.id)
                                        }
                                    },
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.address,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.size(6.dp))
                                        Text(
                                            text = "${item.category.badge} • ${fmt.format(Date(item.dateMs))}",
                                            color = badgeColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        text = item.body.replace("\n", " ").trim(),
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.reason,
                                            color = badgeColor.copy(alpha = 0.9f),
                                            fontSize = 10.sp,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!state.permissions.isDefaultSmsApp) {
                                            androidx.compose.material3.TextButton(
                                                onClick = { onOpenSmsThread(item.address) },
                                            ) {
                                                Text("Abrir", color = CyanAccent, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (filteredItems.size > 60) {
                        Text(
                            text = "Mostrando as 60 primeiras de ${filteredItems.size} mensagens filtradas (o botão Excluir remove todas as marcadas).",
                            color = TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProToolsLockedView(
    state: CadeUiState,
    sharedLinkText: String,
    onOpenSubscription: () -> Unit,
) {
    val cfg = state.appConfig
    val ptBr = Locale("pt", "BR")
    val pass24hStr = String.format(ptBr, "R$ %.2f", cfg.pass24hPriceBrl)
    val annualStr = String.format(ptBr, "R$ %.2f/ano", cfg.annualPriceBrl)
    val isTrial = state.access.isTrial

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero card PRO bloqueado
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, ProGold.copy(alpha = 0.42f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(ProGold.copy(alpha = 0.18f), BgCard),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ProGold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ProGold.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = ProGold, modifier = Modifier.size(13.dp))
                        Text(
                            text = if (isTrial) {
                                "PERÍODO DE TESTE • APENAS ENCONTRAR CELULAR"
                            } else {
                                "LICENÇA EXPIRADA • RECURSOS PRO"
                            },
                            color = ProGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ProGold.copy(alpha = 0.16f),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.WorkspacePremium,
                                contentDescription = null,
                                tint = ProGold,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Suíte PRO de Limpeza & Saúde",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = if (isTrial) {
                                "Restam ${state.access.daysRemaining} dia(s) do teste grátis para Encontrar Celular."
                            } else {
                                "Ative um plano Pix para desbloquear todas as ferramentas."
                            },
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }

                Text(
                    text = if (isTrial) {
                        "Durante os ${cfg.trialDays} dias de teste grátis, você pode usar à vontade toda a função Encontrar Celular (Painel Web, Sirene máxima no silencioso, GPS, Modo Perdido, SMS Offline, WhatsApp, Palmas e Cofre B.O.). Para liberar as 6 ferramentas de limpeza, saúde e anti-golpe abaixo, ative qualquer plano Pix:"
                    } else {
                        "Ative qualquer plano Pix para liberar imediatamente tanto a proteção Encontrar Celular quanto as 6 ferramentas PRO de limpeza, saúde e anti-golpe:"
                    },
                    color = TextPrimary.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )

                if (sharedLinkText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CyanAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Link recebido para verificação Anti-Golpe: \"$sharedLinkText\". Ative um plano Pix para analisar links suspeitos instantaneamente.",
                            color = CyanAccent,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }

        // Grade 2 colunas das 6 ferramentas PRO bloqueadas
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProFeatureLockTile(
                    icon = Icons.Default.HealthAndSafety,
                    accent = EmeraldPrimary,
                    title = "Raio-X da Saúde",
                    subtitle = "Nota 0–100, RAM, temperatura e alertas 80%/100%",
                    modifier = Modifier.weight(1f),
                )
                ProFeatureLockTile(
                    icon = Icons.Default.PhotoLibrary,
                    accent = CyanAccent,
                    title = "Limpa Galeria",
                    subtitle = "Fotos e vídeos pesados estilo Tinder",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProFeatureLockTile(
                    icon = Icons.Default.Apps,
                    accent = AmberWarn,
                    title = "Apps Esquecidos",
                    subtitle = "Remova apps sem uso há meses",
                    modifier = Modifier.weight(1f),
                )
                ProFeatureLockTile(
                    icon = Icons.Default.FolderDelete,
                    accent = CyanAccent,
                    title = "Arquivos Mortos",
                    subtitle = "APKs antigos, downloads e pastas vazias",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProFeatureLockTile(
                    icon = Icons.Default.Sms,
                    accent = EmeraldPrimary,
                    title = "Limpar SMS Spam",
                    subtitle = "Códigos OTP expirados, promos e golpes",
                    modifier = Modifier.weight(1f),
                )
                ProFeatureLockTile(
                    icon = Icons.Default.Security,
                    accent = CrimsonAlert,
                    title = "Anti-Golpe Links",
                    subtitle = "Analisa links falsos antes de clicar",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Destaque Ação Única 24h + CTA principal
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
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
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Quer só fazer uma faxina hoje?",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
                Text(
                    text = "Com a Ação Única de $pass24hStr você libera TODAS as 6 ferramentas PRO por 24 horas sem assinatura — ou assine o plano Individual por $annualStr.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Button(
                    onClick = onOpenSubscription,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color(0xFF042F2E),
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Icon(Icons.Default.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Ver Planos Pix e Desbloquear", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ProFeatureLockTile(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = BgCard,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Recurso PRO",
                    tint = ProGold.copy(alpha = 0.85f),
                    modifier = Modifier.size(15.dp),
                )
            }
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
                lineHeight = 15.sp,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

