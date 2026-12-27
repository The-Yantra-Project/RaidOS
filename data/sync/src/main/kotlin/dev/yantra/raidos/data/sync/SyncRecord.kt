package dev.yantra.raidos.data.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * One row of a syncable table, as it travels between phones.
 *
 * Attributes:
 *     table: Table name, so the receiving phone knows which DAO stores it.
 *     id: The row's id.
 *     updatedAtMs: When it last changed; the newer edit wins.
 *     deviceId: Phone that made that change; breaks ties between equal times.
 *     row: The whole row.
 */
@Serializable
data class SyncRecord(
    val table: String,
    val id: String,
    val updatedAtMs: Long,
    val deviceId: String,
    val row: JsonElement,
)

/** One upload from one phone: the rows it changed since its last upload. */
@Serializable
data class ChangeFile(val deviceId: String, val records: List<SyncRecord>)

/**
 * Whether [remote] should replace a local row that last changed at [localMs] on [localDevice].
 *
 * Args:
 *     localMs: The local row's change time, or null when the row is not here yet.
 */
fun SyncRecord.winsOver(localMs: Long?, localDevice: String?): Boolean = when {
    localMs == null -> true
    updatedAtMs != localMs -> updatedAtMs > localMs
    else -> deviceId > (localDevice ?: "")
}
