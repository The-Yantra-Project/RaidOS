package dev.yantra.raidos.feature.ride

import android.app.NotificationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.bike.link.BikePairing
import dev.yantra.raidos.bike.link.LinkState
import dev.yantra.raidos.bike.link.LiveBike
import dev.yantra.raidos.bridge.dnd.RideDnd
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.IconTile
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.location.SamplingProfile
import dev.yantra.raidos.core.map.Maneuver
import dev.yantra.raidos.core.map.ManeuverType
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.core.map.NavFeed
import dev.yantra.raidos.core.map.NavProvider
import dev.yantra.raidos.core.map.NavProviderId
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.domain.garage.nextService
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

// shortcut: redline and scale from the Raider 125's spec sheet, not read from the bike; recheck after the capture.
private const val RPM_MAX = 10_000
private const val RPM_RED = 9_000
private const val RPM_SEGMENTS = 20

/**
 * Ride tab: the live ride map while the bike is connected, the bike-off summary otherwise.
 *
 * Args:
 *     data: Storage.
 *     map: The map provider.
 *     maneuvers: The next turn from navigation, null when none.
 *     onParking: Opens "Where did I park".
 *     onRide: Opens a ride by id.
 *     nav: The in-app navigation provider, if one is loaded.
 *     onEndRide: Ends the ride being recorded.
 */
@Composable
fun RideScreen(
    data: DataLayer,
    map: MapSurface,
    maneuvers: Flow<Maneuver?>,
    onParking: () -> Unit,
    onRide: (String) -> Unit,
    nav: NavProvider?,
    onEndRide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bike = liveBike()
    val recording by remember { data.recording() }.collectAsStateWithLifecycle(false)
    val navigating by NavFeed.active.collectAsStateWithLifecycle()
    val route = nav?.takeIf { navigating }
    val scope = rememberCoroutineScope()
    val endRoute: () -> Unit = { scope.launch { route?.guidance?.stop() } }
    // Google's map draws its own turn header, so ours would repeat it.
    val ownBanner = route?.id != NavProviderId.GoogleInApp
    if (bike.link == LinkState.Ready) {
        val maneuver by remember { maneuvers }.collectAsStateWithLifecycle(null)
        RideConnected(
            bike,
            maneuver.takeIf { ownBanner },
            route?.map ?: map,
            onParking,
            modifier,
            endRoute.takeIf { route != null },
            onEndRide.takeIf { recording },
        )
    } else if (route != null) {
        val maneuver by remember { maneuvers }.collectAsStateWithLifecycle(null)
        Column(modifier.fillMaxSize().background(RaidColors.Ground)) {
            RideMap(route.map, maneuver.takeIf { ownBanner }, endRoute, Modifier.fillMaxWidth().weight(1f))
            Row(
                Modifier.fillMaxWidth().background(RaidColors.Surface).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot("Bike off", RaidColors.TextMuted)
                HelmetDot(Modifier.padding(start = 12.dp))
            }
        }
    } else {
        BikeOff(data, bike.link, onParking, onRide, modifier)
    }
}

