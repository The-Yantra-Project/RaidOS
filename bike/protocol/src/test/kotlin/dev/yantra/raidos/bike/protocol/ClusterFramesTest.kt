package dev.yantra.raidos.bike.protocol

import kotlin.test.Test
import kotlin.test.assertEquals

class ClusterFramesTest {
    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF

    @Test
    fun `cluster text keeps letters, digits and single spaces`() {
        assertEquals("Cafe Mysuru Rd", clusterText("Café — Mysuru  Rd."))
        assertEquals("Outer Ring Road S", clusterText("Outer Ring Road Service Lane"))
    }

    @Test
    fun `control frame packs distances, arrow and status`() {
        val f = navControlFrame(ClusterArrow.RIGHT, nextM = 300, minutesLeft = 12, leftM = 70_000, text = "Turn right")
        assertEquals(listOf(0x5A, 0x4E, 0x01, 0x2C, 0x00, 0x0C, 0x01, 0x11, 0x70, 3, 1, 1), (0..11).map { f.u(it) })
        assertEquals(1, f.u(14))
        assertEquals(0xFF, f.u(19))
    }

    @Test
    fun `status follows the distance and side of the turn`() {
        assertEquals(4, navStatus(ClusterArrow.RIGHT, 40, "Turn right"))
        assertEquals(3, navStatus(ClusterArrow.LEFT, 40, "Turn left"))
        assertEquals(5, navStatus(ClusterArrow.STRAIGHT, 2_000, "Continue"))
        assertEquals(0, navStatus(ClusterArrow.ROUNDABOUT_STRAIGHT, 40, "Roundabout"))
        assertEquals(8, navStatus(ClusterArrow.ARRIVE, 0, "Arrive"))
        assertEquals(0, navControlFrame(ClusterArrow.ARRIVE, 500, 0, 0, "").u(3))
    }

    @Test
    fun `text frames carry the cleaned text`() {
        val f = callerFrame("Rahul Sharma")
        assertEquals(listOf(0x5B, 0x43), (0..1).map { f.u(it) })
        assertEquals("Rahul Sharma", String(f, 2, 12, Charsets.US_ASCII))
        assertEquals(0x4F, navTextFrame("MG Road").u(1))
    }
}
