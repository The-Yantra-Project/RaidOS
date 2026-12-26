package dev.yantra.raidos.nav.google

import android.app.Activity
import android.app.Application
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.NavigationUpdatesOptions
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.Waypoint
import dev.yantra.raidos.core.map.Guidance
import dev.yantra.raidos.core.map.NavFeed
import dev.yantra.raidos.core.map.Place
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Two-wheeler guidance from the Google Navigation SDK.
 *
 * Turn-by-turn data reaches [NavFeed] through [NavUpdatesService]; Google's own map, voice and
 * notification run alongside.
 */
internal class GoogleGuidance(private val app: Application) : Guidance {
    private var navigator: Navigator? = null
    private val arrival = Navigator.ArrivalListener { stopNow() }

    override suspend fun start(activity: Activity, destination: Place): String? {
        if (!NavigationApi.areTermsAccepted(app) && !acceptTerms(activity)) return "Google's terms were not accepted"
        val nav = navigator ?: connect().getOrElse { return it.message }.also { navigator = it }
        val waypoint = try {
            Waypoint.builder().setTitle(destination.title).apply {
                val p = destination.position
                if (p != null) setLatLng(p.lat, p.lng) else setPlaceIdString(destination.id)
            }.build()
        } catch (_: Waypoint.UnsupportedPlaceIdException) {
            return "Google can't route to this place"
        }
        val status = suspendCancellableCoroutine { c ->
            nav.setDestination(waypoint, RoutingOptions().travelMode(RoutingOptions.TravelMode.TWO_WHEELER)) {
                c.resume(it.routeStatus)
            }
        }
        if (status != Navigator.RouteStatus.OK) return routeError(status)
        val feed = NavigationUpdatesOptions.builder()
            .setNumNextStepsToPreview(0)
            .setGeneratedStepImagesType(NavigationUpdatesOptions.GeneratedStepImagesType.NONE)
            .build()
        nav.registerServiceForNavUpdates(app.packageName, NavUpdatesService::class.java.name, feed)
        nav.addArrivalListener(arrival)
        nav.startGuidance()
        NavFeed.active.value = true
        return null
    }

    override suspend fun stop() = stopNow()

    private fun stopNow() {
        navigator?.run {
            removeArrivalListener(arrival)
            unregisterServiceForNavUpdates()
            stopGuidance()
            clearDestinations()
        }
        NavFeed.active.value = false
        NavFeed.maneuver.value = null
    }

    private suspend fun acceptTerms(activity: Activity): Boolean = suspendCancellableCoroutine { c ->
        NavigationApi.showTermsAndConditionsDialog(activity, "RaidOS") { c.resume(it) }
    }

    private suspend fun connect(): Result<Navigator> = suspendCancellableCoroutine { c ->
        NavigationApi.getNavigator(
            app,
            object : NavigationApi.NavigatorListener {
                override fun onNavigatorReady(navigator: Navigator) = c.resume(Result.success(navigator))

                override fun onError(errorCode: Int) =
                    c.resume(Result.failure(IllegalStateException(navigatorError(errorCode))))
            },
        )
    }
}

private fun navigatorError(code: Int) = when (code) {
    NavigationApi.ErrorCode.NOT_AUTHORIZED -> "The Maps API key is not allowed to use the Navigation SDK"
    NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> "Google's terms were not accepted"
    NavigationApi.ErrorCode.NETWORK_ERROR -> "No network"
    NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> "Needs location access"
    else -> "Google navigation failed ($code)"
}

private fun routeError(status: Navigator.RouteStatus) = when (status) {
    Navigator.RouteStatus.NO_ROUTE_FOUND -> "No route found"
    Navigator.RouteStatus.NETWORK_ERROR, Navigator.RouteStatus.ROUTING_TIMEOUT -> "No network"
    Navigator.RouteStatus.QUOTA_CHECK_FAILED -> "The Maps API key is out of quota or has no billing"
    Navigator.RouteStatus.LOCATION_DISABLED, Navigator.RouteStatus.LOCATION_UNKNOWN -> "Waiting for your location"
    else -> "Route failed ($status)"
}
