package dev.yantra.raidos.feature.garage

import android.app.DatePickerDialog
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.core.model.ExpenseCategory
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.domain.garage.fuelEconomy
import dev.yantra.raidos.domain.garage.label
import dev.yantra.raidos.domain.garage.nextService
import dev.yantra.raidos.domain.garage.reminders
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

private enum class Form { Fuel, Service, Expense }

/** What the delete dialog is about to remove. */
private data class PendingDelete(val label: String, val delete: suspend () -> Unit)

/**
 * Garage: reminders, the next service, the fuel log with km/l, expenses and document expiry.
 *
 * Args:
 *     data: Storage.
 */
@Composable
fun GarageScreen(data: DataLayer, modifier: Modifier = Modifier) {
    val garage = data.garage
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val fuel by remember { garage.fuel }.collectAsStateWithLifecycle(emptyList())
    val services by remember { garage.services }.collectAsStateWithLifecycle(emptyList())
    val expenses by remember { garage.expenses }.collectAsStateWithLifecycle(emptyList())
    val documents by remember { garage.documents }.collectAsStateWithLifecycle(emptyList())
    val odometer by remember { garage.odometerKm }.collectAsStateWithLifecycle(0.0)
    var form by remember { mutableStateOf<Form?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    val economy = remember(fuel) { fuelEconomy(fuel) }
    val due = remember(services, odometer) { nextService(services, odometer) }
    val alerts = remember(documents, due, odometer) { reminders(documents, due, odometer, LocalDate.now()) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    fun rupees(paise: Long) = String.format(locale, "₹%,.0f", paise / 100.0)
    fun day(ms: Long) = DateUtils.formatDateTime(
        context,
        ms,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
    )

    LazyColumn(
        modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "Garage",
                color = RaidColors.Text,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
        items(alerts, key = { it.key }) { r ->
            Text(
                r.text,
                color = if (r.overdue) RaidColors.Text else RaidColors.OnAccent,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(if (r.overdue) RaidColors.Sos else RaidColors.Accent, RoundedCornerShape(12.dp))
                        .padding(12.dp),
            )
        }

        section("Next service")
        item {
            Card {
                Big(String.format(locale, "%,d km", due.dueKm.toInt()))
                Muted(
                    listOfNotNull(
                        String.format(locale, "%,d km to go", (due.dueKm - odometer).toInt().coerceAtLeast(0)),
                        due.dueOn?.let { "by ${it.format(dateFormat)}" },
                    ).joinToString(" · "),
                )
                Action("Log service") { form = Form.Service }
            }
        }
        items(services, key = { it.meta.id }) { s ->
            Line(
                day(s.atMs),
                String.format(locale, "%s · %,d km · %s", s.kind.name, s.odometerKm.toInt(), rupees(s.costPaise)),
            ) {
                pendingDelete = PendingDelete("this service visit") { garage.deleteService(s.meta.id) }
            }
        }

        section("Fuel")
        item {
            Card {
                Big(economy.kmPerLitre?.let { String.format(locale, "%.1f km/l", it) } ?: "No km/l yet")
                Muted(
                    economy.paisePerKm?.let { String.format(locale, "₹%.2f per km", it / 100) }
                        ?: "Log two fills, topping up to full each time, to see km/l.",
                )
                Action("Log fuel") { form = Form.Fuel }
            }
        }
        items(fuel, key = { it.meta.id }) { f ->
            val kmpl = economy.perFill[f.meta.id]?.let { String.format(locale, " · %.1f km/l", it) }.orEmpty()
            Line(
                day(f.atMs),
                String.format(locale, "%.2f l · %s · %,d km", f.litres, rupees(f.costPaise), f.odometerKm.toInt()) +
                    kmpl,
            ) {
                pendingDelete = PendingDelete("this fill-up") { garage.deleteFuel(f.meta.id) }
            }
        }

        section("Expenses")
        item {
            Card {
                val year = LocalDate.now().year
                val thisYear = expenses.filter {
                    java.time.Instant.ofEpochMilli(it.atMs).atZone(java.time.ZoneId.systemDefault()).year ==
                        year
                }
                Big(rupees(thisYear.sumOf { it.amountPaise }))
                Muted("Spent in $year, besides fuel and service")
                Action("Add expense") { form = Form.Expense }
            }
        }
        items(expenses, key = { it.meta.id }) { e ->
            Line(day(e.atMs), listOfNotNull(e.category.name, rupees(e.amountPaise), e.note).joinToString(" · ")) {
                pendingDelete = PendingDelete("this expense") { garage.deleteExpense(e.meta.id) }
            }
        }

        section("Documents")
        items(DocumentKind.entries) { kind ->
            val doc = documents.firstOrNull { it.kind == kind }
            Line(
                kind.label,
                doc?.expiresOn?.let {
                    "Expires ${it.format(dateFormat)}"
                } ?: "Tap to set the expiry date",
            ) {
                val start = doc?.expiresOn ?: LocalDate.now().plusYears(1)
                DatePickerDialog(
                    context,
                    { _, y, m, d -> scope.launch { garage.setDocument(kind, LocalDate.of(y, m + 1, d)) } },
                    start.year,
                    start.monthValue - 1,
                    start.dayOfMonth,
                ).show()
            }
        }
        item { Muted("Tap an entry to delete it.", Modifier.padding(top = 8.dp, bottom = 120.dp)) }
    }

    when (form) {
        Form.Fuel -> FuelForm(garage.bikeOdometerKm() ?: odometer, onDismiss = {
            form = null
        }) { litres, paise, odo, fromBike ->
            scope.launch { garage.addFuel(litres, paise, odo, fromBike) }
        }

        Form.Service -> ServiceForm(odometer, onDismiss = { form = null }) { kind, odo, paise, nextKm ->
            scope.launch { garage.addService(kind, odo, paise, System.currentTimeMillis(), nextKm) }
        }

        Form.Expense -> ExpenseForm(onDismiss = { form = null }) { category, paise, note ->
            scope.launch { garage.addExpense(category, paise, note) }
        }

        null -> Unit
    }
    pendingDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${p.label}?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { p.delete() }
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Keep") } },
        )
    }
}

