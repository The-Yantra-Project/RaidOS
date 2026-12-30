package dev.yantra.raidos.domain.trip

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MIN = 60_000L

class TripMachineTest {
    private val machine = TripMachine()

    private fun run(
        vararg events: TripEvent,
        from: TripState = TripState.Idle,
        on: TripMachine = machine,
    ): Pair<TripState, List<TripEffect>> {
        var state = from
        val effects = mutableListOf<TripEffect>()
        for (event in events) {
            val t = on.reduce(state, event)
            state = t.state
            effects += t.effects
        }
        return state to effects
    }

    @Test
    fun `default windows are two minutes unplugged and five minutes engine off`() {
        assertEquals(2 * MIN, TRIP_END_GRACE_MS)
        assertEquals(5 * MIN, TRIP_END_ENGINE_OFF_MS)
    }

    @Test
    fun `connecting starts a trip`() {
        val (state, effects) = run(TripEvent.LinkUp(1_000))
        assertEquals(TripState.Riding(1_000), state)
        assertEquals(listOf(TripEffect.Started(1_000)), effects)
    }

    @Test
    fun `trip ends at disconnect time once grace expires`() {
        val (state, effects) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.LinkDown(30 * MIN),
                TripEvent.Tick(32 * MIN),
            )
        assertEquals(TripState.Idle, state)
        assertEquals(TripEffect.Ended(0, 30 * MIN, 0), effects.last())
    }

    @Test
    fun `tick just before the deadline keeps the trip open`() {
        val (state, effects) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.LinkDown(10 * MIN),
                TripEvent.Tick(12 * MIN - 1),
            )
        assertEquals(TripState.Grace(0, 0, 10 * MIN), state)
        assertEquals(listOf<TripEffect>(TripEffect.Started(0)), effects)
    }

    @Test
    fun `reconnect within grace continues the same trip and counts the gap as idle`() {
        val (state, effects) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.LinkDown(10 * MIN),
                TripEvent.LinkUp(11 * MIN),
            )
        assertEquals(TripState.Riding(0, MIN), state)
        assertEquals(listOf<TripEffect>(TripEffect.Started(0)), effects)
    }

    @Test
    fun `short engine auto-off with link up keeps the trip`() {
        val (state, effects) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.EngineOff(5 * MIN),
                TripEvent.Tick(10 * MIN - 1),
                TripEvent.EngineOn(10 * MIN - 1),
            )
        assertEquals(TripState.Riding(0, 5 * MIN - 1), state)
        assertEquals(listOf<TripEffect>(TripEffect.Started(0)), effects)
    }

    @Test
    fun `engine off past the window ends the trip at the stop and the next start begins a new one`() {
        val (state, effects) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.EngineOff(20 * MIN),
                TripEvent.Tick(25 * MIN),
                TripEvent.EngineOn(40 * MIN),
            )
        assertEquals(TripState.Riding(40 * MIN), state)
        assertEquals(
            listOf(TripEffect.Started(0), TripEffect.Ended(0, 20 * MIN, 0), TripEffect.Started(40 * MIN)),
            effects,
        )
    }

    @Test
    fun `engine start after a missed engine-off tick still splits the rides`() {
        val (state, effects) = run(TripEvent.EngineOn(30 * MIN), from = TripState.EngineAutoOff(0, MIN, 10 * MIN))
        assertEquals(TripState.Riding(30 * MIN), state)
        assertEquals(listOf(TripEffect.Ended(0, 10 * MIN, MIN), TripEffect.Started(30 * MIN)), effects)
    }

    @Test
    fun `end ride while riding ends now and waits for the next engine start`() {
        val (state, effects) = run(TripEvent.EndRequested(9 * MIN), from = TripState.Riding(0, MIN))
        assertEquals(TripState.Connected, state)
        assertEquals(listOf<TripEffect>(TripEffect.Ended(0, 9 * MIN, MIN)), effects)

        val (next, started) = run(TripEvent.EngineOff(10 * MIN), TripEvent.EngineOn(11 * MIN), from = state)
        assertEquals(TripState.Riding(11 * MIN), next)
        assertEquals(listOf<TripEffect>(TripEffect.Started(11 * MIN)), started)
    }

    @Test
    fun `end ride during auto-off or grace ends at the stop`() {
        val autoOff = run(TripEvent.EndRequested(9 * MIN), from = TripState.EngineAutoOff(0, MIN, 8 * MIN))
        assertEquals(TripState.Connected to listOf<TripEffect>(TripEffect.Ended(0, 8 * MIN, MIN)), autoOff)

        val grace = run(TripEvent.EndRequested(9 * MIN), from = TripState.Grace(0, MIN, 8 * MIN))
        assertEquals(TripState.Idle to listOf<TripEffect>(TripEffect.Ended(0, 8 * MIN, MIN)), grace)

        assertEquals(TripState.Idle to emptyList(), run(TripEvent.EndRequested(1)))
    }

    @Test
    fun `link drop during auto-off keeps the idle time and starts the grace window`() {
        val (state, effects) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.EngineOff(5 * MIN),
                TripEvent.LinkDown(8 * MIN),
                TripEvent.Tick(10 * MIN),
            )
        assertEquals(TripState.Idle, state)
        assertEquals(TripEffect.Ended(0, 8 * MIN, 3 * MIN), effects.last())
    }

    @Test
    fun `late reconnect after a missed tick ends the old trip and starts a new one`() {
        val (state, effects) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.LinkDown(10 * MIN),
                TripEvent.LinkUp(60 * MIN),
            )
        assertEquals(TripState.Riding(60 * MIN), state)
        assertEquals(
            listOf(TripEffect.Started(0), TripEffect.Ended(0, 10 * MIN, 0), TripEffect.Started(60 * MIN)),
            effects,
        )
    }

    @Test
    fun `idle time accumulates across several auto-offs and reconnects`() {
        val (_, effects) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.EngineOff(MIN),
                TripEvent.EngineOn(2 * MIN),
                TripEvent.LinkDown(5 * MIN),
                TripEvent.LinkUp(6 * MIN),
                TripEvent.EngineOff(7 * MIN),
                TripEvent.EngineOn(9 * MIN),
                TripEvent.LinkDown(20 * MIN),
                TripEvent.Tick(23 * MIN),
            )
        assertEquals(TripEffect.Ended(0, 20 * MIN, 4 * MIN), effects.last())
    }

    @Test
    fun `deadline is only set while in grace or engine off`() {
        val grace = TripState.Grace(0, 0, 10 * MIN)
        assertEquals(12 * MIN, machine.deadlineMs(grace))
        assertEquals(15 * MIN, machine.deadlineMs(TripState.EngineAutoOff(0, 0, 10 * MIN)))
        assertNull(machine.deadlineMs(TripState.Riding(0)))
        assertNull(machine.deadlineMs(TripState.Idle))
    }

    @Test
    fun `custom grace window is respected`() {
        val short = TripMachine(TripRules(graceMs = 30_000))
        val (state, _) =
            run(
                TripEvent.LinkUp(0),
                TripEvent.LinkDown(MIN),
                TripEvent.Tick(MIN + 30_000),
                on = short,
            )
        assertEquals(TripState.Idle, state)
    }

    @Test
    fun `events that do not apply are ignored`() {
        val idle = run(TripEvent.LinkDown(0), TripEvent.EngineOff(1), TripEvent.Tick(2))
        assertEquals(TripState.Idle to emptyList(), idle)

        val riding = TripState.Riding(0)
        assertEquals(riding to emptyList(), run(TripEvent.LinkUp(5), TripEvent.EngineOn(6), from = riding))

        val grace = TripState.Grace(0, 0, 10)
        assertEquals(grace to emptyList(), run(TripEvent.EngineOff(11), TripEvent.EngineOn(12), from = grace))
    }

    @Test
    fun `out of order timestamps never produce negative idle time`() {
        val (state, _) = run(TripEvent.EngineOn(100), from = TripState.EngineAutoOff(0, 0, sinceMs = 500))
        assertEquals(TripState.Riding(0, 0), state)
    }

    @Test
    fun `engine start mode waits for the engine before starting`() {
        val engine = TripMachine(TripRules(startOnEngine = true))
        val (connected, none) = run(TripEvent.LinkUp(0), on = engine)
        assertEquals(TripState.Connected, connected)
        assertTrue(none.isEmpty())

        val (riding, started) = run(TripEvent.EngineOn(MIN), from = connected, on = engine)
        assertEquals(TripState.Riding(MIN), riding)
        assertEquals(listOf<TripEffect>(TripEffect.Started(MIN)), started)

        assertEquals(TripState.Idle, run(TripEvent.LinkDown(2 * MIN), from = connected, on = engine).first)
    }

    @Test
    fun `engine start mode late reconnect ends the old trip without starting one`() {
        val engine = TripMachine(TripRules(startOnEngine = true))
        val (state, effects) = run(TripEvent.LinkUp(60 * MIN), from = TripState.Grace(0, 0, 10 * MIN), on = engine)
        assertEquals(TripState.Connected, state)
        assertEquals(listOf<TripEffect>(TripEffect.Ended(0, 10 * MIN, 0)), effects)
    }
}
