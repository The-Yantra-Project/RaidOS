package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

internal fun monthOf(ms: Long): YearMonth = YearMonth.from(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

/** Month heading with the month's total on the right. */
@Composable
internal fun MonthHeading(name: String, total: String) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        MonoLabel(name, Modifier.weight(1f))
        DisplayText(total, size = 15.sp)
    }
}

/** One timeline entry: a ringed icon, title and detail, amount on the right. */
@Composable
internal fun TimelineRow(
    icon: ImageVector,
    color: Color,
    title: String,
    detail: String,
    amount: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).border(2.dp, color, CircleShape).background(RaidColors.Surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp)) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = RaidColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = RaidColors.TextMuted, fontSize = 12.sp)
        }
        DisplayText(amount, size = 16.sp)
    }
}

/** Floating add button in the bottom corner of the Expenses and Fuel screens. */
@Composable
internal fun AddButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        containerColor = RaidColors.Accent,
        contentColor = RaidColors.OnAccent,
        icon = { Icon(RaidIcons.Plus, contentDescription = null) },
        text = { Text(label, fontWeight = FontWeight.Bold) },
        modifier = modifier,
    )
}
