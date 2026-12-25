package dev.yantra.raidos.core.designsystem

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** One full set of RaidOS colours; every text colour passes WCAG AA on its background. */
@Immutable
data class RaidPalette(
    val ground: Color,
    val surface: Color,
    val raised: Color,
    val outline: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val secondary: Color,
    val ok: Color,
    val warn: Color,
    val danger: Color,
    val onDanger: Color,
    val dark: Boolean,
)

val LightPalette = RaidPalette(
    ground = Color(0xFFF3F5F9), surface = Color(0xFFFFFFFF), raised = Color(0xFFE9EEF5), outline = Color(0xFFD3DAE4),
    text = Color(0xFF111827), muted = Color(0xFF4B5563), accent = Color(0xFF1D4ED8), onAccent = Color(0xFFFFFFFF),
    secondary = Color(0xFF6D28D9), ok = Color(0xFF15803D), warn = Color(0xFFB45309), danger = Color(0xFFB91C1C),
    onDanger = Color(0xFFFFFFFF), dark = false,
)

val DarkPalette = RaidPalette(
    ground = Color(0xFF060A12), surface = Color(0xFF0E1522), raised = Color(0xFF162033), outline = Color(0xFF233149),
    text = Color(0xFFE6EDF7), muted = Color(0xFF9AA8BC), accent = Color(0xFF60A5FA), onAccent = Color(0xFF04101F),
    secondary = Color(0xFFA78BFA), ok = Color(0xFF4ADE80), warn = Color(0xFFFBBF24), danger = Color(0xFFF87171),
    onDanger = Color(0xFF1A0505), dark = true,
)

val LocalRaidPalette = staticCompositionLocalOf { DarkPalette }

/** The active palette's colours by role, so screens follow light and dark mode without passing it around. */
object RaidColors {
    val Ground: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.ground
    val Surface: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.surface
    val SurfaceRaised: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.raised
    val Outline: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.outline
    val Text: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.text
    val TextMuted: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.muted
    val Accent: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.accent
    val OnAccent: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.onAccent
    val Secondary: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.secondary
    val Connected: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.ok
    val Warn: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.warn
    val Sos: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.danger
    val OnSos: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.onDanger
    val Position: Color
        @Composable @ReadOnlyComposable
        get() = LocalRaidPalette.current.secondary
}

/** Display face for titles and big numbers, mono face for uppercase labels; body stays Roboto. */
object RaidFonts {
    val Display = FontFamily(Font(R.font.audiowide))
    val Mono = FontFamily(Font(R.font.anonymous_pro_bold, FontWeight.Bold))
}

/** Light, dark, or whatever the phone is set to. */
enum class Appearance { Auto, Light, Dark }

/** Stores the [Appearance] choice; read once at start and watched while the app runs. */
object AppearancePrefs {
    private const val PREFS = "ui"
    private const val KEY = "appearance"

    fun get(context: Context): Appearance = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY, null)?.let { runCatching { Appearance.valueOf(it) }.getOrNull() } ?: Appearance.Auto

    fun set(context: Context, appearance: Appearance) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, appearance.name).apply()
    }

    /** The current choice as state that updates when Settings changes it. */
    @Composable
    fun state(): State<Appearance> {
        val context = LocalContext.current
        val state = remember { mutableStateOf(get(context)) }
        DisposableEffect(context) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
                if (k == KEY) state.value = get(context)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        return state
    }
}

/** Whether [appearance] resolves to dark on this phone right now. */
@Composable
fun isDark(appearance: Appearance): Boolean = when (appearance) {
    Appearance.Auto -> isSystemInDarkTheme()
    Appearance.Light -> false
    Appearance.Dark -> true
}

/**
 * Applies the RaidOS theme to [content].
 *
 * Args:
 *     dark: Dark palette when true, light when false.
 */
@Composable
fun RaidOsTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, secondary = p.secondary, background = p.ground,
            onBackground = p.text, surface = p.surface, onSurface = p.text, surfaceVariant = p.raised,
            onSurfaceVariant = p.muted, surfaceContainerHigh = p.raised, outline = p.outline, error = p.danger,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, secondary = p.secondary, background = p.ground,
            onBackground = p.text, surface = p.surface, onSurface = p.text, surfaceVariant = p.raised,
            onSurfaceVariant = p.muted, surfaceContainerHigh = p.raised, outline = p.outline, error = p.danger,
        )
    }
    val base = Typography()
    val typography = base.copy(
        headlineMedium = base.headlineMedium.copy(fontFamily = RaidFonts.Display),
        headlineSmall = base.headlineSmall.copy(fontFamily = RaidFonts.Display),
        titleLarge = base.titleLarge.copy(fontFamily = RaidFonts.Display),
    )
    CompositionLocalProvider(LocalRaidPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

/** Uppercase mono label used above values, as in the designs. */
val MonoLabelStyle = TextStyle(fontFamily = RaidFonts.Mono, fontSize = 12.sp, letterSpacing = 1.4.sp)
