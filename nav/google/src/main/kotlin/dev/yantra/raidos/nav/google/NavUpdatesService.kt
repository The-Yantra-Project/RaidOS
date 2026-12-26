package dev.yantra.raidos.nav.google

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Messenger
import com.google.android.libraries.mapsplatform.turnbyturn.TurnByTurnManager
import com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver as G
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import dev.yantra.raidos.core.map.Maneuver
import dev.yantra.raidos.core.map.ManeuverType
import dev.yantra.raidos.core.map.NavFeed

/** Receives the Navigation SDK's turn-by-turn feed and publishes it on [NavFeed]. */
class NavUpdatesService : Service() {
    private val turnByTurn = TurnByTurnManager.createInstance()
    private val messenger = Messenger(
        Handler(Looper.getMainLooper()) { msg ->
            if (msg.what == TurnByTurnManager.MSG_NAV_INFO) {
                val info = turnByTurn.readNavInfoFromBundle(msg.data)
                // A reroute keeps the last turn on the cluster rather than blanking it.
                if (info.navState !=
                    NavState.REROUTING
                ) {
                    NavFeed.maneuver.value = info.toManeuver(System.currentTimeMillis())
                }
            }
            true
        },
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder
}

/**
 * Converts one feed update.
 *
 * Args:
 *     nowMs: Current time, to turn seconds left into an arrival time.
 *
 * Returns:
 *     The next maneuver, or null when guidance has stopped.
 */
internal fun NavInfo.toManeuver(nowMs: Long): Maneuver? {
    val step = currentStep ?: return null
    if (navState == NavState.STOPPED) return null
    return Maneuver(
        type = maneuverType(step.maneuver),
        distanceM = distanceToCurrentStepMeters ?: 0,
        street = step.simpleRoadName ?: step.fullRoadName,
        etaMs = timeToFinalDestinationSeconds?.let { nowMs + it * 1000L },
        remainingM = distanceToFinalDestinationMeters,
    )
}

/** Maps the SDK's 66 maneuvers onto the few arrows the cluster can show. */
internal fun maneuverType(m: Int): ManeuverType = when (m) {
    G.DESTINATION, G.DESTINATION_LEFT, G.DESTINATION_RIGHT -> ManeuverType.Arrive

    G.TURN_LEFT, G.ON_RAMP_LEFT, G.OFF_RAMP_LEFT -> ManeuverType.Left

    G.TURN_RIGHT, G.ON_RAMP_RIGHT, G.OFF_RAMP_RIGHT -> ManeuverType.Right

    G.TURN_KEEP_LEFT, G.TURN_SLIGHT_LEFT, G.ON_RAMP_KEEP_LEFT, G.ON_RAMP_SLIGHT_LEFT,
    G.OFF_RAMP_KEEP_LEFT, G.OFF_RAMP_SLIGHT_LEFT,
    -> ManeuverType.SlightLeft

    G.TURN_KEEP_RIGHT, G.TURN_SLIGHT_RIGHT, G.ON_RAMP_KEEP_RIGHT, G.ON_RAMP_SLIGHT_RIGHT,
    G.OFF_RAMP_KEEP_RIGHT, G.OFF_RAMP_SLIGHT_RIGHT,
    -> ManeuverType.SlightRight

    G.TURN_SHARP_LEFT, G.ON_RAMP_SHARP_LEFT, G.OFF_RAMP_SHARP_LEFT -> ManeuverType.SharpLeft

    G.TURN_SHARP_RIGHT, G.ON_RAMP_SHARP_RIGHT, G.OFF_RAMP_SHARP_RIGHT -> ManeuverType.SharpRight

    G.TURN_U_TURN_CLOCKWISE, G.TURN_U_TURN_COUNTERCLOCKWISE, G.ON_RAMP_U_TURN_CLOCKWISE,
    G.ON_RAMP_U_TURN_COUNTERCLOCKWISE, G.OFF_RAMP_U_TURN_CLOCKWISE, G.OFF_RAMP_U_TURN_COUNTERCLOCKWISE,
    G.ROUNDABOUT_U_TURN_CLOCKWISE, G.ROUNDABOUT_U_TURN_COUNTERCLOCKWISE,
    -> ManeuverType.UTurn

    G.MERGE_UNSPECIFIED, G.MERGE_LEFT, G.MERGE_RIGHT -> ManeuverType.Merge

    G.FORK_LEFT, G.FORK_RIGHT -> ManeuverType.Fork

    G.ROUNDABOUT_EXIT_CLOCKWISE, G.ROUNDABOUT_EXIT_COUNTERCLOCKWISE -> ManeuverType.RoundaboutExit

    in G.ROUNDABOUT_CLOCKWISE..G.ROUNDABOUT_SHARP_RIGHT_COUNTERCLOCKWISE -> ManeuverType.RoundaboutEnter

    else -> ManeuverType.Straight
}
