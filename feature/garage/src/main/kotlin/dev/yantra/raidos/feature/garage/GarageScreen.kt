package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.IconTile
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.ProgressLine
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.core.model.ExpenseCategory
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.domain.garage.DOCUMENT_WARN_DAYS
import dev.yantra.raidos.domain.garage.checklist
import dev.yantra.raidos.domain.garage.fuelEconomy
import dev.yantra.raidos.domain.garage.label
import dev.yantra.raidos.domain.garage.nextService
import dev.yantra.raidos.domain.garage.reminders
import dev.yantra.raidos.domain.garage.serviceSlot
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

/** The three expense groups the Garage and Expenses screens show; fuel is tracked on its own. */
internal enum class SpendGroup(val label: String) {
    Service("Service"),
    Parts("Parts and other"),
    Papers("Insurance and PUC"),
}

internal fun ExpenseCategory.group() = when (this) {
    ExpenseCategory.Insurance, ExpenseCategory.Puc -> SpendGroup.Papers
    else -> SpendGroup.Parts
}

/**
 * Garage: alerts behind the bell, expenses without fuel, the fuel summary, the next service and
 * the document cards.
 *
 * Args:
 *     data: Storage.
 *     onSchedule: Opens the service schedule and checklist.
 *     onSpending: Opens the expenses timeline.
 *     onFuel: Opens the fuel log.
 */
