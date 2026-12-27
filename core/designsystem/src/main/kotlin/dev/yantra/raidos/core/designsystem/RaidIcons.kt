package dev.yantra.raidos.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Stroke icons from the designs, built in code so no icon library is pulled in. */
object RaidIcons {
    val Ride: ImageVector by lazy { stroke("Ride", "M3.3 19a9 9 0 1 1 17.4 0", "M12 14l4-4") }
    val History: ImageVector by lazy {
        stroke("History", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18", "M12 7v5l3 2")
    }
    val Garage: ImageVector by lazy {
        stroke("Garage", "M14.7 6.3a4 4 0 0 0-5.4 5.4L3 18l3 3 6.3-6.3a4 4 0 0 0 5.4-5.4l-2.5 2.5-2.5-.5-.5-2.5z")
    }
    val Settings: ImageVector by lazy {
        stroke(
            "Settings",
            "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12",
            "M16 4a2 2 0 1 0 0 4a2 2 0 1 0 0-4",
            "M10 10a2 2 0 1 0 0 4a2 2 0 1 0 0-4",
            "M18 16a2 2 0 1 0 0 4a2 2 0 1 0 0-4",
        )
    }

    val Bell: ImageVector by lazy {
        stroke("Alerts", "M6 16V11a6 6 0 0 1 12 0v5l2 2H4z", "M10 20a2 2 0 0 0 4 0")
    }
    val Back: ImageVector by lazy { stroke("Back", "M15 5l-7 7 7 7") }
    val Home: ImageVector by lazy { stroke("Home", "M3 11l9-7 9 7", "M5 10v10h14V10", "M10 20v-6h4v6") }
    val Receipt: ImageVector by lazy { stroke("Receipt", "M6 3h12v18l-3-2-3 2-3-2-3 2z", "M9 8h6M9 12h6") }
    val Fuel: ImageVector by lazy {
        stroke(
            "Fuel",
            "M5 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16M3 21h14M15 9h2a2 2 0 0 1 2 2v6a1.5 1.5 0 0 0 3 0V8l-3-3",
            "M7 7h6",
        )
    }
    val Shield: ImageVector by lazy { stroke("Shield", "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z") }
    val Card: ImageVector by lazy {
        stroke("Card", rrect(3f, 5f, 18f, 14f, 2f), circle(9f, 12f, 2.5f), "M14 10h4M14 14h3")
    }
    val Leaf: ImageVector by lazy { stroke("Leaf", "M5 19c0-9 6-14 15-14 0 9-5 15-14 15", "M5 19l7-7") }
    val Bolt: ImageVector by lazy { stroke("Bolt", "M13 2L4 14h7l-1 8 9-12h-7z") }
    val Calendar: ImageVector by lazy { stroke("Calendar", rrect(3f, 5f, 18f, 16f, 2f), "M3 10h18M8 3v4M16 3v4") }
    val Check: ImageVector by lazy { stroke("Check", "M5 12l5 5 9-10") }
    val Plus: ImageVector by lazy { stroke("Plus", "M12 5v14M5 12h14") }
    val Minus: ImageVector by lazy { stroke("Minus", "M5 12h14") }
    val Compass: ImageVector by lazy { stroke("Compass", circle(12f, 12f, 9f), "M12 6l3 7h-6z") }
    val Chevron: ImageVector by lazy { stroke("Chevron", "M9 6l6 6-6 6") }
    val Gauge: ImageVector by lazy { stroke("Gauge", "M4 18a8 8 0 1 1 16 0", "M12 18l4-6") }
    val Battery: ImageVector by lazy { stroke("Battery", rrect(2f, 7f, 17f, 10f, 2f), "M22 11v2", "M6 10v4M10 10v4") }
    val Bike: ImageVector by lazy {
        stroke("Bike", circle(6f, 17f, 3f), circle(18f, 17f, 3f), "M6 17l4-7h5l3 7M10 10L8 7H6M14 7h3")
    }
    val Phone: ImageVector by lazy {
        stroke("Phone", "M5 4h4l2 5-3 2a11 11 0 0 0 5 5l2-3 5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2")
    }
    val Pin: ImageVector by lazy {
        stroke("Pin", "M12 21s-7-6.5-7-12a7 7 0 0 1 14 0c0 5.5-7 12-7 12z", circle(12f, 9f, 2.5f))
    }
    val Moon: ImageVector by lazy { stroke("Moon", "M20 14A8 8 0 1 1 10 4a6 6 0 0 0 10 10z") }
    val Cloud: ImageVector by lazy { stroke("Cloud", "M7 18a4 4 0 0 1 0-8 6 6 0 0 1 11.5 2A3.5 3.5 0 0 1 18 18z") }
    val Headset: ImageVector by lazy {
        stroke("Headset", "M4 15v-3a8 8 0 0 1 16 0v3", rrect(3f, 14f, 4f, 6f, 1f), rrect(17f, 14f, 4f, 6f, 1f))
    }
    val Search: ImageVector by lazy { stroke("Search", circle(11f, 11f, 7f), "M20 20l-4-4") }
    val Mic: ImageVector by lazy { stroke("Mic", rrect(9f, 3f, 6f, 11f, 3f), "M5 11a7 7 0 0 0 14 0M12 18v3") }
    val Nav: ImageVector by lazy { stroke("Nav", "M12 3l7 18-7-4-7 4z") }
    val Dnd: ImageVector by lazy { stroke("Dnd", circle(12f, 12f, 9f), "M8 12h8") }
    val Trend: ImageVector by lazy { stroke("Trend", "M3 17l6-6 4 4 8-8", "M15 7h6v6") }
    val Turn: ImageVector by lazy { stroke("Turn", "M6 20v-7a4 4 0 0 1 4-4h9", "M15 5l4 4-4 4") }
    val Target: ImageVector by lazy { stroke("Target", circle(12f, 12f, 4f), "M12 2v3M12 19v3M2 12h3M19 12h3") }
    val Download: ImageVector by lazy { stroke("Download", "M12 4v11M7 10l5 5 5-5M5 20h14") }
    val Trash: ImageVector by lazy { stroke("Trash", "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6") }
    val Drag: ImageVector by lazy { stroke("Drag", "M5 8h14M5 12h14M5 16h14") }
    val Contacts: ImageVector by lazy { stroke("Contacts", circle(12f, 9f, 3.5f), "M5 20a7 7 0 0 1 14 0") }

    // Turn arrows: a stem from the bottom edge and one arrowhead, drawn thicker so they read at a glance.
    // U-turn and roundabouts go clockwise, as in left-hand traffic.
    val TurnStraight: ImageVector by lazy { turn("TurnStraight", "M12 21V4", "M6 10l6-6 6 6") }
    val TurnLeft: ImageVector by lazy { turn("TurnLeft", "M16 21v-8a3 3 0 0 0-3-3H5", "M9 6l-4 4 4 4") }
    val TurnRight: ImageVector by lazy { turn("TurnRight", "M8 21v-8a3 3 0 0 1 3-3h8", "M15 6l4 4-4 4") }
    val TurnSlightLeft: ImageVector by lazy { turn("TurnSlightLeft", "M14 21v-7L7 7", "M7 13V7h6") }
    val TurnSlightRight: ImageVector by lazy { turn("TurnSlightRight", "M10 21v-7l7-7", "M17 13V7h-6") }
    val TurnSharpLeft: ImageVector by lazy { turn("TurnSharpLeft", "M17 21V5L6 16", "M6 10v6h6") }
    val TurnSharpRight: ImageVector by lazy { turn("TurnSharpRight", "M7 21V5l11 11", "M18 10v6h-6") }
    val TurnU: ImageVector by lazy { turn("TurnU", "M8 21V10a4 4 0 0 1 8 0v10", "M12 16l4 4 4-4") }
    val TurnRoundabout: ImageVector by lazy {
        turn("TurnRoundabout", circle(12f, 14.5f, 3.5f), "M12 21.5V18", "M12 11V3", "M8 7l4-4 4 4")
    }
    val TurnMerge: ImageVector by lazy { turn("TurnMerge", "M7 21v-4l5-5V4", "M17 21v-4l-5-5", "M7 9l5-5 5 5") }
    val Arrive: ImageVector by lazy {
        turn("Arrive", "M12 21s-6-5.5-6-11a6 6 0 0 1 12 0c0 5.5-6 11-6 11z", circle(12f, 10f, 2f))
    }

    private fun turn(name: String, vararg paths: String) = stroke(name, *paths, width = 2.75f)

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} $cy a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 ${-2 * r} 0"

    private fun rrect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} $y h${w - 2 * r} a$r $r 0 0 1 $r $r v${h - 2 * r} a$r $r 0 0 1 ${-r} $r " +
            "h${-(w - 2 * r)} a$r $r 0 0 1 ${-r} ${-r} v${-(h - 2 * r)} a$r $r 0 0 1 $r ${-r} z"

    private fun stroke(name: String, vararg paths: String, width: Float = 2f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
