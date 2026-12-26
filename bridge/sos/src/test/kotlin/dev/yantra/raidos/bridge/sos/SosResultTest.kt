package dev.yantra.raidos.bridge.sos

import kotlin.test.Test
import kotlin.test.assertEquals

class SosResultTest {
    @Test
    fun `result says how many went out and whether location was in it`() {
        assertEquals("Sent to all 2 contacts.", sosResult(2, 2, withLocation = true))
        assertEquals(
            "Sent to your emergency contact. Location was not available.",
            sosResult(1, 1, withLocation = false),
        )
        assertEquals("Sent to 1 of 3 contacts. Check your SIM for the rest.", sosResult(1, 3, withLocation = true))
        assertEquals(
            "Could not send. Check that your SIM can send SMS and has balance.",
            sosResult(0, 2, withLocation = false),
        )
    }
}
