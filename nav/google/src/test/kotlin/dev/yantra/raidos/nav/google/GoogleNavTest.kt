package dev.yantra.raidos.nav.google

import com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver as G
import dev.yantra.raidos.core.map.ManeuverType
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric only for org.json, which the plain JVM android.jar stubs out.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleNavTest {
    @Test
    fun `maneuvers fold onto the cluster's arrows`() {
        assertEquals(ManeuverType.Left, maneuverType(G.TURN_LEFT))
        assertEquals(ManeuverType.SlightRight, maneuverType(G.OFF_RAMP_KEEP_RIGHT))
        assertEquals(ManeuverType.UTurn, maneuverType(G.ROUNDABOUT_U_TURN_CLOCKWISE))
        assertEquals(ManeuverType.RoundaboutEnter, maneuverType(G.ROUNDABOUT_LEFT_COUNTERCLOCKWISE))
        assertEquals(ManeuverType.RoundaboutExit, maneuverType(G.ROUNDABOUT_EXIT_CLOCKWISE))
        assertEquals(ManeuverType.Arrive, maneuverType(G.DESTINATION_RIGHT))
        assertEquals(ManeuverType.Straight, maneuverType(G.NAME_CHANGE))
    }

    @Test
    fun `autocomplete keeps place predictions in order`() {
        val json = """
            {"suggestions": [
              {"placePrediction": {"placeId": "p1", "text": {"text": "Indian Oil, MG Road, Pune"},
                "structuredFormat": {"mainText": {"text": "Indian Oil"}, "secondaryText": {"text": "MG Road, Pune"}}}},
              {"queryPrediction": {"text": {"text": "petrol pump near me"}}},
              {"placePrediction": {"placeId": "p2", "text": {"text": "HP Petrol Pump"}}}
            ]}
        """.trimIndent()
        val places = parseSuggestions(json)
        assertEquals(listOf("p1", "p2"), places.map { it.id })
        assertEquals("Indian Oil", places[0].title)
        assertEquals("MG Road, Pune", places[0].subtitle)
        assertEquals("HP Petrol Pump", places[1].title)
        assertEquals(emptyList(), parseSuggestions("{}"))
    }
}
