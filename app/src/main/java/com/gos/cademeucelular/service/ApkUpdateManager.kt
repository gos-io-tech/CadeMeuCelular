package com.gos.cademeucelular.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.gos.cademeucelular.BuildConfig
import com.gos.cademeucelular.data.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ApkUpdateInfo(
    val hasUpdate: Boolean = false,
    val latestVersionCode: Int = BuildConfig.VERSION_CODE,
    val latestVersionName: String = BuildConfig.VERSION_NAME,
    val apkUrl: String = "",
    val releaseNotes: String = "",
    val mandatory: Boolean = false,
)

/**
 * Gerenciador de auto-atualizacao direta de APK oficial assinado via Firestore `config/release`.
 */
object ApkUpdateManager {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun evaluate(config: AppConfig, currentVersionCode: Int = BuildConfig.VERSION_CODE): ApkUpdateInfo {
        val url = config.apkDownloadUrl.trim()
        val hasUpdate = config.latestVersionCode > currentVersionCode && url.startsWith("https://")
        return ApkUpdateInfo(
            hasUpdate = hasUpdate,
            latestVersionCode = config.latestVersionCode,
            latestVersionName = config.latestVersionName,
            apkUrl = url,
            releaseNotes = config.releaseNotes,
            mandatory = config.mandatoryUpdate || config.minVersionCode > currentVersionCode,
        )
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        versionName: String,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Limpa APKs antigos antes de baixar o novo
        updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

        val safeName = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destFile = File(updatesDir, "CadeMeuCelular-$safeName.apk")

        val req = Request.Builder().url(apkUrl).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Falha ao baixar atualizacao (HTTP ${resp.code}).")
            val body = resp.body
            val total = body.contentLength()
            var downloaded = 0L
            var lastReported = -1

            body.byteStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0L) {
                            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }
        }
        onProgress(100)
        destFile
    }

    fun launchInstallIntent(context: Context, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
