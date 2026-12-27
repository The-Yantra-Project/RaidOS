package dev.yantra.raidos

import android.content.Context
import dev.yantra.raidos.core.common.Clock
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.core.map.NavFeed
import dev.yantra.raidos.core.map.NavPrefs
import dev.yantra.raidos.core.map.NavProvider
import dev.yantra.raidos.core.map.NavProviderFactory
import dev.yantra.raidos.core.map.NavProviderId
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.nav.osm.OsmMapSurface
import dev.yantra.raidos.nav.osm.OsmNavProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val GOOGLE_ENTRY = "dev.yantra.raidos.nav.google.GoogleNavProviderEntry"

/**
 * Manual dependency graph for the whole app; one instance lives in [RaidOsApplication].
 *
 * Args:
 *     context: Application context.
 */
class AppGraph(val context: Context) {
    val clock: Clock = Clock.System
    val data = DataLayer(context)

    /** Map for rides, parking and history, which hold only RaidOS's own data. */
    val map: MapSurface = OsmMapSurface

    private val _navChoice = MutableStateFlow(NavPrefs.get(context))
    private val _nav = MutableStateFlow<NavProvider?>(null)
    private val _navStatus = MutableStateFlow<String?>(null)

    /** Whether this APK includes Google's in-app navigation; only the full APK does. */
    val googleNavAvailable: Boolean = runCatching { Class.forName(GOOGLE_ENTRY) }.isSuccess

    /** The provider picked in Settings. */
    val navChoice: StateFlow<NavProviderId> = _navChoice

    /** The loaded in-app provider; null while the Google Maps app is used. */
    val nav: StateFlow<NavProvider?> = _nav

    /** Why the chosen provider is not ready yet, for Settings to show. */
    val navStatus: StateFlow<String?> = _navStatus

    init {
        load(_navChoice.value)
    }

    /**
     * Switches provider; refused while a route is running, since a switch applies to the next route.
     *
     * Args:
     *     id: The provider to use.
     */
    fun chooseNav(id: NavProviderId) {
        if (NavFeed.active.value) {
            _navStatus.value = "Finish the current route first"
            return
        }
        NavPrefs.set(context, id)
        _navChoice.value = id
        _navStatus.value = null
        _nav.value = null
        load(id)
    }

    private fun load(id: NavProviderId) = when (id) {
        NavProviderId.GoogleInApp -> loadGoogle()
        NavProviderId.Osm -> _nav.value = OsmNavProvider(context)
        NavProviderId.GoogleMapsApp -> Unit
    }

    /** Reloads the Google provider after its keys change in Settings. */
    fun keysChanged() {
        if (_navChoice.value == NavProviderId.GoogleInApp && !NavFeed.active.value) loadGoogle()
    }

    private fun loadGoogle() {
        if (!googleNavAvailable) {
            _navStatus.value = "Not in this APK; install the full APK for Google navigation"
            return
        }
        createGoogle()
    }

    private fun createGoogle() {
        val factory = Class.forName(GOOGLE_ENTRY).getDeclaredConstructor().newInstance() as NavProviderFactory
        _nav.value = factory.create(context)
        _navStatus.value = if (_nav.value == null) "Add a Maps API key under Google Cloud below" else null
    }
}
