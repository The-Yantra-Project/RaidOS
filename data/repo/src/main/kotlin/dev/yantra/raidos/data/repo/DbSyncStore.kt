package dev.yantra.raidos.data.repo

import dev.yantra.raidos.data.db.EmergencyContactEntity
import dev.yantra.raidos.data.db.ExpenseEntity
import dev.yantra.raidos.data.db.FuelEntryEntity
import dev.yantra.raidos.data.db.ParkingSpotEntity
import dev.yantra.raidos.data.db.RaidOsDatabase
import dev.yantra.raidos.data.db.ServiceRecordEntity
import dev.yantra.raidos.data.db.SyncColumns
import dev.yantra.raidos.data.db.SyncStamp
import dev.yantra.raidos.data.db.TripEntity
import dev.yantra.raidos.data.db.VehicleDocumentEntity
import dev.yantra.raidos.data.sync.SyncRecord
import dev.yantra.raidos.data.sync.SyncStore
import dev.yantra.raidos.data.sync.winsOver
import dev.yantra.raidos.data.telemetry.CorruptRideException
import dev.yantra.raidos.data.telemetry.RideFileStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** [SyncStore] over the Room tables and ride files. */
internal class DbSyncStore(private val db: RaidOsDatabase, private val files: RideFileStore) : SyncStore {
    private val json = Json { ignoreUnknownKeys = true }

    /** How each table is read, compared and written. */
    private class Table<T>(
        val name: String,
        val serializer: KSerializer<T>,
        val sync: (T) -> SyncColumns,
        val changed: suspend (Long) -> List<T>,
        val stamp: suspend (String) -> SyncStamp?,
        val upsert: suspend (T) -> Unit,
        val share: (T) -> Boolean = { true },
    )

    private val tables: List<Table<*>> = listOf(
        // A trip still being ridden is not shared: the other phone would take it for its own open trip.
        Table("trips", TripEntity.serializer(), {
            it.sync
        }, db.trips()::changedSince, db.trips()::stamp, db.trips()::upsert, {
            it.endMs !=
                null
        }),
        Table("parking", ParkingSpotEntity.serializer(), {
            it.sync
        }, db.parking()::changedSince, db.parking()::stamp, db.parking()::upsert),
        Table("fuel", FuelEntryEntity.serializer(), {
            it.sync
        }, db.garage()::fuelChangedSince, db.garage()::stampFuel, db.garage()::upsertFuel),
        Table("service", ServiceRecordEntity.serializer(), {
            it.sync
        }, db.garage()::serviceChangedSince, db.garage()::stampService, db.garage()::upsertService),
        Table("expenses", ExpenseEntity.serializer(), {
            it.sync
        }, db.garage()::expensesChangedSince, db.garage()::stampExpense, db.garage()::upsertExpense),
        Table("documents", VehicleDocumentEntity.serializer(), {
            it.sync
        }, db.garage()::documentsChangedSince, db.garage()::stampDocument, db.garage()::upsertDocument),
        Table("contacts", EmergencyContactEntity.serializer(), {
            it.sync
        }, db.contacts()::changedSince, db.contacts()::stamp, db.contacts()::upsert),
    )

    override suspend fun localChanges(sinceMs: Long, deviceId: String): List<SyncRecord> =
        tables.flatMap { changes(it, sinceMs, deviceId) }.sortedBy { it.updatedAtMs }

    private suspend fun <T> changes(t: Table<T>, sinceMs: Long, deviceId: String) =
        t.changed(sinceMs).filter { t.sync(it).deviceId == deviceId && t.share(it) }.map {
            val s = t.sync(it)
            SyncRecord(t.name, s.id, s.updatedAtMs, s.deviceId, json.encodeToJsonElement(t.serializer, it))
        }

    override suspend fun apply(records: List<SyncRecord>) {
        val byName = tables.associateBy { it.name }
        // A table this version does not know, from a newer app on another phone, is skipped.
        records.forEach { r -> byName[r.table]?.let { store(it, r) } }
    }

    private suspend fun <T> store(t: Table<T>, r: SyncRecord) {
        val row = json.decodeFromJsonElement(t.serializer, r.row)
        // The id inside the row is the one that counts; the envelope is only a summary of it.
        val s = t.sync(row)
        val local = t.stamp(s.id)
        if (r.copy(
                id = s.id,
                updatedAtMs = s.updatedAtMs,
                deviceId = s.deviceId,
            ).winsOver(local?.updatedAtMs, local?.deviceId)
        ) {
            t.upsert(row)
        }
    }

    override suspend fun finishedRideIds(): List<String> = db.trips().observeAll().first().filter {
        it.endMs != null
    }.map { it.sync.id }

    override fun rideFile(rideId: String): ByteArray? = try {
        files.packedBytes(rideId)
    } catch (_: CorruptRideException) {
        null
    }

    override fun hasRideFile(rideId: String) =
        files.storage(rideId) != dev.yantra.raidos.data.telemetry.RideStorage.Missing

    override fun saveRideFile(rideId: String, bytes: ByteArray) {
        try {
            files.importPacked(rideId, bytes)
        } catch (_: CorruptRideException) {
            // shortcut: a damaged upload is downloaded again on every run; delete it from Drive once that shows up.
        }
    }
}
