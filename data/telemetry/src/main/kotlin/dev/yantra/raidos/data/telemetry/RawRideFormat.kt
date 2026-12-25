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
 * final record, which the writer cuts off before appending and the reader skips.
 */
internal object RawRideFormat {
    val MAGIC = byteArrayOf('R'.code.toByte(), 'D'.code.toByte(), 'R'.code.toByte(), '1'.code.toByte())
    const val TAG_GPS = 0x01
    const val TAG_BIKE = 0x02
    const val GPS_BYTES = 1 + 8 + 4 + 4 + 4 + 2 + 2 + 2
    const val BIKE_BYTES = 1 + 8 + 2 + 4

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
     *     CorruptRideException: The header is wrong or a record has an unknown tag.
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
                    when (val tag = input.read()) {
                        -1 -> break
                        TAG_GPS -> gps += readGps(input)
                        TAG_BIKE -> bike += readBike(input)
                        else -> throw CorruptRideException("unknown record tag $tag in ${file.name}")
                    }
                } catch (_: EOFException) {
                    break
                }
            }
        }
        return RideSamples(gps, bike)
    }

    /**
     * Finds the length of the file up to the last complete record.
     *
     * Args:
     *     file: A raw ride file.
     *
     * Returns:
     *     Byte offset after the last complete record, or 0 if even the header is incomplete.
     */
    fun validLength(file: File): Long {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            if (len < MAGIC.size) return 0
            var pos = MAGIC.size.toLong()
            while (pos < len) {
                raf.seek(pos)
                val size =
                    when (raf.read()) {
                        TAG_GPS -> GPS_BYTES
                        TAG_BIKE -> BIKE_BYTES
                        else -> return pos
                    }
                if (pos + size > len) return pos
                pos += size
            }
            return pos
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

/**
 * Appends samples to a raw ride file.
 *
 * Opening an existing file first cuts off any torn record left by a crash, so a resumed trip keeps
 * appending to a valid file. Samples are buffered; call [flush] regularly.
 *
 * Args:
 *     file: The raw ride file; created if missing.
 */
class RawRideWriter internal constructor(file: File) : Closeable {
    private val fileStream: FileOutputStream
    private val out: DataOutputStream

    init {
        file.parentFile?.mkdirs()
        val valid = if (file.exists()) RawRideFormat.validLength(file) else 0L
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
