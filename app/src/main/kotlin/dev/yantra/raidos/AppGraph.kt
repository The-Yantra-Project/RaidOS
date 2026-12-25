package dev.yantra.raidos

import android.content.Context
import dev.yantra.raidos.core.common.Clock
import dev.yantra.raidos.core.map.NavProviderId
import dev.yantra.raidos.data.repo.DataLayer

/**
 * Manual dependency graph for the whole app; one instance lives in [RaidOsApplication].
 *
 * Args:
 *     context: Application context.
 */
class AppGraph(val context: Context) {
    val clock: Clock = Clock.System
    val defaultNavProvider: NavProviderId = NavProviderId.GoogleMapsApp
    val data = DataLayer(context)
}
