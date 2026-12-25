package dev.yantra.raidos.bridge.sos

import dev.yantra.raidos.core.model.LatLng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SosMessageTest {
    @Test
    fun `message links the location and fits one SMS`() {
        val m = sosMessage(LatLng(12.9716, 77.5946))
        assertTrue(m.endsWith("https://maps.google.com/?q=12.971600,77.594600"))
        assertTrue(m.length <= 160)
        assertEquals("SOS from RaidOS, I need help. My location is not available.", sosMessage(null))
    }
}
