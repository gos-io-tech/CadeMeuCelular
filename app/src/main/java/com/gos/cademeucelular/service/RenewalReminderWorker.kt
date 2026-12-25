package com.gos.cademeucelular.service

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.gos.cademeucelular.CadeApplication
import com.gos.cademeucelular.MainActivity
import com.gos.cademeucelular.R
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.SubscriptionAccessState
import java.util.Locale

/**
 * Worker diario (`WorkManager`) que verifica a validade da assinatura anual / teste de 7 dias
 * e dispara notificacao diaria ao usuario quando estiver expirada ou prestes a vencer (<= 7 dias).
 */
class RenewalReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = CadePreferences(applicationContext)
        val repository = CadeRepository()
        val uid = repository.currentUid ?: return Result.success()

        val config = runCatching { repository.fetchAppConfig() }.getOrNull()
        if (config != null) {
            prefs.annualPriceBrl = config.annualPriceBrl
            prefs.webPanelUrl = config.webPanelUrl
        }

        val profile = runCatching {
            repository.loadOrBootstrapUserProfile(uid, repository.currentEmail)
        }.getOrNull()

        val access = if (profile != null) {
            SubscriptionAccessState.evaluate(profile).also { state ->
                prefs.subscriptionStatus = when {
                    state.isPaidActive -> "active"
                    state.isTrial -> "trial"
                    else -> "expired"
                }
                prefs.subscriptionExpiresAtMs = state.expiresAtMs
            }
        } else {
            val valid = prefs.hasValidLocalLicense()
            SubscriptionAccessState(
                hasActiveProtection = valid,
                isTrial = prefs.subscriptionStatus == "trial" && valid,
                isPaidActive = prefs.subscriptionStatus == "active" && valid,
                isExpired = !valid,
                expiresAtMs = prefs.subscriptionExpiresAtMs,
                daysRemaining = 0,
            )
        }

        val priceFormatted = String.format(Locale("pt", "BR"), "R$ %.2f", prefs.annualPriceBrl)

        when {
            access.isExpired -> {
                // Interrompe rastreamento ativo se a assinatura expirou
                if (prefs.isLostModeActive) {
                    prefs.isLostModeActive = false
                    LostModeTrackingService.stop(applicationContext)
                }
                postBillingNotification(
                    title = "Protecao bloqueada — Renove o CadeMeuCelular",
                    body = "Sua licenca anual expirou e os comandos remotos estao pausados. Renove por $priceFormatted/ano para reativar.",
                )
            }

            access.daysRemaining in 1..7 -> {
                val label = if (access.isTrial) "Seu teste gratis" else "Sua assinatura anual"
                postBillingNotification(
                    title = "$label vence em ${access.daysRemaining} dia(s)",
                    body = "Mantenha seu celular protegido contra perda e roubo por apenas $priceFormatted/ano.",
                )
            }
        }

        return Result.success()
    }

    private fun postBillingNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "subscription")
        }
        val pending = PendingIntent.getActivity(
            applicationContext,
            BILLING_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, CadeApplication.CHANNEL_BILLING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        runCatching { nm?.notify(BILLING_NOTIFICATION_ID, notification) }
    }

    companion object {
        private const val BILLING_NOTIFICATION_ID = 4301
    }
}
