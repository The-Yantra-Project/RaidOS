package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.IconTile
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.designsystem.ScreenHeader
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.core.model.ServiceRecord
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
    val custom = remember(due.slot.number) { mutableStateListOf<String>() }
    var other by remember { mutableStateOf("") }
    var odo by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var otherVisit by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ServiceRecord?>(null) }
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
            RaidCard(hero = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(RaidIcons.Garage, RaidColors.Secondary)
                    Column(Modifier.padding(start = 12.dp)) {
                        MonoLabel(if (due.slot.free) "Up next · free service" else "Up next")
                        DisplayText(
                            String.format(locale, "Service %d · %,d km", due.slot.number, due.dueKm.toInt()),
                            size = 20.sp,
                        )
                    }
                }
                Muted(
                    listOfNotNull(
                        due.dueOn?.let { "by ${it.format(dateFormat)}" },
                        if (due.slot.free) "free service" else "paid service",
                    ).joinToString(" · "),
                )
                Muted("Tick what the service centre did.")
            }
        }
        item {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                MonoLabel("Checklist", Modifier.weight(1f))
                Muted("${done.size} of ${items.size + custom.size} done")
            }
        }
        item {
            RaidCard(padding = 0.dp) {
                // The card scrolls on its own so the odometer and save button stay close.
                Column(
                    Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                ) {
                    (
                        items.map {
                            it.item to it.action
                        } + custom.map { it to "Your own item" }
                        ).forEach { (item, action) ->
                        val line = "$item: $action"
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(line in done, role = Role.Checkbox) {
                                    if (it) done.add(line) else done.remove(line)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = line in done,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = RaidColors.Accent,
                                    checkmarkColor = RaidColors.OnAccent,
                                ),
                            )
                            Text(
                                item,
                                color = RaidColors.Text,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f).padding(start = 12.dp),
                            )
                            Text(action, color = RaidColors.TextMuted, fontSize = 13.sp)
                        }
                    }
                }
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = other,
                        onValueChange = { other = it },
                        label = { Text("Other item") },
                        placeholder = { Text("Add your own") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = other.isNotBlank(),
                        onClick = {
                            val item = other.trim()
                            if (item !in custom) custom.add(item)
                            done.add("$item: Your own item")
                            other = ""
                        },
                    ) { Icon(RaidIcons.Plus, contentDescription = "Add item", tint = RaidColors.Accent) }
                }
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
                val amount = paise(cost) ?: 0
                val notes = done.joinToString("\n")
                scope.launch {
                    garage.addService(ServiceKind.Scheduled, km, amount, System.currentTimeMillis(), null, notes)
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
                editing = s
                otherVisit = true
            }
        }
        item {
            Action("Log a repair or other visit") {
                editing = null
                otherVisit = true
            }
            Muted(
                "Tap a visit to edit it, see its checklist or delete it.",
                Modifier.padding(top = 8.dp, bottom = 48.dp),
            )
        }
    }

    if (otherVisit) {
        val e = editing
        VisitForm(
            garage,
            e,
            knownKm = known,
            onDismiss = { otherVisit = false },
            onDelete = e?.let { v ->
                { pendingDelete = PendingDelete("this visit") { garage.deleteService(v.meta.id) } }
            },
            launch = { block -> scope.launch { block() } },
        )
    }
    pendingDelete?.let { p -> DeleteDialog(p, onDismiss = { pendingDelete = null }) { scope.launch { p.delete() } } }
}
