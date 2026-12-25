package dev.yantra.raidos.feature.ride

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.yantra.raidos.core.designsystem.PlaceholderScreen

/** Ride screen. */
@Composable
fun RideScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "Ride",
        note = "Landing with stats and search, and the live ride map.",
        modifier = modifier,
    )
}
