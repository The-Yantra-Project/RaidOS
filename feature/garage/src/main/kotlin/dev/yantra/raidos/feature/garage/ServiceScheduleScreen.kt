package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.ScreenHeader
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.domain.garage.checklist
import dev.yantra.raidos.domain.garage.nextService
import dev.yantra.raidos.domain.garage.serviceSlot
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

/**
 * The TVS Raider 125 service schedule: the next service's checklist with an odometer entry, the
 * services after it, and the visits logged so far.
 *
 * Args:
 *     data: Storage.
 *     onBack: Returns to the garage.
 */
@Composable
fun ServiceScheduleScreen(data: DataLayer, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val garage = data.garage
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val services by remember { garage.services }.collectAsStateWithLifecycle(emptyList())
    val odometer by remember { garage.odometerKm }.collectAsStateWithLifecycle(0.0)
    val soldOn by remember { garage.soldOn }.collectAsStateWithLifecycle(null)
    val due = remember(services, odometer, soldOn) { nextService(services, odometer, soldOn) }
    val items = remember(due.slot.number) { checklist(due.slot.number) }
    val done = remember(due.slot.number) { mutableStateListOf<String>() }
    var odo by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var otherVisit by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val known = odometer.takeIf { it > 0 }
    val odoValue = number(odo) ?: known.takeIf { odo.isBlank() }

    LazyColumn(
        modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ScreenHeader("Service schedule", onBack) }
        item {
            Line("Bought on", soldOn?.format(dateFormat) ?: "Set the date of sale") {
                pickDate(context, soldOn ?: LocalDate.now()) { garage.setSoldOn(it) }
            }
        }
        item {
            Card {
                Big(String.format(locale, "Service %d · %,d km", due.slot.number, due.dueKm.toInt()))
                Muted(
                    listOfNotNull(
                        due.dueOn?.let { "by ${it.format(dateFormat)}" },
                        if (due.slot.free) "free service" else "paid service",
                    ).joinToString(" · "),
                )
                Muted("Tick what the service centre did.")
            }
        }
        items(items, key = { it.item }) { c ->
            val line = c.toString()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                    if (line in
                        done
                    ) {
                        done.remove(line)
                    } else {
                        done.add(line)
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = line in done,
                    onCheckedChange = { if (it) done.add(line) else done.remove(line) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = RaidColors.Accent,
                        checkmarkColor = RaidColors.OnAccent,
                    ),
                )
                Text(c.item, color = RaidColors.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(c.action, color = RaidColors.TextMuted, fontSize = 13.sp)
            }
        }
        item {
            NumberField(
                "Odometer at the service (km)",
                odo,
                placeholder = known?.let {
                    "%.0f".format(java.util.Locale.ROOT, it)
                },
            ) {
                odo =
                    it
            }
            NumberField("Amount paid (₹)", cost) { cost = it }
            Action("Mark service ${due.slot.number} done") {
                val km = odoValue ?: return@Action
                val notes = items.map { it.toString() }.filter { it in done }.joinToString("\n")
                scope.launch {
                    garage.addService(
                        ServiceKind.Scheduled,
                        km,
                        ((number(cost) ?: 0.0) * 100).toLong(),
                        System.currentTimeMillis(),
                        null,
                        notes,
                    )
                }
                odo = ""
                cost = ""
            }
        }

        item { Section("After that") }
        items((due.slot.number + 1..due.slot.number + 2).map(::serviceSlot)) { s ->
            Line(
                "Service ${s.number}",
                String.format(locale, "%,d km · %d months from sale", s.dueKm, s.afterSale.toTotalMonths()),
            )
            {}
        }

        item { Section("Logged visits") }
        if (services.isEmpty()) item { Muted("None yet.") }
        items(services, key = { it.meta.id }) { s ->
            Line(
                day(context, s.atMs),
                String.format(
                    locale,
                    "%s · %,d km · %s",
                    s.kind.name,
                    s.odometerKm.toInt(),
                    rupees(locale, s.costPaise),
                ),
            ) {
                pendingDelete =
                    PendingDelete("this visit", s.notes ?: "No checklist saved.") { garage.deleteService(s.meta.id) }
            }
        }
        item {
            Action("Log a repair or other visit") { otherVisit = true }
            Muted("Tap a visit to see its checklist or delete it.", Modifier.padding(top = 8.dp, bottom = 48.dp))
        }
    }

    if (otherVisit) {
        var kind by remember { mutableStateOf(ServiceKind.Repair) }
        var vOdo by remember { mutableStateOf("") }
        var vCost by remember { mutableStateOf("") }
        val vKm = number(vOdo) ?: known.takeIf { vOdo.isBlank() }
        FormDialog("Log a visit", vKm != null && number(vCost) != null, onDismiss = { otherVisit = false }, onSave = {
            scope.launch {
                garage.addService(kind, vKm!!, (number(vCost)!! * 100).toLong(), System.currentTimeMillis(), null)
            }
        }) {
            Chips(ServiceKind.entries.filter { it != ServiceKind.Scheduled }, kind) { kind = it }
            NumberField("Odometer (km)", vOdo, placeholder = known?.let { "%.0f".format(java.util.Locale.ROOT, it) }) {
                vOdo =
                    it
            }
            NumberField("Amount paid (₹)", vCost) { vCost = it }
        }
    }
    pendingDelete?.let { p -> DeleteDialog(p, onDismiss = { pendingDelete = null }) { scope.launch { p.delete() } } }
}
