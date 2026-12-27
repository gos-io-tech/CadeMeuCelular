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

data class InstalledAppItem(
    val packageName: String,
    val appName: String,
    val apkSizeBytes: Long,
    val lastUsedMs: Long,
    val daysSinceLastUse: Int,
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

    /** Lista apps instalados pelo usuario ordenados por tempo sem abrir e tamanho (estilo Tinder). */
    suspend fun loadUnusedUserApps(context: Context, nowMs: Long = System.currentTimeMillis()): List<InstalledAppItem> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val usageMap = mutableMapOf<String, Long>()
            if (hasUsageStatsPermission(context)) {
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

                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
                val apkSize = runCatching { File(info.sourceDir).length() }.getOrDefault(0L)
                val lastUsed = usageMap[info.packageName] ?: 0L
                val daysUnused = if (lastUsed <= 0L) {
                    999
                } else {
                    TimeUnit.MILLISECONDS.toDays((nowMs - lastUsed).coerceAtLeast(0L)).toInt()
                }
                InstalledAppItem(
                    packageName = info.packageName,
                    appName = label,
                    apkSizeBytes = apkSize,
                    lastUsedMs = lastUsed,
                    daysSinceLastUse = daysUnused,
                )
            }.sortedWith(
                compareByDescending<InstalledAppItem> { it.daysSinceLastUse }
                    .thenByDescending { it.apkSizeBytes },
            )
        }

    fun createUninstallIntent(packageName: String): Intent =
        Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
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
