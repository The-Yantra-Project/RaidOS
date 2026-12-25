package dev.yantra.raidos.core.model

/**
 * Sync bookkeeping carried by every record that goes to Google Drive.
 *
 * Attributes:
 *     id: Stable UUID of the record.
 *     updatedAtMs: Last change, epoch milliseconds; the newer edit wins on merge.
 *     deviceId: Phone that made the last change.
 *     deleted: Tombstone instead of a hard delete.
 */
data class SyncMeta(
    val id: String,
    val updatedAtMs: Long,
    val deviceId: String,
    val deleted: Boolean = false,
)

/** A point on the earth in WGS84 degrees. */
data class LatLng(val lat: Double, val lng: Double)

/**
 * One finished or ongoing ride.
 *
 * Attributes:
 *     startMs: When the bike connected (or the engine started, if the bike reports it).
 *     endMs: When the link dropped for good; null while riding.
 *     distanceM: Distance in metres.
 *     idleMs: Time stopped or in engine auto-off.
 */
data class Trip(
    val meta: SyncMeta,
    val startMs: Long,
    val endMs: Long?,
    val distanceM: Double,
    val idleMs: Long,
    val topSpeedKmh: Float,
)

/** Where the bike was left at the end of a trip, or saved by hand. */
data class ParkingSpot(
    val meta: SyncMeta,
    val position: LatLng,
    val accuracyM: Float,
    val savedAtMs: Long,
    val note: String? = null,
)

/** One fill-up in the fuel log. */
data class FuelEntry(
    val meta: SyncMeta,
    val atMs: Long,
    val litres: Double,
    val costPaise: Long,
    val odometerKm: Double,
    val odometerFromBike: Boolean,
)

/** Someone who gets the SOS SMS. */
data class EmergencyContact(val meta: SyncMeta, val name: String, val phone: String)
