package dev.yantra.raidos.domain.trip

import dev.yantra.raidos.core.model.BikeChannel
import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.RideSamples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TripStatsTest {
    // 0.0009 degrees of latitude is about 100 m.
    private fun fix(tS: Long, latE7: Int, speedCmS: Int, accuracyDm: Int = 50) =
        GpsSample(tS * 1000, latE7, 775_946_000, 0, speedCmS, 0, accuracyDm)

    @Test
    fun `distance, top and average speed come from moving fixes`() {
        val gps = (0..10).map { fix(it * 10L, 129_716_000 + it * 9_000, 1_000) }
        val stats = tripStats(RideSamples(gps, emptyList()))
        assertEquals(1_000.0, stats.distanceM, 5.0)
        assertEquals(36f, stats.topSpeedKmh, 0.01f)
        assertEquals(100_000L, stats.movingMs)
        assertEquals(36f, stats.avgSpeedKmh, 0.5f)
    }

    @Test
    fun `drift while stopped and inaccurate fixes add nothing`() {
        val stopped = (0..5).map { fix(it.toLong(), 129_716_000 + it * 50, 20) }
        val jump = fix(6, 130_000_000, 3_000, accuracyDm = 900)
        val stats = tripStats(RideSamples(stopped + jump, emptyList()))
        assertEquals(0.0, stats.distanceM)
        assertEquals(0.72f, stats.topSpeedKmh, 0.01f)
        assertEquals(0f, stats.avgSpeedKmh)
    }

    @Test
    fun `long gaps count distance but not moving time`() {
        val gps = listOf(fix(0, 129_716_000, 1_000), fix(60, 129_725_000, 1_000))
        val stats = tripStats(RideSamples(gps, emptyList()))
        assertEquals(100.0, stats.distanceM, 1.0)
        assertEquals(0L, stats.movingMs)
    }

    @Test
    fun `max rpm comes from bike samples only when present`() {
        val bike = listOf(BikeSample(0, BikeChannel.Rpm.id, 4_200), BikeSample(1, BikeChannel.Gear.id, 9_999))
        assertEquals(4_200, tripStats(RideSamples(emptyList(), bike)).maxRpm)
        assertNull(tripStats(RideSamples.Empty).maxRpm)
    }

    @Test
    fun `bike odometer and speed win over gps`() {
        val bike =
            listOf(
                BikeSample(0, BikeChannel.OdometerM.id, 1_000_000),
                BikeSample(0, BikeChannel.SpeedKmh.id, 30),
                BikeSample(5_000, BikeChannel.SpeedKmh.id, 42),
                BikeSample(10_000, BikeChannel.SpeedKmh.id, 0),
                BikeSample(60_000, BikeChannel.OdometerM.id, 1_000_100),
            )
        val gps = (0..10).map { fix(it * 10L, 129_716_000 + it * 9_000, 1_000) }
        val stats = tripStats(RideSamples(gps, bike))
        assertEquals(100.0, stats.distanceM)
        assertEquals(42f, stats.topSpeedKmh)
        assertEquals(10_000L, stats.movingMs)
        assertEquals(36f, stats.avgSpeedKmh, 0.01f)
    }
}
