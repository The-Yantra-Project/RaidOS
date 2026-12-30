package dev.yantra.raidos.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Rides. Deleted rows are hidden from every query except [changedSince]. */
@Dao
interface TripDao {
    @Upsert
    suspend fun upsert(trip: TripEntity)

    @Query("SELECT * FROM trips WHERE id = :id AND deleted = 0")
    suspend fun byId(id: String): TripEntity?

    /** All rides, newest first. */
    @Query("SELECT * FROM trips WHERE deleted = 0 ORDER BY start_ms DESC")
    fun observeAll(): Flow<List<TripEntity>>

    /** Rides that started in `[fromMs, toMs)`, newest first; used for the week and month filters. */
    @Query("SELECT * FROM trips WHERE deleted = 0 AND start_ms >= :fromMs AND start_ms < :toMs ORDER BY start_ms DESC")
    fun observeBetween(fromMs: Long, toMs: Long): Flow<List<TripEntity>>

    /** Ended rides whose route box overlaps the given viewport. */
    @Query(
        """
        SELECT * FROM trips WHERE deleted = 0 AND route IS NOT NULL
        AND max_lat >= :south AND min_lat <= :north AND max_lng >= :west AND min_lng <= :east
        ORDER BY start_ms DESC
        """,
    )
    suspend fun inViewport(south: Double, west: Double, north: Double, east: Double): List<TripEntity>

    /** The most recent ended ride, for the landing screen card. */
    @Query("SELECT * FROM trips WHERE deleted = 0 AND end_ms IS NOT NULL ORDER BY start_ms DESC LIMIT 1")
    fun observeLastEnded(): Flow<TripEntity?>

    /** The ride in progress, if the service crashed and needs to resume it. */
    @Query("SELECT * FROM trips WHERE deleted = 0 AND end_ms IS NULL ORDER BY start_ms DESC LIMIT 1")
    suspend fun open(): TripEntity?

    /** Whether a ride is being recorded, for the End ride button. */
    @Query("SELECT EXISTS(SELECT 1 FROM trips WHERE deleted = 0 AND end_ms IS NULL)")
    fun observeRecording(): Flow<Boolean>

    /** Totals for the landing screen: count, distance and riding time of ended rides since [fromMs]. */
    @Query(
        """
        SELECT COUNT(*) AS rides, COALESCE(SUM(distance_m), 0) AS distanceM,
        COALESCE(SUM(end_ms - start_ms), 0) AS durationMs, COALESCE(MAX(top_speed_kmh), 0) AS topSpeedKmh
        FROM trips WHERE deleted = 0 AND end_ms IS NOT NULL AND start_ms >= :fromMs
        """,
    )
    fun observeTotals(fromMs: Long): Flow<TripTotals>

    @Query("UPDATE trips SET deleted = 1, updated_at_ms = :atMs, device_id = :deviceId WHERE id = :id")
    suspend fun markDeleted(id: String, atMs: Long, deviceId: String)

    /** Every row changed after [sinceMs], tombstones included, for sync. */
    @Query("SELECT * FROM trips WHERE updated_at_ms > :sinceMs ORDER BY updated_at_ms")
    suspend fun changedSince(sinceMs: Long): List<TripEntity>

    /** Change time and device of a row, deleted ones included, for the sync newer-wins check. */
    @Query("SELECT updated_at_ms AS updatedAtMs, device_id AS deviceId FROM trips WHERE id = :id")
    suspend fun stamp(id: String): SyncStamp?
}

/**
 * Aggregates over ended rides.
 *
 * Attributes:
 *     rides: Number of rides.
 *     distanceM: Total distance in metres.
 *     durationMs: Total time from start to end.
 *     topSpeedKmh: Highest top speed.
 */
data class TripTotals(val rides: Int, val distanceM: Double, val durationMs: Long, val topSpeedKmh: Float)

/** Parking spots; only the latest one matters to the UI. */
@Dao
interface ParkingDao {
    @Upsert
    suspend fun upsert(spot: ParkingSpotEntity)

    @Query("SELECT * FROM parking_spots WHERE deleted = 0 ORDER BY saved_at_ms DESC LIMIT 1")
    fun observeLatest(): Flow<ParkingSpotEntity?>

    @Query("UPDATE parking_spots SET deleted = 1, updated_at_ms = :atMs, device_id = :deviceId WHERE id = :id")
    suspend fun markDeleted(id: String, atMs: Long, deviceId: String)

    @Query("SELECT * FROM parking_spots WHERE updated_at_ms > :sinceMs ORDER BY updated_at_ms")
    suspend fun changedSince(sinceMs: Long): List<ParkingSpotEntity>

    /** Change time and device of a row, deleted ones included, for the sync newer-wins check. */
    @Query("SELECT updated_at_ms AS updatedAtMs, device_id AS deviceId FROM parking_spots WHERE id = :id")
    suspend fun stamp(id: String): SyncStamp?
}

/** Garage: fuel, service, expenses and documents. */
@Dao
interface GarageDao {
    @Upsert
    suspend fun upsertFuel(entry: FuelEntryEntity)

    @Upsert
    suspend fun upsertService(record: ServiceRecordEntity)

    @Upsert
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Upsert
    suspend fun upsertDocument(document: VehicleDocumentEntity)

