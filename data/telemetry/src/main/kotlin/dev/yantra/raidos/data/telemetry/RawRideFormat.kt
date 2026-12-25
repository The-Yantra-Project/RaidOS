package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.RideSamples
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * Uncompressed, append-only ride file used while riding and for the last 7 days.
 *
 * Layout: the 4-byte magic `RDR1`, then fixed-width records. GPS records are a `0x01` tag and 26
 * bytes; bike records are a `0x02` tag and 14 bytes. Fixed widths mean a crash can only leave a torn
 * final record or a zero-filled tail, which the writer cuts off before appending and the reader
 * skips. Any other bad byte is damage: the reader rejects the file and the writer keeps a copy.
 */
internal object RawRideFormat {
    val MAGIC = byteArrayOf('R'.code.toByte(), 'D'.code.toByte(), 'R'.code.toByte(), '1'.code.toByte())
    const val TAG_GPS = 0x01
    const val TAG_BIKE = 0x02
    const val GPS_BYTES = 1 + 8 + 4 + 4 + 4 + 2 + 2 + 2
    const val BIKE_BYTES = 1 + 8 + 2 + 4
    const val CORRUPT_SUFFIX = ".corrupt"

    /**
     * Reads every complete record.
     *
     * Args:
     *     file: A raw ride file.
     *
     * Returns:
     *     The samples, in file order.
     *
     * Raises:
     *     CorruptRideException: The header is wrong or a record has an unknown tag that is not the
     *         start of a zero-filled tail.
     */
    fun read(file: File): RideSamples {
        val gps = ArrayList<GpsSample>()
        val bike = ArrayList<BikeSample>()
        DataInputStream(BufferedInputStream(file.inputStream(), 64 * 1024)).use { input ->
            val magic = ByteArray(4)
            try {
                input.readFully(magic)
            } catch (_: EOFException) {
                return RideSamples.Empty
            }
            if (!magic.contentEquals(MAGIC)) throw CorruptRideException("not a raw ride file: ${file.name}")
            while (true) {
                try {
                    when (input.read()) {
                        -1 -> break
                        TAG_GPS -> gps += readGps(input)
                        TAG_BIKE -> bike += readBike(input)
                        0 -> if (restIsZero { input.read(it) }) break else throw damaged(file)
                        else -> throw damaged(file)
                    }
                } catch (_: EOFException) {
                    break
                }
            }
        }
        return RideSamples(gps, bike)
    }

    /**
     * Finds where the good records of a raw file end.
     *
     * Args:
     *     file: A raw ride file.
     *
     * Returns:
     *     The byte offset after the last complete record (0 if the header is incomplete or wrong),
     *     and whether the bytes after it are damage rather than crash debris.
     */
    fun scan(file: File): RawScan {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            if (len < MAGIC.size) return RawScan(0, corrupt = false)
            val magic = ByteArray(MAGIC.size).also(raf::readFully)
            if (!magic.contentEquals(MAGIC)) return RawScan(0, corrupt = true)
            var pos = MAGIC.size.toLong()
            while (pos < len) {
                raf.seek(pos)
                val size =
                    when (raf.read()) {
                        TAG_GPS -> GPS_BYTES

                        TAG_BIKE -> BIKE_BYTES

                        else -> {
                            raf.seek(pos)
                            return RawScan(pos, corrupt = !restIsZero { raf.read(it) })
                        }
                    }
                if (pos + size > len) return RawScan(pos, corrupt = false)
                pos += size
            }
            return RawScan(pos, corrupt = false)
        }
    }

    private fun damaged(file: File) = CorruptRideException("damaged raw ride file: ${file.name}")

    // A crash can leave a zero-filled tail; any other byte after the last good record is damage.
    private inline fun restIsZero(read: (ByteArray) -> Int): Boolean {
        val buf = ByteArray(8 * 1024)
        while (true) {
            val n = read(buf)
            if (n < 0) return true
            for (i in 0 until n) if (buf[i] != 0.toByte()) return false
        }
    }

    private fun readGps(input: DataInputStream) = GpsSample(
        tMs = input.readLong(),
        latE7 = input.readInt(),
        lngE7 = input.readInt(),
        altDm = input.readInt(),
        speedCmS = input.readUnsignedShort(),
        bearingDeci = input.readUnsignedShort(),
        accuracyDm = input.readUnsignedShort(),
    )

    private fun readBike(input: DataInputStream) =
        BikeSample(tMs = input.readLong(), channelId = input.readUnsignedShort(), value = input.readInt())
}

/** Result of [RawRideFormat.scan]. */
internal data class RawScan(val validLength: Long, val corrupt: Boolean)

/**
 * Appends samples to a raw ride file.
 *
 * Opening an existing file first cuts off any torn record left by a crash, so a resumed trip keeps
 * appending to a valid file. If the file is damaged instead, a full copy is kept next to it as
 * `<name>.corrupt` before the good records are kept and appending resumes. Samples are buffered;
 * call [flush] regularly.
 *
 * Args:
 *     file: The raw ride file; created if missing.
 */
class RawRideWriter internal constructor(file: File) : Closeable {
    private val fileStream: FileOutputStream
    private val out: DataOutputStream

    init {
        file.parentFile?.mkdirs()
        val scan = if (file.exists()) RawRideFormat.scan(file) else RawScan(0, corrupt = false)
        val valid = scan.validLength
        if (scan.corrupt) file.copyTo(File(file.path + RawRideFormat.CORRUPT_SUFFIX), overwrite = true)
        if (file.exists() && valid != file.length()) {
            RandomAccessFile(file, "rw").use { it.setLength(valid) }
        }
        fileStream = FileOutputStream(file, true)
        out = DataOutputStream(BufferedOutputStream(fileStream, 8 * 1024))
        if (valid == 0L) out.write(RawRideFormat.MAGIC)
    }

    /** Buffers one GPS fix; values outside the stored range are clamped. */
    fun append(s: GpsSample) {
        out.writeByte(RawRideFormat.TAG_GPS)
        out.writeLong(s.tMs)
        out.writeInt(s.latE7)
        out.writeInt(s.lngE7)
        out.writeInt(s.altDm)
        out.writeShort(s.speedCmS.coerceIn(0, 0xFFFF))
        out.writeShort(s.bearingDeci.coerceIn(0, 3599))
        out.writeShort(s.accuracyDm.coerceIn(0, 0xFFFF))
    }

    /** Buffers one bike reading. */
    fun append(s: BikeSample) {
        out.writeByte(RawRideFormat.TAG_BIKE)
        out.writeLong(s.tMs)
        out.writeShort(s.channelId.coerceIn(0, 0xFFFF))
        out.writeInt(s.value)
    }

    /**
     * Writes buffered samples to the file.
     *
     * Args:
     *     sync: Also force them to storage. Costs a disk sync, so use it at most every few seconds.
     */
    fun flush(sync: Boolean = false) {
        out.flush()
        if (sync) fileStream.fd.sync()
    }

    override fun close() {
        flush(sync = true)
        out.close()
    }
}
