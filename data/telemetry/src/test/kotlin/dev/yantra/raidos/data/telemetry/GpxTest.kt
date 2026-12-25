package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.GpsSample
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class GpxTest {
    @Test
    fun `track points carry position, height and UTC time`() {
        val gpx = toGpx("Ride <1> & co", listOf(GpsSample(0, 129_716_000, 775_946_000, 9_205, 0, 0, 50)))
        assertContains(
            gpx,
            """<trkpt lat="12.9716000" lon="77.5946000"><ele>920.5</ele><time>1970-01-01T00:00:00Z</time></trkpt>""",
        )
        assertContains(gpx, "<name>Ride &lt;1&gt; &amp; co</name>")
        assertEquals(1, Regex("<trkpt ").findAll(gpx).count())
    }
}
