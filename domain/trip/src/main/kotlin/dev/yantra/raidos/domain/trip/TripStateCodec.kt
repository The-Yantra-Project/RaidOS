package dev.yantra.raidos.domain.trip

/**
 * Writes a trip state as a short string, so the ride service can resume it after Android kills the
 * process.
 *
 * Returns:
 *     A string that [decodeTripState] reads back.
 */
fun TripState.encode(): String = when (this) {
    TripState.Idle -> "idle"
    TripState.Connected -> "connected"
    is TripState.Riding -> "riding:$startMs:$idleMs"
    is TripState.EngineAutoOff -> "autooff:$startMs:$idleMs:$sinceMs"
    is TripState.Grace -> "grace:$startMs:$idleMs:$disconnectedAtMs"
}

/**
 * Reads a state written by [encode].
 *
 * Args:
 *     text: The stored string, or null if nothing was stored.
 *
 * Returns:
 *     The state, or [TripState.Idle] when the text is missing or unreadable.
 */
fun decodeTripState(text: String?): TripState {
    val parts = text?.split(':') ?: return TripState.Idle
    val n = parts.drop(1).map { it.toLongOrNull() ?: return TripState.Idle }
    return when {
        parts[0] == "connected" && n.isEmpty() -> TripState.Connected
        parts[0] == "riding" && n.size == 2 -> TripState.Riding(n[0], n[1])
        parts[0] == "autooff" && n.size == 3 -> TripState.EngineAutoOff(n[0], n[1], n[2])
        parts[0] == "grace" && n.size == 3 -> TripState.Grace(n[0], n[1], n[2])
        else -> TripState.Idle
    }
}
