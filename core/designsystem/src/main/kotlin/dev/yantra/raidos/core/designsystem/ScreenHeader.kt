package dev.yantra.raidos.core.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    Row(modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp).border(1.dp, RaidColors.Outline, CircleShape),
        ) { Icon(RaidIcons.Back, contentDescription = "Back", tint = RaidColors.Text) }
        Text(
            title,
            color = RaidColors.Text,
            fontFamily = RaidFonts.Display,
            fontSize = 24.sp,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}
