package dev.yantra.raidos.nav.osm

import dev.yantra.raidos.core.map.ManeuverType
import dev.yantra.raidos.core.model.LatLng
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONObject

/**
 * One turn on a route.
 *
 * Attributes:
 *     atM: Distance from the route start to the turn, in metres.
 */
internal data class OsmStep(val type: ManeuverType, val street: String?, val atM: Double)

/**
 * A route to follow.
 *
 * Attributes:
 *     line: Route shape.
 *     alongM: Distance from the start to each point of [line], in metres.
 *     steps: Turns in order; the last is the arrival.
 *     timeS: Expected riding time for the whole route.
 */
internal class OsmRoute(val line: List<LatLng>, val alongM: DoubleArray, val steps: List<OsmStep>, val timeS: Double) {
    val lengthM get() = alongM.last()
}

/**
 * Reads a Valhalla `/route` response.
 *
 * Args:
 *     json: Response body.
 *
 * Returns:
 *     The first leg as a route, or null when it has no shape.
 */
internal fun parseValhalla(json: String): OsmRoute? {
    val trip = JSONObject(json).optJSONObject("trip") ?: return null
    val leg = trip.getJSONArray("legs").getJSONObject(0)
    val line = decodePolyline6(leg.getString("shape"))
    if (line.size < 2) return null
    val along = DoubleArray(line.size)
    for (i in 1 until line.size) along[i] = along[i - 1] + metres(line[i - 1], line[i])
    val maneuvers = leg.getJSONArray("maneuvers")
    val steps = (0 until maneuvers.length()).map { i ->
        val m = maneuvers.getJSONObject(i)
        val names = m.optJSONArray("street_names")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty()
        OsmStep(
            type = valhallaType(m.getInt("type")),
            // Prefer "Shivaji Road" over route numbers like "NH60".
            street = names.firstOrNull { n -> n.any(Char::isLowerCase) } ?: names.firstOrNull(),
            atM = along[m.getInt("begin_shape_index").coerceIn(0, line.lastIndex)],
        )
    }
    return OsmRoute(line, along, steps, trip.getJSONObject("summary").getDouble("time"))
}

/** Valhalla's maneuver codes, from its API reference, onto the cluster's arrows. */
internal fun valhallaType(t: Int): ManeuverType = when (t) {
    4, 5, 6 -> ManeuverType.Arrive
    9, 23 -> ManeuverType.SlightRight
    10, 18, 20 -> ManeuverType.Right
    11 -> ManeuverType.SharpRight
    12, 13 -> ManeuverType.UTurn
    14 -> ManeuverType.SharpLeft
    15, 19, 21 -> ManeuverType.Left
    16, 24 -> ManeuverType.SlightLeft
    25, 37, 38 -> ManeuverType.Merge
    26 -> ManeuverType.RoundaboutEnter
    27 -> ManeuverType.RoundaboutExit
    else -> ManeuverType.Straight
}

/** Decodes Google's encoded-polyline format at the 1e-6 precision Valhalla uses. */
internal fun decodePolyline6(s: String): List<LatLng> {
    val out = ArrayList<LatLng>()
    var i = 0
    var lat = 0L
    var lng = 0L
    while (i < s.length) {
        for (axis in 0..1) {
            var shift = 0
            var acc = 0L
            do {
                val b = s[i++].code - 63
                acc = acc or ((b and 0x1F).toLong() shl shift)
                shift += 5
            } while (b >= 0x20)
            val delta = if (acc and 1L != 0L) (acc shr 1).inv() else acc shr 1
            if (axis == 0) lat += delta else lng += delta
        }
        out += LatLng(lat / 1e6, lng / 1e6)
    }
    return out
}

private const val EARTH_M = 6_371_000.0

/** Great-circle distance in metres. */
internal fun metres(a: LatLng, b: LatLng): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).pow(2)
    return 2 * EARTH_M * asin(sqrt(h))
}
