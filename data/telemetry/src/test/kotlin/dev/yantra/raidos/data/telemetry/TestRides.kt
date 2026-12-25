package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.BikeChannel
import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.RideSamples
import kotlin.random.Random

/** A plausible ride: 1 Hz GPS wandering through a city plus 10 Hz RPM and occasional gear changes. */
internal fun sampleRide(seconds: Int = 3600, seed: Int = 7): RideSamples {
    val rnd = Random(seed)
    val t0 = 1_766_000_000_000L
    var lat = 129_716_000
    var lng = 775_946_000
    var bearing = 900
    val gps =
        List(seconds) { i ->
            bearing = (bearing + rnd.nextInt(-40, 41) + 3600) % 3600
            lat += rnd.nextInt(-60, 61)
            lng += rnd.nextInt(-60, 61)
            GpsSample(
                tMs = t0 + i * 1000L + rnd.nextInt(-3, 4),
                latE7 = lat,
                lngE7 = lng,
                altDm = 9200 + rnd.nextInt(-5, 6),
                speedCmS = rnd.nextInt(0, 2000),
                bearingDeci = bearing,
                accuracyDm = rnd.nextInt(30, 80),
            )
        }
    var rpm = 3000
    val bike = ArrayList<BikeSample>()
    for (i in 0 until seconds * 10) {
        rpm = (rpm + rnd.nextInt(-150, 151)).coerceIn(1200, 9000)
        bike += BikeSample(t0 + i * 100L, BikeChannel.Rpm.id, rpm)
        if (i % 300 == 0) bike += BikeSample(t0 + i * 100L, BikeChannel.Gear.id, rnd.nextInt(0, 6))
    }
    return RideSamples(gps, bike)
}
