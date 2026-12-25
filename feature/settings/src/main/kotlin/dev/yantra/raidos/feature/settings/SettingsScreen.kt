package dev.yantra.raidos.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.yantra.raidos.core.designsystem.PlaceholderScreen

/** Settings screen. */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "Settings",
        note = "Devices, navigation provider, riding, safety and data.",
        modifier = modifier,
    )
}
