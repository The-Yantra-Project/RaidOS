package dev.yantra.raidos.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** RaidOS palette, taken from the screen designs. */
object RaidColors {
    val Ground = Color(0xFF0E1013)
    val Surface = Color(0xFF171A1F)
    val SurfaceRaised = Color(0xFF1B1F25)
    val Outline = Color(0xFF2A2F37)
    val Text = Color(0xFFF2F3F5)
    val TextMuted = Color(0xFF9BA1AB)
    val Accent = Color(0xFFFFB020)
    val OnAccent = Color(0xFF1A1203)
    val Connected = Color(0xFF5EE0B5)
    val Position = Color(0xFF6CA8FF)
    val Sos = Color(0xFFC8322B)
}

private val RaidDarkScheme = darkColorScheme(
    primary = RaidColors.Accent,
    onPrimary = RaidColors.OnAccent,
    background = RaidColors.Ground,
    onBackground = RaidColors.Text,
    surface = RaidColors.Surface,
    onSurface = RaidColors.Text,
    surfaceVariant = RaidColors.SurfaceRaised,
    onSurfaceVariant = RaidColors.TextMuted,
    outline = RaidColors.Outline,
    error = RaidColors.Sos,
)

/** Applies the dark RaidOS theme to [content]. */
@Composable
fun RaidOsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RaidDarkScheme, content = content)
}
