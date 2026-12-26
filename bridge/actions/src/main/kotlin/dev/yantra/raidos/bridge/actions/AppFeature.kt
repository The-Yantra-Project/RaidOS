package dev.yantra.raidos.bridge.actions

import android.content.Intent

/**
 * A screen or action that a voice command or launcher shortcut can open.
 *
 * Attributes:
 *     key: The shortcut id in `shortcuts.xml`, which Assistant passes back when the spoken name matches.
 *     words: Words that pick this feature when Assistant passes the raw spoken text instead.
 */
enum class AppFeature(val key: String, val words: List<String>) {
    Sos("sos", listOf("sos", "emergency", "help")),
    Fuel("fuel", listOf("fuel", "petrol", "refuel")),
    Parking("parking", listOf("park", "parking", "bike")),
    LastRide("last_ride", listOf("last ride", "ride history", "history", "trip")),
    Service("service", listOf("service", "maintenance")),
    Ride("ride", listOf("ride", "dashboard", "speed")),
    ;

    companion object {
        /** Scheme and host of the deep link the `OPEN_APP_FEATURE` capability builds. */
        const val SCHEME = "raidos"
        const val HOST = "open"
        const val PARAM = "feature"

        /**
         * Picks the feature for a voice parameter.
         *
         * Args:
         *     value: A shortcut id, or the spoken feature name.
         *
         * Returns:
         *     The feature, or null when nothing matches.
         */
        fun parse(value: String?): AppFeature? {
            val v = value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
            entries.firstOrNull { it.key == v }?.let { return it }
            // Longest word first, so "last ride" wins over "ride".
            return entries
                .flatMap { f -> f.words.map { it to f } }
                .sortedByDescending { it.first.length }
                .firstOrNull { (w, _) -> w in v }
                ?.second
        }

        /**
         * Reads the feature from an intent that opened the app.
         *
         * Returns:
         *     The feature, or null for a normal launch.
         */
        fun from(intent: Intent?): AppFeature? {
            val data = intent?.data ?: return null
            if (data.scheme != SCHEME || data.host != HOST) return null
            return parse(data.getQueryParameter(PARAM))
        }
    }
}
