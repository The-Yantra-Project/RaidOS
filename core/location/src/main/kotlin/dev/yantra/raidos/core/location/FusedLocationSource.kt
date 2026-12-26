package dev.yantra.raidos.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dev.yantra.raidos.core.model.LatLng
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * [LocationSource] backed by the Fused Location Provider.
 *
 * Args:
 *     context: Any context; the application context is kept.
 */
class FusedLocationSource(context: Context) : LocationSource {
    private val appContext = context.applicationContext
    private val client by lazy { LocationServices.getFusedLocationProviderClient(appContext) }

    /** Whether fine location is granted; [fixes] emits nothing useful without it. */
    fun hasPermission(): Boolean = appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // callers check hasPermission(); a revoke mid-ride closes the flow
    override fun fixes(profile: SamplingProfile): Flow<Fix> = callbackFlow {
        val request =
            when (profile) {
                SamplingProfile.Ride -> LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000).build()

                SamplingProfile.Idle ->
                    LocationRequest
                        .Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 60_000)
                        .setMinUpdateDistanceMeters(50f)
                        .build()
            }
        val callback =
            object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.locations.forEach { trySend(it.toFix()) }
                }
            }
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            close(e)
        }
        awaitClose { client.removeLocationUpdates(callback) }
    }

    /** The phone's last known position, or null without permission or any earlier fix. */
    @SuppressLint("MissingPermission")
    suspend fun lastFix(): Fix? = if (!hasPermission()) {
        null
    } else {
        suspendCancellableCoroutine { c ->
            client.lastLocation
                .addOnSuccessListener { c.resume(it?.toFix()) }
                .addOnFailureListener { c.resume(null) }
        }
    }

    private fun Location.toFix() = Fix(
        position = LatLng(latitude, longitude),
        accuracyM = if (hasAccuracy()) accuracy else Float.MAX_VALUE,
        speedMps = if (hasSpeed()) speed else 0f,
        bearingDeg = if (hasBearing()) bearing else 0f,
        altitudeM = if (hasAltitude()) altitude else 0.0,
        atMs = time,
    )
}
