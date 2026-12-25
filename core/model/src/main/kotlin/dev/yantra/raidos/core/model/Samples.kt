package dev.yantra.raidos.core.model

/**
 * One GPS fix recorded during a ride, already quantised to the precision RaidOS stores.
 *
 * Attributes:
 *     tMs: Fix time, epoch milliseconds.
 *     latE7: Latitude in 1e-7 degrees.
 *     lngE7: Longitude in 1e-7 degrees.
 *     altDm: Altitude in decimetres.
 *     speedCmS: Ground speed in centimetres per second.
 *     bearingDeci: Heading in tenths of a degree, 0..3599.
 *     accuracyDm: Horizontal accuracy in decimetres.
 */
data class GpsSample(
    val tMs: Long,
    val latE7: Int,
    val lngE7: Int,
    val altDm: Int,
    val speedCmS: Int,
    val bearingDeci: Int,
    val accuracyDm: Int,
) {
    /** Position in degrees. */
    val position: LatLng get() = LatLng(latE7 / 1e7, lngE7 / 1e7)

    /** Speed in km/h. */
    val speedKmh: Float get() = speedCmS * 0.036f
}

/**
 * Bike telemetry channels. The ids are stored on disk, so existing ones must never change.
 *
 * Attributes:
 *     id: Stable on-disk id.
 */
enum class BikeChannel(val id: Int) {
    Rpm(1),
    Gear(2),
    FuelPercent(3),
    OdometerM(4),
    SpeedKmh(5),
    BatteryMv(6),
    EngineTempC(7),
    RideMode(8),
    AvgKmpl(9),
    ;

    companion object {
        private val byId = entries.associateBy(BikeChannel::id)

        /** Returns the channel with [id], or null for ids written by a newer app version. */
        fun of(id: Int): BikeChannel? = byId[id]
    }
}

/**
 * One reading from the bike.
 *
 * Attributes:
 *     tMs: When it was received, epoch milliseconds.
 *     channelId: [BikeChannel.id]; kept as an int so unknown channels survive a round trip.
 *     value: Reading in the channel's unit.
 */
data class BikeSample(val tMs: Long, val channelId: Int, val value: Int) {
    /** The decoded channel, or null if this app version does not know it. */
    val channel: BikeChannel? get() = BikeChannel.of(channelId)
}

/** Everything recorded for one ride, each list in time order. */
data class RideSamples(val gps: List<GpsSample>, val bike: List<BikeSample>) {
    companion object {
        val Empty = RideSamples(emptyList(), emptyList())
    }
}
