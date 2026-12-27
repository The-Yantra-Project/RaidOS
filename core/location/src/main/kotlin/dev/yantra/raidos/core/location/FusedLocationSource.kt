package dev.yantra.raidos.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import dev.yantra.raidos.core.model.LatLng
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * [LocationSource] on Android's own location service, so it needs no Google Play services.
 *
 * Uses the phone's fused provider (GPS, Wi-Fi and cell together) where the phone has one, and
 * falls back to GPS for rides and the network provider when idle.
 *
 * Args:
 *     context: Any context; the application context is kept.
 */
class FusedLocationSource(context: Context) : LocationSource {
    private val appContext = context.applicationContext
    private val manager by lazy { appContext.getSystemService(LocationManager::class.java) }

    /** Whether fine location is granted; [fixes] emits nothing useful without it. */
    fun hasPermission(): Boolean = appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    private fun provider(profile: SamplingProfile): String = when {
        manager.hasProvider(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER

        profile == SamplingProfile.Ride || !manager.hasProvider(
            LocationManager.NETWORK_PROVIDER,
        ) -> LocationManager.GPS_PROVIDER

        else -> LocationManager.NETWORK_PROVIDER
    }

    @SuppressLint("MissingPermission") // callers check hasPermission(); a revoke mid-ride closes the flow
    override fun fixes(profile: SamplingProfile): Flow<Fix> = callbackFlow {
        val request =
            when (profile) {
                SamplingProfile.Ride ->
                    LocationRequest.Builder(1_000).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()

                SamplingProfile.Idle ->
                    LocationRequest
                        .Builder(60_000)
                        .setQuality(LocationRequest.QUALITY_BALANCED_POWER_ACCURACY)
                        .setMinUpdateDistanceMeters(50f)
                        .build()
            }
        val listener = LocationListener { trySend(it.toFix()) }
        try {
            manager.requestLocationUpdates(provider(profile), request, appContext.mainExecutor, listener)
        } catch (e: SecurityException) {
            close(e)
        }
        awaitClose { manager.removeUpdates(listener) }
    }

    /** The phone's last known position, or null without permission or any earlier fix. */
    @SuppressLint("MissingPermission")
    fun lastFix(): Fix? = if (!hasPermission()) {
        null
    } else {
        listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter(manager::hasProvider)
            .mapNotNull { manager.getLastKnownLocation(it) }
            .maxByOrNull { it.time }
            ?.toFix()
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
