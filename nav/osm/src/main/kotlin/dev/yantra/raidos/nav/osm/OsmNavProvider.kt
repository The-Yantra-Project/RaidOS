package dev.yantra.raidos.nav.osm

import android.app.Activity
import android.content.Context
import dev.yantra.raidos.core.location.FusedLocationSource
import dev.yantra.raidos.core.location.SamplingProfile
import dev.yantra.raidos.core.map.Guidance
import dev.yantra.raidos.core.map.Maneuver
import dev.yantra.raidos.core.map.ManeuverType
import dev.yantra.raidos.core.map.NavFeed
import dev.yantra.raidos.core.map.NavProvider
import dev.yantra.raidos.core.map.NavProviderId
import dev.yantra.raidos.core.map.Place
import dev.yantra.raidos.core.map.PlaceSearch
import dev.yantra.raidos.core.model.LatLng
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val FIRST_FIX_MS = 20_000L
private const val REROUTE_GAP_MS = 15_000L
private const val ARRIVED_SHOWN_MS = 10_000L

/**
 * The OSM stack: Photon search, Valhalla routes and RaidOS's own guidance on the MapLibre map.
 *
 * Args:
 *     context: Any context; the application context is kept.
 */
class OsmNavProvider(context: Context) : NavProvider {
    override val id = NavProviderId.Osm
    override val search: PlaceSearch = PhotonSearch
    override val guidance: Guidance = OsmGuidance(context.applicationContext)
    override val map = OsmMapSurface
}

/** Follows the rider along a Valhalla route, rerouting when they leave it. */
private class OsmGuidance(context: Context) : Guidance {
    // shortcut: fixes keep flowing with the screen off only while the ride service runs; add a location foreground service if riders navigate with the bike off.
    private val location = FusedLocationSource(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override suspend fun start(activity: Activity, destination: Place): String? {
        val to = destination.position ?: return "This place has no position"
        if (!location.hasPermission()) return "Needs location access"
        val here = withTimeoutOrNull(FIRST_FIX_MS) { location.fixes(SamplingProfile.Ride).first() }
            ?: return "Waiting for your location"
        val route = ValhallaRouter.route(here.position, to) ?: return "No route found, or no network"
        stop()
        NavFeed.route.value = route.line
        NavFeed.active.value = true
        job = scope.launch {
            follow(route, to)
            delay(ARRIVED_SHOWN_MS)
            clear()
        }
        return null
    }

    override suspend fun stop() {
        job?.cancel()
        job = null
        clear()
    }

    private suspend fun follow(first: OsmRoute, to: LatLng) {
        var tracker = RouteTracker(first)
        var reroutedAt = 0L
        location.fixes(SamplingProfile.Ride).first { fix ->
            val now = System.currentTimeMillis()
            val p = tracker.update(fix.position, fix.accuracyM, now)
            if (p.arrived) {
                NavFeed.maneuver.value = Maneuver(ManeuverType.Arrive, 0, null, now, 0)
            } else {
                p.next?.let { NavFeed.maneuver.value = it }
            }
            // The last turn stays on the cluster while the new route loads.
            if (p.offRoute && now - reroutedAt > REROUTE_GAP_MS) {
                reroutedAt = now
                ValhallaRouter.route(fix.position, to)?.let {
                    tracker = RouteTracker(it)
                    NavFeed.route.value = it.line
                }
            }
            p.arrived
        }
    }

    private fun clear() {
        NavFeed.active.value = false
        NavFeed.maneuver.value = null
        NavFeed.route.value = emptyList()
    }
}
