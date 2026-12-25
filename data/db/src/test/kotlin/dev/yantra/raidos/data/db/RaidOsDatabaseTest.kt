package dev.yantra.raidos.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.core.model.ServiceKind
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RaidOsDatabaseTest {
    private val db =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), RaidOsDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    @After
    fun close() = db.close()

    private fun sync(id: String, at: Long = 1) = SyncColumns(id, at, "phone-a")

    private fun trip(
        id: String,
        start: Long,
        end: Long? = start + 1_000,
        distance: Double = 1_000.0,
        box: Pair<Double, Double>? = null,
    ) = TripEntity(
        sync = sync(id, start),
        startMs = start,
        endMs = end,
        distanceM = distance,
        idleMs = 0,
        topSpeedKmh = (start / 100).toFloat(),
        route = box?.let { byteArrayOf(1) },
        minLat = box?.first,
        minLng = box?.second,
        maxLat = box?.let { it.first + 0.1 },
        maxLng = box?.let { it.second + 0.1 },
    )

    @Test
    fun tripsRoundTripAndListNewestFirst() = runTest {
        val t = trip("a", 1_000, box = 12.9 to 77.5)
        db.trips().upsert(t)
        db.trips().upsert(trip("b", 5_000))
        assertEquals(t, db.trips().byId("a"))
        assertEquals(listOf("b", "a"), db.trips().observeAll().first().map { it.sync.id })
    }

    @Test
    fun deletedRowsAreHiddenButStillSync() = runTest {
        db.trips().upsert(trip("a", 1_000))
        db.trips().markDeleted("a", atMs = 9_000, deviceId = "phone-b")
        assertNull(db.trips().byId("a"))
        assertEquals(emptyList(), db.trips().observeAll().first())
        val tombstone = db.trips().changedSince(5_000).single()
        assertEquals(SyncColumns("a", 9_000, "phone-b", deleted = true), tombstone.sync)
    }

    @Test
    fun viewportQueryMatchesOverlappingRoutes() = runTest {
        db.trips().upsert(trip("blr", 1_000, box = 12.9 to 77.5))
        db.trips().upsert(trip("mys", 2_000, box = 12.2 to 76.6))
        db.trips().upsert(trip("noroute", 3_000))
        val hits = db.trips().inViewport(south = 12.95, west = 77.55, north = 13.5, east = 78.0)
        assertEquals(listOf("blr"), hits.map { it.sync.id })
    }

    @Test
    fun openTripAndLastEndedAreFound() = runTest {
        db.trips().upsert(trip("done", 1_000))
        db.trips().upsert(trip("riding", 5_000, end = null))
        assertEquals("riding", db.trips().open()?.sync?.id)
        assertEquals("done", db.trips().observeLastEnded().first()?.sync?.id)
    }

    @Test
    fun totalsCoverEndedRidesSinceTheCutoff() = runTest {
        db.trips().upsert(trip("old", 1_000, distance = 50.0))
        db.trips().upsert(trip("a", 10_000, distance = 1_500.0))
        db.trips().upsert(trip("b", 20_000, distance = 2_500.0))
        db.trips().upsert(trip("riding", 30_000, end = null, distance = 99.0))
        assertEquals(TripTotals(2, 4_000.0, 2_000, 200f), db.trips().observeTotals(fromMs = 5_000).first())
        assertEquals(TripTotals(0, 0.0, 0, 0f), db.trips().observeTotals(fromMs = 99_000).first())
    }

    @Test
    fun odometerIsTheHighestFuelOrServiceReading() = runTest {
        assertNull(db.garage().observeOdometerKm().first())
        db.garage().upsertFuel(FuelEntryEntity(sync("f"), 1, 5.0, 53_000, 1_200.0, false))
        db.garage().upsertService(ServiceRecordEntity(sync("s"), 2, ServiceKind.Scheduled, 1_500.0, 90_000))
        assertEquals(1_500.0, db.garage().observeOdometerKm().first())
    }

    @Test
    fun documentsStoreDatesAndSortByExpiry() = runTest {
        val puc = VehicleDocumentEntity(sync("p"), DocumentKind.Puc, LocalDate.of(2027, 3, 1))
        val ins = VehicleDocumentEntity(sync("i"), DocumentKind.Insurance, LocalDate.of(2027, 1, 15), "POL-1")
        db.garage().upsertDocument(puc)
        db.garage().upsertDocument(ins)
        assertEquals(listOf(ins, puc), db.garage().observeDocuments().first())
    }

    @Test
    fun contactsKeepCallOrder() = runTest {
        db.contacts().upsert(EmergencyContactEntity(sync("2"), "B", "+910000000002", position = 1))
        db.contacts().upsert(EmergencyContactEntity(sync("1"), "A", "+910000000001", position = 0))
        assertEquals(listOf("A", "B"), db.contacts().all().map { it.name })
    }

    @Test
    fun latestParkingSpotWins() = runTest {
        db.parking().upsert(ParkingSpotEntity(sync("p1"), 12.9, 77.5, 5f, savedAtMs = 1_000))
        db.parking().upsert(ParkingSpotEntity(sync("p2"), 13.0, 77.6, 5f, savedAtMs = 2_000))
        assertEquals("p2", db.parking().observeLatest().first()?.sync?.id)
    }
}
