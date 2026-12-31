package dev.yantra.raidos.data.repo

import android.content.Context
import androidx.room.InvalidationTracker
import dev.yantra.raidos.core.model.EmergencyContact
import dev.yantra.raidos.core.model.LatLng
import dev.yantra.raidos.core.model.ParkingSpot
import dev.yantra.raidos.core.model.RideSamples
import dev.yantra.raidos.core.model.Trip
import dev.yantra.raidos.data.db.EmergencyContactEntity
import dev.yantra.raidos.data.db.ParkingSpotEntity
import dev.yantra.raidos.data.db.RaidOsDatabase
import dev.yantra.raidos.data.db.SyncColumns
import dev.yantra.raidos.data.telemetry.CompactRidesWorker
import dev.yantra.raidos.data.telemetry.RideFileStore
import dev.yantra.raidos.data.telemetry.RideSampleCache
import dev.yantra.raidos.data.telemetry.RouteLine
import dev.yantra.raidos.data.telemetry.ridesDir
import dev.yantra.raidos.data.telemetry.toGpx
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A finished ride and its route, simplified to at most a few hundred points.
 *
 * Attributes:
 *     route: Empty when the ride had no GPS fixes.
 */
data class RideOnMap(val trip: Trip, val route: List<LatLng>)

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

    /** This phone's sync id, created on first use and kept for the life of the install. */
    val deviceId: String by lazy {
        val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)
        prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("id", it).apply() }
    }

    /** Records the ride in progress. */
    val rideRecorder: RideRecorder by lazy {
        RideRecorder(database.trips(), database.parking(), rideFiles, { deviceId })
    }

    /** Whether a ride is being recorded right now. */
    fun recording(): Flow<Boolean> = database.trips().observeRecording()

    /** Finished rides, newest first, each with its simplified route for maps. */
    fun finishedRides(): Flow<List<RideOnMap>> = database.trips().observeAll().map { all ->
        all.filter { it.endMs != null }.map {
            RideOnMap(
                Trip(it.sync.meta(), it.startMs, it.endMs, it.distanceM, it.idleMs, it.topSpeedKmh),
                it.route?.let(RouteLine::decode).orEmpty(),
            )
        }
    }.flowOn(Dispatchers.Default)

    /**
     * Everything recorded for one ride; reads the raw or packed file off the main thread.
     *
     * Args:
     *     rideId: The trip's id.
     */
    suspend fun rideSamples(rideId: String): RideSamples = withContext(Dispatchers.IO) { rideCache.get(rideId) }

    /**
     * A ride's GPS track as a GPX document.
     *
     * Args:
     *     rideId: The trip's id.
     *     name: Track name inside the file.
     */
    suspend fun rideGpx(rideId: String, name: String): String = toGpx(name, rideSamples(rideId).gps)

    /** The latest parking spot, or null before the first one. */
    fun latestParking(): Flow<ParkingSpot?> = database.parking().observeLatest().map { e ->
        e?.let { ParkingSpot(it.sync.meta(), LatLng(it.lat, it.lng), it.accuracyM, it.savedAtMs, it.note) }
    }

    /**
     * Saves where the bike is now, from the "Park here" button.
     *
     * Args:
     *     position: Where the bike is.
     *     accuracyM: GPS accuracy of [position].
     *     atMs: When it was saved.
     */
    suspend fun saveParking(position: LatLng, accuracyM: Float, atMs: Long) = database.parking().upsert(
        ParkingSpotEntity(
            SyncColumns(UUID.randomUUID().toString(), atMs, deviceId),
            position.lat,
            position.lng,
            accuracyM,
            atMs,
        ),
    )

    /** Emergency contacts' phone numbers, in order. */
    suspend fun emergencyPhones(): List<String> = database.contacts().all().map { it.phone }

    /** Emergency contacts with their names, in the order SOS should use them. */
    suspend fun emergencyContacts(): List<EmergencyContact> =
        database.contacts().all().map { EmergencyContact(it.sync.meta(), it.name, it.phone) }

    /**
     * Replaces the emergency contacts.
     *
     * Args:
     *     contacts: Name and phone number pairs, in the order SOS should use them. A blank name
     *         shows the number instead.
     */
    suspend fun setEmergencyContacts(contacts: List<Pair<String, String>>) {
        val now = System.currentTimeMillis()
        val dao = database.contacts()
        val keep = contacts
            .map { (name, phone) -> name.trim() to phone.filter { c -> c.isDigit() || c == '+' } }
            .filter { it.second.isNotEmpty() }
            .distinctBy { it.second }
        val phones = keep.map { it.second }
        dao.all().filter { it.phone !in phones }.forEach { dao.markDeleted(it.sync.id, now, deviceId) }
        // Keyed by the number, so saving the same list again on any phone yields the same rows.
        keep.forEachIndexed { i, (name, phone) ->
            dao.upsert(
                EmergencyContactEntity(
                    SyncColumns("phone:$phone", now, deviceId),
                    name = name.ifEmpty { phone },
                    phone = phone,
                    position = i,
                ),
            )
        }
    }

    /**
     * Replaces the emergency contacts from bare numbers, keeping the names of numbers already saved.
     *
     * Args:
     *     phones: Phone numbers, in the order SOS should use them.
     */
    suspend fun setEmergencyPhones(phones: List<String>) {
        val names = database.contacts().all().associate { it.phone to it.name }
        setEmergencyContacts(
            phones.map { it.filter { c -> c.isDigit() || c == '+' } }.map { (names[it] ?: it) to it },
        )
    }

    /** Fuel log, service, expenses and documents. */
    val garage: GarageStore by lazy {
        GarageStore(database.garage(), context.getSharedPreferences("garage", Context.MODE_PRIVATE), { deviceId })
    }

    /** Schedules background upkeep (ride compaction, garage reminders, Drive sync); call once per app start. */
    fun scheduleMaintenance() {
        val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_STATS_VERSION, 0) < STATS_VERSION) {
            CoroutineScope(Dispatchers.IO).launch {
                rideRecorder.restatFinished(System.currentTimeMillis())
                prefs.edit().putInt(KEY_STATS_VERSION, STATS_VERSION).apply()
            }
        }
        CompactRidesWorker.schedule(context)
        GarageReminderWorker.schedule(context)
        DriveSync.request(context, now = true)
        // Any edit, a finished ride included, asks for a sync; Room batches the notifications.
        database.invalidationTracker.addObserver(
            object : InvalidationTracker.Observer(SYNCED_TABLES) {
                override fun onInvalidated(tables: Set<String>) = DriveSync.request(context)
            },
        )
    }

    private companion object {
        // Raise to recompute every ride's stats once at the next app start, after the stats rules change.
        const val STATS_VERSION = 1
        const val KEY_STATS_VERSION = "stats_version"
        val SYNCED_TABLES =
            arrayOf(
                "trips",
                "parking_spots",
                "fuel_entries",
                "service_records",
                "expenses",
                "documents",
                "emergency_contacts",
            )
    }
}
