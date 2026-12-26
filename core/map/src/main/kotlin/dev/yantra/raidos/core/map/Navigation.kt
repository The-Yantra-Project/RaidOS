package dev.yantra.raidos.core.map

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.yantra.raidos.core.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow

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

/** Live turn-by-turn for one route; progress is published on [NavFeed]. */
interface Guidance {
    /**
     * Routes to a place and starts guidance.
     *
     * Args:
     *     activity: Hosts any dialog the provider must show first, such as its terms.
     *     destination: Where to go.
     *
     * Returns:
     *     Null once guidance runs, otherwise why it could not start, for the rider to read.
     */
    suspend fun start(activity: Activity, destination: Place): String?

    suspend fun stop()
}

/** What an in-app provider is doing right now; the ride service sends [maneuver] to the cluster. */
object NavFeed {
    val active = MutableStateFlow(false)
    val maneuver = MutableStateFlow<Maneuver?>(null)

    /** The route line, for providers whose route RaidOS draws on its own map; empty otherwise. */
    val route = MutableStateFlow<List<LatLng>>(emptyList())
}

/** Builds a provider that lives in an on-demand module, which the app loads by class name. */
interface NavProviderFactory {
    /**
     * Returns:
     *     The provider, or null when it is not configured (for example a missing API key).
     */
    fun create(context: Context): NavProvider?
}

/** The rider's provider choice, kept across launches. */
object NavPrefs {
    private const val PREFS = "nav"
    private const val KEY = "provider"

    fun get(context: Context): NavProviderId = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY, null)
        ?.let { runCatching { NavProviderId.valueOf(it) }.getOrNull() }
        ?: NavProviderId.GoogleMapsApp

    fun set(context: Context, id: NavProviderId) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, id.name).apply()
    }
}

/**
 * What to draw on a map. The camera fits everything drawn; with nothing drawn it shows India.
 *
 * Attributes:
 *     routes: Lines to draw, such as ride tracks.
 *     me: Where the rider is, drawn as a position symbol.
 *     meBearingDeg: Heading while moving, which turns the position symbol into an arrow.
 *     bike: Where the bike is parked, drawn as a bike symbol.
 *     followMe: Keeps the camera on the rider, heading up, instead of fitting everything.
 */
data class MapContent(
    val routes: List<List<LatLng>> = emptyList(),
    val me: LatLng? = null,
    val meBearingDeg: Float? = null,
    val bike: LatLng? = null,
    val followMe: Boolean = false,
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

/**
 * Google Cloud credentials the rider types into Settings, kept in app-private storage.
 *
 * The Maps API key drives the Google navigation provider; the OAuth client ID is for Drive sync.
 */
object GoogleCloudKeys {
    private const val PREFS = "google_cloud"
    private const val MAPS_KEY = "maps_api_key"
    private const val CLIENT_ID = "oauth_client_id"

    fun mapsApiKey(context: Context): String? = read(context, MAPS_KEY)

    fun oauthClientId(context: Context): String? = read(context, CLIENT_ID)

    /**
     * Args:
     *     mapsApiKey: Maps API key; blank clears it.
     *     oauthClientId: OAuth client ID; blank clears it.
     */
    fun set(context: Context, mapsApiKey: String, oauthClientId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(MAPS_KEY, mapsApiKey.trim())
            .putString(CLIENT_ID, oauthClientId.trim())
            .apply()
    }

    private fun read(context: Context, key: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null)?.takeIf { it.isNotBlank() }
}
