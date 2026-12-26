package dev.yantra.raidos.nav.google

import android.content.Context
import android.content.pm.PackageManager
import com.google.android.libraries.navigation.NavigationApi
import dev.yantra.raidos.core.map.GoogleCloudKeys
import dev.yantra.raidos.core.map.Guidance
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.core.map.NavProvider
import dev.yantra.raidos.core.map.NavProviderFactory
import dev.yantra.raidos.core.map.NavProviderId
import dev.yantra.raidos.core.map.PlaceSearch

/** Entry point that the app loads by class name once this on-demand module is installed. */
class GoogleNavProviderEntry : NavProviderFactory {
    override fun create(context: Context): NavProvider? {
        val app = context.applicationContext
        val key = GoogleCloudKeys.mapsApiKey(app) ?: buildKey(app) ?: return null
        if (appliedKey == null) {
            NavigationApi.setApiKey(key)
            appliedKey = key
        }
        return object : NavProvider {
            override val id = NavProviderId.GoogleInApp
            override val search: PlaceSearch = GooglePlaceSearch(app, key)
            override val guidance: Guidance = GoogleGuidance(app as android.app.Application)
            override val map: MapSurface = GoogleMapSurface
        }
    }
}

// The SDK takes its key once per process, so a key changed in Settings reaches navigation after a restart.
private var appliedKey: String? = null

/** The Maps API key from local.properties at build time, or null when there was none. */
private fun buildKey(context: Context): String? = context.packageManager
    .getApplicationInfo(
        context.packageName,
        PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
    )
    .metaData
    ?.getString("dev.yantra.raidos.MAPS_API_KEY")
    ?.takeIf { it.isNotBlank() }
