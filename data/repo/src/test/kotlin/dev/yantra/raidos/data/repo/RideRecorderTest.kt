package dev.yantra.raidos.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.yantra.raidos.core.model.BikeChannel
import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.data.db.RaidOsDatabase
import dev.yantra.raidos.data.telemetry.RideFileStore
import dev.yantra.raidos.data.telemetry.RouteLine
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RideRecorderTest {
    private val db =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), RaidOsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private val dir: File = createTempDirectory("rides").toFile()
    private val files = RideFileStore(dir)

    private fun recorder() = RideRecorder(db.trips(), db.parking(), files, { "phone-a" }, Dispatchers.Unconfined)

    // 9_000e-7 degrees of latitude is about 100 m; 10 m/s is 36 km/h.
    private fun fix(tS: Long) = GpsSample(tS * 1000, 129_716_000 + (tS * 900).toInt(), 775_946_000, 0, 1_000, 0, 50)

    @After
    fun close() {
        db.close()
        dir.deleteRecursively()
    }

    @Test
    fun `a finished trip stores stats and route, leaving out fixes after the end`() = runTest {
        val rec = recorder()
        val id = rec.start(0)
        (0L..100L).forEach { rec.record(fix(it)) }
        rec.record(fix(200))

        rec.finish(endMs = 100_000, idleMs = 7)

        val trip = assertNotNull(db.trips().byId(id))
        assertEquals(100_000L, trip.endMs)
        assertEquals(1_000.0, trip.distanceM, 5.0)
        assertEquals(36f, trip.topSpeedKmh, 0.01f)
        assertEquals(7L, trip.idleMs)
        assertEquals(fix(100).position.lat, RouteLine.decode(trip.route!!).last().lat, 1e-4)
        assertNull(db.trips().open())
        val spot = assertNotNull(db.parking().observeLatest().first())
        assertEquals(fix(100).position.lat, spot.lat, 1e-6)
        assertEquals(5f, spot.accuracyM)
    }

    @Test
    fun `recording resumes after a restart and a stale trip is closed by the next start`() = runTest {
        val first = recorder()
        val stale = first.start(0)
        (0L..10L).forEach { first.record(fix(it)) }

        val restarted = recorder()
        restarted.resume()
        (11L..30L).forEach { restarted.record(fix(it)) }
        val next = restarted.start(40_000)

        val closed = assertNotNull(db.trips().byId(stale))
        assertEquals(30_000L, closed.endMs)
        assertEquals(300.0, closed.distanceM, 3.0)
        assertEquals(next, db.trips().open()?.sync?.id)
    }

    @Test
    fun `a trip under the minimum is deleted with its file and saves no parking`() = runTest {
        val rec = recorder()
        val id = rec.start(0)
        (0L..1L).forEach { rec.record(fix(it)) }

        rec.finish(endMs = 1_000, idleMs = 0)

        assertNull(db.trips().byId(id))
        assertNull(db.trips().open())
        assertNull(db.parking().observeLatest().first())
        assertEquals(emptyList(), dir.listFiles().orEmpty().toList())
    }

    @Test
    fun `the odometer keeps a trip that GPS missed`() = runTest {
        val rec = recorder()
        val id = rec.start(0)
        rec.record(BikeSample(0, BikeChannel.OdometerM.id, 1_000_000))
        rec.record(BikeSample(60_000, BikeChannel.OdometerM.id, 1_000_300))

        rec.finish(endMs = 60_000, idleMs = 0)

        assertNotNull(db.trips().byId(id))
    }

    @Test
    fun `restat replaces gps stats with the bike's and skips rides without bike readings`() = runTest {
        val rec = recorder()
        val withBike = rec.start(0)
        (0L..10L).forEach { rec.record(fix(it)) }
        rec.record(BikeSample(0, BikeChannel.OdometerM.id, 1_000_000))
        rec.record(BikeSample(10_000, BikeChannel.OdometerM.id, 1_000_500))
        rec.finish(endMs = 10_000, idleMs = 0)
        db.trips().upsert(db.trips().byId(withBike)!!.copy(distanceM = 0.0))
        val gpsOnly = rec.start(20_000)
        (20L..50L).forEach { rec.record(fix(it)) }
        rec.finish(endMs = 50_000, idleMs = 0)

        rec.restatFinished(nowMs = 99_000)

        val fixed = assertNotNull(db.trips().byId(withBike))
        assertEquals(500.0, fixed.distanceM)
        assertEquals(99_000L, fixed.sync.updatedAtMs)
        assertEquals(50_000L, db.trips().byId(gpsOnly)!!.sync.updatedAtMs)
    }
}