private fun LazyListScope.section(title: String) = item {
    Text(title, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(RaidColors.Surface, RoundedCornerShape(16.dp)).padding(16.dp)) {
        content()
    }
}

@Composable
private fun Big(text: String) = Text(text, color = RaidColors.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = modifier.padding(top = 4.dp))

@Composable
private fun Action(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = RaidColors.Accent, contentColor = RaidColors.OnAccent),
        modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp),
    ) { Text(label) }
}

@Composable
private fun Line(title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = RaidColors.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(detail, color = RaidColors.TextMuted, fontSize = 14.sp)
    }
}

private fun number(s: String) = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = value.isNotEmpty() && number(value) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

@Composable
private fun FormDialog(
    title: String,
    canSave: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun FuelForm(odometerKm: Double, onDismiss: () -> Unit, onSave: (Double, Long, Double, Boolean) -> Unit) {
    val prefilled = if (odometerKm > 0) "%.0f".format(java.util.Locale.ROOT, odometerKm) else ""
    var litres by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var odo by remember { mutableStateOf(prefilled) }
    val ok = number(litres)?.let { it > 0 } == true && number(cost) != null && number(odo) != null
    FormDialog("Log fuel", ok, onDismiss, onSave = {
        onSave(
            number(litres)!!,
            (number(cost)!! * 100).toLong(),
            number(odo)!!,
            odo == prefilled && prefilled.isNotEmpty(),
        )
    }) {
        NumberField("Litres", litres) { litres = it }
        NumberField("Amount paid (₹)", cost) { cost = it }
        NumberField("Odometer (km)", odo) { odo = it }
    }
}

@Composable
private fun ServiceForm(
    odometerKm: Double,
    onDismiss: () -> Unit,
    onSave: (ServiceKind, Double, Long, Double?) -> Unit,
) {
    var kind by remember { mutableStateOf(ServiceKind.Scheduled) }
    var odo by remember { mutableStateOf(if (odometerKm > 0) "%.0f".format(java.util.Locale.ROOT, odometerKm) else "") }
    var cost by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    val ok = number(odo) != null && number(cost) != null && (next.isBlank() || number(next) != null)
    FormDialog("Log service", ok, onDismiss, onSave = {
        onSave(kind, number(odo)!!, (number(cost)!! * 100).toLong(), number(next))
    }) {
        Chips(ServiceKind.entries, kind) { kind = it }
        NumberField("Odometer (km)", odo) { odo = it }
        NumberField("Amount paid (₹)", cost) { cost = it }
        NumberField("Next service at (km), if written on the bill", next) { next = it }
    }
}

@Composable
private fun ExpenseForm(onDismiss: () -> Unit, onSave: (ExpenseCategory, Long, String?) -> Unit) {
    var category by remember { mutableStateOf(ExpenseCategory.Insurance) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    FormDialog("Add expense", number(amount) != null, onDismiss, onSave = {
        onSave(category, (number(amount)!! * 100).toLong(), note)
    }) {
        Chips(ExpenseCategory.entries, category) { category = it }
        NumberField("Amount (₹)", amount) { amount = it }
        OutlinedTextField(note, {
            note = it
        }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun <T : Enum<T>> Chips(options: List<T>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(o.name) })
        }
    }
}
