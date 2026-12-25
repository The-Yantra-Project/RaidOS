package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.core.model.Expense
import dev.yantra.raidos.core.model.FuelEntry
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.domain.garage.DOCUMENT_WARN_DAYS
import dev.yantra.raidos.domain.garage.fuelEconomy
import dev.yantra.raidos.domain.garage.label
import dev.yantra.raidos.domain.garage.nextService
import dev.yantra.raidos.domain.garage.reminders
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private sealed interface Edit {
    data class Fuel(val entry: FuelEntry?) : Edit

    data class Spend(val entry: Expense?) : Edit
}

/**
 * Garage: alerts, total spend, the next service, the fuel log and document cards.
 *
 * Args:
 *     data: Storage.
 *     onSchedule: Opens the service schedule and checklist.
 *     onSpending: Opens the spending timeline.
 */
@Composable
fun GarageScreen(data: DataLayer, onSchedule: () -> Unit, onSpending: () -> Unit, modifier: Modifier = Modifier) {
    val garage = data.garage
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val fuel by remember { garage.fuel }.collectAsStateWithLifecycle(emptyList())
    val services by remember { garage.services }.collectAsStateWithLifecycle(emptyList())
    val expenses by remember { garage.expenses }.collectAsStateWithLifecycle(emptyList())
    val documents by remember { garage.documents }.collectAsStateWithLifecycle(emptyList())
    val odometer by remember { garage.odometerKm }.collectAsStateWithLifecycle(0.0)
    val soldOn by remember { garage.soldOn }.collectAsStateWithLifecycle(null)
    var form by remember { mutableStateOf<Edit?>(null) }
    var alertsOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    val economy = remember(fuel) { fuelEconomy(fuel) }
    val due = remember(services, odometer, soldOn) { nextService(services, odometer, soldOn) }
    val alerts = remember(documents, due, odometer) { reminders(documents, due, odometer, LocalDate.now()) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val fuelPaise = fuel.sumOf { it.costPaise }
    val servicePaise = services.sumOf { it.costPaise }
    val otherPaise = expenses.sumOf { it.amountPaise }

    LazyColumn(
        modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    IconButton(onClick = { alertsOpen = !alertsOpen }) {
                        Icon(
                            RaidIcons.Bell,
                            contentDescription = "${alerts.size} alerts",
                            tint = if (alerts.isEmpty()) RaidColors.TextMuted else RaidColors.Accent,
                        )
                    }
                    if (alerts.isNotEmpty()) {
                        Text(
                            "${alerts.size}",
                            color = RaidColors.Text,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-6).dp, y = 6.dp)
                                    .background(
                                        if (alerts.any {
                                                it.overdue
                                            }
                                        ) {
                                            RaidColors.Sos
                                        } else {
                                            RaidColors.Accent
                                        },
                                        CircleShape,
                                    )
                                    .padding(horizontal = 5.dp),
                        )
                    }
                }
                Text("Garage", color = RaidColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (alertsOpen) {
            if (alerts.isEmpty()) item { Muted("No alerts.") }
            items(alerts, key = { it.key }) { r ->
                Row(
                    Modifier.fillMaxWidth().background(
                        RaidColors.Surface,
                        RoundedCornerShape(10.dp),
                    ).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(
                            8.dp,
                        ).background(if (r.overdue) RaidColors.Sos else RaidColors.Accent, CircleShape),
                    )
                    Text(r.text, color = RaidColors.Text, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp))
                }
            }
        }

        item { Section("Spent on the bike") }
        item {
            Card(onClick = onSpending) {
                Big(rupees(locale, fuelPaise + servicePaise + otherPaise))
                Muted(
                    "Fuel ${rupees(
                        locale,
                        fuelPaise,
                    )} · Service ${rupees(locale, servicePaise)} · Other ${rupees(locale, otherPaise)}",
                )
                Muted("Tap for the timeline")
                Action("Add expense") { form = Edit.Spend(null) }
            }
        }

        item { Section("Next service") }
        item {
            Card(onClick = onSchedule) {
                Big(String.format(locale, "Service %d · %,d km", due.slot.number, due.dueKm.toInt()))
                Muted(
                    listOfNotNull(
                        String.format(locale, "%,d km to go", (due.dueKm - odometer).toInt().coerceAtLeast(0)),
                        due.dueOn?.let { "by ${it.format(dateFormat)}" },
                        "free service".takeIf { due.slot.free },
                    ).joinToString(" · "),
                )
                Action("Open checklist", onSchedule)
            }
        }

        item { Section("Fuel") }
        item {
            Card {
                Big(economy.kmPerLitre?.let { String.format(locale, "%.1f km/l", it) } ?: "No km/l yet")
                Muted(
                    economy.paisePerKm?.let { String.format(locale, "₹%.2f per km", it / 100) }
                        ?: "Log two fills, topping up to full each time, to see km/l.",
                )
                Action("Log fuel") { form = Edit.Fuel(null) }
            }
        }
        items(fuel.take(5), key = { it.meta.id }) { f ->
            val kmpl = economy.perFill[f.meta.id]?.let { String.format(locale, " · %.1f km/l", it) }.orEmpty()
            Line(
                day(context, f.atMs),
                String.format(
                    locale,
                    "%.2f l · %s · %,d km",
                    f.litres,
                    rupees(locale, f.costPaise),
                    f.odometerKm.toInt(),
                ) +
                    kmpl,
            ) {
                form = Edit.Fuel(f)
            }
        }

        item { Section("Documents") }
        items(DocumentKind.entries.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { kind ->
                    val doc = documents.firstOrNull { it.kind == kind }
                    val days = doc?.let { ChronoUnit.DAYS.between(LocalDate.now(), it.expiresOn) }
                    val status =
                        when {
                            days == null -> "Tap to set"
                            days < 0 -> "Expired"
                            days <= DOCUMENT_WARN_DAYS -> "$days days left"
                            else -> "Valid"
                        }
                    Card(
                        Modifier.weight(1f),
                        border =
                            when {
                                days == null -> RaidColors.Outline
                                days < 0 -> RaidColors.Sos
                                days <= DOCUMENT_WARN_DAYS -> RaidColors.Accent
                                else -> RaidColors.Connected
                            },
                        onClick = {
                            pickDate(context, doc?.expiresOn ?: LocalDate.now()) {
                                scope.launch { garage.setDocument(kind, it) }
                            }
                        },
                    ) {
                        Text(kind.label, color = RaidColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Muted(doc?.expiresOn?.format(dateFormat) ?: "No date")
                        Muted(status)
                    }
                }
            }
        }
        item { Muted("Tap a fill-up to edit or delete it.", Modifier.padding(top = 8.dp, bottom = 120.dp)) }
    }

    val launch: (suspend () -> Unit) -> Unit = { block -> scope.launch { block() } }
    when (val f = form) {
        is Edit.Fuel -> FuelForm(
            garage,
            f.entry,
            knownKm = garage.bikeOdometerKm() ?: odometer.takeIf { it > 0 },
            fromBike = garage.bikeOdometerKm() != null,
            onDismiss = { form = null },
            onDelete = f.entry?.let { e ->
                {
                    pendingDelete =
                        PendingDelete("this fill-up") { garage.deleteFuel(e.meta.id) }
                }
            },
            launch = launch,
        )

        is Edit.Spend -> ExpenseForm(garage, f.entry, onDismiss = { form = null }, onDelete = null, launch = launch)

        null -> Unit
    }
    pendingDelete?.let { p -> DeleteDialog(p, onDismiss = { pendingDelete = null }) { scope.launch { p.delete() } } }
}
