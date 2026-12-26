package dev.yantra.raidos.core.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.yantra.raidos.core.model.LatLng
import kotlinx.coroutines.flow.Flow

/** The three navigation providers the user can switch between in Settings. */
enum class NavProviderId { GoogleMapsApp, GoogleInApp, Osm }

/** The kind of turn shown on the cluster. */
enum class ManeuverType {
    Straight,
    SlightLeft,
    Left,
    SharpLeft,
    SlightRight,
    Right,
    SharpRight,
    UTurn,
    RoundaboutEnter,
    RoundaboutExit,
    Merge,
    Fork,
    Arrive,
}

/**
 * Provider-neutral next-turn instruction; every provider converts to this before it
 * reaches the bike.
 *
 * Attributes:
 *     distanceM: Distance to the maneuver in metres.
 *     street: Street to turn onto, if known.
 *     etaMs: Arrival time in epoch milliseconds, if known.
 *     remainingM: Distance left to the destination in metres, if known.
 */
data class Maneuver(
    val type: ManeuverType,
    val distanceM: Int,
    val street: String?,
    val etaMs: Long?,
    val remainingM: Int?,
)

/** A search result the user can navigate to. */
data class Place(val id: String, val title: String, val subtitle: String?, val position: LatLng?)

/** Destination search for the landing screen. */
interface PlaceSearch {
    /**
     * Args:
     *     query: Text typed by the user.
     *     near: Bias results towards this point.
     *
     * Returns:
     *     Suggestions, best first.
     */
    suspend fun suggest(query: String, near: LatLng?): List<Place>
}

/** Live turn-by-turn for one route. */
interface Guidance {
    /** Next maneuver, updated as the rider moves; completes on arrival or cancel. */
    val maneuvers: Flow<Maneuver>

    /**
     * Starts guidance.
     *
     * Args:
     *     destination: Where to go.
     */
    suspend fun start(destination: Place)

    suspend fun stop()
}

/**
 * What to draw on a map. The camera fits everything drawn; with nothing drawn it shows India.
 *
 * Attributes:
 *     routes: Lines to draw, such as ride tracks.
 *     me: Where the rider is, drawn as a position symbol.
 *     meBearingDeg: Heading while moving, which turns the position symbol into an arrow.
 *     bike: Where the bike is parked, drawn as a bike symbol.
 */
data class MapContent(
    val routes: List<List<LatLng>> = emptyList(),
    val me: LatLng? = null,
    val meBearingDeg: Float? = null,
    val bike: LatLng? = null,
)

/** Map surface; each provider draws with its own SDK. */
interface MapSurface {
    /**
     * Args:
     *     content: Routes and symbols to draw.
     */
    @Composable
    fun Map(content: MapContent, modifier: Modifier)
}

/** One switchable navigation stack. Search, guidance and map always come from the same provider. */
interface NavProvider {
    val id: NavProviderId
    val search: PlaceSearch
    val guidance: Guidance
    val map: MapSurface
}
