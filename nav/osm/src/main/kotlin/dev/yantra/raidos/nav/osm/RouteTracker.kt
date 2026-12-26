package dev.yantra.raidos.nav.osm

import dev.yantra.raidos.core.map.Maneuver
import dev.yantra.raidos.core.map.ManeuverType
import dev.yantra.raidos.core.model.LatLng
import kotlin.math.cos

private const val LOOK_AHEAD_M = 1_000.0
private const val OFF_ROUTE_MIN_M = 35.0
private const val OFF_ROUTE_FIXES = 3
private const val ARRIVED_M = 25.0

/**
 * Where the rider is on a route.
 *
 * Attributes:
 *     next: The next turn, or the arrival.
 *     offRoute: The last few fixes were all away from the route.
 *     arrived: Within a few metres of the destination.
 */
internal data class Progress(val next: Maneuver?, val offRoute: Boolean, val arrived: Boolean)

/**
 * Snaps GPS fixes onto one route and finds the next turn; pure, so it runs in unit tests.
 *
 * Matching only searches ahead of the last match, so a road that loops back near itself does
 * not make the rider jump along the route.
 */
internal class RouteTracker(private val route: OsmRoute) {
    private var segment = 0
    private var away = 0

    /**
     * Args:
     *     p: The fix position.
     *     accuracyM: Its accuracy radius; a poor fix needs to be further away to count as off route.
     *     nowMs: Current time, for the arrival estimate.
     */
    fun update(p: LatLng, accuracyM: Float, nowMs: Long): Progress {
        val line = route.line
        var best = segment
        var bestD = Double.MAX_VALUE
        var bestT = 0.0
        var i = (segment - 1).coerceAtLeast(0)
        while (i < line.lastIndex && route.alongM[i] <= route.alongM[segment] + LOOK_AHEAD_M) {
            val (d, t) = toSegment(p, line[i], line[i + 1])
            if (d < bestD) {
                bestD = d
                best = i
                bestT = t
            }
            i++
        }
        if (bestD > maxOf(OFF_ROUTE_MIN_M, accuracyM * 1.5)) {
            away++
            return Progress(null, offRoute = away >= OFF_ROUTE_FIXES, arrived = false)
        }
        away = 0
        segment = best
        val done = route.alongM[best] + bestT * (route.alongM[best + 1] - route.alongM[best])
        val left = route.lengthM - done
        val step = route.steps.firstOrNull { it.atM > done } ?: route.steps.last()
        // shortcut: arrival time scales the router's total by distance left; use per-step times if it drifts.
        val etaMs = nowMs + (route.timeS * left / route.lengthM * 1000).toLong()
        return Progress(
            Maneuver(step.type, (step.atM - done).coerceAtLeast(0.0).toInt(), step.street, etaMs, left.toInt()),
            offRoute = false,
            arrived = left < ARRIVED_M,
        )
    }
}

/**
 * Distance from a point to a segment, in a local flat projection that is exact enough below a few km.
 *
 * Returns:
 *     Metres to the closest point, and how far along the segment it lies (0 to 1).
 */
private fun toSegment(p: LatLng, a: LatLng, b: LatLng): Pair<Double, Double> {
    val k = cos(Math.toRadians(p.lat))
    val ax = (a.lng - p.lng) * k
    val ay = a.lat - p.lat
    val bx = (b.lng - p.lng) * k
    val by = b.lat - p.lat
    val dx = bx - ax
    val dy = by - ay
    val len2 = dx * dx + dy * dy
    val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
    val x = ax + t * dx
    val y = ay + t * dy
    return Math.toRadians(kotlin.math.sqrt(x * x + y * y)) * 6_371_000.0 to t
}