    @Query("SELECT * FROM fuel_entries WHERE deleted = 0 ORDER BY at_ms DESC")
    fun observeFuel(): Flow<List<FuelEntryEntity>>

    @Query("SELECT * FROM service_records WHERE deleted = 0 ORDER BY at_ms DESC")
    fun observeService(): Flow<List<ServiceRecordEntity>>

    @Query("SELECT * FROM expenses WHERE deleted = 0 ORDER BY at_ms DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM documents WHERE deleted = 0 ORDER BY expires_on")
    fun observeDocuments(): Flow<List<VehicleDocumentEntity>>

    /** The highest odometer reading in any fuel or service entry, as the best guess of the current one. */
    @Query(
        """
        SELECT MAX(km) FROM (
            SELECT MAX(odometer_km) AS km FROM fuel_entries WHERE deleted = 0
            UNION ALL SELECT MAX(odometer_km) FROM service_records WHERE deleted = 0
        )
        """,
    )
    fun observeOdometerKm(): Flow<Double?>

    @Query("UPDATE fuel_entries SET deleted = 1, updated_at_ms = :atMs, device_id = :deviceId WHERE id = :id")
    suspend fun deleteFuel(id: String, atMs: Long, deviceId: String)

    @Query("UPDATE service_records SET deleted = 1, updated_at_ms = :atMs, device_id = :deviceId WHERE id = :id")
    suspend fun deleteService(id: String, atMs: Long, deviceId: String)

    @Query("UPDATE expenses SET deleted = 1, updated_at_ms = :atMs, device_id = :deviceId WHERE id = :id")
    suspend fun deleteExpense(id: String, atMs: Long, deviceId: String)

    @Query("UPDATE documents SET deleted = 1, updated_at_ms = :atMs, device_id = :deviceId WHERE id = :id")
    suspend fun deleteDocument(id: String, atMs: Long, deviceId: String)

    @Query("SELECT * FROM fuel_entries WHERE updated_at_ms > :sinceMs ORDER BY updated_at_ms")
    suspend fun fuelChangedSince(sinceMs: Long): List<FuelEntryEntity>

    /** Change time and device of a row, deleted ones included, for the sync newer-wins check. */
    @Query("SELECT updated_at_ms AS updatedAtMs, device_id AS deviceId FROM fuel_entries WHERE id = :id")
    suspend fun stampFuel(id: String): SyncStamp?

    @Query("SELECT * FROM service_records WHERE updated_at_ms > :sinceMs ORDER BY updated_at_ms")
    suspend fun serviceChangedSince(sinceMs: Long): List<ServiceRecordEntity>

    /** Change time and device of a row, deleted ones included, for the sync newer-wins check. */
    @Query("SELECT updated_at_ms AS updatedAtMs, device_id AS deviceId FROM service_records WHERE id = :id")
    suspend fun stampService(id: String): SyncStamp?

    @Query("SELECT * FROM expenses WHERE updated_at_ms > :sinceMs ORDER BY updated_at_ms")
    suspend fun expensesChangedSince(sinceMs: Long): List<ExpenseEntity>

    /** Change time and device of a row, deleted ones included, for the sync newer-wins check. */
    @Query("SELECT updated_at_ms AS updatedAtMs, device_id AS deviceId FROM expenses WHERE id = :id")
    suspend fun stampExpense(id: String): SyncStamp?

    @Query("SELECT * FROM documents WHERE updated_at_ms > :sinceMs ORDER BY updated_at_ms")
    suspend fun documentsChangedSince(sinceMs: Long): List<VehicleDocumentEntity>

    /** Change time and device of a row, deleted ones included, for the sync newer-wins check. */
    @Query("SELECT updated_at_ms AS updatedAtMs, device_id AS deviceId FROM documents WHERE id = :id")
    suspend fun stampDocument(id: String): SyncStamp?
}

/** Emergency contacts in call order. */
@Dao
interface ContactDao {
    @Upsert
    suspend fun upsert(contact: EmergencyContactEntity)

    @Query("SELECT * FROM emergency_contacts WHERE deleted = 0 ORDER BY position")
    fun observeAll(): Flow<List<EmergencyContactEntity>>

    /** Snapshot for the SOS flow, which must not wait on a Flow. */
    @Query("SELECT * FROM emergency_contacts WHERE deleted = 0 ORDER BY position")
    suspend fun all(): List<EmergencyContactEntity>

    @Query("UPDATE emergency_contacts SET deleted = 1, updated_at_ms = :atMs, device_id = :deviceId WHERE id = :id")
    suspend fun markDeleted(id: String, atMs: Long, deviceId: String)

    @Query("SELECT * FROM emergency_contacts WHERE updated_at_ms > :sinceMs ORDER BY updated_at_ms")
    suspend fun changedSince(sinceMs: Long): List<EmergencyContactEntity>

    /** Change time and device of a row, deleted ones included, for the sync newer-wins check. */
    @Query("SELECT updated_at_ms AS updatedAtMs, device_id AS deviceId FROM emergency_contacts WHERE id = :id")
    suspend fun stamp(id: String): SyncStamp?
}

/** When a row last changed, and on which phone. */
data class SyncStamp(val updatedAtMs: Long, val deviceId: String)
