package dev.yantra.raidos.data.repo

import android.content.Context
import dev.yantra.raidos.data.db.RaidOsDatabase
import dev.yantra.raidos.data.telemetry.CompactRidesWorker
import dev.yantra.raidos.data.telemetry.RideFileStore
import dev.yantra.raidos.data.telemetry.RideSampleCache
import dev.yantra.raidos.data.telemetry.ridesDir

/**
 * Entry point to storage. Everything opens lazily, so creating this costs nothing at app start.
 *
 * Args:
 *     context: Application context.
 */
class DataLayer(private val context: Context) {
    internal val database: RaidOsDatabase by lazy { RaidOsDatabase.get(context) }
    internal val rideFiles: RideFileStore by lazy { RideFileStore(context.ridesDir()) }
    internal val rideCache: RideSampleCache by lazy { RideSampleCache(rideFiles) }

    /** Schedules background upkeep (daily ride compaction); safe to call on every start. */
    fun scheduleMaintenance() = CompactRidesWorker.schedule(context)
}
