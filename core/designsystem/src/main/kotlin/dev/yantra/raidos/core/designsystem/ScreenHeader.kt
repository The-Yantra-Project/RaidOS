package dev.yantra.raidos.core.designsystem

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Title row for a full-screen page that hides the nav bar, with a back button.
 *
 * Args:
 *     title: Page title.
 *     onBack: Called when the back button is tapped.
 */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(RaidIcons.Back, contentDescription = "Back", tint = RaidColors.Text) }
        Text(title, color = RaidColors.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}
