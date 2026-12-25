package dev.yantra.raidos.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Stand-in body for screens that are not built yet. */
@Composable
fun PlaceholderScreen(title: String, note: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .background(RaidColors.Ground)
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(title, color = RaidColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(note, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
