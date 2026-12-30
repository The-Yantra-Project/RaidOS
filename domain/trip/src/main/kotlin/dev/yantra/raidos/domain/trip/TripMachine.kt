package dev.yantra.raidos.domain.trip

/**
 * Pure trip lifecycle: start on connect (or engine start), survive short engine auto-offs, and end
 * after a continuous disconnection longer than the grace window, an engine-off longer than the
 * engine-off window, or an End ride tap. A trip that ends with the link still up leaves the machine
 * in [TripState.Connected], so the next engine start begins a new trip.
 *
 * The machine keeps no state of its own and never reads the clock; callers pass the current state
 * and timestamped events, which keeps it deterministic and easy to persist.
 *
 * Args:
 *     rules: Grace and engine-off windows and start trigger.
 */
class TripMachine(private val rules: TripRules = TripRules()) {
    /**
     * Applies one event.
     *
     * Args:
     *     state: The current state.
     *     event: What just happened.
     *
     * Returns:
     *     The next state and the effects to carry out. Events that do not apply to the current
     *     state leave it unchanged with no effects.
     */
    fun reduce(state: TripState, event: TripEvent): TripTransition {
        val at = event.atMs
        return when (state) {
            TripState.Idle -> onIdle(event, at)
            TripState.Connected -> onConnected(event, at)
            is TripState.Riding -> onRiding(state, event, at)
            is TripState.EngineAutoOff -> onAutoOff(state, event, at)
            is TripState.Grace -> onGrace(state, event, at)
        }
    }

    /**
     * When the caller must send a [TripEvent.Tick] so a pending grace or engine-off window can expire.
     *
     * Args:
     *     state: The current state.
     *
     * Returns:
     *     The epoch millisecond at which the trip ends if nothing changes, or null when no deadline
     *     is pending.
     */
    fun deadlineMs(state: TripState): Long? = when (state) {
        is TripState.Grace -> state.disconnectedAtMs + rules.graceMs
        is TripState.EngineAutoOff -> state.sinceMs + rules.engineOffMs
        else -> null
    }

    private fun onIdle(event: TripEvent, at: Long): TripTransition = when (event) {
        is TripEvent.LinkUp -> if (rules.startOnEngine) TripTransition(TripState.Connected) else start(at)
        is TripEvent.EngineOn -> start(at)
        else -> TripTransition(TripState.Idle)
    }

    private fun onConnected(event: TripEvent, at: Long): TripTransition = when (event) {
        is TripEvent.EngineOn -> start(at)
        is TripEvent.LinkDown -> TripTransition(TripState.Idle)
        else -> TripTransition(TripState.Connected)
    }

    private fun onRiding(state: TripState.Riding, event: TripEvent, at: Long): TripTransition = when (event) {
        is TripEvent.EngineOff -> TripTransition(TripState.EngineAutoOff(state.startMs, state.idleMs, at))

        is TripEvent.LinkDown -> TripTransition(TripState.Grace(state.startMs, state.idleMs, at))

        is TripEvent.EndRequested -> TripTransition(
            TripState.Connected,
            listOf(TripEffect.Ended(state.startMs, at, state.idleMs)),
        )

        else -> TripTransition(state)
    }

    private fun onAutoOff(state: TripState.EngineAutoOff, event: TripEvent, at: Long): TripTransition {
        val idle = state.idleMs + elapsed(state.sinceMs, at)
        val expired = elapsed(state.sinceMs, at) >= rules.engineOffMs
        // The ride stopped when the engine did, so the engine-off time is never part of the trip.
        val ended = TripEffect.Ended(state.startMs, state.sinceMs, state.idleMs)
        return when (event) {
            // As in grace, a late event after a missed tick must not merge two rides.
            is TripEvent.EngineOn ->
                if (expired) {
                    TripTransition(TripState.Riding(at), listOf(ended, TripEffect.Started(at)))
                } else {
                    TripTransition(TripState.Riding(state.startMs, idle))
                }

            is TripEvent.LinkDown ->
                if (expired) {
                    TripTransition(
                        TripState.Idle,
                        listOf(ended),
                    )
                } else {
                    TripTransition(TripState.Grace(state.startMs, idle, at))
                }

            is TripEvent.Tick -> if (expired) {
                TripTransition(
                    TripState.Connected,
                    listOf(ended),
                )
            } else {
                TripTransition(state)
            }

            is TripEvent.EndRequested -> TripTransition(TripState.Connected, listOf(ended))

            is TripEvent.LinkUp, is TripEvent.EngineOff -> TripTransition(state)
        }
    }

    private fun onGrace(state: TripState.Grace, event: TripEvent, at: Long): TripTransition {
        val expired = elapsed(state.disconnectedAtMs, at) >= rules.graceMs
        val ended = TripEffect.Ended(state.startMs, state.disconnectedAtMs, state.idleMs)
        return when (event) {
            // A missed tick (process killed, doze) must not merge two rides: a late reconnect ends the
            // old trip at its disconnect time before starting the new one.
            is TripEvent.LinkUp ->
                when {
                    !expired -> {
                        val idle = state.idleMs + elapsed(state.disconnectedAtMs, at)
                        TripTransition(TripState.Riding(state.startMs, idle))
                    }

                    rules.startOnEngine -> TripTransition(TripState.Connected, listOf(ended))

                    else -> TripTransition(TripState.Riding(at), listOf(ended, TripEffect.Started(at)))
                }

            is TripEvent.Tick, is TripEvent.LinkDown ->
                if (expired) TripTransition(TripState.Idle, listOf(ended)) else TripTransition(state)

            is TripEvent.EndRequested -> TripTransition(TripState.Idle, listOf(ended))

            is TripEvent.EngineOn, is TripEvent.EngineOff -> TripTransition(state)
        }
    }

    private fun start(at: Long) = TripTransition(TripState.Riding(at), listOf(TripEffect.Started(at)))

    private fun elapsed(fromMs: Long, toMs: Long): Long = (toMs - fromMs).coerceAtLeast(0)
}
