package dev.yantra.raidos.bike.link

import dev.yantra.raidos.bike.protocol.BikeFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The bike as the screens see it: link state plus the latest reading of each value.
 *
 * Attributes:
 *     rideMode: 0 = Eco, 1 = Power, null until the bike reports it.
 */
data class LiveBike(
    val link: LinkState = LinkState.Off,
    val speedKmh: Int? = null,
    val rpm: Int? = null,
    val fuelBars: Int? = null,
    val gear: Int? = null,
    val rideMode: Int? = null,
    val avgKmpl: Int? = null,
    val batteryTenthV: Int? = null,
    val tripBTenthKm: Int? = null,
)

/** Process-wide live bike state, written by the ride service and read by the screens. */
object BikeLive {
    private val _bike = MutableStateFlow(LiveBike())
    val bike: StateFlow<LiveBike> = _bike.asStateFlow()

    /** Records a link change; readings are cleared when the link is not ready, so nothing stale shows. */
    fun onLink(state: LinkState) = _bike.update {
        if (state ==
            LinkState.Ready
        ) {
            it.copy(link = state)
        } else {
            LiveBike(state)
        }
    }

    /** Folds one decoded frame into the live state. */
    fun onFrame(frame: BikeFrame) = _bike.update {
        when (frame) {
            is BikeFrame.Ride -> it.copy(
                speedKmh = frame.speedKmh,
                rpm = frame.rpm,
                fuelBars = frame.fuelBars ?: it.fuelBars,
                rideMode = frame.rideMode ?: it.rideMode,
                avgKmpl = frame.avgKmpl ?: it.avgKmpl,
            )

            is BikeFrame.State -> it.copy(gear = frame.gear)

            is BikeFrame.Engine -> it.copy(batteryTenthV = frame.batteryTenthV)

            is BikeFrame.Economy -> it.copy(tripBTenthKm = frame.tripBTenthKm)
        }
    }
}
