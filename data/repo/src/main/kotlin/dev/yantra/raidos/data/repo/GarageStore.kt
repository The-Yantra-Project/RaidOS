package dev.yantra.raidos.data.repo

import android.content.SharedPreferences
import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.core.model.Expense
import dev.yantra.raidos.core.model.ExpenseCategory
import dev.yantra.raidos.core.model.FuelEntry
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.core.model.ServiceRecord
import dev.yantra.raidos.core.model.SyncMeta
import dev.yantra.raidos.core.model.VehicleDocument
import dev.yantra.raidos.data.db.ExpenseEntity
import dev.yantra.raidos.data.db.FuelEntryEntity
import dev.yantra.raidos.data.db.GarageDao
import dev.yantra.raidos.data.db.ServiceRecordEntity
import dev.yantra.raidos.data.db.SyncColumns
import dev.yantra.raidos.data.db.VehicleDocumentEntity
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

private const val KEY_BIKE_ODOMETER = "bike_odometer_km"
private const val KEY_FUEL_BARS = "bike_fuel_bars"
private const val KEY_TRIP_B = "bike_trip_b_tenth_km"
private const val KEY_TRIP_A_FROM = "trip_a_from_km"
private const val KEY_SOLD_ON = "sold_on"
private const val KEY_BIKE_NAME = "bike_name"
private const val KEY_REGISTRATION = "registration"
private const val DEFAULT_BIKE_NAME = "Raider"

/**
 * Fuel log, service visits, expenses and documents.
 *
 * Args:
 *     dao: The garage tables.
 *     prefs: Holds the bike's last odometer reading.
 *     deviceId: This phone's sync id.
 */
