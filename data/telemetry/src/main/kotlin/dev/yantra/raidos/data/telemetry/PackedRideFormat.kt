package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.BikeSample
import dev.yantra.raidos.core.model.GpsSample
import dev.yantra.raidos.core.model.RideSamples
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Compressed ride format for rides older than 7 days and for Drive upload.
 *
 * Layout: the 4-byte magic `RDZ1`, then a Deflate stream of columns. Each GPS field is stored as its
 * own column of zigzag-varint deltas from the previous sample; bike values are delta-coded per
 * channel. Neighbouring samples barely differ, so most deltas take one byte before Deflate even
 * starts. Lossless with respect to the raw format.
 */
internal object PackedRideFormat {
    val MAGIC = byteArrayOf('R'.code.toByte(), 'D'.code.toByte(), 'Z'.code.toByte(), '1'.code.toByte())
    private const val MAX_INFLATED_BYTES = 256 * 1024 * 1024

    /**
     * Packs samples into the compressed format.
     *
     * Args:
     *     samples: The ride, each list in time order.
     *
     * Returns:
     *     The file contents.
     */
    fun encode(samples: RideSamples): ByteArray {
        val sink = ByteSink(samples.gps.size * 12 + samples.bike.size * 6 + 16)
        encodeGps(sink, samples.gps)
        encodeBike(sink, samples.bike)
        return MAGIC + deflate(sink.toByteArray())
    }

    /**
     * Unpacks a compressed ride.
     *
     * Args:
     *     bytes: File contents written by [encode].
     *
     * Returns:
     *     The samples.
     *
     * Raises:
     *     CorruptRideException: The data is not a valid packed ride.
     */
    fun decode(bytes: ByteArray): RideSamples {
        if (bytes.size < MAGIC.size || !bytes.copyOf(MAGIC.size).contentEquals(MAGIC)) {
            throw CorruptRideException("not a packed ride file")
        }
        val src = ByteSource(inflate(bytes, MAGIC.size))
        val gps = decodeGps(src)
        val bike = decodeBike(src)
        if (src.remaining != 0) throw CorruptRideException("trailing bytes in packed ride")
        return RideSamples(gps, bike)
    }

    private fun encodeGps(sink: ByteSink, gps: List<GpsSample>) {
        sink.writeVarLong(gps.size.toLong())
        column(sink, gps) { it.tMs }
        column(sink, gps) { it.latE7.toLong() }
        column(sink, gps) { it.lngE7.toLong() }
        column(sink, gps) { it.altDm.toLong() }
        column(sink, gps) { it.speedCmS.toLong() }
        column(sink, gps) { it.bearingDeci.toLong() }
        column(sink, gps) { it.accuracyDm.toLong() }
    }

    private inline fun column(sink: ByteSink, gps: List<GpsSample>, field: (GpsSample) -> Long) {
        var prev = 0L
        for (s in gps) {
            val v = field(s)
            sink.writeSignedVarLong(v - prev)
            prev = v
        }
    }

    private fun decodeGps(src: ByteSource): List<GpsSample> {
        val n = src.readCount()
        val cols = Array(7) { readColumn(src, n) }
        return List(n) { i ->
            GpsSample(
                tMs = cols[0][i],
                latE7 = cols[1][i].toInt(),
                lngE7 = cols[2][i].toInt(),
                altDm = cols[3][i].toInt(),
                speedCmS = cols[4][i].toInt(),
                bearingDeci = cols[5][i].toInt(),
                accuracyDm = cols[6][i].toInt(),
            )
        }
    }

    private fun readColumn(src: ByteSource, n: Int): LongArray {
        val out = LongArray(n)
        var prev = 0L
        for (i in 0 until n) {
            prev += src.readSignedVarLong()
            out[i] = prev
        }
        return out
    }

    private fun encodeBike(sink: ByteSink, bike: List<BikeSample>) {
        sink.writeVarLong(bike.size.toLong())
        var prevT = 0L
        for (s in bike) {
            sink.writeSignedVarLong(s.tMs - prevT)
            prevT = s.tMs
        }
        for (s in bike) sink.writeVarLong(s.channelId.toLong())
        val last = HashMap<Int, Long>()
        for (s in bike) {
            sink.writeSignedVarLong(s.value - (last[s.channelId] ?: 0L))
            last[s.channelId] = s.value.toLong()
        }
    }

    private fun decodeBike(src: ByteSource): List<BikeSample> {
        val n = src.readCount()
        val times = readColumn(src, n)
        val channels = IntArray(n) { src.readVarLong().toInt() }
        val last = HashMap<Int, Long>()
        return List(n) { i ->
            val value = (last[channels[i]] ?: 0L) + src.readSignedVarLong()
            last[channels[i]] = value
            BikeSample(times[i], channels[i], value.toInt())
        }
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(data)
            deflater.finish()
            val sink = ByteSink(maxOf(64, data.size / 4))
            val chunk = ByteArray(16 * 1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(chunk)
                sink.writeBytes(if (n == chunk.size) chunk else chunk.copyOf(n))
            }
            return sink.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflate(bytes: ByteArray, offset: Int): ByteArray {
        val inflater = Inflater()
        try {
            inflater.setInput(bytes, offset, bytes.size - offset)
            val sink = ByteSink(maxOf(64, (bytes.size - offset) * 4))
            val chunk = ByteArray(16 * 1024)
            while (!inflater.finished()) {
                val n = inflater.inflate(chunk)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    throw CorruptRideException("truncated packed ride")
                }
                sink.writeBytes(if (n == chunk.size) chunk else chunk.copyOf(n))
                if (sink.size > MAX_INFLATED_BYTES) throw CorruptRideException("packed ride too large")
            }
            return sink.toByteArray()
        } catch (e: DataFormatException) {
            throw CorruptRideException("bad deflate data: ${e.message}")
        } finally {
            inflater.end()
        }
    }
}
