package dev.yantra.raidos.domain.trip

import kotlin.test.Test
import kotlin.test.assertEquals

class TripStateCodecTest {
    @Test
    fun `every state round-trips`() {
        listOf(
            TripState.Idle,
            TripState.Connected,
            TripState.Riding(10, 2),
            TripState.EngineAutoOff(10, 2, 30),
            TripState.Grace(10, 2, 40),
        ).forEach { assertEquals(it, decodeTripState(it.encode())) }
    }

    @Test
    fun `missing or unreadable text falls back to idle`() {
        listOf(null, "", "riding", "riding:x:1", "grace:1:2", "bogus:1").forEach {
            assertEquals(TripState.Idle, decodeTripState(it))
        }
    }
}
