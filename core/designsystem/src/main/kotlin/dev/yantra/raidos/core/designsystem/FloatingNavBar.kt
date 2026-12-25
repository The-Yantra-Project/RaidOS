package dev.yantra.raidos.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One tab in [FloatingNavBar]. */
data class NavTab(val key: String, val label: String, val icon: ImageVector)

/**
 * Pill-shaped bottom bar that floats over content.
 *
 * Inactive tabs show only their icon; the active tab shows icon and label.
 *
 * Args:
 *     tabs: Tabs in display order.
 *     selectedKey: Key of the active tab.
 *     onSelect: Called with a tab's key when it is tapped.
 */
@Composable
fun FloatingNavBar(
    tabs: List<NavTab>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pill = RoundedCornerShape(32.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .shadow(16.dp, pill)
            .background(RaidColors.SurfaceRaised, pill)
            .border(1.dp, RaidColors.Outline, pill)
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val active = tab.key == selectedKey
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (active) RaidColors.Accent else RaidColors.SurfaceRaised)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab.key) })
                    .padding(horizontal = if (active) 18.dp else 17.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = if (active) null else tab.label,
                    tint = if (active) RaidColors.OnAccent else RaidColors.TextMuted,
                )
                AnimatedVisibility(visible = active) {
                    Row {
                        Spacer(Modifier.width(8.dp))
                        Text(tab.label, color = RaidColors.OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
