package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.RideSamples
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RideFormatTest {
    private val dir: File = createTempDirectory("rides").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun writeRaw(file: File, samples: RideSamples) {
        RawRideWriter(file).use { w ->
            samples.gps.forEach(w::append)
            samples.bike.forEach(w::append)
        }
    }

    @Test
    fun `raw file round trips`() {
        val ride = sampleRide(seconds = 120)
        val file = File(dir, "a.rdr")
        writeRaw(file, ride)
        assertEquals(ride, RawRideFormat.read(file))
    }

    @Test
    fun `packed format round trips losslessly`() {
        val ride = sampleRide()
        assertEquals(ride, PackedRideFormat.decode(PackedRideFormat.encode(ride)))
    }

    @Test
    fun `packed format handles empty rides and extreme values`() {
        assertEquals(RideSamples.Empty, PackedRideFormat.decode(PackedRideFormat.encode(RideSamples.Empty)))
        val extreme =
            RideSamples(
                gps =
                    listOf(
                        GpsSample(Long.MIN_VALUE / 4, Int.MIN_VALUE, Int.MAX_VALUE, Int.MIN_VALUE, 0, 0, 0),
                        GpsSample(Long.MAX_VALUE / 4, Int.MAX_VALUE, Int.MIN_VALUE, Int.MAX_VALUE, 65535, 3599, 65535),
                    ),
                bike = listOf(BikeSample(0, 65535, Int.MIN_VALUE), BikeSample(1, 65535, Int.MAX_VALUE)),
            )
        assertEquals(extreme, PackedRideFormat.decode(PackedRideFormat.encode(extreme)))
    }

    @Test
    fun `an hour of riding packs to under a fifth of the raw size`() {
        val ride = sampleRide()
        val file = File(dir, "hour.rdr")
        writeRaw(file, ride)
        val packed = PackedRideFormat.encode(ride).size
        assertTrue(packed * 5 < file.length(), "packed $packed bytes vs raw ${file.length()}")
    }

    @Test
    fun `reader skips a torn final record`() {
        val ride = sampleRide(seconds = 10)
        val file = File(dir, "torn.rdr")
        writeRaw(file, ride)
        RandomAccessFile(file, "rw").use { it.setLength(it.length() - 5) }
        val read = RawRideFormat.read(file)
        assertEquals(ride.gps, read.gps)
        assertEquals(ride.bike.dropLast(1), read.bike)
    }

    @Test
    fun `reopening after a crash cuts the torn record and keeps appending`() {
        val first = sampleRide(seconds = 5)
        val file = File(dir, "resume.rdr")
        writeRaw(file, first)
        RandomAccessFile(file, "rw").use { it.setLength(it.length() - 3) }
        val extra = GpsSample(42, 1, 2, 3, 4, 5, 6)
        RawRideWriter(file).use { it.append(extra) }
        val read = RawRideFormat.read(file)
        assertEquals(first.gps + extra, read.gps)
        assertEquals(first.bike.dropLast(1), read.bike)
    }

    @Test
    fun `writer clamps values to the stored range`() {
        val file = File(dir, "clamp.rdr")
        RawRideWriter(file).use { it.append(GpsSample(1, 0, 0, 0, 100_000, 5000, -3)) }
        val s = RawRideFormat.read(file).gps.single()
        assertEquals(Triple(65535, 3599, 0), Triple(s.speedCmS, s.bearingDeci, s.accuracyDm))
    }

    @Test
    fun `corrupt data is rejected`() {
        val good = PackedRideFormat.encode(sampleRide(seconds = 30))
        assertFailsWith<CorruptRideException> { PackedRideFormat.decode(good.copyOf(good.size / 2)) }
        assertFailsWith<CorruptRideException> { PackedRideFormat.decode(byteArrayOf(1, 2, 3, 4, 5)) }
        val wrongMagic = File(dir, "bad.rdr").apply { writeBytes(byteArrayOf(9, 9, 9, 9, 1)) }
        assertFailsWith<CorruptRideException> { RawRideFormat.read(wrongMagic) }
    }

    @Test
    fun `zero-filled tail after a crash is cut without a copy`() {
        val ride = sampleRide(seconds = 5)
        val file = File(dir, "zeros.rdr")
        writeRaw(file, ride)
        file.appendBytes(ByteArray(100))
        assertEquals(ride, RawRideFormat.read(file))
        RawRideWriter(file).close()
        assertEquals(ride, RawRideFormat.read(file))
        assertTrue(!File(dir, "zeros.rdr.corrupt").exists())
    }

    @Test
    fun `damage mid-file keeps a full copy and the records before it`() {
        val ride = sampleRide(seconds = 10)
        val file = File(dir, "damaged.rdr")
        writeRaw(file, ride)
        val damagedLength = file.length()
        RandomAccessFile(file, "rw").use {
            it.seek(4L + 3 * RawRideFormat.GPS_BYTES)
            it.write(0x7F)
        }
        assertFailsWith<CorruptRideException> { RawRideFormat.read(file) }

        val extra = GpsSample(42, 1, 2, 3, 4, 5, 6)
        RawRideWriter(file).use { it.append(extra) }

        assertEquals(damagedLength, File(dir, "damaged.rdr.corrupt").length())
        val read = RawRideFormat.read(file)
        assertEquals(ride.gps.take(3) + extra, read.gps)
        assertEquals(emptyList(), read.bike)
    }
}
