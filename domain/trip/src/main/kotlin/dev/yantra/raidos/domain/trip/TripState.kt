package dev.yantra.raidos.domain.trip

/** How long the bike may stay disconnected before the trip ends. */
const val TRIP_END_GRACE_MS: Long = 2 * 60 * 1000

/**
 * Tunables for the trip state machine.
 *
 * Attributes:
 *     graceMs: Continuous disconnection after which a trip ends.
 *     startOnEngine: Start trips on engine start instead of on connect. Only useful once the bike
 *         protocol is known to report engine state.
 */
data class TripRules(val graceMs: Long = TRIP_END_GRACE_MS, val startOnEngine: Boolean = false)

/** Inputs to the trip state machine, each stamped with the time it happened. */
sealed interface TripEvent {
    val atMs: Long

    /** The bike's Bluetooth link came up. */
    data class LinkUp(override val atMs: Long) : TripEvent

    /** The bike's Bluetooth link dropped. */
    data class LinkDown(override val atMs: Long) : TripEvent

    /** The bike reported the engine stopped while the link stayed up (fuel-saving auto-off). */
    data class EngineOff(override val atMs: Long) : TripEvent

    /** The bike reported the engine running. */
    data class EngineOn(override val atMs: Long) : TripEvent

    /** Time passed with nothing else happening; lets the grace window expire. */
    data class Tick(override val atMs: Long) : TripEvent
}

/**
 * Where the trip lifecycle is.
 *
 * Every state that belongs to a trip carries its start time and the idle time collected so far, so
 * the state alone is enough to resume after the process is killed.
 */
sealed interface TripState {
    /** No bike and no trip. */
    data object Idle : TripState

    /** Bike connected but no trip yet; only reached when trips start on engine start. */
    data object Connected : TripState

    /**
     * A trip is running with the engine on.
     *
     * Attributes:
     *     startMs: When the trip started.
     *     idleMs: Engine-off and disconnected time collected so far.
     */
    data class Riding(val startMs: Long, val idleMs: Long = 0) : TripState

    /**
     * A trip is paused by the bike's fuel-saving auto-off; the link is still up.
     *
     * Attributes:
     *     startMs: When the trip started.
     *     idleMs: Idle time collected before this auto-off.
     *     sinceMs: When this auto-off began.
     */
    data class EngineAutoOff(val startMs: Long, val idleMs: Long, val sinceMs: Long) : TripState

    /**
     * The link dropped during a trip; it ends unless the bike reconnects within the grace window.
     *
     * Attributes:
     *     startMs: When the trip started.
     *     idleMs: Idle time collected before the disconnect.
     *     disconnectedAtMs: When the link dropped; becomes the trip end time if the window expires.
     */
    data class Grace(val startMs: Long, val idleMs: Long, val disconnectedAtMs: Long) : TripState
}

/** Side effects the ride service must carry out after a transition. */
sealed interface TripEffect {
    /**
     * A new trip began.
     *
     * Attributes:
     *     startMs: Trip start time.
     */
    data class Started(val startMs: Long) : TripEffect

    /**
     * A trip finished.
     *
     * Attributes:
     *     startMs: Trip start time.
     *     endMs: The moment the link dropped for the last time.
     *     idleMs: Total engine-off and reconnected-within-grace time.
     */
    data class Ended(val startMs: Long, val endMs: Long, val idleMs: Long) : TripEffect
}

/**
 * The result of feeding one event to the state machine.
 *
 * Attributes:
 *     state: The new state.
 *     effects: What changed, in order.
 */
data class TripTransition(val state: TripState, val effects: List<TripEffect> = emptyList())
