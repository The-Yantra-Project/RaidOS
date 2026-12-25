package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.RideSamples

/**
 * Keeps the last few decoded rides in memory so reopening a ride or its chart is instant.
 *
 * Args:
 *     store: Where samples are read from on a miss.
 *     maxRides: How many decoded rides to keep; an hour of riding is a few MB decoded.
 */
class RideSampleCache(private val store: RideFileStore, private val maxRides: Int = 4) {
    private val entries =
        object : LinkedHashMap<String, RideSamples>(maxRides + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, RideSamples>) = size > maxRides
        }

    /**
     * Returns a ride's samples, decoding them on a miss.
     *
     * Raises:
     *     CorruptRideException: The ride file cannot be decoded.
     */
    fun get(rideId: String): RideSamples {
        synchronized(entries) { entries[rideId]?.let { return it } }
        val samples = store.read(rideId)
        synchronized(entries) { entries[rideId] = samples }
        return samples
    }

    /** Drops a ride, for example after it was written to or compacted. */
    fun invalidate(rideId: String) {
        synchronized(entries) { entries.remove(rideId) }
    }
}
