package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.LatLng
import kotlin.math.cos
import kotlin.math.roundToLong

/** Points kept in a ride's simplified route line. */
const val ROUTE_LINE_POINTS = 200

/** Fixes less accurate than this (in decimetres) are left out of route lines. */
const val ROUTE_MAX_ACCURACY_DM = 500

/**
 * Bounding box of a route, so the History map can query rides by viewport without decoding them.
 *
 * Attributes:
 *     minLat: Southern edge in degrees.
 *     minLng: Western edge in degrees.
 *     maxLat: Northern edge in degrees.
 *     maxLng: Eastern edge in degrees.
 */
data class RouteBounds(val minLat: Double, val minLng: Double, val maxLat: Double, val maxLng: Double)

/** Builds, simplifies and encodes the small uncompressed route line kept for every ride. */
object RouteLine {
    private const val EARTH_RADIUS_M = 6_371_000.0
    private const val CODEC_SCALE = 1e5

    /**
     * Turns a ride's GPS fixes into its simplified route line.
     *
     * Args:
     *     gps: The ride's fixes in time order.
     *     maxPoints: Upper bound on the points kept.
     *
     * Returns:
     *     At most [maxPoints] positions, always including the first and last good fix.
     */
    fun fromSamples(gps: List<GpsSample>, maxPoints: Int = ROUTE_LINE_POINTS): List<LatLng> =
        simplify(gps.filter { it.accuracyDm <= ROUTE_MAX_ACCURACY_DM }.map { it.position }, maxPoints)

    /**
     * Douglas–Peucker simplification to a fixed point budget.
     *
     * Each point gets the deviation Douglas–Peucker measured when it split its segment, and the
     * [maxPoints] most significant points are kept. A budget gives every ride the same small size,
     * which a distance tolerance would not.
     *
     * Args:
     *     points: Route in order.
     *     maxPoints: Upper bound on the points kept; at least 2.
     *
     * Returns:
     *     The kept points, in their original order.
     */
    fun simplify(points: List<LatLng>, maxPoints: Int): List<LatLng> {
        require(maxPoints >= 2) { "maxPoints must be at least 2" }
        if (points.size <= maxPoints) return points
        val (xs, ys) = project(points)
        val significance = DoubleArray(points.size)
        significance[0] = Double.POSITIVE_INFINITY
        significance[points.lastIndex] = Double.POSITIVE_INFINITY
        val stack = ArrayDeque<Long>()
        stack.addLast(pack(0, points.lastIndex))
        while (stack.isNotEmpty()) {
            val seg = stack.removeLast()
            val a = (seg ushr 32).toInt()
            val b = seg.toInt()
            if (b - a < 2) continue
            var best = -1
            var bestDist = -1.0
            for (i in a + 1 until b) {
                val d = segmentDistanceSq(xs, ys, i, a, b)
                if (d > bestDist) {
                    bestDist = d
                    best = i
                }
            }
            significance[best] = bestDist
            stack.addLast(pack(a, best))
            stack.addLast(pack(best, b))
        }
        val keep = significance.indices.sortedByDescending { significance[it] }.take(maxPoints).sorted()
        return keep.map(points::get)
    }

    /**
     * Encodes a route line as zigzag varint deltas of 1e-5 degrees (about 1 m).
     *
     * Args:
     *     points: The route line.
     *
     * Returns:
     *     Bytes for the database column; about 2–4 bytes per point.
     */
    fun encode(points: List<LatLng>): ByteArray {
        val sink = ByteSink(points.size * 4 + 4)
        sink.writeVarLong(points.size.toLong())
        var lat = 0L
        var lng = 0L
        for (p in points) {
            val qLat = (p.lat * CODEC_SCALE).roundToLong()
            val qLng = (p.lng * CODEC_SCALE).roundToLong()
            sink.writeSignedVarLong(qLat - lat)
            sink.writeSignedVarLong(qLng - lng)
            lat = qLat
            lng = qLng
        }
        return sink.toByteArray()
    }

    /**
     * Decodes bytes written by [encode].
     *
     * Raises:
     *     CorruptRideException: The bytes are not a valid route line.
     */
    fun decode(bytes: ByteArray): List<LatLng> {
        val src = ByteSource(bytes)
        val n = src.readCount()
        var lat = 0L
        var lng = 0L
        return List(n) {
            lat += src.readSignedVarLong()
            lng += src.readSignedVarLong()
            LatLng(lat / CODEC_SCALE, lng / CODEC_SCALE)
        }
    }

    /** Returns the bounding box of [points], or null when there are none. */
    fun bounds(points: List<LatLng>): RouteBounds? {
        if (points.isEmpty()) return null
        return RouteBounds(
            minLat = points.minOf { it.lat },
            minLng = points.minOf { it.lng },
            maxLat = points.maxOf { it.lat },
            maxLng = points.maxOf { it.lng },
        )
    }

    // Equirectangular projection around the route's mean latitude: accurate to well under 1% over
    // the size of a ride and far cheaper than haversine in the inner loop.
    private fun project(points: List<LatLng>): Pair<DoubleArray, DoubleArray> {
        val k = cos(Math.toRadians(points.sumOf { it.lat } / points.size))
        val xs = DoubleArray(points.size) { Math.toRadians(points[it].lng) * k * EARTH_RADIUS_M }
        val ys = DoubleArray(points.size) { Math.toRadians(points[it].lat) * EARTH_RADIUS_M }
        return xs to ys
    }

    private fun segmentDistanceSq(xs: DoubleArray, ys: DoubleArray, p: Int, a: Int, b: Int): Double {
        val dx = xs[b] - xs[a]
        val dy = ys[b] - ys[a]
        val len = dx * dx + dy * dy
        val t = if (len == 0.0) 0.0 else (((xs[p] - xs[a]) * dx + (ys[p] - ys[a]) * dy) / len).coerceIn(0.0, 1.0)
        val ex = xs[a] + t * dx - xs[p]
        val ey = ys[a] + t * dy - ys[p]
        return ex * ex + ey * ey
    }

    private fun pack(a: Int, b: Int): Long = (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)
}
