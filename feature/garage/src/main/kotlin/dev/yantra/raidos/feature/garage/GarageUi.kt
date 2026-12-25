package dev.yantra.raidos.feature.garage

import android.app.DatePickerDialog
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yantra.raidos.core.designsystem.RaidColors
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToLong

internal fun rupees(locale: Locale, paise: Long) = String.format(locale, "₹%,.0f", paise / 100.0)

internal fun day(context: Context, ms: Long) = DateUtils.formatDateTime(
    context,
    ms,
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
)

internal fun number(s: String) = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }

internal fun pickDate(context: Context, start: LocalDate, onPick: (LocalDate) -> Unit) = DatePickerDialog(
    context,
    { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) },
    start.year,
    start.monthValue - 1,
    start.dayOfMonth,
).show()

@Composable
internal fun Card(
    modifier: Modifier = Modifier,
    border: Color = RaidColors.Surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(RaidColors.Surface, shape)
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

@Composable
internal fun Big(text: String) = Text(text, color = RaidColors.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)

@Composable
internal fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = modifier.padding(top = 4.dp))

@Composable
internal fun Section(title: String) =
    Text(title, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))

@Composable
internal fun Action(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = RaidColors.Accent, contentColor = RaidColors.OnAccent),
        modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp),
    ) { Text(label) }
}

@Composable
internal fun Line(title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = RaidColors.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(detail, color = RaidColors.TextMuted, fontSize = 14.sp)
    }
}

/**
 * Number entry. With a [placeholder], leaving the field empty means "use the placeholder", so a
 * pre-filled odometer never has to be erased before typing.
 */
@Composable
internal fun NumberField(label: String, value: String, placeholder: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = placeholder?.takeIf { value.isEmpty() }?.let { { Text("Leave empty for $it") } },
        singleLine = true,
        isError = value.isNotEmpty() && number(value) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

/** A number as typed by a person: no trailing zeros, no grouping. */
internal fun plain(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

internal fun plainRupees(paise: Long): String = BigDecimal.valueOf(paise, 2).stripTrailingZeros().toPlainString()

internal fun paise(rupees: String): Long? = number(rupees)?.let { (it * 100).roundToLong() }

/**
 * Add or edit dialog. [onDelete], when given, adds a Delete button for an existing entry.
 */
@Composable
internal fun FormDialog(
    title: String,
    canSave: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column { content() } },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                onSave()
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                onDelete?.let {
                    TextButton(onClick = {
                        onDismiss()
                        it()
                    }) { Text("Delete", color = RaidColors.Sos) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** What the delete dialog is about to remove. */
internal data class PendingDelete(val label: String, val detail: String? = null, val delete: suspend () -> Unit)

@Composable
internal fun DeleteDialog(pending: PendingDelete, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${pending.label}?") },
        text = pending.detail?.let { { Text(it) } },
        confirmButton = {
            TextButton(onClick = {
                onDelete()
                onDismiss()
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } },
    )
}

@Composable
internal fun <T : Enum<T>> Chips(options: List<T>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(o.name) })
        }
    }
}
