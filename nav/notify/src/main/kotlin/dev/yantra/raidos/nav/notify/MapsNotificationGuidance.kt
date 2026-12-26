package dev.yantra.raidos.nav.notify

import dev.yantra.raidos.bridge.notifications.MapsText
import dev.yantra.raidos.bridge.notifications.NotificationBridge
import dev.yantra.raidos.core.map.Maneuver
import dev.yantra.raidos.core.map.ManeuverType
import dev.yantra.raidos.core.map.NavFeed
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart

private val DISTANCE = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m|mi|ft|yd)\b""", RegexOption.IGNORE_CASE)
private val HOURS = Regex("""(\d+)\s*(?:h|hr|hrs|hour|hours)\b""", RegexOption.IGNORE_CASE)
private val MINUTES = Regex("""(\d+)\s*(?:min|mins|minutes)\b""", RegexOption.IGNORE_CASE)
private val STREET = Regex("""\b(?:onto|on to|toward|towards|on)\s+(.+)$""", RegexOption.IGNORE_CASE)

/**
 * Next maneuver from Google Maps' navigation notification; null when Maps is not navigating.
 *
 * A notification that does not parse (for example "Rerouting…") keeps the last maneuver, so the
 * cluster does not blank out.
 */
val mapsManeuvers: Flow<Maneuver?> =
    flow {
        var last: Maneuver? = null
        NotificationBridge.maps.collect { t ->
            last = if (t == null) null else parseMapsNotification(t, System.currentTimeMillis()) ?: last
            emit(last)
        }
    }

/**
 * The next turn from whichever navigation runs: in-app guidance wins, and routes started by voice
 * still arrive through the Maps app notification.
 */
val liveManeuvers: Flow<Maneuver?> =
    combine(NavFeed.maneuver, mapsManeuvers.onStart { emit(null) }) { inApp, maps -> inApp ?: maps }

/**
 * Reads one Google Maps navigation notification.
 *
 * Maps typically shows the distance to the turn in the title, the instruction in the text, and
 * "12 min · 4.5 km · 10:20 ETA" in the sub-text; every field is searched so layout changes hurt
 * less.
 *
 * Args:
 *     t: The notification text.
 *     nowMs: Current time, to turn minutes left into an arrival time.
 *
 * Returns:
 *     The maneuver, or null when no distance and no arrival is found.
 */
// shortcut: English notification text only; add the phone's language once someone rides in another.
fun parseMapsNotification(t: MapsText, nowMs: Long): Maneuver? {
    val words = listOf(t.title, t.text, t.bigText).joinToString(" | ").lowercase()
    val type = maneuverType(words)
    val next = listOf(t.title, t.text, t.bigText).firstNotNullOfOrNull(::metres)
    if (next == null && type != ManeuverType.Arrive) return null
    val minutesLeft =
        (HOURS.find(t.subText)?.groupValues?.get(1)?.toInt() ?: 0) * 60 +
            (MINUTES.find(t.subText)?.groupValues?.get(1)?.toInt() ?: 0)
    val instruction = listOf(t.text, t.title, t.bigText).firstOrNull { DISTANCE.find(it) == null && it.isNotBlank() }
    return Maneuver(
        type = type,
        distanceM = next ?: 0,
        street = instruction?.let { STREET.find(it)?.groupValues?.get(1)?.trim() },
        etaMs = if (minutesLeft > 0 || MINUTES.containsMatchIn(t.subText)) nowMs + minutesLeft * 60_000L else null,
        remainingM = metres(t.subText),
    )
}

private fun maneuverType(s: String): ManeuverType = when {
    "destination" in s || "arrive" in s -> ManeuverType.Arrive
    "u-turn" in s || "u turn" in s -> ManeuverType.UTurn
    "exit the roundabout" in s -> ManeuverType.RoundaboutExit
    "roundabout" in s -> ManeuverType.RoundaboutEnter
    "sharp left" in s -> ManeuverType.SharpLeft
    "sharp right" in s -> ManeuverType.SharpRight
    Regex("""(slight|slightly|keep|bear)\s+left""").containsMatchIn(s) -> ManeuverType.SlightLeft
    Regex("""(slight|slightly|keep|bear)\s+right""").containsMatchIn(s) -> ManeuverType.SlightRight
    "merge" in s -> ManeuverType.Merge
    Regex("""\bleft\b""").containsMatchIn(s) -> ManeuverType.Left
    Regex("""\bright\b""").containsMatchIn(s) -> ManeuverType.Right
    else -> ManeuverType.Straight
}

private fun metres(s: String): Int? {
    val m = DISTANCE.find(s) ?: return null
    val v = m.groupValues[1].replace(',', '.').toDouble()
    return when (m.groupValues[2].lowercase()) {
        "km" -> v * 1000
        "mi" -> v * 1609.344
        "ft" -> v * 0.3048
        "yd" -> v * 0.9144
        else -> v
    }.roundToInt()
}
