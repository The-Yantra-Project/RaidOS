package dev.yantra.raidos.data.sync

/** The local side of sync: reads this phone's changes and stores the other phones' rows. */
interface SyncStore {
    /**
     * Rows this phone changed after [sinceMs], oldest first.
     *
     * Args:
     *     deviceId: This phone's id; rows last changed by other phones are not sent back.
     */
    suspend fun localChanges(sinceMs: Long, deviceId: String): List<SyncRecord>

    /** Stores each record whose edit is newer than the local copy. */
    suspend fun apply(records: List<SyncRecord>)

    /** Ids of finished rides, whose sample files can be shared. */
    suspend fun finishedRideIds(): List<String>

    /** The ride's samples, packed for upload, or null when this phone has none. */
    fun rideFile(rideId: String): ByteArray?

    /** Whether this phone already has the ride's samples. */
    fun hasRideFile(rideId: String): Boolean

    /** Saves a downloaded packed ride file. */
    fun saveRideFile(rideId: String, bytes: ByteArray)
}

/** Where sync keeps its own progress; a file in tests, shared preferences on the phone. */
interface SyncState {
    var pushedUntilMs: Long
    var seenFiles: Set<String>
    var uploadedRides: Set<String>
}

/** A [SyncState] in memory, for tests. */
class MemorySyncState : SyncState {
    override var pushedUntilMs = 0L
    override var seenFiles = emptySet<String>()
    override var uploadedRides = emptySet<String>()
}
