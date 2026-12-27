package dev.yantra.raidos.data.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive

private class FakeDrive : Drive {
    val files = LinkedHashMap<String, Pair<String, ByteArray>>()

    override suspend fun list(prefix: String) = files.filter {
        it.value.first.startsWith(prefix)
    }.map { DriveFile(it.key, it.value.first) }

    override suspend fun download(id: String) = files.getValue(id).second

    override suspend fun upload(name: String, bytes: ByteArray) {
        files["f${files.size}"] = name to bytes
    }
}

/** A phone: rows by id, plus ride files. */
private class FakePhone(val device: String) : SyncStore {
    val rows = HashMap<String, SyncRecord>()
    val rides = HashMap<String, ByteArray>()
    val finished = ArrayList<String>()

    fun edit(id: String, value: String, atMs: Long) {
        rows[id] = SyncRecord("fuel", id, atMs, device, JsonPrimitive(value))
    }

    override suspend fun localChanges(sinceMs: Long, deviceId: String) =
        rows.values.filter { it.updatedAtMs > sinceMs && it.deviceId == deviceId }.sortedBy { it.updatedAtMs }

    override suspend fun apply(records: List<SyncRecord>) = records.forEach { r ->
        val local = rows[r.id]
        if (r.winsOver(local?.updatedAtMs, local?.deviceId)) rows[r.id] = r
    }

    override suspend fun finishedRideIds() = finished

    override fun rideFile(rideId: String) = rides[rideId]

    override fun hasRideFile(rideId: String) = rideId in rides

    override fun saveRideFile(rideId: String, bytes: ByteArray) {
        rides[rideId] = bytes
    }
}

class SyncEngineTest {
    private val drive = FakeDrive()
    private val a = FakePhone("a")
    private val b = FakePhone("b")
    private val syncA = SyncEngine(drive, a, MemorySyncState(), "a")
    private val syncB = SyncEngine(drive, b, MemorySyncState(), "b")

    @Test
    fun newerEditWinsOnBothPhones() = runTest {
        a.edit("x", "from a", 100)
        b.edit("x", "from b", 200)
        syncA.run(rideFiles = false)
        syncB.run(rideFiles = false)
        syncA.run(rideFiles = false)
        assertEquals(JsonPrimitive("from b"), a.rows.getValue("x").row)
        assertEquals(JsonPrimitive("from b"), b.rows.getValue("x").row)
    }

    @Test
    fun rowsFromOtherPhonesAreNotSentBack() = runTest {
        a.edit("x", "v", 100)
        syncA.run(rideFiles = false)
        val before = drive.files.size
        assertEquals(0, syncB.run(rideFiles = false).pushed)
        assertEquals(1, b.rows.size)
        assertEquals(before, drive.files.size)
    }

    @Test
    fun secondRunSendsOnlyNewEdits() = runTest {
        a.edit("x", "v", 100)
        assertEquals(1, syncA.run(rideFiles = false).pushed)
        assertEquals(0, syncA.run(rideFiles = false).pushed)
        a.edit("y", "w", 150)
        assertEquals(1, syncA.run(rideFiles = false).pushed)
    }

    @Test
    fun rideFilesGoUpOnceAndDownWhereMissing() = runTest {
        a.finished += "r1"
        a.rides["r1"] = byteArrayOf(1, 2, 3)
        assertEquals(1, syncA.run(rideFiles = true).ridesUp)
        assertEquals(0, syncA.run(rideFiles = true).ridesUp)
        b.finished += "r1"
        assertEquals(1, syncB.run(rideFiles = true).ridesDown)
        assertTrue(b.hasRideFile("r1"))
        assertFalse(syncB.run(rideFiles = true).ridesDown > 0)
    }

    @Test
    fun tieGoesToTheHigherDeviceId() {
        val r = SyncRecord("fuel", "x", 100, "b", JsonPrimitive(1))
        assertTrue(r.winsOver(100, "a"))
        assertFalse(r.copy(deviceId = "a").winsOver(100, "b"))
        assertTrue(r.winsOver(null, null))
    }
}
