package dev.yantra.raidos.bike.protocol

import dev.yantra.raidos.core.model.BikeChannel
import dev.yantra.raidos.core.model.BikeSample
import java.time.LocalDateTime
import java.util.UUID

/**
 * The SmartXonnect cluster's BLE protocol, as far as RaidOS uses it.
 *
 * Every frame is 20 bytes and ends with `0xFF`; frames from the bike carry a checksum in byte 18.
 * Byte positions come from the open-source Disha app, tested on a Raider; see PROTOCOL.md.
 */
object SmartXonnect {
    /** The cluster's GATT service ("TVSMVGSASBENTORQ" in ASCII). */
    val SERVICE: UUID = UUID.fromString("5456534d-5647-5341-5342-454e544f5251")

    /** Phone → bike. */
    val WRITE: UUID = UUID.fromString("00005352-0000-1000-8000-00805f9b34fb")

    /** Bike → phone notifications. */
    val NOTIFY: UUID = UUID.fromString("00005354-0000-1000-8000-00805f9b34fb")

    /** Client characteristic configuration descriptor, to turn notifications on. */
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** MTU the official app requests. */
    const val MTU = 137

    /** The bike sends nothing until it gets a phone status frame, and expects one this often. */
    const val STATUS_EVERY_MS = 2_000L

    const val FRAME_SIZE = 20

    /**
     * Builds the phone status frame (`5B 4A`): phone battery bars and the clock for the cluster.
     *
     * Args:
     *     batteryBars: Phone battery, 0..5 bars.
     *     now: Local time to show on the cluster.
     *
     * Returns:
     *     The 20-byte frame.
     */
    fun phoneStatus(batteryBars: Int, now: LocalDateTime): ByteArray {
        val f = ByteArray(FRAME_SIZE)
        f[0] = 0x5B
        f[1] = 0x4A
        f[2] = (0x50 or batteryBars.coerceIn(0, 5)).toByte() // high nibble: signal bars, not read by the bike
        f[5] = 2
        val hour12 = now.hour % 12
        f[6] = (if (hour12 == 0) 12 else hour12).toByte()
        f[7] = now.minute.toByte()
        f[8] = now.second.toByte()
        f[9] = (if (now.hour < 12) 0 else 1).toByte()
        f[12] = now.dayOfMonth.toByte()
        f[13] = now.monthValue.toByte()
        f[14] = (now.year % 100).toByte()
        f[19] = 0xFF.toByte()
        return f
    }

    /**
     * Decodes a notification from the bike.
     *
     * Args:
     *     frame: The notification value.
     *
     * Returns:
     *     The decoded frame, or null for a wrong size, header or checksum, or a frame type RaidOS
     *     does not use.
     */
    fun decode(frame: ByteArray): BikeFrame? {
        if (frame.size < FRAME_SIZE || u(frame, 0) != 0x5A) return null
        val sum = (0 until 18).sumOf { u(frame, it) }
        if (255 - sum % 256 != u(frame, 18)) return null
        return when (u(frame, 1)) {
            0x10 ->
                BikeFrame.Ride(
                    speedKmh = u(frame, 2),
                    odometerTenthKm = be(frame, 3, 3),
                    fuelBars = u(frame, 6).takeIf { it <= 5 },
                    rpm = be(frame, 16, 2),
                    rideMode = u(frame, 8).takeIf { it <= 1 },
                    avgKmpl = u(frame, 13).takeIf { it > 0 },
                )

            0x11 -> BikeFrame.State(gear = u(frame, 5) and 0x0F)

            0x18 -> BikeFrame.Engine(batteryTenthV = u(frame, 11), engineTempC = u(frame, 8))

            // shortcut: trip B bytes are from Disha, not our own capture; confirm on the bike.
            0x19 -> BikeFrame.Economy(tripBTenthKm = be(frame, 8, 2))

            else -> null
        }
    }

    private fun u(b: ByteArray, i: Int) = b[i].toInt() and 0xFF

    private fun be(b: ByteArray, at: Int, len: Int) = (at until at + len).fold(0) { n, i -> n shl 8 or u(b, i) }
}

/** A decoded frame from the bike. */
sealed interface BikeFrame {
    /**
     * Converts the frame into readings to store with the ride.
     *
     * Args:
     *     tMs: When the frame arrived.
     *
     * Returns:
     *     One sample per channel the frame carries.
     */
    fun samples(tMs: Long): List<BikeSample>

    /**
     * Type `10`: speed, odometer, fuel and RPM, all confirmed on a Raider.
     *
     * Attributes:
     *     fuelBars: 0..5, or null when the byte is out of range.
     *     rideMode: 0 = Eco, 1 = Power, null when out of range. Candidate field, not yet confirmed.
     *     avgKmpl: The cluster's average mileage, null when 0.
     */
    data class Ride(
        val speedKmh: Int,
        val odometerTenthKm: Int,
        val fuelBars: Int?,
        val rpm: Int,
        val rideMode: Int? = null,
        val avgKmpl: Int? = null,
    ) : BikeFrame {
        override fun samples(tMs: Long) = listOfNotNull(
            BikeSample(tMs, BikeChannel.Rpm.id, rpm),
            BikeSample(tMs, BikeChannel.SpeedKmh.id, speedKmh),
            BikeSample(tMs, BikeChannel.OdometerM.id, odometerTenthKm * 100),
            fuelBars?.let { BikeSample(tMs, BikeChannel.FuelPercent.id, it * 20) },
            rideMode?.let { BikeSample(tMs, BikeChannel.RideMode.id, it) },
            avgKmpl?.let { BikeSample(tMs, BikeChannel.AvgKmpl.id, it) },
        )
    }

    /** Type `11`: the gear the cluster shows, 0 = neutral. Not yet confirmed on our bike. */
    data class State(val gear: Int) : BikeFrame {
        override fun samples(tMs: Long) = listOf(BikeSample(tMs, BikeChannel.Gear.id, gear))
    }

    /** Type `18`: battery voltage and engine temperature. Not yet confirmed on our bike. */
    // Trip meter B, in tenths of a km; shown live, not stored per ride.
    data class Economy(val tripBTenthKm: Int) : BikeFrame {
        override fun samples(tMs: Long) = emptyList<BikeSample>()
    }

    data class Engine(val batteryTenthV: Int, val engineTempC: Int) : BikeFrame {
        override fun samples(tMs: Long) = listOf(
            BikeSample(tMs, BikeChannel.BatteryMv.id, batteryTenthV * 100),
            BikeSample(tMs, BikeChannel.EngineTempC.id, engineTempC),
        )
    }
}
