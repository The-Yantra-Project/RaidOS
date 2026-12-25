package dev.yantra.raidos.nav.notify

import dev.yantra.raidos.bridge.notifications.MapsText
import dev.yantra.raidos.core.map.Maneuver
import dev.yantra.raidos.core.map.ManeuverType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MapsNotificationParserTest {
    private fun parse(title: String, text: String, sub: String = "12 min · 4,5 km · 10:20 ETA") =
        parseMapsNotification(MapsText(title, text, sub, ""), nowMs = 0)

    @Test
    fun `turn with distance, street and trip left`() {
        assertEquals(
            Maneuver(ManeuverType.Left, 250, "MG Road", etaMs = 12 * 60_000L, remainingM = 4_500),
            parse("250 m", "Turn left onto MG Road"),
        )
    }

    @Test
    fun `turn words map to the right maneuver`() {
        assertEquals(ManeuverType.SlightRight, parse("1.2 km", "Keep right toward NH 48")?.type)
        assertEquals(ManeuverType.RoundaboutEnter, parse("300 m", "At the roundabout, take the 2nd exit")?.type)
        assertEquals(ManeuverType.UTurn, parse("100 m", "Make a U-turn")?.type)
        assertEquals(ManeuverType.Straight, parse("2 km", "Continue on Outer Ring Rd")?.type)
        assertEquals(1_200, parse("1.2 km", "Keep right")?.distanceM)
    }

    @Test
    fun `hours and minutes add up`() {
        assertEquals(65 * 60_000L, parse("5 km", "Head north", sub = "1 hr 5 min · 70 km")?.etaMs)
    }

    @Test
    fun `arrival needs no distance and other text without one is ignored`() {
        assertEquals(ManeuverType.Arrive, parse("Arrive at destination", "Home")?.type)
        assertNull(parse("Rerouting…", ""))
    }
}
