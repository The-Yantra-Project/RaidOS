package dev.yantra.raidos.core.location

import dev.yantra.raidos.core.model.LatLng
import kotlinx.coroutines.flow.Flow

/** A single GPS fix. */
data class Fix(
    val position: LatLng,
    val accuracyM: Float,
    val speedMps: Float,
    val bearingDeg: Float,
    val atMs: Long,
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
