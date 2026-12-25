package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.ScreenHeader
import dev.yantra.raidos.data.repo.DataLayer
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** One payment on the timeline, whatever table it came from. */
private data class Spend(
    val id: String,
    val atMs: Long,
    val what: String,
    val detail: String?,
    val paise: Long,
    val delete: suspend () -> Unit,
)

/**
 * Everything spent on the bike, newest first, grouped by month with month totals.
 *
 * Args:
 *     data: Storage.
 *     onBack: Returns to the garage.
 */
@Composable
fun SpendingScreen(data: DataLayer, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val garage = data.garage
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val fuel by remember { garage.fuel }.collectAsStateWithLifecycle(emptyList())
    val services by remember { garage.services }.collectAsStateWithLifecycle(emptyList())
    val expenses by remember { garage.expenses }.collectAsStateWithLifecycle(emptyList())
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    val all =
        remember(fuel, services, expenses) {
            (
                fuel.map {
                    Spend(it.meta.id, it.atMs, "Fuel", String.format(locale, "%.2f l", it.litres), it.costPaise) {
                        garage.deleteFuel(it.meta.id)
                    }
                } +
                    services.map {
                        Spend(it.meta.id, it.atMs, "Service", it.kind.name, it.costPaise) {
                            garage.deleteService(it.meta.id)
                        }
                    } +
                    expenses.map {
                        Spend(it.meta.id, it.atMs, it.category.name, it.note, it.amountPaise) {
                            garage.deleteExpense(it.meta.id)
                        }
                    }
                ).sortedByDescending { it.atMs }
        }
    val zone = ZoneId.systemDefault()
    val months = remember(all) { all.groupBy { YearMonth.from(Instant.ofEpochMilli(it.atMs).atZone(zone)) } }
    val monthFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }

    LazyColumn(
        modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { ScreenHeader("Spending", onBack) }
        item {
            Card {
                Big(rupees(locale, all.sumOf { it.paise }))
                Muted("Spent on the bike in total, fuel and service included")
            }
        }
        if (all.isEmpty()) item { Muted("Nothing logged yet.") }
        months.forEach { (month, spends) ->
            item(key = month.toString()) {
                Section("${month.format(monthFormat)} · ${rupees(locale, spends.sumOf { it.paise })}")
            }
            items(spends, key = { it.what + it.id }) { s ->
                Line(
                    "${day(context, s.atMs)}  ${s.what}",
                    listOfNotNull(s.detail, rupees(locale, s.paise)).joinToString(" · "),
                ) {
                    pendingDelete = PendingDelete("this ${s.what.lowercase()} entry", delete = s.delete)
                }
            }
        }
        item { Muted("Tap an entry to delete it.", Modifier.padding(top = 8.dp, bottom = 48.dp)) }
    }
    pendingDelete?.let { p -> DeleteDialog(p, onDismiss = { pendingDelete = null }) { scope.launch { p.delete() } } }
}
