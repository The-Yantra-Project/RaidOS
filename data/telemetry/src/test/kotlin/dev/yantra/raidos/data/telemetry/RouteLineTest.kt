package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.LatLng
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RouteLineTest {
    @Test
    fun `short routes are kept as they are`() {
        val pts = List(10) { LatLng(12.9 + it * 1e-4, 77.5) }
        assertEquals(pts, RouteLine.simplify(pts, 200))
    }

    @Test
    fun `long routes shrink to the budget and keep both ends`() {
        val gps = sampleRide().gps
        val line = RouteLine.fromSamples(gps)
        assertEquals(ROUTE_LINE_POINTS, line.size)
        assertEquals(gps.first().position, line.first())
        assertEquals(gps.last().position, line.last())
    }

    @Test
    fun `corners survive and straight stretches collapse`() {
        val east = List(500) { LatLng(12.9, 77.5 + it * 1e-5) }
        val north = List(500) { LatLng(12.9 + (it + 1) * 1e-5, 77.5 + 499e-5) }
        val line = RouteLine.simplify(east + north, 3)
        assertEquals(listOf(east.first(), east.last(), north.last()), line)
    }

    @Test
    fun `inaccurate fixes are left out`() {
        val good = GpsSample(0, 129_000_000, 775_000_000, 0, 0, 0, 50)
        val bad = good.copy(tMs = 1, latE7 = 130_000_000, accuracyDm = ROUTE_MAX_ACCURACY_DM + 1)
        assertEquals(listOf(good.position), RouteLine.fromSamples(listOf(good, bad)))
    }

    @Test
    fun `encoding keeps positions within about a metre`() {
        val line = RouteLine.fromSamples(sampleRide().gps)
        val decoded = RouteLine.decode(RouteLine.encode(line))
        assertEquals(line.size, decoded.size)
        line.zip(decoded).forEach { (a, b) ->
            assertTrue(abs(a.lat - b.lat) <= 5.1e-6 && abs(a.lng - b.lng) <= 5.1e-6, "$a vs $b")
        }
        assertTrue(RouteLine.encode(line).size < line.size * 6)
    }

    @Test
    fun `bounds cover every point`() {
        val pts = listOf(LatLng(1.0, 5.0), LatLng(-2.0, 7.0), LatLng(3.0, 6.0))
        assertEquals(RouteBounds(-2.0, 5.0, 3.0, 7.0), RouteLine.bounds(pts))
        assertEquals(null, RouteLine.bounds(emptyList()))
    }
}
