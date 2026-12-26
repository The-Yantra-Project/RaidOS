package dev.yantra.raidos.bike.link

import dev.yantra.raidos.bike.protocol.ClusterArrow
import dev.yantra.raidos.bike.protocol.SmartXonnect
import dev.yantra.raidos.bike.protocol.navControlFrame
import dev.yantra.raidos.bike.protocol.navTextFrame
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Fixed turns sent to the cluster from Settings, to check on the bike which frame layout and
 * arrow codes it really reads. The ride service resends [frames] while it is set.
 */
object ClusterTest {
    /** Frames to resend, or null when no test runs. */
    val frames = MutableStateFlow<List<ByteArray>?>(null)

    /** Test turn: 250 m, 12 min and 4.5 km left. */
    const val NEXT_M = 250
    const val MINUTES = 12
    const val LEFT_M = 4_500

    /**
     * Our layout from PROTOCOL.md: distances in bytes 2 to 8, arrow in byte 9.
     *
     * Args:
     *     arrow: Arrow code to send.
     */
    fun ours(arrow: Int = ClusterArrow.LEFT) = listOf(
        navControlFrame(arrow, NEXT_M, MINUTES, LEFT_M, "Left"),
        navTextFrame("Test $arrow"),
    )

    /** The TVS Connect spec's layout: metres in byte 2, minutes in byte 3, arrow in byte 5, where 2 is left. */
    fun tvs(): List<ByteArray> {
        val f = ByteArray(SmartXonnect.FRAME_SIZE)
        f[0] = 0x5A
        f[1] = 0x4E
        f[2] = NEXT_M.toByte()
        f[3] = MINUTES.toByte()
        f[5] = 2
        f[19] = 0xFF.toByte()
        return listOf(f, navTextFrame("Test TVS"))
    }
}
