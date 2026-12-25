package dev.yantra.raidos.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.yantra.raidos.core.designsystem.PlaceholderScreen

/** Onboarding screen. */
@Composable
fun OnboardingScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "Onboarding",
        note = "Pair the bike, pick the intercom, add emergency contacts.",
        modifier = modifier,
    )
}
