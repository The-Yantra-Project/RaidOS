package dev.yantra.raidos.core.location

import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.LatLng
import kotlinx.coroutines.flow.Flow

/** A single GPS fix. */
data class Fix(
    val position: LatLng,
    val accuracyM: Float,
    val speedMps: Float,
    val bearingDeg: Float,
    val altitudeM: Double,
    val atMs: Long,
)

/** Quantises a fix to the precision ride files store. */
fun Fix.toGpsSample() = GpsSample(
    tMs = atMs,
    latE7 = Math.round(position.lat * 1e7).toInt(),
    lngE7 = Math.round(position.lng * 1e7).toInt(),
    altDm = Math.round(altitudeM * 10).toInt(),
    speedCmS = Math.round(speedMps * 100).coerceAtLeast(0),
    bearingDeci = Math.round(bearingDeg * 10).mod(3600),
    accuracyDm = Math.round(accuracyM * 10).coerceAtLeast(0),
)

/** How often to sample: dense while riding, sparse otherwise. */
enum class SamplingProfile { Ride, Idle }

/** Stream of GPS fixes from the Fused Location Provider. */
interface LocationSource {
    /**
     * Starts location updates for as long as the flow is collected.
     *
     * Args:
     *     profile: Sampling rate and accuracy to request.
     *
     * Returns:
     *     A cold flow of fixes.
     */
    fun fixes(profile: SamplingProfile): Flow<Fix>
}
