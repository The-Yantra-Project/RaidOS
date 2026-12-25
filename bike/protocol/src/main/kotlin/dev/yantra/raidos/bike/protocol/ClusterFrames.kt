package dev.yantra.raidos.bike.protocol

import java.text.Normalizer

/** Turn arrow codes the cluster draws; see PROTOCOL.md section 3.5. */
object ClusterArrow {
    const val LEFT = 0
    const val SHARP_LEFT = 1
    const val SLIGHT_LEFT = 2
    const val RIGHT = 3
    const val SHARP_RIGHT = 4
    const val SLIGHT_RIGHT = 5
    const val STRAIGHT = 7
    const val ARRIVE = 8
    const val UTURN_RIGHT = 41

    /** Roundabout ring with the exit arrow pointing left; codes 65..71 step 45° clockwise. */
    const val ROUNDABOUT_LEFT = 66
    const val ROUNDABOUT_STRAIGHT = 68
    const val ROUNDABOUT_RIGHT = 70
    const val ROUNDABOUT_SHARP_RIGHT = 71

    /** Codes 65..71 are roundabouts. */
    fun isRoundabout(code: Int) = code in 65..71
}

/** Longest text the cluster shows. */
const val CLUSTER_TEXT_MAX = 17

/**
 * Cleans text for the cluster: letters, digits and single spaces only, accents dropped, at most
 * [CLUSTER_TEXT_MAX] characters.
 *
 * Args:
 *     s: Any text.
 *
 * Returns:
 *     Text the cluster can draw.
 */
fun clusterText(s: String): String {
    val plain = Normalizer.normalize(s, Normalizer.Form.NFD)
    val b = StringBuilder()
    for (c in plain) {
        when {
            c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' -> b.append(c)
            Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit
            b.isNotEmpty() && b.last() != ' ' -> b.append(' ')
        }
    }
    return b.trim().take(CLUSTER_TEXT_MAX).trim().toString()
}

/**
 * Builds the navigation control frame (`5A 4E`): distances, arrow and status.
 *
 * Args:
 *     arrow: A [ClusterArrow] code.
 *     nextM: Metres to the next turn.
 *     minutesLeft: Minutes to the destination.
 *     leftM: Metres to the destination.
 *     text: The instruction text, used to pick the status byte.
 *
 * Returns:
 *     The 20-byte frame.
 */
fun navControlFrame(arrow: Int, nextM: Int, minutesLeft: Int, leftM: Int, text: String): ByteArray {
    val f = ByteArray(SmartXonnect.FRAME_SIZE)
    val next = if (arrow == ClusterArrow.ARRIVE) 0 else nextM.coerceIn(0, 0xFFFF)
    val mins = minutesLeft.coerceIn(0, 0xFFFF)
    val left = leftM.coerceIn(0, 0xFFFFFF)
    f[0] = 0x5A
    f[1] = 0x4E
    f[2] = (next shr 8).toByte()
    f[3] = next.toByte()
    f[4] = (mins shr 8).toByte()
    f[5] = mins.toByte()
    f[6] = (left shr 16).toByte()
    f[7] = (left shr 8).toByte()
    f[8] = left.toByte()
    f[9] = arrow.toByte()
    f[10] = 1
    f[11] = 1
    f[14] = navStatus(arrow, next, text).toByte()
    f[19] = 0xFF.toByte()
    return f
}

/** Builds the navigation text frame (`5B 4F`). */
fun navTextFrame(text: String): ByteArray = textFrame(0x4F, text)

/** Builds the incoming-call frame (`5B 43`); the cluster shows "Calling <name>". */
fun callerFrame(name: String): ByteArray = textFrame(0x43, name)

private fun textFrame(type: Int, text: String): ByteArray {
    val f = ByteArray(SmartXonnect.FRAME_SIZE)
    f[0] = 0x5B
    f[1] = type.toByte()
    clusterText(text).toByteArray(Charsets.US_ASCII).copyInto(f, 2)
    f[19] = 0xFF.toByte()
    return f
}

// Status byte rules from PROTOCOL.md section 3.6: how the cluster highlights the coming turn.
internal fun navStatus(arrow: Int, nextM: Int, text: String): Int {
    if (arrow == ClusterArrow.ARRIVE) return 8
    if (ClusterArrow.isRoundabout(arrow)) return if (nextM in 65..1000) 1 else 0
    val default = if (arrow == ClusterArrow.STRAIGHT) 5 else 0
    val t = text.lowercase()
    return when {
        nextM < 65 && "left" in t -> 3
        nextM < 65 && "right" in t -> 4
        nextM < 65 -> default
        nextM <= 1000 -> 1
        else -> default
    }
}
