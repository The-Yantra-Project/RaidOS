package dev.yantra.raidos.domain.trip

/** How long the bike may stay disconnected before the trip ends. */
const val TRIP_END_GRACE_MS: Long = 2 * 60 * 1000

/** Inputs to the trip state machine. */
sealed interface TripEvent {
    val atMs: Long

    data class LinkUp(override val atMs: Long) : TripEvent
    data class LinkDown(override val atMs: Long) : TripEvent
    data class EngineOff(override val atMs: Long) : TripEvent
    data class EngineOn(override val atMs: Long) : TripEvent
    data class Tick(override val atMs: Long) : TripEvent
}

/** Where a trip is in its lifecycle. */
sealed interface TripState {
    data object Idle : TripState
    data class Riding(val startMs: Long) : TripState
    data class EngineAutoOff(val startMs: Long, val sinceMs: Long) : TripState
    data class Grace(val startMs: Long, val disconnectedAtMs: Long) : TripState
    data class Ended(val startMs: Long, val endMs: Long) : TripState
}