@Composable
fun GarageScreen(
    data: DataLayer,
    onSchedule: () -> Unit,
    onSpending: () -> Unit,
    onFuel: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
    val name by remember { garage.bikeName }.collectAsStateWithLifecycle("Raider")
    var alertsOpen by rememberSaveable { mutableStateOf(true) }

    val economy = remember(fuel) { fuelEconomy(fuel) }
    val due = remember(services, odometer, soldOn) { nextService(services, odometer, soldOn) }
    val alerts = remember(documents, due, odometer) { reminders(documents, due, odometer, LocalDate.now()) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val servicePaise = services.sumOf { it.costPaise }
    val byGroup = expenses.groupBy { it.category.group() }.mapValues { (_, e) -> e.sumOf { it.amountPaise } }
    val partsPaise = byGroup[SpendGroup.Parts] ?: 0
    val papersPaise = byGroup[SpendGroup.Papers] ?: 0
    val lastDueKm = if (due.slot.number > 1) serviceSlot(due.slot.number - 1).dueKm.toDouble() else 0.0
    val alertColor = if (alerts.any { it.overdue }) RaidColors.Sos else RaidColors.Warn

    LazyColumn(
        modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    MonoLabel(String.format(locale, "%s · TVS Raider 125 · %,d km", name, odometer.toInt()))
                    DisplayText("Garage", size = 30.sp)
                }
                Box {
                    IconButton(
                        onClick = { alertsOpen = !alertsOpen },
                        modifier = Modifier.size(44.dp).border(1.dp, RaidColors.Outline, CircleShape)
                            .semantics { stateDescription = if (alertsOpen) "Alerts shown" else "Alerts hidden" },
                    ) {
                        Icon(
                            RaidIcons.Bell,
                            contentDescription = "${alerts.size} alerts, show or hide",
                            tint = if (alerts.isEmpty()) RaidColors.TextMuted else alertColor,
                        )
                    }
                    if (alerts.isNotEmpty()) {
                        Text(
                            "${alerts.size}",
                            color = RaidColors.Ground,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.TopEnd).background(alertColor, CircleShape)
                                .padding(horizontal = 5.dp),
                        )
                    }
                }
            }
        }
        if (alertsOpen) {
            items(alerts, key = { it.key }) { r ->
                Row(
                    Modifier.fillMaxWidth().background(RaidColors.SurfaceRaised, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (r.key.startsWith("service")) RaidIcons.Garage else RaidIcons.Shield,
                        contentDescription = null,
                        tint = if (r.overdue) RaidColors.Sos else RaidColors.Warn,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(r.text, color = RaidColors.Text, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp))
                }
            }
        }

        item {
            SummaryCard(
                RaidIcons.Receipt,
                RaidColors.Warn,
                "Expenses · excl. fuel",
                rupees(locale, servicePaise + partsPaise + papersPaise),
                "Service ${rupees(locale, servicePaise)} · Parts ${rupees(locale, partsPaise)} · " +
                    "Insurance and PUC ${rupees(locale, papersPaise)}",
                onSpending,
            )
        }
        item {
            SummaryCard(
                RaidIcons.Fuel,
                RaidColors.Accent,
                "Fuel",
                rupees(locale, fuel.sumOf { it.costPaise }),
                listOfNotNull(
                    economy.kmPerLitre?.let { String.format(locale, "%.1f km/l", it) },
                    economy.paisePerKm?.let { String.format(locale, "₹%.2f per km", it / 100) },
                    "${fuel.size} fills",
                ).joinToString(" · "),
                onFuel,
            )
        }
        item {
            RaidCard(onClick = onSchedule) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(RaidIcons.Garage, RaidColors.Secondary)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Row {
                            MonoLabel("Next service", Modifier.weight(1f))
                            if (due.slot.free) MonoLabel("Free", color = RaidColors.Connected)
                        }
                        DisplayText(
                            String.format(locale, "Service %d · %,d km", due.slot.number, due.dueKm.toInt()),
                            size = 18.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Muted(
                    listOfNotNull(
                        String.format(locale, "%,d km to go", (due.dueKm - odometer).toInt().coerceAtLeast(0)),
                        due.dueOn?.let { "by ${it.format(dateFormat)}" },
                        "${checklist(due.slot.number).size} checks",
                    ).joinToString(" · "),
                    Modifier.padding(top = 4.dp),
                )
                ProgressLine(
                    ((odometer - lastDueKm) / (due.dueKm - lastDueKm)).toFloat(),
                    RaidColors.Warn,
                    Modifier.padding(top = 10.dp),
                )
            }
        }

        item { MonoLabel("Documents", Modifier.padding(top = 4.dp), icon = RaidIcons.Card) }
        items(DocumentKind.entries.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { kind ->
                    val doc = documents.firstOrNull { it.kind == kind }
                    val days = doc?.let { ChronoUnit.DAYS.between(LocalDate.now(), it.expiresOn) }
                    val (status, color) = when {
                        days == null -> "Tap to set" to RaidColors.TextMuted
                        days < 0 -> "Expired" to RaidColors.Sos
                        days <= DOCUMENT_WARN_DAYS -> "$days days left" to RaidColors.Warn
                        else -> "Valid" to RaidColors.Connected
                    }
                    DocCard(
                        kind.label,
                        kind.icon(),
                        doc?.expiresOn?.format(dateFormat) ?: "No date",
                        status,
                        color,
                        Modifier.weight(1f),
                    ) {
                        pickDate(context, doc?.expiresOn ?: LocalDate.now()) {
                            scope.launch { garage.setDocument(kind, it) }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(120.dp)) }
    }
}

private fun DocumentKind.icon() = when (this) {
    DocumentKind.Insurance -> RaidIcons.Shield
    DocumentKind.Puc -> RaidIcons.Leaf
    else -> RaidIcons.Card
}

@Composable
private fun SummaryCard(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    detail: String,
    onClick: () -> Unit,
) {
    RaidCard(hero = true, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, tint)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                MonoLabel(label)
                DisplayText(value, size = 26.sp, modifier = Modifier.padding(top = 4.dp))
                Text(detail, color = RaidColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Icon(RaidIcons.Chevron, contentDescription = null, tint = RaidColors.TextMuted)
        }
    }
}

@Composable
private fun DocCard(
    title: String,
    icon: ImageVector,
    date: String,
    status: String,
    color: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).background(RaidColors.Surface, shape).border(1.dp, RaidColors.Outline, shape)
            .drawBehind { drawRect(color, size = size.copy(height = 3.dp.toPx())) }
            .clickable(onClick = onClick).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = RaidColors.Text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        }
        Text(date, color = RaidColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        MonoLabel(status, Modifier.padding(top = 6.dp), color = color)
    }
}
