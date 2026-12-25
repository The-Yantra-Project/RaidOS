package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.designsystem.ScreenHeader
import dev.yantra.raidos.core.model.FuelEntry
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.domain.garage.fuelEconomy
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/**
 * Fuel on its own: total spent, km/l trend, the fills by month, and logging a new fill.
 *
 * Args:
 *     data: Storage.
 *     onBack: Returns to the garage.
 */
@Composable
fun FuelLogScreen(data: DataLayer, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val garage = data.garage
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val fuel by remember { garage.fuel }.collectAsStateWithLifecycle(emptyList())
    val odometer by remember { garage.odometerKm }.collectAsStateWithLifecycle(0.0)
    var editing by remember { mutableStateOf<FuelEntry?>(null) }
    var adding by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }
    val economy = remember(fuel) { fuelEconomy(fuel) }
    val newestFirst = remember(fuel) { fuel.sortedByDescending { it.atMs } }
    val trend =
        remember(newestFirst, economy) { newestFirst.mapNotNull { economy.perFill[it.meta.id] }.take(8).reversed() }
    val monthFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }

    Box(modifier.fillMaxSize().background(RaidColors.Ground)) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item { ScreenHeader("Fuel", onBack) }
            item {
                RaidCard(hero = true, padding = 16.dp) {
                    MonoLabel("Spent on fuel")
                    DisplayText(
                        rupees(
                            locale,
                            fuel.sumOf {
                                it.costPaise
                            },
                        ),
                        size = 36.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    if (trend.size >= 2) {
                        MonoLabel("km/l · last ${trend.size} fills", Modifier.padding(top = 12.dp))
                        Trend(trend, economy.kmPerLitre)
                    } else if (economy.kmPerLitre == null) {
                        Muted("Fill to full twice to see km/l.")
                    } else {
                        Muted("The km/l trend shows from the third fill.")
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Stat(
                        "Mileage",
                        economy.kmPerLitre?.let {
                            String.format(locale, "%.1f", it)
                        } ?: "–",
                        "km/l",
                        Modifier.weight(1f),
                    )
                    Stat(
                        "Per km",
                        economy.paisePerKm?.let {
                            String.format(locale, "₹%.2f", it / 100)
                        } ?: "–",
                        "",
                        Modifier.weight(1f),
                    )
                    Stat("Fills", "${fuel.size}", "", Modifier.weight(1f))
                }
            }
            newestFirst.groupBy { monthOf(it.atMs) }.forEach { (month, fills) ->
                item(key = month.toString()) {
                    MonthHeading(month.format(monthFormat), rupees(locale, fills.sumOf { it.costPaise }))
                }
                items(fills, key = { it.meta.id }) { f ->
                    TimelineRow(
                        RaidIcons.Fuel,
                        RaidColors.Accent,
                        economy.perFill[f.meta.id]?.let { String.format(locale, "%.1f km/l", it) } ?: "First fill",
                        String.format(
                            locale,
                            "%s · %.2f l · %,d km",
                            day(context, f.atMs),
                            f.litres,
                            f.odometerKm.toInt(),
                        ),
                        rupees(locale, f.costPaise),
                    ) { editing = f }
                }
            }
            item {
                Muted(
                    "km/l assumes you fill to full each time. The odometer comes from the bike when it is connected.",
                    Modifier.padding(top = 8.dp, bottom = 120.dp),
                )
            }
        }
        AddButton("Log fuel", Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp)) {
            adding =
                true
        }
    }

    val bikeKm = garage.bikeOdometerKm()
    if (adding || editing != null) {
        val e = editing
        FuelForm(
            garage,
            e,
            knownKm = bikeKm ?: odometer.takeIf { it > 0 },
            fromBike = bikeKm != null,
            onDismiss = {
                adding = false
                editing = null
            },
            onDelete = e?.let { f ->
                { pendingDelete = PendingDelete("this fill-up") { garage.deleteFuel(f.meta.id) } }
            },
            launch = { block -> scope.launch { block() } },
        )
    }
    pendingDelete?.let { p -> DeleteDialog(p, onDismiss = { pendingDelete = null }) { scope.launch { p.delete() } } }
}

@Composable
private fun Stat(label: String, value: String, unit: String, modifier: Modifier) {
    RaidCard(modifier, padding = 12.dp) {
        MonoLabel(label)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
            DisplayText(value, size = 20.sp)
            if (unit.isNotEmpty()) Muted(" $unit")
        }
    }
}

/** km/l per fill as a line, with the overall average dashed behind it. */
@Composable
private fun Trend(values: List<Double>, average: Double?) {
    val line = RaidColors.Accent
    val guide = RaidColors.Outline
    val lo = (values + listOfNotNull(average)).min() - 0.5
    val hi = (values + listOfNotNull(average)).max() + 0.5
    Canvas(
        Modifier.fillMaxWidth().height(80.dp).padding(top = 8.dp)
            .semantics { contentDescription = "km per litre over the last ${values.size} fills" },
    ) {
        fun y(v: Double) = size.height * (1 - ((v - lo) / (hi - lo)).toFloat())
        average?.let {
            drawLine(
                guide,
                Offset(0f, y(it)),
                Offset(size.width, y(it)),
                2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            )
        }
        val step = size.width / (values.size - 1)
        val path = Path().apply {
            values.forEachIndexed { i, v ->
                if (i ==
                    0
                ) {
                    moveTo(0f, y(v))
                } else {
                    lineTo(i * step, y(v))
                }
            }
        }
        drawPath(path, line, style = Stroke(width = 5f, join = StrokeJoin.Round))
    }
}
