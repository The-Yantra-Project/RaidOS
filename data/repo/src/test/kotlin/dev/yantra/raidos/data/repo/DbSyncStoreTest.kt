package dev.yantra.raidos.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.data.db.FuelEntryEntity
import dev.yantra.raidos.data.db.RaidOsDatabase
import dev.yantra.raidos.data.db.SyncColumns
import dev.yantra.raidos.data.db.TripEntity
import dev.yantra.raidos.data.db.VehicleDocumentEntity
import dev.yantra.raidos.data.telemetry.RideFileStore
import java.time.LocalDate
import kotlin.io.path.createTempDirectory
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DbSyncStoreTest {
    private fun db() = Room
        .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), RaidOsDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    private val dbA = db()
    private val dbB = db()
    private val a = DbSyncStore(dbA, RideFileStore(createTempDirectory("a").toFile()))
    private val b = DbSyncStore(dbB, RideFileStore(createTempDirectory("b").toFile()))

    private fun fuel(litres: Double, atMs: Long, device: String) =
        FuelEntryEntity(SyncColumns("f1", atMs, device), atMs, litres, 50_000, 1200.0, false)

    @After
    fun close() {
        dbA.close()
        dbB.close()
    }

    @Test
    fun rowsTravelAndOlderEditsLose() = runTest {
        dbA.garage().upsertFuel(fuel(5.0, 100, "a"))
        dbA.garage().upsertDocument(
            VehicleDocumentEntity(SyncColumns("d1", 100, "a"), DocumentKind.entries.first(), LocalDate.of(2027, 3, 31)),
        )
        b.apply(a.localChanges(0, "a"))
        assertEquals(5.0, dbB.garage().observeFuel().first().single().litres)
        assertEquals(LocalDate.of(2027, 3, 31), dbB.garage().observeDocuments().first().single().expiresOn)

        dbB.garage().upsertFuel(fuel(6.0, 200, "b"))
        b.apply(listOf(a.localChanges(0, "a").first { it.table == "fuel" }))
        assertEquals(6.0, dbB.garage().observeFuel().first().single().litres)
    }

    @Test
    fun deletesTravelAndOpenTripsStayHome() = runTest {
        dbA.garage().upsertFuel(fuel(5.0, 100, "a"))
        b.apply(a.localChanges(0, "a"))
        dbA.garage().deleteFuel("f1", 300, "a")
        dbA.trips().upsert(TripEntity(SyncColumns("t1", 300, "a"), 300, null, 0.0, 0, 0f))
        val changes = a.localChanges(100, "a")
        assertEquals(listOf("fuel"), changes.map { it.table })
        b.apply(changes)
        assertEquals(emptyList(), dbB.garage().observeFuel().first())
        assertNull(dbB.trips().open())
    }

    @Test
    fun rowsFromOtherPhonesAreNotResent() = runTest {
        dbA.garage().upsertFuel(fuel(5.0, 100, "b"))
        assertEquals(emptyList(), a.localChanges(0, "a"))
    }
}
