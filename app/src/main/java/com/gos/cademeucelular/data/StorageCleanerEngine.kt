package com.gos.cademeucelular.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class GalleryFilter(val label: String) {
    ALL("Tudo"),
    SCREENSHOTS("Prints"),
    WHATSAPP("WhatsApp"),
    HEAVY_VIDEOS("Videos +10MB"),
}

data class GalleryMediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val isVideo: Boolean,
)

enum class AppUninstallRecommendation(
    val badge: String,
    val sortPriority: Int,
) {
    SAFE("Seguro para desinstalar", 0),
    CAUTION("Avalie antes de remover", 1),
    DO_NOT_UNINSTALL("Não recomendado remover", 2),
}

data class InstalledAppItem(
    val packageName: String,
    val appName: String,
    val apkSizeBytes: Long,
    val lastUsedMs: Long,
    val daysSinceLastUse: Int,
    val isSystemApp: Boolean = false,
    val recommendation: AppUninstallRecommendation = AppUninstallRecommendation.SAFE,
    val recommendationReason: String = "",
)

data class LauncherGuideInfo(
    val launcherName: String,
    val launcherPackage: String,
    val tipTitle: String,
    val steps: List<String>,
)

enum class DeadFileCategory(val label: String) {
    OLD_APK("APKs antigos"),
    WHATSAPP_JUNK("WhatsApp Sent / Backups"),
    DUPLICATE("Arquivos duplicados"),
    EMPTY_FOLDER("Pastas vazias"),
}

data class DeadFileItem(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val category: DeadFileCategory,
)

/**
 * Motor unificado de limpeza (Galeria estilo Tinder, Desinstalador de Apps estilo Tinder e Limpeza Profunda).
 */
