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

    private fun stroke(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