class GarageStore internal constructor(
    private val dao: GarageDao,
    private val prefs: SharedPreferences,
    private val deviceId: () -> String,
) {
    /** Fill-ups, newest first. */
    val fuel: Flow<List<FuelEntry>> = dao.observeFuel().map { l ->
        l.map { FuelEntry(it.sync.meta(), it.atMs, it.litres, it.costPaise, it.odometerKm, it.odometerFromBike) }
    }

    /** Service visits, newest first. */
    val services: Flow<List<ServiceRecord>> = dao.observeService().map { l ->
        l.map {
            ServiceRecord(
                it.sync.meta(),
                it.atMs,
                it.kind,
                it.odometerKm,
                it.costPaise,
                it.notes,
                it.nextDueKm,
                it.nextDueMs,
            )
        }
    }

    /** Other expenses, newest first. */
    val expenses: Flow<List<Expense>> = dao.observeExpenses().map { l ->
        l.map { Expense(it.sync.meta(), it.atMs, it.category, it.amountPaise, it.note) }
    }

    /** Documents, soonest expiry first. */
    val documents: Flow<List<VehicleDocument>> = dao.observeDocuments().map { l ->
        l.map { VehicleDocument(it.sync.meta(), it.kind, it.expiresOn, it.number) }
    }

    /** Best guess of the odometer: the highest of the bike's last reading and every logged one. */
    val odometerKm: Flow<Double> = dao.observeOdometerKm().combine(bikeOdometerFlow()) { logged, bike ->
        maxOf(logged ?: 0.0, bike ?: 0.0)
    }

    /** The bike's date of sale, which the TVS schedule's dates count from; null until set. */
    val soldOn: Flow<LocalDate?> get() = prefFlow(KEY_SOLD_ON, ::soldOnNow)

    /**
     * Sets the bike's date of sale.
     *
     * Args:
     *     date: The date on the invoice.
     */
    fun setSoldOn(date: LocalDate) = prefs.edit().putLong(KEY_SOLD_ON, date.toEpochDay()).apply()

    private fun soldOnNow(): LocalDate? =
        prefs.getLong(KEY_SOLD_ON, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)

    /** The rider's name for the bike; "Raider" until they pick one. */
    val bikeName: Flow<String> get() = prefFlow(KEY_BIKE_NAME) {
        prefs.getString(KEY_BIKE_NAME, null)
            ?: DEFAULT_BIKE_NAME
    }

    /** The registration number, or null until set. */
    val registration: Flow<String?> get() = prefFlow(KEY_REGISTRATION) { prefs.getString(KEY_REGISTRATION, null) }

    /**
     * Saves the bike's name and registration number; blank values reset them.
     *
     * Args:
     *     name: What the rider calls the bike.
     *     registration: The number plate.
     */
    fun setProfile(name: String, registration: String) = prefs.edit()
        .putString(KEY_BIKE_NAME, name.trim().ifEmpty { null })
        .putString(KEY_REGISTRATION, registration.trim().uppercase().ifEmpty { null })
        .apply()

    /** The odometer the bike last reported, or null if it never did. */
    fun bikeOdometerKm(): Double? = prefs.getFloat(KEY_BIKE_ODOMETER, -1f).takeIf { it >= 0 }?.toDouble()

    /**
     * Remembers the bike's odometer, from the bike's own frames.
     *
     * Args:
     *     km: The reading.
     */
    fun setBikeOdometerKm(km: Double) {
        if (km.toFloat() !=
            prefs.getFloat(KEY_BIKE_ODOMETER, -1f)
        ) {
            prefs.edit().putFloat(KEY_BIKE_ODOMETER, km.toFloat()).apply()
        }
    }

    /** Fuel bars (0 to 5) the bike last reported, so Home can show them with the bike off. */
    val bikeFuelBars: Flow<Int?> get() = prefFlow(KEY_FUEL_BARS) { prefs.getInt(KEY_FUEL_BARS, -1).takeIf { it >= 0 } }

    /** Trip B the bike last reported, in tenths of a km. */
    val bikeTripBTenthKm: Flow<Int?> get() = prefFlow(KEY_TRIP_B) { prefs.getInt(KEY_TRIP_B, -1).takeIf { it >= 0 } }

    /** Odometer reading trip A counts from, or null until it is first reset. */
    val tripAFromKm: Flow<Double?> get() = prefFlow(KEY_TRIP_A_FROM) {
        prefs.getFloat(KEY_TRIP_A_FROM, -1f).takeIf { it >= 0 }?.toDouble()
    }

    /**
     * Remembers the bike's last fuel bars and trip B; null leaves a value as it was.
     *
     * Args:
     *     fuelBars: Fuel bars, 0 to 5.
     *     tripBTenthKm: Trip B, in tenths of a km.
     */
    fun setBikeReadings(fuelBars: Int?, tripBTenthKm: Int?) {
        val e = prefs.edit()
        if (fuelBars != null && fuelBars != prefs.getInt(KEY_FUEL_BARS, -1)) e.putInt(KEY_FUEL_BARS, fuelBars)
        if (tripBTenthKm != null && tripBTenthKm != prefs.getInt(KEY_TRIP_B, -1)) e.putInt(KEY_TRIP_B, tripBTenthKm)
        e.apply()
    }

    /**
     * Starts trip A again from this odometer reading.
     *
     * Args:
     *     odometerKm: The reading now.
     */
    fun resetTripA(odometerKm: Double) = prefs.edit().putFloat(KEY_TRIP_A_FROM, odometerKm.toFloat()).apply()

    /**
     * Logs a fill-up.
     *
     * Args:
     *     litres: Fuel added.
     *     costPaise: Amount paid.
     *     odometerKm: Odometer at the pump.
     *     fromBike: Whether [odometerKm] came from the bike rather than being typed.
     */
    suspend fun addFuel(litres: Double, costPaise: Long, odometerKm: Double, fromBike: Boolean) {
        val now = System.currentTimeMillis()
        dao.upsertFuel(FuelEntryEntity(newRow(now), now, litres, costPaise, odometerKm, fromBike))
    }

    /**
     * Logs a service visit.
     *
     * Args:
     *     kind: What the visit was.
     *     odometerKm: Odometer at the visit.
     *     costPaise: Amount paid.
     *     atMs: Date of the visit.
     *     nextDueKm: Next service odometer, if the centre wrote one.
     *     notes: Checklist items done, one per line, or other notes.
     */
    suspend fun addService(
        kind: ServiceKind,
        odometerKm: Double,
        costPaise: Long,
        atMs: Long,
        nextDueKm: Double?,
        notes: String? = null,
    ) {
        val row = newRow(System.currentTimeMillis())
        dao.upsertService(
            ServiceRecordEntity(
                row,
                atMs,
                kind,
                odometerKm,
                costPaise,
                notes?.takeIf {
                    it.isNotBlank()
                },
                nextDueKm,
            ),
        )
    }

    /**
     * Logs an expense.
     *
     * Args:
     *     category: What it was for.
     *     amountPaise: Amount paid.
     *     note: Free text, if any.
     */
    suspend fun addExpense(category: ExpenseCategory, amountPaise: Long, note: String?) {
        val now = System.currentTimeMillis()
        dao.upsertExpense(ExpenseEntity(newRow(now), now, category, amountPaise, note?.takeIf { it.isNotBlank() }))
    }

    /**
     * Sets when a document expires; each kind has one entry, so this replaces the old date.
     *
     * Args:
     *     kind: Which document.
     *     expiresOn: Its last valid day.
     */
    suspend fun setDocument(kind: DocumentKind, expiresOn: LocalDate) {
        dao.upsertDocument(
            VehicleDocumentEntity(
                SyncColumns("doc:${kind.name}", System.currentTimeMillis(), deviceId()),
                kind,
                expiresOn,
            ),
        )
    }

    /** Deletes a fill-up. */
    suspend fun deleteFuel(id: String) = dao.deleteFuel(id, System.currentTimeMillis(), deviceId())

    /** Deletes a service visit. */
    suspend fun deleteService(id: String) = dao.deleteService(id, System.currentTimeMillis(), deviceId())

    /** Deletes an expense. */
    suspend fun deleteExpense(id: String) = dao.deleteExpense(id, System.currentTimeMillis(), deviceId())

    /** Saves changes to a fill-up, keeping its id and time. */
    suspend fun updateFuel(e: FuelEntry) = dao.upsertFuel(
        FuelEntryEntity(edited(e.meta.id), e.atMs, e.litres, e.costPaise, e.odometerKm, e.odometerFromBike),
    )

    /** Saves changes to a service visit, keeping its id and time. */
    suspend fun updateService(s: ServiceRecord) = dao.upsertService(
        ServiceRecordEntity(
            edited(s.meta.id),
            s.atMs,
            s.kind,
            s.odometerKm,
            s.costPaise,
            s.notes,
            s.nextDueKm,
            s.nextDueMs,
        ),
    )

    /** Saves changes to an expense, keeping its id and time. */
    suspend fun updateExpense(e: Expense) = dao.upsertExpense(
        ExpenseEntity(
            edited(e.meta.id),
            e.atMs,
            e.category,
            e.amountPaise,
            e.note?.takeIf {
                it.isNotBlank()
            },
        ),
    )

    private fun newRow(now: Long) = SyncColumns(UUID.randomUUID().toString(), now, deviceId())

    private fun edited(id: String) = SyncColumns(id, System.currentTimeMillis(), deviceId())

    private fun bikeOdometerFlow(): Flow<Double?> = prefFlow(KEY_BIKE_ODOMETER, ::bikeOdometerKm)

    private fun <T> prefFlow(key: String, read: () -> T): Flow<T> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, k -> if (k == key) trySend(read()) }
        trySend(read())
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}

internal fun SyncColumns.meta() = SyncMeta(id, updatedAtMs, deviceId, deleted)
