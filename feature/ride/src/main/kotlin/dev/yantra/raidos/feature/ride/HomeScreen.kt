package dev.yantra.raidos.feature.ride

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.bike.link.LinkState
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.data.repo.DataLayer
import kotlin.math.roundToInt

private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

/**
 * Home: where you are and where the bike is, a destination search that hands off to Google Maps,
 * this week's riding against last week, and the last ride.
 *
 * Args:
 *     data: Storage.
 *     map: The map provider.
 *     onRide: Opens a ride by id.
 *     onParking: Opens "Where did I park".
 */
@Composable
fun HomeScreen(
    data: DataLayer,
    map: MapSurface,
    onRide: (String) -> Unit,
    onParking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val rides by remember { data.finishedRides() }.collectAsStateWithLifecycle(emptyList())
    val parking by remember { data.latestParking() }.collectAsStateWithLifecycle(null)
    val name by remember { data.garage.bikeName }.collectAsStateWithLifecycle("Raider")
    val bike = liveBike()
    val fix = rememberFix()
    var query by rememberSaveable { mutableStateOf("") }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { navigateTo(context, it) }
    }

    val now = remember(rides) { System.currentTimeMillis() }
    val thisWeek = rides.filter { it.trip.startMs >= now - WEEK_MS }
    val lastWeek = rides.filter { it.trip.startMs in (now - 2 * WEEK_MS) until (now - WEEK_MS) }
    val km = thisWeek.sumOf { it.trip.distanceM } / 1000
    val lastKm = lastWeek.sumOf { it.trip.distanceM } / 1000
    val rideMs = thisWeek.sumOf { (it.trip.endMs ?: it.trip.startMs) - it.trip.startMs }

    Column(modifier.fillMaxSize().background(RaidColors.Ground).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(320.dp)) {
            map.Map(MapContent(markers = listOfNotNull(fix?.position, parking?.position)), Modifier.fillMaxSize())
            Column(Modifier.padding(16.dp)) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search your next destination") },
                    leadingIcon = { Icon(RaidIcons.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = {
                            val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                )
                                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Where to?")
                            try {
                                voice.launch(ask)
                            } catch (_: ActivityNotFoundException) {
                                query = ""
                            }
                        }) { Icon(RaidIcons.Mic, contentDescription = "Say a destination", tint = RaidColors.Accent) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (query.isNotBlank()) navigateTo(context, query)
                    }),
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = RaidColors.Surface,
                        unfocusedContainerColor = RaidColors.Surface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().border(1.dp, RaidColors.Outline, RoundedCornerShape(28.dp)),
                )
                Row(
                    Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "Petrol pump" to RaidIcons.Fuel,
                        "TVS service centre" to RaidIcons.Garage,
                    ).forEach { (label, icon) ->
                        AssistChip(
                            onClick = { navigateTo(context, label) },
                            label = { Text(label) },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = RaidColors.Surface),
                        )
                    }
                    if (parking != null) {
                        AssistChip(
                            onClick = onParking,
                            label = { Text("My bike") },
                            leadingIcon = {
                                Icon(RaidIcons.Pin, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = AssistChipDefaults.assistChipColors(containerColor = RaidColors.Surface),
                        )
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                DisplayText(name, size = 26.sp, modifier = Modifier.weight(1f))
                if (bike.link == LinkState.Ready) {
                    ModePill(bike.rideMode)
                    StatusDot("Bike on", RaidColors.Connected)
                } else {
                    StatusDot("Bike off", RaidColors.TextMuted)
                }
            }
            RaidCard(hero = true, padding = 16.dp) {
                MonoLabel("Last 7 days", icon = RaidIcons.Trend)
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
                    DisplayText(String.format(locale, "%.0f", km), size = 40.sp)
                    Text(
                        " km",
                        color = RaidColors.TextMuted,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    if (lastKm > 0) {
                        val change = ((km - lastKm) / lastKm * 100).roundToInt()
                        Text(
                            "${if (change >= 0) "+" else ""}$change% vs last week",
                            color = if (change >= 0) RaidColors.Connected else RaidColors.Warn,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeekStat("Rides", "${thisWeek.size}", Modifier.weight(1f))
                    WeekStat("Time", durationText(rideMs), Modifier.weight(1f))
                    WeekStat(
                        "Top",
                        "${thisWeek.maxOfOrNull {
                            it.trip.topSpeedKmh.toInt()
                        } ?: 0} km/h",
                        Modifier.weight(1f),
                    )
                }
            }
            LastRideCard(rides.firstOrNull()) { rides.firstOrNull()?.let { onRide(it.trip.meta.id) } }
            Spacer(Modifier.height(110.dp))
        }
    }
}

@Composable
private fun WeekStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(RaidColors.SurfaceRaised, RoundedCornerShape(10.dp)).padding(10.dp)) {
        MonoLabel(label)
        Text(value, color = RaidColors.Text, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
