package dev.yantra.raidos.data.sync

/** A file in the Drive app folder. */
data class DriveFile(val id: String, val name: String)

/** The few Drive calls sync needs; [DriveRest] on the phone, a map in tests. */
interface Drive {
    /** Files in the app folder whose name starts with [prefix]. */
    suspend fun list(prefix: String): List<DriveFile>

    /** The file's bytes. */
    suspend fun download(id: String): ByteArray

    /** Creates a new file in the app folder. */
    suspend fun upload(name: String, bytes: ByteArray)
}
