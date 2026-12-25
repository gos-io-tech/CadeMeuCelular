package com.gos.cademeucelular.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.Timestamp
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.data.CadeRepository
import com.gos.cademeucelular.data.DeviceInfoCollector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

data class ReportedLocation(
    val lat: Double,
    val lng: Double,
    val accuracy: Double,
    val speed: Double,
    val address: String,
)

/**
 * Coleta a posicao GPS atual (FusedLocationProviderClient), faz geocodificacao reversa
 * e persiste no Firestore (`devices/{deviceId}` e subcolecao `locations`).
 */
object LocationReporter {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        val comp = ComponentName(context, CadeDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(comp)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)
        val cts = CancellationTokenSource()
        val fresh = runCatching {
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
        }.getOrNull()
        if (fresh != null) return fresh
        return runCatching { client.lastLocation.await() }.getOrNull()
    }

    suspend fun captureAndUpload(
        context: Context,
        repository: CadeRepository,
        prefs: CadePreferences,
        source: String,
    ): ReportedLocation? {
        val uid = repository.currentUid ?: return null
        val loc = fetchCurrentLocation(context) ?: return null
        return uploadKnownLocation(context, repository, prefs, uid, loc, source)
    }

    suspend fun uploadKnownLocation(
        context: Context,
        repository: CadeRepository,
        prefs: CadePreferences,
        uid: String,
        location: Location,
        source: String,
    ): ReportedLocation {
        val address = reverseGeocode(context, location.latitude, location.longitude)
        val snapshot = DeviceInfoCollector.collect(context, prefs)
        val now = Timestamp.now()

        repository.syncDeviceRecord(
            uid = uid,
            snapshot = snapshot,
            deviceAdminEnabled = isDeviceAdminActive(context),
            isLostModeOverride = prefs.isLostModeActive,
            isAlarmActiveOverride = AlarmController.isRinging.value,
            lastLatOverride = location.latitude,
            lastLngOverride = location.longitude,
            lastAccuracyOverride = location.accuracy.toDouble(),
            lastAddressOverride = address,
            lastLocationAtOverride = now,
        )

        repository.appendLocationPoint(
            uid = uid,
            deviceId = snapshot.deviceId,
            lat = location.latitude,
            lng = location.longitude,
            accuracy = location.accuracy.toDouble(),
            speed = location.speed.toDouble().coerceAtLeast(0.0),
            batteryLevel = snapshot.batteryLevel,
            source = source,
        )

        return ReportedLocation(
            lat = location.latitude,
            lng = location.longitude,
            accuracy = location.accuracy.toDouble(),
            speed = location.speed.toDouble().coerceAtLeast(0.0),
            address = address,
        )
    }

    private suspend fun reverseGeocode(context: Context, lat: Double, lng: Double): String =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext ""
            runCatching {
                val geocoder = Geocoder(context, Locale("pt", "BR"))
                @Suppress("DEPRECATION")
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    // Uso sincrono seguro em IO thread para compatibilidade simples; fallback amigavel se falhar
                    geocoder.getFromLocation(lat, lng, 1)
                } else {
                    geocoder.getFromLocation(lat, lng, 1)
                }
                val item = list?.firstOrNull() ?: return@withContext ""
                listOfNotNull(
                    item.thoroughfare,
                    item.subThoroughfare,
                    item.subLocality,
                    item.locality ?: item.subAdminArea,
                    item.adminArea,
                ).filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(", ")
                    .take(200)
            }.getOrDefault("")
        }
}
