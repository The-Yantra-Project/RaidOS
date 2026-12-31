package dev.yantra.raidos.data.repo

import dev.yantra.raidos.core.model.BikeChannel
import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.RideSamples
import dev.yantra.raidos.data.db.ParkingDao
import dev.yantra.raidos.data.db.ParkingSpotEntity
import dev.yantra.raidos.data.db.SyncColumns
import dev.yantra.raidos.data.db.TripDao
import dev.yantra.raidos.data.db.TripEntity
import dev.yantra.raidos.data.telemetry.CorruptRideException
import dev.yantra.raidos.data.telemetry.RawRideWriter
import dev.yantra.raidos.data.telemetry.RideFileStore
import dev.yantra.raidos.data.telemetry.RouteLine
import dev.yantra.raidos.domain.trip.tripStats
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** How often buffered samples are forced to storage; a crash loses at most this much ride. */
private const val SYNC_EVERY_MS = 5_000L

/** Shorter trips (moving the bike in the parking lot, GPS drift) are thrown away. */
const val MIN_TRIP_M = 100.0

/**
 * Records the ride in progress: one open trip row plus its raw ride file.
 *
 * All calls run on one background thread, so the writer is never used concurrently. The open trip
 * is found in the database rather than kept in memory, so recording resumes after a process kill.
 *
 * Args:
 *     trips: The trips table.
 *     parking: Parking spots; the trip's last fix is saved there when it ends.
 *     files: Ride file storage.
 *     deviceId: This phone's sync id.
 *     io: Dispatcher for disk work; must run one task at a time.
 */
class RideRecorder internal constructor(
    private val trips: TripDao,
    private val parking: ParkingDao,
    private val files: RideFileStore,
    private val deviceId: () -> String,
    @Suppress("OPT_IN_USAGE") private val io: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) {
    private var writer: RawRideWriter? = null
    private var lastSyncMs = 0L

    /**
     * Starts a new trip. A trip left open by a crash is finished first, at its last sample.
     *
     * Args:
     *     startMs: Trip start time.
     *
     * Returns:
     *     The new trip's id.
     */
    suspend fun start(startMs: Long): String = withContext(io) {
        trips.open()?.let { finishOpen(it, endMs = null, idleMs = it.idleMs) }
        val id = UUID.randomUUID().toString()
        trips.upsert(TripEntity(SyncColumns(id, startMs, deviceId()), startMs, endMs = null, 0.0, 0, 0f))
        writer = files.openWriter(id)
        id
    }

    /** Reopens the ride file of the open trip, after the process was restarted mid-ride. */
    suspend fun resume() = withContext(io) {
        if (writer == null) trips.open()?.let { writer = files.openWriter(it.sync.id) }
    }

    /**
     * Appends one GPS fix to the open trip; ignored when no trip is open.
     *
     * Args:
     *     sample: The fix.
     */
    suspend fun record(sample: GpsSample) = withContext(io) {
        val w = writer ?: return@withContext
        w.append(sample)
        flush(w, sample.tMs)
    }

    /**
     * Appends one bike reading to the open trip; ignored when no trip is open.
     *
     * Args:
     *     sample: The reading.
     */
    suspend fun record(sample: BikeSample) = withContext(io) {
        val w = writer ?: return@withContext
        w.append(sample)
        flush(w, sample.tMs)
    }

    private fun flush(w: RawRideWriter, atMs: Long) {
        val sync = atMs - lastSyncMs >= SYNC_EVERY_MS
        if (sync) lastSyncMs = atMs
        w.flush(sync)
    }

    /**
     * Ends the open trip and stores its summary and route line.
     *
     * Samples after [endMs] (walking away during the grace window) are left out of the summary. A
     * trip shorter than [MIN_TRIP_M] is deleted with its ride file and saves no parking spot.
     *
     * Args:
     *     endMs: When the link dropped for the last time.
     *     idleMs: Idle time from the trip state machine.
     */
    suspend fun finish(endMs: Long, idleMs: Long) = withContext(io) {
        trips.open()?.let { finishOpen(it, endMs, idleMs) }
    }

    /**
     * Recomputes the stats of finished rides from their ride files, so rides stored before stats
     * came from the bike show the bike's distance and speed. Rides without bike readings, or
     * without a ride file on this phone, are left as they are.
     *
     * Args:
     *     nowMs: Change time to stamp, so sync carries the new stats to other phones.
     */
    suspend fun restatFinished(nowMs: Long) = withContext(io) {
        for (trip in trips.observeAll().first()) {
            val end = trip.endMs ?: continue
            val all =
                try {
                    files.read(trip.sync.id)
                } catch (_: CorruptRideException) {
                    continue
                }
            val bike = all.bike.filter { it.tMs <= end }
            if (bike.none { it.channel == BikeChannel.OdometerM }) continue
            val stats = tripStats(RideSamples(all.gps.filter { it.tMs <= end }, bike))
            trips.upsert(
                trip.copy(
                    sync = trip.sync.copy(updatedAtMs = nowMs, deviceId = deviceId()),
                    distanceM = stats.distanceM,
                    topSpeedKmh = stats.topSpeedKmh,
                    avgSpeedKmh = stats.avgSpeedKmh,
                    maxRpm = stats.maxRpm,
                ),
            )
        }
    }

    private suspend fun finishOpen(trip: TripEntity, endMs: Long?, idleMs: Long) {
        writer?.close()
        writer = null
        // A damaged ride file must not keep the trip open forever; its bytes stay on disk for repair.
        val all =
            try {
                files.read(trip.sync.id)
            } catch (_: CorruptRideException) {
                RideSamples.Empty
            }
        val end = endMs ?: all.gps.lastOrNull()?.tMs ?: trip.startMs
        val samples = RideSamples(all.gps.filter { it.tMs <= end }, all.bike.filter { it.tMs <= end })
        val stats = tripStats(samples)
        if (stats.distanceM < MIN_TRIP_M) {
            // A tombstone, not a row delete: sync may already have uploaded the open trip.
            trips.markDeleted(trip.sync.id, end, deviceId())
            files.delete(trip.sync.id)
            return
        }
        val route = RouteLine.fromSamples(samples.gps)
        val box = RouteLine.bounds(route)
        trips.upsert(
            trip.copy(
                sync = trip.sync.copy(updatedAtMs = end, deviceId = deviceId()),
                endMs = end,
                distanceM = stats.distanceM,
                idleMs = idleMs,
                topSpeedKmh = stats.topSpeedKmh,
                avgSpeedKmh = stats.avgSpeedKmh,
                maxRpm = stats.maxRpm,
                route = route.takeIf { it.isNotEmpty() }?.let(RouteLine::encode),
                minLat = box?.minLat,
                minLng = box?.minLng,
                maxLat = box?.maxLat,
                maxLng = box?.maxLng,
            ),
        )
        // Keyed by the trip, so finishing the same trip twice never adds a second spot.
        samples.gps.lastOrNull()?.let {
            parking.upsert(
                ParkingSpotEntity(
                    sync = SyncColumns(trip.sync.id, it.tMs, deviceId()),
                    lat = it.position.lat,
                    lng = it.position.lng,
                    accuracyM = it.accuracyDm / 10f,
                    savedAtMs = it.tMs,
                ),
            )
        }
    }
}
