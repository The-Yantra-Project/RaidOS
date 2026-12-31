package dev.yantra.raidos.domain.trip

import dev.yantra.raidos.core.model.BikeChannel
import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.RideSamples
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Fixes worse than this are dropped from stats; city GPS is usually under 10 m. */
private const val MAX_ACCURACY_DM = 300

/** Below this the bike counts as stopped, so GPS drift at a light adds no distance. */
private const val MOVING_CM_S = 150

/** A gap between fixes longer than this (tunnel, GPS lost) adds no moving time. */
private const val MAX_GAP_MS = 10_000L

/**
 * Summary of a finished ride.
 *
 * Attributes:
 *     distanceM: Distance ridden, in metres.
 *     topSpeedKmh: Highest GPS speed.
 *     avgSpeedKmh: Distance over moving time.
 *     movingMs: Time spent moving.
 *     maxRpm: Highest RPM the bike reported, or null without bike data.
 */
data class TripStats(
    val distanceM: Double,
    val topSpeedKmh: Float,
    val avgSpeedKmh: Float,
    val movingMs: Long,
    val maxRpm: Int?,
)

/**
 * Computes ride stats from recorded samples.
 *
 * Distance, top speed and moving time come from the bike's odometer and speedometer, the same
 * numbers the rider sees on the cluster. GPS only gives the route, and stands in for a stat the
 * bike never reported, such as in rides recorded without a bike link.
 *
 * Args:
 *     samples: The ride's samples, each list in time order.
 *
 * Returns:
 *     The stats; all zero for a ride without usable fixes or bike readings.
 */
fun tripStats(samples: RideSamples): TripStats {
    val fixes = samples.gps.filter { it.accuracyDm <= MAX_ACCURACY_DM }
    var distance = 0.0
    var movingMs = 0L
    for (i in 1 until fixes.size) {
        val a = fixes[i - 1]
        val b = fixes[i]
        if (maxOf(a.speedCmS, b.speedCmS) < MOVING_CM_S) continue
        distance += metresBetween(a, b)
        val dt = b.tMs - a.tMs
        if (dt in 1..MAX_GAP_MS) movingMs += dt
    }
    val odometer = samples.bike.filter { it.channel == BikeChannel.OdometerM }.map { it.value }
    val speeds = samples.bike.filter { it.channel == BikeChannel.SpeedKmh }
    if (odometer.isNotEmpty()) distance = (odometer.max() - odometer.min()).toDouble()
    if (speeds.isNotEmpty()) movingMs = bikeMovingMs(speeds)
    return TripStats(
        distanceM = distance,
        topSpeedKmh = speeds.maxOfOrNull { it.value.toFloat() } ?: fixes.maxOfOrNull { it.speedKmh } ?: 0f,
        avgSpeedKmh = if (movingMs > 0) (distance / movingMs * 3600).toFloat() else 0f,
        movingMs = movingMs,
        maxRpm = samples.bike.filter { it.channel == BikeChannel.Rpm }.maxOfOrNull { it.value },
    )
}

// shortcut: speed is stored only when it changes, so a long steady cruise past MAX_GAP_MS adds no moving time; store a heartbeat sample if averages read low.
private fun bikeMovingMs(speeds: List<BikeSample>): Long = speeds.zipWithNext().sumOf { (a, b) ->
    val dt = b.tMs - a.tMs
    if (a.value > 0 && dt in 1..MAX_GAP_MS) dt else 0L
}

private fun metresBetween(a: GpsSample, b: GpsSample): Double {
    val lat1 = Math.toRadians(a.latE7 / 1e7)
    val lat2 = Math.toRadians(b.latE7 / 1e7)
    val dLat = lat2 - lat1
    val dLng = Math.toRadians((b.lngE7 - a.lngE7) / 1e7)
    val h = sin(dLat / 2).let { it * it } + cos(lat1) * cos(lat2) * sin(dLng / 2).let { it * it }
    return 2 * EARTH_RADIUS_M * asin(sqrt(h))
}

private const val EARTH_RADIUS_M = 6_371_000.0
