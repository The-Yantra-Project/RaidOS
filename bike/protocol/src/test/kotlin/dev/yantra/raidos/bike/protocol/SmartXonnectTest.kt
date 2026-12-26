package dev.yantra.raidos.bike.protocol

import dev.yantra.raidos.core.model.BikeChannel
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SmartXonnectTest {
    private fun fromBike(type: Int, vararg bytes: Pair<Int, Int>): ByteArray {
        val f = ByteArray(20)
        f[0] = 0x5A
        f[1] = type.toByte()
        bytes.forEach { (i, v) -> f[i] = v.toByte() }
        f[18] = (255 - (0 until 18).sumOf { f[it].toInt() and 0xFF } % 256).toByte()
        f[19] = 0xFF.toByte()
        return f
    }

    @Test
    fun `phone status carries battery and a 12-hour clock`() {
        val f = SmartXonnect.phoneStatus(3, LocalDateTime.of(2026, 12, 25, 0, 7, 9))
        assertEquals(listOf(0x5B, 0x4A, 0x53), f.take(3).map { it.toInt() and 0xFF })
        assertEquals(listOf(12, 7, 9, 0), (6..9).map { f[it].toInt() })
        assertEquals(listOf(25, 12, 26), (12..14).map { f[it].toInt() })
        assertEquals(0xFF, f[19].toInt() and 0xFF)
        assertEquals(1, SmartXonnect.phoneStatus(5, LocalDateTime.of(2026, 1, 1, 13, 0))[9].toInt())
    }

    @Test
    fun `economy frame decodes trip B in tenths of a km`() {
        assertEquals(BikeFrame.Economy(1_234), SmartXonnect.decode(fromBike(0x19, 8 to 0x04, 9 to 0xD2)))
    }

    @Test
    fun `ride frame decodes speed, odometer, fuel and rpm`() {
        val f = fromBike(
            0x10, 2 to 47, 3 to 0x01, 4 to 0x48, 5 to 0x6C, 6 to 4, 8 to 1, 13 to 56, 16 to 0x10,
            17 to 0x68,
        )
        val ride = SmartXonnect.decode(f) as BikeFrame.Ride
        assertEquals(BikeFrame.Ride(47, 84_076, 4, 4_200, rideMode = 1, avgKmpl = 56), ride)
        assertNull((SmartXonnect.decode(fromBike(0x10, 8 to 7)) as BikeFrame.Ride).rideMode)
        val byChannel = ride.samples(5).associate { it.channel to it.value }
        assertEquals(8_407_600, byChannel[BikeChannel.OdometerM])
        assertEquals(80, byChannel[BikeChannel.FuelPercent])
    }

    @Test
    fun `gear uses the low nibble and out-of-range fuel is dropped`() {
        assertEquals(BikeFrame.State(3), SmartXonnect.decode(fromBike(0x11, 5 to 0x13)))
        assertNull((SmartXonnect.decode(fromBike(0x10, 6 to 0x0F)) as BikeFrame.Ride).fuelBars)
    }

    @Test
    fun `bad checksum, header, size or unknown type are ignored`() {
        val good = fromBike(0x10, 2 to 10)
        assertNull(SmartXonnect.decode(good.copyOf().also { it[2] = 11 }))
        assertNull(SmartXonnect.decode(good.copyOf().also { it[0] = 0x5B }))
        assertNull(SmartXonnect.decode(good.copyOf(19)))
        assertNull(SmartXonnect.decode(fromBike(0x1A)))
    }
}
