package dev.yantra.raidos.bridge.actions

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppFeatureTest {
    @Test
    fun shortcutIdsMatchExactly() {
        AppFeature.entries.forEach { assertEquals(it, AppFeature.parse(it.key)) }
    }

    @Test
    fun spokenNamesMatchByWord() {
        assertEquals(AppFeature.Parking, AppFeature.parse("where did I park"))
        assertEquals(AppFeature.Fuel, AppFeature.parse("Log Petrol"))
        assertEquals(AppFeature.LastRide, AppFeature.parse("my last ride"))
        assertEquals(AppFeature.Ride, AppFeature.parse("ride"))
        assertEquals(AppFeature.Service, AppFeature.parse("next service due"))
        assertEquals(AppFeature.Sos, AppFeature.parse("emergency"))
    }

    @Test
    fun unknownOrBlankIsNull() {
        assertNull(AppFeature.parse("weather"))
        assertNull(AppFeature.parse("  "))
        assertNull(AppFeature.parse(null))
    }
}
