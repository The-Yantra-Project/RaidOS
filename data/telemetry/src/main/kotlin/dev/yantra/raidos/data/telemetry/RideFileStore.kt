package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.RideSamples
import java.io.File
import java.io.FileOutputStream

/** Rides younger than this stay raw; older ones are compacted. */
const val RAW_RETENTION_MS: Long = 7L * 24 * 60 * 60 * 1000

/** How a ride's samples are stored on disk. */
enum class RideStorage { Missing, Raw, Packed }

/**
 * One file per ride under [dir]: `<id>.rdr` while raw, `<id>.rdz` once compacted.
 *
 * The extension is the only storage state, so the compaction job needs no database access and a
 * crash between steps leaves at worst both files, which [compact] cleans up on its next run.
 *
 * Args:
 *     dir: Folder for ride files, created on first write.
 *     nowMs: Time source for the retention cut-off.
 */
class RideFileStore(private val dir: File, private val nowMs: () -> Long = System::currentTimeMillis) {
    /**
     * Opens the raw file of a ride for appending.
     *
     * Args:
     *     rideId: The trip id.
     *
     * Returns:
     *     A writer; the caller must close it when the trip ends.
     */
    fun openWriter(rideId: String): RawRideWriter = RawRideWriter(rawFile(rideId))

    /** Reports whether a ride is raw, packed or has no samples. */
    fun storage(rideId: String): RideStorage = when {
        packedFile(rideId).exists() -> RideStorage.Packed
        rawFile(rideId).exists() -> RideStorage.Raw
        else -> RideStorage.Missing
    }

    /**
     * Reads a ride's samples from whichever file holds them.
     *
     * Returns:
     *     The samples, or [RideSamples.Empty] when the ride has none.
     *
     * Raises:
     *     CorruptRideException: The file cannot be decoded.
     */
    fun read(rideId: String): RideSamples = when (storage(rideId)) {
        RideStorage.Packed -> PackedRideFormat.decode(packedFile(rideId).readBytes())
        RideStorage.Raw -> RawRideFormat.read(rawFile(rideId))
        RideStorage.Missing -> RideSamples.Empty
    }

    /**
     * Compacts one ride from raw to packed.
     *
     * The packed file is written to a temporary name, synced and renamed before the raw file is
     * deleted, so the ride is never without a complete copy. A raw file left next to a packed one
     * is deleted only if the packed copy decodes; otherwise the packed copy is rebuilt from it.
     *
     * Returns:
     *     True if the ride was compacted, false if it was not raw.
     *
     * Raises:
     *     CorruptRideException: The raw file is damaged.
     */
    fun compact(rideId: String): Boolean {
        val raw = rawFile(rideId)
        val packed = packedFile(rideId)
        if (packed.exists()) {
            val packedOk =
                try {
                    PackedRideFormat.decode(packed.readBytes())
                    true
                } catch (_: CorruptRideException) {
                    false
                }
            if (packedOk) raw.delete()
            if (packedOk || !raw.exists()) return false
            packed.delete()
        }
        if (!raw.exists()) return false
        val bytes = PackedRideFormat.encode(RawRideFormat.read(raw))
        val tmp = File(dir, "$rideId.rdz.tmp")
        FileOutputStream(tmp).use {
            it.write(bytes)
            it.fd.sync()
        }
        if (!tmp.renameTo(packed)) {
            tmp.delete()
            throw java.io.IOException("could not rename ${tmp.name}")
        }
        raw.delete()
        return true
    }

    /**
     * Compacts every raw ride last written before the retention cut-off.
     *
     * A ride in progress is flushed every few seconds, so its file is always recent and never
     * picked up here. A damaged ride is skipped and stays raw, so the rest still get compacted.
     *
     * Args:
     *     retentionMs: How long rides stay raw.
     *
     * Returns:
     *     The ids of the rides that were compacted.
     */
    fun compactOlderThan(retentionMs: Long = RAW_RETENTION_MS): List<String> {
        dir.listFiles { f -> f.name.endsWith(".rdz.tmp") }?.forEach(File::delete)
        val cutoff = nowMs() - retentionMs
        return dir
            .listFiles { f -> f.name.endsWith(RAW_EXT) && f.lastModified() < cutoff }
            .orEmpty()
            .map { it.name.removeSuffix(RAW_EXT) }
            .filter { isValidId(it) && compactUnlessDamaged(it) }
    }

    // shortcut: a damaged ride is re-read and skipped on every daily run; quarantine it once rides have a repair screen.
    private fun compactUnlessDamaged(rideId: String) = try {
        compact(rideId)
    } catch (_: CorruptRideException) {
        false
    }

    /**
     * A ride's samples in the packed format, for upload; packs a raw ride in memory.
     *
     * Returns:
     *     The bytes, or null when the ride has no samples.
     *
     * Raises:
     *     CorruptRideException: The file cannot be decoded.
     */
    fun packedBytes(rideId: String): ByteArray? = when (storage(rideId)) {
        RideStorage.Packed -> packedFile(rideId).readBytes()
        RideStorage.Raw -> PackedRideFormat.encode(RawRideFormat.read(rawFile(rideId)))
        RideStorage.Missing -> null
    }

    /** Returns the packed file of a ride for upload, or null if it has not been compacted. */
    fun packedFileOrNull(rideId: String): File? = packedFile(rideId).takeIf(File::exists)

    /**
     * Stores a packed ride received from another phone.
     *
     * Raises:
     *     CorruptRideException: The bytes are not a valid packed ride.
     */
    fun importPacked(rideId: String, bytes: ByteArray) {
        val target = packedFile(rideId)
        PackedRideFormat.decode(bytes)
        dir.mkdirs()
        val tmp = File(dir, "$rideId.rdz.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) throw java.io.IOException("could not rename ${tmp.name}")
    }

    /** Deletes every file of a ride. */
    fun delete(rideId: String) {
        rawFile(rideId).delete()
        File(rawFile(rideId).path + RawRideFormat.CORRUPT_SUFFIX).delete()
        packedFile(rideId).delete()
    }

    private fun rawFile(rideId: String) = File(dir, checkedId(rideId) + RAW_EXT)

    private fun packedFile(rideId: String) = File(dir, checkedId(rideId) + PACKED_EXT)

    // Ride ids also arrive from other phones through Drive, so they are checked before they become
    // file names.
    private fun checkedId(rideId: String): String {
        require(isValidId(rideId)) { "invalid ride id" }
        return rideId
    }

    private fun isValidId(id: String) = id.length in 1..64 && id.all { it.isLetterOrDigit() || it == '-' }

    private companion object {
        const val RAW_EXT = ".rdr"
        const val PACKED_EXT = ".rdz"
    }
}
