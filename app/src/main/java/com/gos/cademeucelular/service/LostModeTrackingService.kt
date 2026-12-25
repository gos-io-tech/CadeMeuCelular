package com.gos.cademeucelular.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.gos.cademeucelular.CadeApplication
import com.gos.cademeucelular.MainActivity
import com.gos.cademeucelular.R
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground Service de Modo Perdido: transmite a localizacao do smartphone a cada 30 segundos
 * sempre que houver mudanca de posicao (>= 15m), respeitando a licenca ativa do usuario.
 */
class LostModeTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefs: CadePreferences
    private lateinit var repository: CadeRepository
    private lateinit var fusedClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        prefs = CadePreferences(applicationContext)
        repository = CadeRepository()
        fusedClient = LocationServices.getFusedLocationProviderClient(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.isLostModeActive = false
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        if (!LocationReporter.hasLocationPermission(this) || repository.currentUid == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        prefs.isLostModeActive = true
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startLocationUpdates()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (locationCallback != null) return

        // Envia uma primeira captura imediata assim que o Modo Perdido e ativado.
        serviceScope.launch {
            runCatching {
                LocationReporter.captureAndUpload(applicationContext, repository, prefs, source = "lost_mode")
            }
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 30_000L)
            .setMinUpdateIntervalMillis(25_000L)
            .setMinUpdateDistanceMeters(15f)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val uid = repository.currentUid ?: return
                if (!prefs.hasValidLocalLicense()) {
                    prefs.isLostModeActive = false
                    stopTrackingAndSelf()
                    return
                }
                serviceScope.launch {
                    runCatching {
                        LocationReporter.uploadKnownLocation(
                            context = applicationContext,
                            repository = repository,
                            prefs = prefs,
                            uid = uid,
                            location = loc,
                            source = "lost_mode",
                        )
                    }
                }
            }
        }
        locationCallback = callback
        runCatching {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        }
    }

    private fun stopTrackingAndSelf() {
        locationCallback?.let { cb ->
            runCatching { fusedClient.removeLocationUpdates(cb) }
        }
        locationCallback = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CadeApplication.CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_tracking_title))
            .setContentText(getString(R.string.notification_tracking_body))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pending)
            .build()
    }

    override fun onDestroy() {
        locationCallback?.let { cb ->
            runCatching { fusedClient.removeLocationUpdates(cb) }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_START = "com.gos.cademeucelular.action.START_TRACKING"
        private const val ACTION_STOP = "com.gos.cademeucelular.action.STOP_TRACKING"

        fun start(context: Context) {
            val intent = Intent(context, LostModeTrackingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LostModeTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
