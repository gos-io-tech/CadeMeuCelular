package com.gos.cademeucelular.ui.screens

import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderDelete
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.data.DeviceHealthAnalyzer
import com.gos.cademeucelular.data.GalleryFilter
import com.gos.cademeucelular.data.GalleryMediaItem
import com.gos.cademeucelular.data.LinkRiskLevel
import com.gos.cademeucelular.data.SmsJunkCategory
import com.gos.cademeucelular.data.StorageCleanerEngine
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgCardElevated
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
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
    onRefreshHealth: () -> Unit,
    onUpdateBatteryAlerts: (targetPercent: Int, overheatEnabled: Boolean) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onLoadGallery: (GalleryFilter) -> Unit,
    onTrashGalleryItem: (GalleryMediaItem) -> Unit,
    onKeepGalleryItem: (GalleryMediaItem) -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onLoadUnusedApps: () -> Unit,
    onUninstallApp: (String) -> Unit,
    onKeepApp: (String) -> Unit,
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
    var activeSubTab by remember(initialSubTab) { mutableStateOf(initialSubTab) }
    var linkText by remember(initialLinkText) { mutableStateOf(initialLinkText) }

    LaunchedEffect(initialLinkText) {
        if (initialLinkText.isNotBlank()) {
            activeSubTab = CleanerSubTab.LINKS
            linkText = initialLinkText
            onAnalyzeLink(initialLinkText)
        }
    }

    LaunchedEffect(activeSubTab) {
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
                    onTrash = onTrashGalleryItem,
                    onKeep = onKeepGalleryItem,
                )
                CleanerSubTab.APPS -> AppsTinderTabContent(
                    state = state,
                    onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                    onReload = onLoadUnusedApps,
                    onUninstall = onUninstallApp,
                    onKeep = onKeepApp,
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
    onTrash: (GalleryMediaItem) -> Unit,
    onKeep: (GalleryMediaItem) -> Unit,
) {
    Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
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
                text = "Deslize para a ESQUERDA para enviar a lixeira ou para a DIREITA para manter.",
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
                    Text("Liberar Acesso a Fotos e Videos", fontWeight = FontWeight.Bold)
                }
                return@Column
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
                    text = "Nenhum item restante neste filtro! Toque em outro filtro ou recarregue.",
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
) {
    Surface(shape = RoundedCornerShape(18.dp), color = BgCard, modifier = Modifier.fillMaxWidth()) {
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

            if (!state.permissions.hasUsageStats) {
                Surface(shape = RoundedCornerShape(12.dp), color = AmberWarn.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Libere Acesso de Uso para ordenar automaticamente pelos apps ha mais meses sem abrir.",
                            color = TextPrimary,
                            fontSize = 12.sp,
                        )
                        OutlinedButton(onClick = onOpenUsageAccessSettings, modifier = Modifier.fillMaxWidth()) {
                            Text("Liberar Acesso de Uso")
                        }
                    }
                }
            }

            val topApp = state.unusedApps.firstOrNull()
            if (state.isCleanerBusy) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = EmeraldPrimary)
                }
            } else if (topApp == null) {
                Text("Todos os apps da fila foram revisados!", color = EmeraldPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            } else {
                var dragX by remember(topApp.packageName) { mutableFloatStateOf(0f) }
                val animX by animateFloatAsState(targetValue = dragX, label = "appSwipe")

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = BgCardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(animX.roundToInt(), 0) }
                        .graphicsLayer { rotationZ = (animX / 45f).coerceIn(-10f, 10f) }
                        .pointerInput(topApp.packageName) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    when {
                                        dragX < -150f -> onUninstall(topApp.packageName)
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
                        Text(topApp.appName, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text(topApp.packageName, color = TextSecondary, fontSize = 11.sp)
                        val usageBadge = when {
                            !state.permissions.hasUsageStats -> "Tempo sem uso: ative Acesso de Uso"
                            topApp.daysSinceLastUse >= 900 -> "Nao aberto nos ultimos 6 meses"
                            topApp.daysSinceLastUse == 0 -> "Aberto hoje"
                            else -> "Sem abrir ha ${topApp.daysSinceLastUse} dia(s)"
                        }
                        Text(
                            text = "$usageBadge • APK: ${StorageCleanerEngine.formatBytes(topApp.apkSizeBytes)}",
                            color = AmberWarn,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text("Fila restante: ${state.unusedApps.size} app(s)", color = TextSecondary, fontSize = 11.sp)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onUninstall(topApp.packageName) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Desinstalar", fontWeight = FontWeight.Bold)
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
