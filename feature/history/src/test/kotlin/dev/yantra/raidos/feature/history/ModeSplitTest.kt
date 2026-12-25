package dev.yantra.raidos.feature.history

import dev.yantra.raidos.core.model.BikeChannel
import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.RideSamples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ModeSplitTest {
    private fun mode(t: Long, v: Int) = BikeSample(t, BikeChannel.RideMode.id, v)

    @Test
    fun `eco share counts each mode until the next change or the ride end`() {
        val s = RideSamples(emptyList(), listOf(mode(0, 0), mode(300, 1), mode(400, 0)))
        assertEquals(0.9f, modeSplit(s, 1_000)!!, 1e-6f)
    }

    @Test
    fun `no mode readings gives no split`() {
        assertNull(modeSplit(RideSamples(emptyList(), listOf(BikeSample(0, BikeChannel.Rpm.id, 3000))), 1_000))
    }
}
