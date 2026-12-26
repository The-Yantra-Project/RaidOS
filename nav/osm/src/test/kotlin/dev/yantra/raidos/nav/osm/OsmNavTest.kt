package dev.yantra.raidos.nav.osm

import dev.yantra.raidos.core.map.ManeuverType
import dev.yantra.raidos.core.model.LatLng
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric only for org.json, which the plain JVM android.jar stubs out.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OsmNavTest {
    private fun fixture(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test
    fun `valhalla route matches its own summary`() {
        val r = assertNotNull(parseValhalla(fixture("valhalla_pune.json")))
        assertTrue(abs(r.lengthM - 2_970) < 60, "length ${r.lengthM}")
        assertEquals(LatLng(18.5204, 73.8567).lat, r.line.first().lat, 0.001)
        assertEquals(
            listOf(ManeuverType.Straight, ManeuverType.Left, ManeuverType.Left, ManeuverType.Right),
            r.steps.take(4).map { it.type },
        )
        assertEquals("Shivaji Road", r.steps[2].street)
        assertEquals(ManeuverType.Arrive, r.steps.last().type)
        assertTrue(r.steps.zipWithNext().all { (a, b) -> a.atM <= b.atM })
    }

    @Test
    fun `photon keeps name, area and position`() {
        val p = parsePhoton(fixture("photon_pune.json")).first()
        assertEquals("osm:W1145089204", p.id)
        assertEquals("Shaniwar Wada", p.title)
        assertEquals("Shivaji Road, Pune, Maharashtra", p.subtitle)
        assertEquals(18.5193826, p.position!!.lat, 1e-7)
    }

    @Test
    fun `polyline6 decodes the reference example`() {
        // Google's documented example, scaled to six decimals.
        val line = decodePolyline6("_izlhA~rlgdF_{geC~ywl@_kwzCn`{nI")
        assertEquals(listOf(38.5 to -120.2, 40.7 to -120.95, 43.252 to -126.453), line.map { it.lat to it.lng })
    }

    @Test
    fun `tracker counts down to the turn, flags off-route and arrives`() {
        // 1 km due north, then a right turn and 500 m east.
        val a = LatLng(18.50, 73.85)
        val b = LatLng(18.50 + 1_000 / 111_195.0, 73.85)
        val c = LatLng(b.lat, b.lng + 500 / (111_195.0 * kotlin.math.cos(Math.toRadians(b.lat))))
        val line = listOf(a, b, c)
        val along = doubleArrayOf(0.0, metres(a, b), metres(a, b) + metres(b, c))
        val route = OsmRoute(
            line,
            along,
            listOf(
                OsmStep(ManeuverType.Straight, null, 0.0),
                OsmStep(ManeuverType.Right, "MG Road", along[1]),
                OsmStep(ManeuverType.Arrive, null, along[2]),
            ),
            timeS = 120.0,
        )
        val t = RouteTracker(route)
        val mid = t.update(LatLng(a.lat + 400 / 111_195.0, a.lng), 5f, 0)
        assertEquals(ManeuverType.Right, mid.next!!.type)
        assertTrue(abs(mid.next.distanceM - 600) <= 2, "${mid.next.distanceM}")
        assertEquals("MG Road", mid.next.street)

        val away = LatLng(a.lat + 500 / 111_195.0, a.lng + 0.001) // about 105 m east of the road
        assertFalse(t.update(away, 5f, 0).offRoute)
        assertFalse(t.update(away, 5f, 0).offRoute)
        assertTrue(t.update(away, 5f, 0).offRoute)

        val past = t.update(LatLng(b.lat, b.lng + 0.001), 5f, 0)
        assertEquals(ManeuverType.Arrive, past.next!!.type)
        assertFalse(past.arrived)
        assertTrue(t.update(c, 5f, 0).arrived)
    }
}
