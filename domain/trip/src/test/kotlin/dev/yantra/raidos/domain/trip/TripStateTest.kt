package dev.yantra.raidos.domain.trip

import kotlin.test.Test
import kotlin.test.assertEquals

class TripStateTest {
    @Test
    fun `trip ends after two minutes of disconnection`() {
        assertEquals(120_000L, TRIP_END_GRACE_MS)
    }
}
