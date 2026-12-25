package dev.yantra.raidos.feature.history

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.yantra.raidos.core.designsystem.Segmented
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.data.repo.DataLayer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val periods = listOf("Week", "Month", "Year", "All")

/**
 * History: rides in a period (or between two dates) on one map, with totals and the ride list.
 *
 * Args:
 *     data: Storage.
 *     map: Map to draw the rides on.
 *     onRide: Opens a ride by id.
 */
@Composable
fun HistoryScreen(data: DataLayer, map: MapSurface, onRide: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val zone = ZoneId.systemDefault()
    val rides by remember { data.finishedRides() }.collectAsStateWithLifecycle(emptyList())
    var period by rememberSaveable { mutableIntStateOf(0) }
    var from by remember { mutableStateOf(periodStart(0)) }
    var to by remember { mutableStateOf(LocalDate.now()) }
    val fmt = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val startMs = from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE
    val endMs = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val shown = rides.filter { it.trip.startMs in startMs until endMs }
    val content = remember(shown) { MapContent(routes = shown.map { it.route }) }

    LazyColumn(
        modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { DisplayText("History", size = 30.sp, modifier = Modifier.padding(top = 16.dp)) }
        item {
            Segmented(periods, period, { i ->
                period = i
                from = periodStart(i)
                to = LocalDate.now()
            })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateButton("From", from?.format(fmt) ?: "First ride", Modifier.weight(1f)) {
                    pick(context, from ?: LocalDate.now()) {
                        from = it
                        period = -1
                    }
                }
                DateButton("To", to.format(fmt), Modifier.weight(1f)) {
                    pick(context, to) {
                        to = it
                        period = -1
                    }
                }
            }
        }
        item {
            RaidCard(hero = true) {
                Row {
                    Total("Rides", "${shown.size}", Modifier.weight(1f))
                    Total(
                        "Distance",
                        String.format(
                            locale,
                            "%.0f km",
                            shown.sumOf {
                                it.trip.distanceM
                            } / 1000,
                        ),
                        Modifier.weight(1f),
                    )
                    Total(
                        "Time",
                        hours(
                            shown.sumOf {
                                (it.trip.endMs ?: it.trip.startMs) - it.trip.startMs
                            },
                        ),
                        Modifier.weight(1f),
                    )
                }
            }
        }
        item { map.Map(content, Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp))) }
        if (shown.isEmpty()) {
            item { Text("No rides in this period.", color = RaidColors.TextMuted, fontSize = 15.sp) }
        }
        items(shown, key = { it.trip.meta.id }) { ride ->
            val t = ride.trip
            val start = Instant.ofEpochMilli(t.startMs).atZone(zone)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RaidColors.Surface)
                    .clickable {
                        onRide(t.meta.id)
                    }.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        start.format(
                            DateTimeFormatter.ofLocalizedDateTime(
                                FormatStyle.MEDIUM,
                                FormatStyle.SHORT,
                            ).withLocale(locale),
                        ),
                        color = RaidColors.Text,
                        fontSize = 15.sp,
                    )
                    Text(
                        "${minutes((t.endMs ?: t.startMs) - t.startMs)} · top ${t.topSpeedKmh.toInt()} km/h",
                        color = RaidColors.TextMuted,
                        fontSize = 12.sp,
                    )
                }
                DisplayText(String.format(locale, "%.1f", t.distanceM / 1000), size = 22.sp)
                Text(" km", color = RaidColors.TextMuted, fontSize = 13.sp)
                Icon(
                    RaidIcons.Chevron,
                    contentDescription = null,
                    tint = RaidColors.TextMuted,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        item { Spacer(Modifier.height(110.dp)) }
    }
}

private fun periodStart(i: Int): LocalDate? {
    val today = LocalDate.now()
    return when (i) {
        0 -> today.minusDays(6)
        1 -> today.minusMonths(1).plusDays(1)
        2 -> today.minusYears(1).plusDays(1)
        else -> null
    }
}

private fun pick(context: Context, initial: LocalDate, onPick: (LocalDate) -> Unit) =
    DatePickerDialog(context, { _, y, m, d ->
        onPick(LocalDate.of(y, m + 1, d))
    }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
        .show()

@Composable
private fun DateButton(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Icon(RaidIcons.Calendar, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
        Text("$label: $value", fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
internal fun Total(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        MonoLabel(label)
        DisplayText(value, size = 18.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

internal fun minutes(ms: Long) = "${ms / 60_000} min"

internal fun hours(ms: Long): String = if (ms >=
    3_600_000
) {
    "${ms / 3_600_000} h ${ms % 3_600_000 / 60_000} m"
} else {
    minutes(ms)
}
