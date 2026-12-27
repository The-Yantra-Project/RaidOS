package dev.yantra.raidos.data.sync

import kotlinx.serialization.json.Json

/**
 * What one sync run did.
 *
 * Attributes:
 *     pushed: Rows uploaded.
 *     pulled: Rows received from other phones (before the newer-wins check).
 *     ridesUp: Ride files uploaded.
 *     ridesDown: Ride files downloaded.
 */
data class SyncReport(val pushed: Int, val pulled: Int, val ridesUp: Int, val ridesDown: Int)

/**
 * Two-way sync through the Drive app folder.
 *
 * Each phone uploads its changes as new `changes-<device>-<time>.json` files and never edits
 * them, so phones never overwrite each other's uploads; together a phone's files are its change
 * log. Ride sample files are uploaded once as `ride-<id>.rdz`.
 *
 * Args:
 *     drive: The Drive app folder.
 *     store: Local database and ride files.
 *     state: Sync progress kept between runs.
 *     deviceId: This phone's id.
 */
class SyncEngine(
    private val drive: Drive,
    private val store: SyncStore,
    private val state: SyncState,
    private val deviceId: String,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Runs one sync.
     *
     * Args:
     *     rideFiles: Also move ride sample files; off on metered networks when the rider asks.
     */
    suspend fun run(rideFiles: Boolean): SyncReport {
        val pushed = push()
        val pulled = pull()
        if (!rideFiles) return SyncReport(pushed, pulled, 0, 0)
        val (up, down) = rides()
        return SyncReport(pushed, pulled, up, down)
    }

    private suspend fun push(): Int {
        val changes = store.localChanges(state.pushedUntilMs, deviceId)
        if (changes.isEmpty()) return 0
        val until = changes.maxOf { it.updatedAtMs }
        drive.upload("$CHANGES$deviceId-$until.json", json.encodeToString(ChangeFile(deviceId, changes)).toByteArray())
        state.pushedUntilMs = until
        return changes.size
    }

    private suspend fun pull(): Int {
        val fresh = drive.list(CHANGES).filter {
            it.id !in state.seenFiles && !it.name.startsWith("$CHANGES$deviceId-")
        }
        var count = 0
        // Oldest uploads first, so a later edit from the same phone lands last.
        for (f in fresh.sortedBy { it.name.substringAfterLast('-') }) {
            val file = json.decodeFromString<ChangeFile>(drive.download(f.id).decodeToString())
            store.apply(file.records)
            count += file.records.size
            state.seenFiles += f.id
        }
        return count
    }

    private suspend fun rides(): Pair<Int, Int> {
        val remote = drive.list(RIDE).associateBy { it.name.removePrefix(RIDE).removeSuffix(RIDE_EXT) }
        var up = 0
        var down = 0
        for (id in store.finishedRideIds()) {
            val there = remote[id]
            when {
                there == null && id !in state.uploadedRides -> store.rideFile(id)?.let {
                    drive.upload("$RIDE$id$RIDE_EXT", it)
                    state.uploadedRides += id
                    up++
                }

                there != null && !store.hasRideFile(id) -> {
                    store.saveRideFile(id, drive.download(there.id))
                    down++
                }
            }
        }
        return up to down
    }

    private companion object {
        const val CHANGES = "changes-"
        const val RIDE = "ride-"
        const val RIDE_EXT = ".rdz"
    }
}
