package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.designsystem.ScreenHeader
import dev.yantra.raidos.core.model.Expense
import dev.yantra.raidos.core.model.ExpenseCategory
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.core.model.ServiceRecord
import dev.yantra.raidos.data.repo.DataLayer
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** One payment on the timeline, from the service table or the expense table. */
private data class Spend(
    val id: String,
    val atMs: Long,
    val group: SpendGroup,
    val what: String,
    val detail: String?,
    val paise: Long,
    val entry: Any,
)

/**
 * Everything spent on the bike except fuel, newest first, grouped by month, with a filter by group.
 *
 * Args:
 *     data: Storage.
 *     onBack: Returns to the garage.
 *     onFuel: Opens the fuel log.
 */
@Composable
fun SpendingScreen(data: DataLayer, onBack: () -> Unit, onFuel: () -> Unit, modifier: Modifier = Modifier) {
    val garage = data.garage
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val fuel by remember { garage.fuel }.collectAsStateWithLifecycle(emptyList())
    val services by remember { garage.services }.collectAsStateWithLifecycle(emptyList())
    val expenses by remember { garage.expenses }.collectAsStateWithLifecycle(emptyList())
    val odometer by remember { garage.odometerKm }.collectAsStateWithLifecycle(0.0)
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }
    var editing by remember { mutableStateOf<Any?>(null) }
    var adding by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<SpendGroup?>(null) }

    val all = remember(services, expenses) {
        (
            services.map {
                Spend(
                    it.meta.id,
                    it.atMs,
                    SpendGroup.Service,
                    it.kind.label(),
                    String.format(locale, "%,d km", it.odometerKm.toInt()),
                    it.costPaise,
                    it,
                )
            } + expenses.map {
                Spend(it.meta.id, it.atMs, it.category.group(), it.category.label(), it.note, it.amountPaise, it)
            }
            ).sortedByDescending { it.atMs }
    }
    val totals = SpendGroup.entries.associateWith { g -> all.filter { it.group == g }.sumOf { it.paise } }
    val total = totals.values.sum()
    val shown = all.filter { filter == null || it.group == filter }
    val months = shown.groupBy { monthOf(it.atMs) }
    val monthFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val colors = mapOf(
        SpendGroup.Service to RaidColors.Secondary,
        SpendGroup.Parts to RaidColors.Warn,
        SpendGroup.Papers to RaidColors.Accent,
    )
    val icons = mapOf(
        SpendGroup.Service to RaidIcons.Garage,
        SpendGroup.Parts to RaidIcons.Receipt,
        SpendGroup.Papers to RaidIcons.Shield,
    )

    Box(modifier.fillMaxSize().background(RaidColors.Ground)) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item { ScreenHeader("Expenses", onBack) }
            item {
                RaidCard(hero = true, padding = 16.dp) {
                    MonoLabel("Spent on the bike · excl. fuel")
                    DisplayText(rupees(locale, total), size = 36.sp, modifier = Modifier.padding(top = 6.dp))
                    if (total > 0) {
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(8.dp).clip(RoundedCornerShape(4.dp))) {
                            SpendGroup.entries.filter { totals.getValue(it) > 0 }.forEach { g ->
                                Box(
                                    Modifier.weight(
                                        totals.getValue(g).toFloat(),
                                    ).height(8.dp).background(colors.getValue(g)),
                                )
                            }
                        }
                    }
                    SpendGroup.entries.forEach { g ->
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(colors.getValue(g), CircleShape))
                            Text(
                                "${g.label} ${rupees(locale, totals.getValue(g))}",
                                color = RaidColors.TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    TextButton(onClick = onFuel, modifier = Modifier.padding(top = 4.dp)) {
                        Icon(RaidIcons.Fuel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fuel ${rupees(locale, fuel.sumOf { it.costPaise })} is in the fuel log")
                    }
                }
            }
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (listOf<SpendGroup?>(null) + SpendGroup.entries).forEach { g ->
                        FilterChip(selected = filter == g, onClick = {
                            filter = g
                        }, label = { Text(g?.label ?: "All") })
                    }
                }
            }
            if (shown.isEmpty()) item { Muted("Nothing logged yet.") }
            months.forEach { (month, spends) ->
                item(key = month.toString()) {
                    MonthHeading(month.format(monthFormat), rupees(locale, spends.sumOf { it.paise }))
                }
                items(spends, key = { it.group.name + it.id }) { s ->
                    TimelineRow(
                        icons.getValue(s.group),
                        colors.getValue(s.group),
                        s.what,
                        listOfNotNull(day(context, s.atMs), s.detail).joinToString(" · "),
                        rupees(locale, s.paise),
                    ) { editing = s.entry }
                }
            }
            item {
                Muted(
                    "Tap an entry to edit or delete it. Insurance and PUC renewals also need their date set on the document card.",
                    Modifier.padding(top = 8.dp, bottom = 120.dp),
                )
            }
        }
        AddButton("Add expense", Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp)) {
            adding =
                true
        }
    }
    val launch: (suspend () -> Unit) -> Unit = { block -> scope.launch { block() } }
    val close = {
        editing = null
        adding = false
    }
    val ask = { label: String, delete: suspend () -> Unit -> pendingDelete = PendingDelete(label, delete = delete) }
    if (adding) ExpenseForm(garage, null, close, null, launch)
    when (val e = editing) {
        is ServiceRecord -> VisitForm(garage, e, odometer, close, {
            ask("this visit") { garage.deleteService(e.meta.id) }
        }, launch)

        is Expense -> ExpenseForm(garage, e, close, { ask("this expense") { garage.deleteExpense(e.meta.id) } }, launch)
    }
    pendingDelete?.let { p -> DeleteDialog(p, onDismiss = { pendingDelete = null }) { scope.launch { p.delete() } } }
}

private fun ServiceKind.label() = when (this) {
    ServiceKind.Scheduled -> "Scheduled service"
    else -> name.replaceFirstChar { it.uppercase() }
}

private fun ExpenseCategory.label() = when (this) {
    ExpenseCategory.Puc -> "PUC certificate"
    ExpenseCategory.Insurance -> "Insurance"
    else -> name
}