object StorageCleanerEngine {

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun createAllFilesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }

    suspend fun loadGalleryItems(
        context: Context,
        filter: GalleryFilter,
        limit: Int = 80,
    ): List<GalleryMediaItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<GalleryMediaItem>()
        if (filter != GalleryFilter.HEAVY_VIDEOS) {
            result += queryMediaCollection(context, isVideo = false, filter = filter, limit = limit)
        }
        result += queryMediaCollection(context, isVideo = true, filter = filter, limit = limit)

        when (filter) {
            GalleryFilter.HEAVY_VIDEOS -> result.sortedByDescending { it.sizeBytes }
            else -> result.sortedByDescending { it.dateAddedSec }
        }.take(limit)
    }

    private fun queryMediaCollection(
        context: Context,
        isVideo: Boolean,
        filter: GalleryFilter,
        limit: Int,
    ): List<GalleryMediaItem> {
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            @Suppress("DEPRECATION")
            MediaStore.MediaColumns.DATA
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            pathCol,
        )
        val sortOrder = if (filter == GalleryFilter.HEAVY_VIDEOS) {
            "${MediaStore.MediaColumns.SIZE} DESC"
        } else {
            "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        }

        val items = mutableListOf<GalleryMediaItem>()
        runCatching {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val pathIdx = cursor.getColumnIndex(pathCol)

                while (cursor.moveToNext() && items.size < limit) {
                    val id = cursor.getLong(idIdx)
                    val name = cursor.getString(nameIdx).orEmpty()
                    val size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    val dateAdded = cursor.getLong(dateIdx)
                    val relPath = if (pathIdx >= 0) cursor.getString(pathIdx).orEmpty() else ""
                    val haystack = "$relPath $name".lowercase(Locale.ROOT)

                    val matches = when (filter) {
                        GalleryFilter.ALL -> size > 0L
                        GalleryFilter.SCREENSHOTS -> haystack.contains("screenshot") || haystack.contains("captura")
                        GalleryFilter.WHATSAPP -> haystack.contains("whatsapp")
                        GalleryFilter.HEAVY_VIDEOS -> isVideo && size >= 10L * 1024L * 1024L
                    }
                    if (!matches) continue

                    items += GalleryMediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        displayName = name.ifBlank { if (isVideo) "Video" else "Foto" },
                        relativePath = relPath,
                        sizeBytes = size,
                        dateAddedSec = dateAdded,
                        isVideo = isVideo,
                    )
                }
            }
        }
        return items
    }

    fun createTrashIntentSender(context: Context, uris: List<Uri>): IntentSender? {
        if (uris.isEmpty()) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { MediaStore.createTrashRequest(context.contentResolver, uris, true).intentSender }.getOrNull()
        } else {
            null
        }
    }

    fun deleteLegacyMedia(context: Context, uri: Uri): Boolean {
        return runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
    }

    private val criticalSystemPrefixes = listOf(
        "com.android.",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.webview",
        "com.google.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.google.android.dialer",
        "com.google.android.contacts",
        "com.google.android.apps.messaging",
        "com.google.android.inputmethod",
        "com.google.android.deskclock",
        "com.google.android.calendar",
        "com.google.android.setupwizard",
        "com.sec.android.",
        "com.samsung.android.incallui",
        "com.samsung.android.messaging",
        "com.samsung.android.dialer",
        "com.samsung.android.contacts",
        "com.samsung.android.honeyboard",
        "com.miui.",
        "com.xiaomi.account",
        "com.motorola.camera",
        "com.touchtype.swiftkey",
    )

    private val auth2faKeywords = listOf(
        "authenticator",
        "authy",
        "bitwarden",
        "1password",
        "onepassword",
        "keepass",
        "lastpass",
        "dashlane",
        "nordpass",
        "protonpass",
        "duo.mobile",
        "okta.verify",
        "yubico",
        "aegis",
    )

    private val securityAppKeywords = listOf(
        "cademeucelular",
        "findmydevice",
        "findmymobile",
        "google.android.apps.adm",
        "kaspersky",
        "bitdefender",
        "eset",
        "norton",
        "avast",
        "malwarebytes",
        "cerberus",
    )

    private val bankAndGovKeywords = listOf(
        "gov.br",
        "govbr",
        "serpro",
        "nubank",
        "nu.production",
        "itau",
        "bradesco",
        "santander",
        "bb.android",
        "bancodobrasil",
        "caixa",
        "bancointer",
        "intermedium",
        "c6bank",
        "picpay",
        "mercadopago",
        "pagseguro",
        "pagbank",
        "sicredi",
        "sicoob",
        "btgpactual",
        "xp.investimentos",
        "stone",
        "neon",
        "banrisul",
        "safra",
        "serasa",
        "fgts",
        "meu_inss",
        "meuinss",
        "detran",
        "carteiradigital",
        "receitafederal",
        "etitulo",
        "conectesus",
        "meusus",
        "walletnf",
        "google.android.apps.walletnfcrel",
        "paypal",
    )

    private val communicationAndCloudKeywords = listOf(
        "whatsapp",
        "telegram",
        "signal",
        "google.android.gm",
        "outlook",
        "protonmail",
        "yahoo.mobile.client.android.mail",
        "google.android.apps.docs",
        "google.android.apps.photos",
        "onedrive",
        "dropbox",
        "mega.privacy",
        "microsoft.teams",
        "zoom.us",
        "slack",
    )

    /**
     * Classifica se um app e seguro para desinstalar, requer atencao ou nao deve ser removido.
     * Funcao pura para facilitar testes unitarios.
     */
    fun classifyAppForUninstall(
        packageName: String,
        appName: String,
        isSystemApp: Boolean,
        hasUsageStats: Boolean,
        daysSinceLastUse: Int,
    ): Pair<AppUninstallRecommendation, String> {
        val pkg = packageName.lowercase(Locale.ROOT)
        val name = appName.lowercase(Locale.ROOT)
        val combined = "$pkg $name"

        if (criticalSystemPrefixes.any { pkg.startsWith(it) } ||
            pkg == "com.android.vending" ||
            (isSystemApp && (name.contains("telefone") || name.contains("configura") || name.contains("mensagens") || name.contains("teclado") || name.contains("câmera") || name.contains("camera") || name.contains("relógio") || name.contains("relogio") || name.contains("contatos")))
        ) {
            return AppUninstallRecommendation.DO_NOT_UNINSTALL to
                "App essencial do sistema Android — remover pode afetar o funcionamento do celular."
        }

        if (auth2faKeywords.any { combined.contains(it) }) {
            return AppUninstallRecommendation.DO_NOT_UNINSTALL to
                "Autenticador 2FA ou cofre de senhas — remover sem backup pode bloquear suas contas."
        }

        if (securityAppKeywords.any { combined.contains(it) }) {
            return AppUninstallRecommendation.DO_NOT_UNINSTALL to
                "App de segurança / rastreamento — mantenha instalado para proteger o aparelho."
        }

        if (bankAndGovKeywords.any { combined.contains(it) }) {
            return AppUninstallRecommendation.CAUTION to
                "App bancário, carteira ou Gov.br — confirme se não precisa mais antes de remover."
        }

        if (communicationAndCloudKeywords.any { combined.contains(it) }) {
            return AppUninstallRecommendation.CAUTION to
                "Mensageiro, e-mail ou backup em nuvem — verifique suas conversas e arquivos antes."
        }

        if (isSystemApp) {
            return AppUninstallRecommendation.CAUTION to
                "App pré-instalado pelo fabricante — remover reverte atualizações ou recursos integrados."
        }

        if (hasUsageStats && daysSinceLastUse <= 14) {
            val whenText = if (daysSinceLastUse == 0) "hoje" else "há $daysSinceLastUse dia(s)"
            return AppUninstallRecommendation.CAUTION to
                "Usado recentemente ($whenText) — confirme se realmente deseja desinstalar."
        }

        val safeReason = when {
            !hasUsageStats ->
                "App de terceiros (não essencial ao sistema). Ative Acesso de Uso para ver há quanto tempo não abre."
            daysSinceLastUse >= 900 ->
                "App de terceiros sem uso nos últimos 6 meses — seguro para desinstalar."
            daysSinceLastUse >= 30 ->
                "App de terceiros sem abrir há $daysSinceLastUse dias — seguro para desinstalar."
            else ->
                "App de terceiros sem uso há $daysSinceLastUse dias — não afeta o sistema."
        }
        return AppUninstallRecommendation.SAFE to safeReason
    }

    /** Lista apps instalados ordenados por seguranca de remocao, tempo sem abrir e tamanho (estilo Tinder). */
    suspend fun loadUnusedUserApps(context: Context, nowMs: Long = System.currentTimeMillis()): List<InstalledAppItem> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val hasUsage = hasUsageStatsPermission(context)
            val usageMap = mutableMapOf<String, Long>()
            if (hasUsage) {
                val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                val start = nowMs - TimeUnit.DAYS.toMillis(180)
                runCatching {
                    usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, nowMs)?.forEach { stat ->
                        val prev = usageMap[stat.packageName] ?: 0L
                        if (stat.lastTimeUsed > prev) usageMap[stat.packageName] = stat.lastTimeUsed
                    }
                }
            }

            val apps = runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
            apps.mapNotNull { info ->
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystem = (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                if (isSystem && !isUpdatedSystem) return@mapNotNull null
                if (info.packageName == context.packageName) return@mapNotNull null
                // Ignora componentes invisiveis sem icone de abertura (WebView, Play Services, bibliotecas do sistema)
                if (pm.getLaunchIntentForPackage(info.packageName) == null) return@mapNotNull null

                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
                val apkSize = runCatching { File(info.sourceDir).length() }.getOrDefault(0L)
                val lastUsed = usageMap[info.packageName] ?: 0L
                val daysUnused = if (lastUsed <= 0L) {
                    999
                } else {
                    TimeUnit.MILLISECONDS.toDays((nowMs - lastUsed).coerceAtLeast(0L)).toInt()
                }
                val (recommendation, reason) = classifyAppForUninstall(
                    packageName = info.packageName,
                    appName = label,
                    isSystemApp = isSystem || isUpdatedSystem,
                    hasUsageStats = hasUsage,
                    daysSinceLastUse = daysUnused,
                )
                InstalledAppItem(
                    packageName = info.packageName,
                    appName = label,
                    apkSizeBytes = apkSize,
                    lastUsedMs = lastUsed,
                    daysSinceLastUse = daysUnused,
                    isSystemApp = isSystem || isUpdatedSystem,
                    recommendation = recommendation,
                    recommendationReason = reason,
                )
            }.sortedWith(
                compareBy<InstalledAppItem> { it.recommendation.sortPriority }
                    .thenByDescending { it.daysSinceLastUse }
                    .thenByDescending { it.apkSizeBytes },
            )
        }

    fun createUninstallIntent(packageName: String): Intent =
        Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Detecta o Launcher ativo do smartphone e gera instrucoes sob medida para realinhar icones. */
    fun detectActiveLauncher(context: Context): LauncherGuideInfo {
        val pm = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()
        val pkg = resolved?.activityInfo?.packageName.orEmpty()
        val label = resolved?.loadLabel(pm)?.toString().orEmpty()
        return buildLauncherGuide(pkg, label)
    }

    /** Monta guia especifico do fabricante/launcher para fechar buracos na Tela Inicial (funcao pura/testavel). */
    fun buildLauncherGuide(launcherPackage: String, launcherLabel: String): LauncherGuideInfo {
        val pkg = launcherPackage.trim().lowercase(Locale.ROOT)
        val displayName = launcherLabel.trim().ifBlank {
            when {
                pkg.contains("sec.android.app.launcher") -> "Samsung One UI"
                pkg.contains("miui.home") || pkg.contains("globallauncher") -> "Xiaomi / POCO Launcher"
                pkg.contains("motorola") -> "Moto App Launcher"
                pkg.contains("nexuslauncher") -> "Pixel Launcher"
                else -> "Tela Inicial (Launcher)"
            }
        }

        return when {
            pkg.contains("sec.android.app.launcher") -> LauncherGuideInfo(
                launcherName = displayName,
                launcherPackage = launcherPackage,
                tipTitle = "Samsung One UI — Limpar páginas e realinhar",
                steps = listOf(
                    "Na Gaveta de Apps, toque nos 3 pontinhos (⋮) no topo > 'Limpar páginas' ou 'Ordenar' > 'Ordem alfabética' para fechar todos os buracos de uma vez.",
                    "Na Tela Inicial, faça o movimento de pinça (junte dois dedos) para remover páginas que ficaram vazias.",
                    "Toque em 'Abrir Configurações do Launcher' para ajustar a grade de ícones (ex.: 4x5 ou 5x5) e compactar melhor.",
                ),
            )
            pkg.contains("miui.home") || pkg.contains("globallauncher") -> LauncherGuideInfo(
                launcherName = displayName,
                launcherPackage = launcherPackage,
                tipTitle = "Xiaomi / POCO — Preencher espaços automaticamente",
                steps = listOf(
                    "Toque em 'Abrir Configurações do Launcher' abaixo (ou faça pinça na Tela Inicial > ⚙️ Configurações).",
                    "Ative a opção 'Preencher células de apps desinstalados' — o celular passa a fechar buracos sozinho sempre que você desinstalar um app!",
                    "Dica extra: na tela de edição (pinça), chacoalhe o celular para realinhar os ícones instantaneamente.",
                ),
            )
            pkg.contains("motorola") -> LauncherGuideInfo(
                launcherName = displayName,
                launcherPackage = launcherPackage,
                tipTitle = "Motorola — Organizar Tela Inicial",
                steps = listOf(
                    "Toque em 'Abrir Configurações do Launcher' (ou pressione um espaço vazio na Tela Inicial > 'Configurações da tela inicial').",
                    "Ajuste a grade de ícones ou desative 'Adicionar ícones à tela inicial' para manter os novos apps apenas na gaveta.",
                    "Arraste os ícones das últimas páginas para fechar espaços vazios — páginas totalmente vazias somem sozinhas.",
                ),
            )
            pkg.contains("nexuslauncher") || pkg == "com.android.launcher3" -> LauncherGuideInfo(
                launcherName = displayName,
                launcherPackage = launcherPackage,
                tipTitle = "Android / Pixel — Organizar Tela Inicial",
                steps = listOf(
                    "Toque em 'Abrir Configurações do Launcher' abaixo (ou segure na Tela Inicial > 'Configurações da tela inicial').",
                    "Escolha a grade de ícones ideal e arraste os ícones das últimas telas para preencher os espaços vazios.",
                    "Páginas que ficarem totalmente vazias são removidas automaticamente pelo Android.",
                ),
            )
            else -> LauncherGuideInfo(
                launcherName = displayName,
                launcherPackage = launcherPackage,
                tipTitle = "$displayName — Realinhar Tela Inicial",
                steps = listOf(
                    "Toque em 'Abrir Configurações do Launcher' abaixo ou pressione um espaço vazio na Tela Inicial.",
                    "Procure por opções como 'Preencher células vazias', 'Limpar páginas' ou 'Ordenar em ordem alfabética'.",
                    "Páginas que ficarem totalmente vazias somem automaticamente ao mover o último ícone.",
                ),
            )
        }
    }

    /** Tenta abrir diretamente as Configuracoes do Launcher ativo (com fallback para Apps Padrao / Inicio). */
    fun createLauncherSettingsIntent(context: Context, launcherPackage: String): Intent {
        val pm = context.packageManager
        if (launcherPackage.isNotBlank()) {
            val prefsIntent = Intent(Intent.ACTION_APPLICATION_PREFERENCES).apply {
                `package` = launcherPackage
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (prefsIntent.resolveActivity(pm) != null) {
                return prefsIntent
            }
        }
        val homeSettings = Intent(Settings.ACTION_HOME_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (homeSettings.resolveActivity(pm) != null) {
            return homeSettings
        }
        return Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createGoHomeIntent(): Intent =
        Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Varredura profunda de APKs antigos, WhatsApp Sent/Backups, pastas vazias e duplicados. */
    suspend fun scanDeadFiles(): List<DeadFileItem> = withContext(Dispatchers.IO) {
        if (!hasAllFilesAccess()) return@withContext emptyList()
        val root = Environment.getExternalStorageDirectory()
        if (!root.exists() || !root.canRead()) return@withContext emptyList()

        val found = mutableListOf<DeadFileItem>()
        val downloadDir = File(root, "Download")
        val docsDir = File(root, "Documents")

        // 1. APKs antigos em Download
        if (downloadDir.exists()) {
            downloadDir.walkTopDown().maxDepth(3).forEach { f ->
                if (f.isFile && f.extension.equals("apk", ignoreCase = true)) {
                    found += DeadFileItem(f.absolutePath, f.name, f.length(), DeadFileCategory.OLD_APK)
                }
            }
        }

        // 2. WhatsApp Sent & Backups antigos
        val waRoots = listOf(
            File(root, "Android/media/com.whatsapp/WhatsApp"),
            File(root, "WhatsApp"),
        ).filter { it.exists() }
        for (wa in waRoots) {
            val mediaDir = File(wa, "Media")
            mediaDir.listFiles()?.forEach { sub ->
                val sentDir = File(sub, "Sent")
                if (sentDir.exists() && sentDir.isDirectory) {
                    sentDir.listFiles()?.filter { it.isFile && it.length() > 32 * 1024L }?.take(60)?.forEach { f ->
                        found += DeadFileItem(f.absolutePath, "WhatsApp Sent: ${f.name}", f.length(), DeadFileCategory.WHATSAPP_JUNK)
                    }
                }
            }
            val dbDir = File(wa, "Databases")
            if (dbDir.exists() && dbDir.isDirectory) {
                val backups = dbDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()
                // Mantem o backup mais recente e sugere apagar os antigos
                backups.drop(1).forEach { oldDb ->
                    found += DeadFileItem(oldDb.absolutePath, "Backup antigo: ${oldDb.name}", oldDb.length(), DeadFileCategory.WHATSAPP_JUNK)
                }
            }
        }

        // 3. Duplicados em Download e Documents (por tamanho + SHA-256)
        val candidates = mutableListOf<File>()
        listOf(downloadDir, docsDir).filter { it.exists() }.forEach { dir ->
            dir.walkTopDown().maxDepth(3).filter { it.isFile && it.length() in 20_000L..80_000_000L }.take(250).forEach {
                candidates += it
            }
        }
        val bySize = candidates.groupBy { it.length() }.filterValues { it.size >= 2 }
        for (group in bySize.values) {
            val byHash = group.groupBy { quickSha256(it) }.filterKeys { it.isNotEmpty() }.filterValues { it.size >= 2 }
            for (dups in byHash.values) {
                val sorted = dups.sortedByDescending { it.lastModified() }
                sorted.drop(1).forEach { dup ->
                    found += DeadFileItem(dup.absolutePath, "Duplicado: ${dup.name}", dup.length(), DeadFileCategory.DUPLICATE)
                }
            }
        }

        // 4. Pastas vazias em Download / Documents / raiz
        listOf(downloadDir, docsDir).filter { it.exists() }.forEach { dir ->
            dir.listFiles()?.filter { it.isDirectory && it.listFiles()?.isEmpty() == true }?.take(30)?.forEach { empty ->
                found += DeadFileItem(empty.absolutePath, "Pasta vazia: ${empty.name}", 0L, DeadFileCategory.EMPTY_FOLDER)
            }
        }

        found.distinctBy { it.path }.sortedByDescending { it.sizeBytes }
    }

    suspend fun deleteDeadFiles(paths: List<String>): Pair<Int, Long> = withContext(Dispatchers.IO) {
        var count = 0
        var freed = 0L
        for (path in paths) {
            val file = File(path)
            if (!file.exists()) continue
            val sz = if (file.isFile) file.length() else 0L
            if (runCatching { file.delete() }.getOrDefault(false)) {
                count += 1
                freed += sz
            }
        }
        count to freed
    }

    private fun quickSha256(file: File): String {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                var totalRead = 0
                while (totalRead < 512 * 1024) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    md.update(buf, 0, r)
                    totalRead += r
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale("pt", "BR"), "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale("pt", "BR"), "%.1f MB", mb)
        return String.format(Locale("pt", "BR"), "%.2f GB", mb / 1024.0)
    }
}
