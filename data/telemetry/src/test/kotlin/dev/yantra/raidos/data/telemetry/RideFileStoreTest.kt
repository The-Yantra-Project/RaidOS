package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.RideSamples
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val DAY = 24 * 60 * 60 * 1000L

class RideFileStoreTest {
    private val dir: File = createTempDirectory("store").toFile()
    private var now = 100 * DAY
    private val store = RideFileStore(dir) { now }

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun record(id: String, samples: RideSamples, lastWriteMs: Long) {
        store.openWriter(id).use { w ->
            samples.gps.forEach(w::append)
            samples.bike.forEach(w::append)
        }
        File(dir, "$id.rdr").setLastModified(lastWriteMs)
    }

    @Test
    fun `new ride is raw and reads back`() {
        val ride = sampleRide(seconds = 60)
        record("r1", ride, now)
        assertEquals(RideStorage.Raw, store.storage("r1"))
        assertEquals(ride, store.read("r1"))
    }

    @Test
    fun `unknown ride reads as empty`() {
        assertEquals(RideStorage.Missing, store.storage("nope"))
        assertEquals(RideSamples.Empty, store.read("nope"))
    }

    @Test
    fun `only rides older than seven days are compacted`() {
        val old = sampleRide(seconds = 60, seed = 1)
        val recent = sampleRide(seconds = 60, seed = 2)
        record("old", old, now - 8 * DAY)
        record("recent", recent, now - 6 * DAY)

        assertEquals(listOf("old"), store.compactOlderThan())

        assertEquals(RideStorage.Packed, store.storage("old"))
        assertFalse(File(dir, "old.rdr").exists())
        assertEquals(old, store.read("old"))
        assertEquals(RideStorage.Raw, store.storage("recent"))
    }

    @Test
    fun `compaction cleans up after an interrupted run`() {
        val ride = sampleRide(seconds = 30)
        record("r", ride, now - 30 * DAY)
        File(dir, "x.rdz.tmp").writeBytes(byteArrayOf(1))
        store.compact("r")
        record("r", ride, now - 30 * DAY)

        store.compactOlderThan()

        assertFalse(File(dir, "x.rdz.tmp").exists())
        assertFalse(File(dir, "r.rdr").exists())
        assertEquals(ride, store.read("r"))
    }

    @Test
    fun `packed rides from another phone are validated before import`() {
        val ride = sampleRide(seconds = 30)
        store.importPacked("remote", PackedRideFormat.encode(ride))
        assertEquals(ride, store.read("remote"))
        assertFailsWith<CorruptRideException> { store.importPacked("bad", byteArrayOf(1, 2, 3)) }
        assertEquals(RideStorage.Missing, store.storage("bad"))
    }

    @Test
    fun `ids that could escape the folder are refused`() {
        assertFailsWith<IllegalArgumentException> { store.read("../etc") }
        assertFailsWith<IllegalArgumentException> { store.openWriter("a/b") }
        assertFailsWith<IllegalArgumentException> { store.importPacked("", byteArrayOf()) }
    }

    @Test
    fun `packed file is only offered once compacted`() {
        record("r", sampleRide(seconds = 5), now - 10 * DAY)
        assertNull(store.packedFileOrNull("r"))
        store.compactOlderThan()
        assertTrue(store.packedFileOrNull("r")!!.exists())
        store.delete("r")
        assertEquals(RideStorage.Missing, store.storage("r"))
    }

    @Test
    fun `cache serves repeat reads and evicts the oldest ride`() {
        val cache = RideSampleCache(store, maxRides = 2)
        listOf("a", "b", "c").forEachIndexed { i, id -> record(id, sampleRide(seconds = 5, seed = i), now) }

        val a = cache.get("a")
        store.delete("a")
        assertSame(a, cache.get("a"))

        cache.get("b")
        cache.get("c")
        assertEquals(RideSamples.Empty, cache.get("a"))

        cache.invalidate("c")
        store.delete("c")
        assertEquals(RideSamples.Empty, cache.get("c"))
    }

    @Test
    fun `one damaged ride does not stop the others from compacting`() {
        val good = sampleRide(seconds = 30, seed = 1)
        record("good", good, now - 9 * DAY)
        record("bad", sampleRide(seconds = 30, seed = 2), now - 9 * DAY)
        val bad = File(dir, "bad.rdr")
        java.io.RandomAccessFile(bad, "rw").use {
            it.seek(4)
            it.write(0x7F)
        }
        bad.setLastModified(now - 9 * DAY)

        assertEquals(listOf("good"), store.compactOlderThan())

        assertEquals(good, store.read("good"))
        assertEquals(RideStorage.Raw, store.storage("bad"))
    }

    @Test
    fun `damaged packed copy is rebuilt from the raw file`() {
        val ride = sampleRide(seconds = 30)
        record("r", ride, now - 30 * DAY)
        File(dir, "r.rdz").writeBytes(byteArrayOf(1, 2, 3))

        assertTrue(store.compact("r"))

        assertFalse(File(dir, "r.rdr").exists())
        assertEquals(ride, store.read("r"))
    }
}