@Composable
private fun EndRoute(onClick: () -> Unit, modifier: Modifier) {
    Text(
        "End route",
        color = RaidColors.OnSos,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(RaidColors.Sos)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

/** The live map with the rider, the route line and the turn banner; it follows the rider while routing. */
@Composable
private fun RideMap(map: MapSurface, maneuver: Maneuver?, onEndRoute: (() -> Unit)?, modifier: Modifier) {
    val fix = rememberFix(SamplingProfile.Ride)
    val line by NavFeed.route.collectAsStateWithLifecycle()
    Box(modifier) {
        map.Map(
            MapContent(
                routes = listOf(line).filter { it.size >= 2 },
                me = fix?.position,
                // Bearing is noise below walking pace, so the arrow shows only while moving.
                meBearingDeg = fix?.takeIf { it.speedMps > 1f }?.bearingDeg,
                followMe = onEndRoute != null,
            ),
            Modifier.fillMaxSize(),
        )
        maneuver?.let { TurnCard(it, Modifier.padding(16.dp)) }
        onEndRoute?.let { EndRoute(it, Modifier.align(Alignment.BottomCenter).padding(16.dp)) }
    }
}

@Composable
private fun RideConnected(
    bike: LiveBike,
    maneuver: Maneuver?,
    map: MapSurface,
    onParking: () -> Unit,
    modifier: Modifier,
    onEndRoute: (() -> Unit)?,
    onEndRide: (() -> Unit)?,
) {
    val (_, _, modeColor) = modeLook(bike.rideMode)
    var confirmEnd by remember { mutableStateOf(false) }
    if (confirmEnd && onEndRide != null) {
        // A stray tap mid-ride would cut the ride short, so ending asks first.
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("End this ride?") },
            text = { Text("A new ride starts the next time you start the bike.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmEnd = false
                    onEndRide()
                }) { Text("End ride") }
            },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Keep riding") } },
        )
    }
    Column(modifier.fillMaxSize().background(RaidColors.Ground)) {
        RideMap(map, maneuver, onEndRoute, Modifier.fillMaxWidth().weight(1f))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(RaidColors.Surface)) {
            // The coloured edge makes Eco and Power tell apart at a glance.
            Box(Modifier.width(6.dp).fillMaxHeight().background(modeColor))
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot("Bike on", RaidColors.Connected)
                    HelmetDot(Modifier.padding(start = 12.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ModePill(bike.rideMode)
                    Spacer(Modifier.weight(1f))
                    MonoLabel("Gear")
                    DisplayText(
                        bike.gear?.let {
                            if (it ==
                                0
                            ) {
                                "N"
                            } else {
                                "$it"
                            }
                        } ?: "–",
                        size = 26.sp,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                RpmBar(bike.rpm, modeColor)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile(RaidIcons.Fuel, "Fuel", bike.fuelBars?.let { "$it/5" } ?: "–", Modifier.weight(1f))
                    Tile(RaidIcons.Gauge, "Avg", bike.avgKmpl?.let { "$it km/l" } ?: "–", Modifier.weight(1f))
                    Tile(
                        RaidIcons.Battery,
                        "Battery",
                        bike.batteryTenthV?.let {
                            "${it / 10}.${it % 10} V"
                        } ?: "–",
                        Modifier.weight(1f),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DndToggle()
                    Action(RaidIcons.Pin, "Parking", onParking)
                    if (onEndRide != null) Action(RaidIcons.Check, "End ride") { confirmEnd = true }
                    HoldForSos(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TurnCard(m: Maneuver, modifier: Modifier) {
    val locale = LocalLocale.current.platformLocale
    val time = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
    RaidCard(modifier, hero = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).background(RaidColors.Accent, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    m.type.icon(),
                    contentDescription = m.type.label(),
                    tint = RaidColors.OnAccent,
                    modifier = Modifier.size(36.dp),
                )
            }
            Column(Modifier.padding(start = 12.dp)) {
                DisplayText(
                    if (m.distanceM >=
                        1000
                    ) {
                        "${kmText(m.distanceM.toDouble())} km"
                    } else {
                        "${m.distanceM} m"
                    },
                    size = 26.sp,
                )
                m.street?.let { Text(it, color = RaidColors.Text, fontSize = 15.sp, maxLines = 1) }
            }
        }
        val strip = listOfNotNull(
            m.etaMs?.let { "Left " + durationText((it - System.currentTimeMillis()).coerceAtLeast(0)) },
            m.remainingM?.let { "${kmText(it.toDouble())} km" },
            m.etaMs?.let { "Arrive " + Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(time) },
        )
        if (strip.isNotEmpty()) MonoLabel(strip.joinToString("  ·  "), Modifier.padding(top = 10.dp))
    }
}

private fun ManeuverType.icon() = when (this) {
    ManeuverType.Straight -> RaidIcons.TurnStraight
    ManeuverType.SlightLeft -> RaidIcons.TurnSlightLeft
    ManeuverType.Left -> RaidIcons.TurnLeft
    ManeuverType.SharpLeft -> RaidIcons.TurnSharpLeft
    ManeuverType.SlightRight, ManeuverType.Fork -> RaidIcons.TurnSlightRight
    ManeuverType.Right -> RaidIcons.TurnRight
    ManeuverType.SharpRight -> RaidIcons.TurnSharpRight
    ManeuverType.UTurn -> RaidIcons.TurnU
    ManeuverType.RoundaboutEnter, ManeuverType.RoundaboutExit -> RaidIcons.TurnRoundabout
    ManeuverType.Merge -> RaidIcons.TurnMerge
    ManeuverType.Arrive -> RaidIcons.Arrive
}

private fun ManeuverType.label() = when (this) {
    ManeuverType.Straight -> "Go straight"
    ManeuverType.SlightLeft -> "Slight left"
    ManeuverType.Left -> "Turn left"
    ManeuverType.SharpLeft -> "Sharp left"
    ManeuverType.SlightRight -> "Slight right"
    ManeuverType.Right -> "Turn right"
    ManeuverType.SharpRight -> "Sharp right"
    ManeuverType.UTurn -> "U-turn"
    ManeuverType.RoundaboutEnter -> "Enter the roundabout"
    ManeuverType.RoundaboutExit -> "Exit the roundabout"
    ManeuverType.Merge -> "Merge"
    ManeuverType.Fork -> "Keep at the fork"
    ManeuverType.Arrive -> "Arrive"
}

@Composable
private fun RpmBar(rpm: Int?, color: Color) {
    val lit = ((rpm ?: 0) * RPM_SEGMENTS / RPM_MAX).coerceIn(0, RPM_SEGMENTS)
    Column(Modifier.semantics { contentDescription = "RPM ${rpm ?: "unknown"}" }) {
        Row(verticalAlignment = Alignment.Bottom) {
            MonoLabel("RPM")
            Spacer(Modifier.weight(1f))
            DisplayText(rpm?.let { String.format(LocalLocale.current.platformLocale, "%,d", it) } ?: "–", size = 18.sp)
        }
        Row(
            Modifier.fillMaxWidth().height(14.dp).padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            repeat(RPM_SEGMENTS) { i ->
                val red = (i + 1) * RPM_MAX / RPM_SEGMENTS > RPM_RED
                val c = when {
                    i < lit && red -> RaidColors.Sos
                    i < lit -> color
                    red -> RaidColors.Sos.copy(alpha = 0.25f)
                    else -> RaidColors.Outline
                }
                Box(Modifier.weight(1f).fillMaxHeight().background(c, RoundedCornerShape(2.dp)))
            }
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, label: String, value: String, modifier: Modifier) {
    Column(modifier.background(RaidColors.SurfaceRaised, RoundedCornerShape(12.dp)).padding(10.dp)) {
        MonoLabel(label, icon = icon)
        Text(
            value,
            color = RaidColors.Text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconTile(icon, RaidColors.Accent, 48.dp)
        Text(label, color = RaidColors.TextMuted, fontSize = 11.sp)
    }
}

/** Manual riding DND; without access it opens Android's access page instead. */
@Composable
private fun DndToggle() {
    val context = LocalContext.current
    val nm = remember { context.getSystemService(NotificationManager::class.java) }
    var on by remember { mutableStateOf(nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) }
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).toggleable(on, role = Role.Switch) {
            if (!RideDnd.hasAccess(context)) {
                context.startActivity(RideDnd.accessSettings())
            } else {
                if (it) RideDnd.on(context) else RideDnd.off(context)
                on = it
            }
        }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(
                48.dp,
            ).background(if (on) RaidColors.Secondary else RaidColors.SurfaceRaised, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(RaidIcons.Dnd, contentDescription = null, tint = if (on) RaidColors.OnAccent else RaidColors.Secondary)
        }
        Text(if (on) "DND on" else "DND", color = RaidColors.TextMuted, fontSize = 11.sp)
    }
}

@Composable
private fun BikeOff(
    data: DataLayer,
    link: LinkState,
    onParking: () -> Unit,
    onRide: (String) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val name by remember { data.garage.bikeName }.collectAsStateWithLifecycle("Raider")
    val rides by remember { data.finishedRides() }.collectAsStateWithLifecycle(emptyList())
    val parking by remember { data.latestParking() }.collectAsStateWithLifecycle(null)
    val services by remember { data.garage.services }.collectAsStateWithLifecycle(emptyList())
    val odometer by remember { data.garage.odometerKm }.collectAsStateWithLifecycle(0.0)
    val soldOn by remember { data.garage.soldOn }.collectAsStateWithLifecycle(null)
    val due = remember(services, odometer, soldOn) { nextService(services, odometer, soldOn) }
    val paired = remember { BikePairing.address(context) != null }
    val kmToGo = (due.dueKm - odometer).toInt().coerceAtLeast(0)
    val (status, color) = when {
        !paired -> "Not paired" to RaidColors.Warn
        link == LinkState.Connecting -> "Connecting" to RaidColors.Accent
        link == LinkState.Waiting -> "Waiting for the bike" to RaidColors.TextMuted
        else -> "Bike off" to RaidColors.TextMuted
    }
    Column(
        modifier.fillMaxSize().background(
            RaidColors.Ground,
        ).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.padding(top = 16.dp)) {
            StatusDot(status, color)
            DisplayText("$name is off", size = 28.sp, modifier = Modifier.padding(top = 4.dp))
            Text(
                if (paired) {
                    "The live ride map starts when you switch the ignition on."
                } else {
                    "Pair the bike in Settings to record rides."
                },
                color = RaidColors.TextMuted,
                fontSize = 14.sp,
            )
        }
        RaidCard(hero = true, onClick = onParking) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(RaidIcons.Pin, RaidColors.Secondary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    MonoLabel("Parked")
                    Text(
                        parking?.let { p ->
                            "${durationText(System.currentTimeMillis() - p.savedAtMs)} ago · ±${p.accuracyM.toInt()} m"
                        } ?: "No spot saved yet",
                        color = RaidColors.Text,
                        fontSize = 15.sp,
                    )
                }
                Text("Walk there", color = RaidColors.Accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        LastRideCard(rides.firstOrNull()) { rides.firstOrNull()?.let { onRide(it.trip.meta.id) } }
        RaidCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(RaidIcons.Garage, RaidColors.Warn)
                Column(Modifier.padding(start = 12.dp)) {
                    MonoLabel("Next service")
                    Text(
                        String.format(locale, "Service %d · %,d km to go", due.slot.number, kmToGo),
                        color = RaidColors.Text,
                        fontSize = 15.sp,
                    )
                }
            }
        }
        HoldForSos()
        Spacer(Modifier.height(110.dp))
    }
}
