package dev.yantra.raidos.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Corner shape of the hero cards: two opposite corners cut, the futuristic motif of the designs. */
val HeroShape: Shape = CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp)

/** Uppercase mono label, optionally with a small leading icon. */
@Composable
fun MonoLabel(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = RaidColors.TextMuted,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(it, contentDescription = null, tint = color, modifier = Modifier.size(14.dp)) }
        Text(
            text.uppercase(),
            style = MonoLabelStyle,
            color = color,
            modifier = if (icon != null) Modifier.padding(start = 6.dp) else Modifier,
        )
    }
}

/** A title or big number in the display face. */
@Composable
fun DisplayText(text: String, modifier: Modifier = Modifier, size: TextUnit = 24.sp, color: Color = RaidColors.Text) =
    Text(text, fontFamily = RaidFonts.Display, fontSize = size, color = color, modifier = modifier)

/** Rounded square holding an icon, placed at the start of cards and rows. */
@Composable
fun IconTile(icon: ImageVector, tint: Color = RaidColors.Accent, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).background(RaidColors.SurfaceRaised, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
}

/**
 * Surface card. [hero] cuts two corners; [topEdge] draws a coloured strip along the top.
 *
 * Args:
 *     onClick: Makes the whole card tappable when given.
 */
@Composable
fun RaidCard(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    onClick: (() -> Unit)? = null,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = if (hero) HeroShape else RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RaidColors.Surface, shape)
            .border(1.dp, RaidColors.Outline, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Thin progress bar in [color] over the outline colour. */
@Composable
fun ProgressLine(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).background(RaidColors.Outline, RoundedCornerShape(3.dp))) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).background(color, RoundedCornerShape(3.dp)),
        )
    }
}

/**
 * Pill of mutually exclusive options; the chosen one is filled with the accent colour.
 *
 * Args:
 *     options: Labels in display order.
 *     selected: Index of the chosen option.
 *     onSelect: Called with the tapped option's index.
 */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(24.dp)
    Row(
        modifier.fillMaxWidth().background(
            RaidColors.Surface,
            pill,
        ).border(1.dp, RaidColors.Outline, pill).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) RaidColors.Accent else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (on) RaidColors.OnAccent else RaidColors.TextMuted,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}
