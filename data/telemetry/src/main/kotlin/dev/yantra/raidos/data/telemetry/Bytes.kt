package dev.yantra.raidos.data.telemetry

/** Growable byte buffer with LEB128 varints, used by the packed ride format. */
internal class ByteSink(initialCapacity: Int = 4096) {
    private var buf = ByteArray(initialCapacity)

    /** Number of bytes written so far. */
    var size: Int = 0
        private set

    fun writeByte(b: Int) {
        ensure(1)
        buf[size++] = b.toByte()
    }

    fun writeBytes(bytes: ByteArray) {
        ensure(bytes.size)
        bytes.copyInto(buf, size)
        size += bytes.size
    }

    /** Writes [v] as an unsigned varint; [v] must not be negative. */
    fun writeVarLong(v: Long) {
        require(v >= 0) { "unsigned varint got $v" }
        var x = v
        while (x >= 0x80) {
            writeByte(((x and 0x7F) or 0x80).toInt())
            x = x ushr 7
        }
        writeByte(x.toInt())
    }

    /** Writes a signed value with zigzag encoding so small negatives stay short. */
    fun writeSignedVarLong(v: Long) = writeVarLong((v shl 1) xor (v shr 63))

    fun toByteArray(): ByteArray = buf.copyOf(size)

    private fun ensure(extra: Int) {
        if (size + extra > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, size + extra))
    }
}

/** Reader for [ByteSink] output; throws [CorruptRideException] on truncated input. */
internal class ByteSource(private val buf: ByteArray) {
    private var pos = 0

    val remaining: Int get() = buf.size - pos

    fun readByte(): Int {
        if (pos >= buf.size) throw CorruptRideException("unexpected end of data")
        return buf[pos++].toInt() and 0xFF
    }

    fun readBytes(n: Int): ByteArray {
        if (n > remaining) throw CorruptRideException("unexpected end of data")
        return buf.copyOfRange(pos, pos + n).also { pos += n }
    }

    fun readVarLong(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            if (shift > 63) throw CorruptRideException("varint too long")
            val b = readByte()
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b < 0x80) return result
            shift += 7
        }
    }

    fun readSignedVarLong(): Long {
        val v = readVarLong()
        return (v ushr 1) xor -(v and 1)
    }

    /** Reads a count and checks it against what the remaining bytes could hold. */
    fun readCount(): Int {
        val n = readVarLong()
        if (n > remaining.toLong()) throw CorruptRideException("count $n exceeds data")
        return n.toInt()
    }
}

/** A ride file that cannot be decoded. */
class CorruptRideException(message: String) : java.io.IOException(message)
