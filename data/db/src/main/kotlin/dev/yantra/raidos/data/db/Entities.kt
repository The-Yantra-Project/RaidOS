package dev.yantra.raidos.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.core.model.ExpenseCategory
import dev.yantra.raidos.core.model.ServiceKind
import java.time.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Sync columns shared by every table; see `SyncMeta` in core:model.
 *
 * Attributes:
 *     id: UUID primary key.
 *     updatedAtMs: Last change; the newer edit wins when merging phones.
 *     deviceId: Phone that made the last change.
 *     deleted: Tombstone; rows are never hard-deleted so the deletion can sync.
 */
@Serializable
data class SyncColumns(
    val id: String,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "device_id") val deviceId: String,
    val deleted: Boolean = false,
)

/**
 * A ride. Samples live in ride files (data:telemetry); this row holds the summary and the
 * simplified route line, so lists and the all-rides map never touch those files.
 *
 * Attributes:
 *     endMs: Null while the trip is running.
 *     route: Encoded route line (`RouteLine.encode`), null until the trip ends.
 *     minLat: Route bounding box, for viewport queries; null without a route.
 */
@Serializable
@Entity(
    tableName = "trips",
    primaryKeys = ["id"],
    indices = [Index("start_ms"), Index("updated_at_ms")],
)
data class TripEntity(
    @Embedded val sync: SyncColumns,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    @ColumnInfo(name = "end_ms") val endMs: Long?,
    @ColumnInfo(name = "distance_m") val distanceM: Double,
    @ColumnInfo(name = "idle_ms") val idleMs: Long,
    @ColumnInfo(name = "top_speed_kmh") val topSpeedKmh: Float,
    @ColumnInfo(name = "avg_speed_kmh") val avgSpeedKmh: Float = 0f,
    @ColumnInfo(name = "max_rpm") val maxRpm: Int? = null,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val route: ByteArray? = null,
    @ColumnInfo(name = "min_lat") val minLat: Double? = null,
    @ColumnInfo(name = "min_lng") val minLng: Double? = null,
    @ColumnInfo(name = "max_lat") val maxLat: Double? = null,
    @ColumnInfo(name = "max_lng") val maxLng: Double? = null,
) {
    // Data classes compare arrays by reference; content equality keeps distinctUntilChanged on DAO
    // flows and test assertions meaningful.
    override fun equals(other: Any?): Boolean = other is TripEntity &&
        sync == other.sync &&
        startMs == other.startMs &&
        endMs == other.endMs &&
        distanceM == other.distanceM &&
        idleMs == other.idleMs &&
        topSpeedKmh == other.topSpeedKmh &&
        avgSpeedKmh == other.avgSpeedKmh &&
        maxRpm == other.maxRpm &&
        route.contentEquals(other.route) &&
        minLat == other.minLat &&
        minLng == other.minLng &&
        maxLat == other.maxLat &&
        maxLng == other.maxLng

    override fun hashCode(): Int = 31 * sync.hashCode() + startMs.hashCode()
}

/** Where the bike was parked. */
@Serializable
@Entity(tableName = "parking_spots", primaryKeys = ["id"], indices = [Index("saved_at_ms"), Index("updated_at_ms")])
data class ParkingSpotEntity(
    @Embedded val sync: SyncColumns,
    val lat: Double,
    val lng: Double,
    @ColumnInfo(name = "accuracy_m") val accuracyM: Float,
    @ColumnInfo(name = "saved_at_ms") val savedAtMs: Long,
    val note: String? = null,
)

/** One fill-up. */
@Serializable
@Entity(tableName = "fuel_entries", primaryKeys = ["id"], indices = [Index("at_ms"), Index("updated_at_ms")])
data class FuelEntryEntity(
    @Embedded val sync: SyncColumns,
    @ColumnInfo(name = "at_ms") val atMs: Long,
    val litres: Double,
    @ColumnInfo(name = "cost_paise") val costPaise: Long,
    @ColumnInfo(name = "odometer_km") val odometerKm: Double,
    @ColumnInfo(name = "odometer_from_bike") val odometerFromBike: Boolean,
)

/** One service visit. */
@Serializable
@Entity(tableName = "service_records", primaryKeys = ["id"], indices = [Index("at_ms"), Index("updated_at_ms")])
data class ServiceRecordEntity(
    @Embedded val sync: SyncColumns,
    @ColumnInfo(name = "at_ms") val atMs: Long,
    val kind: ServiceKind,
    @ColumnInfo(name = "odometer_km") val odometerKm: Double,
    @ColumnInfo(name = "cost_paise") val costPaise: Long,
    val notes: String? = null,
    @ColumnInfo(name = "next_due_km") val nextDueKm: Double? = null,
    @ColumnInfo(name = "next_due_ms") val nextDueMs: Long? = null,
)

/** One expense outside fuel and service. */
@Serializable
@Entity(tableName = "expenses", primaryKeys = ["id"], indices = [Index("at_ms"), Index("updated_at_ms")])
data class ExpenseEntity(
    @Embedded val sync: SyncColumns,
    @ColumnInfo(name = "at_ms") val atMs: Long,
    val category: ExpenseCategory,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    val note: String? = null,
)

/** A document with an expiry date. */
@Serializable
@Entity(tableName = "documents", primaryKeys = ["id"], indices = [Index("expires_on"), Index("updated_at_ms")])
data class VehicleDocumentEntity(
    @Embedded val sync: SyncColumns,
    val kind: DocumentKind,
    @ColumnInfo(name = "expires_on") @Serializable(with = LocalDateAsText::class) val expiresOn: LocalDate,
    val number: String? = null,
)

/** Someone who gets the SOS SMS; [position] orders the list and the first one may be called. */
@Serializable
@Entity(tableName = "emergency_contacts", primaryKeys = ["id"], indices = [Index("updated_at_ms")])
data class EmergencyContactEntity(
    @Embedded val sync: SyncColumns,
    val name: String,
    val phone: String,
    val position: Int,
)

/** Dates travel between phones as ISO text, such as 2027-03-31. */
object LocalDateAsText : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
