package dev.yantra.raidos.feature.history

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.designsystem.ScreenHeader
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.core.model.BikeChannel
import dev.yantra.raidos.core.model.RideSamples
import dev.yantra.raidos.data.repo.DataLayer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Charts are drawn from at most this many points; a long ride has tens of thousands. */
private const val CHART_POINTS = 240

/**
 * One ride: its route, totals, speed and RPM over time, time in Eco and Power, and GPX export.
 *
 * Args:
 *     data: Storage.
 *     map: Map to draw the route on.
 *     rideId: The trip's id.
 *     onBack: Returns to the list.
 */
@Composable
fun RideDetailScreen(
    data: DataLayer,
    map: MapSurface,
    rideId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val rides by remember { data.finishedRides() }.collectAsStateWithLifecycle(emptyList())
    val ride = rides.firstOrNull { it.trip.meta.id == rideId }
    val samples by produceState(RideSamples.Empty, rideId) { value = data.rideSamples(rideId) }
    var note by remember { mutableStateOf<String?>(null) }
    val title = ride?.let {
        Instant.ofEpochMilli(it.trip.startMs).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale))
    } ?: "Ride"
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                note = try {
                    val gpx = data.rideGpx(rideId, "RaidOS $title")
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(gpx.toByteArray()) }
                    }
                    "Saved."
                } catch (e: java.io.IOException) {
                    "Could not save: ${e.message}"
                }
            }
        }

    Column(
        modifier.fillMaxSize().background(
            RaidColors.Ground,
        ).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenHeader(title, onBack)
        if (ride == null) {
            Text("This ride is no longer here.", color = RaidColors.TextMuted)
            return@Column
        }
        val t = ride.trip
        val totalMs = (t.endMs ?: t.startMs) - t.startMs
        val movingMs = (totalMs - t.idleMs).coerceAtLeast(1)
        map.Map(
            MapContent(routes = listOf(ride.route)),
            Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp)),
        )
        RaidCard(hero = true) {
            Row {
                Total("Distance", String.format(locale, "%.1f km", t.distanceM / 1000), Modifier.weight(1f))
                Total("Moving", hours(movingMs), Modifier.weight(1f))
                Total("Idle", hours(t.idleMs), Modifier.weight(1f))
            }
            Row(Modifier.padding(top = 12.dp)) {
                Total(
                    "Average",
                    String.format(locale, "%.0f km/h", t.distanceM / 1000 / (movingMs / 3_600_000.0)),
                    Modifier.weight(1f),
                )
                Total("Top", "${t.topSpeedKmh.toInt()} km/h", Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
        }
        val speeds = remember(samples) { downsample(samples.gps.map { it.speedCmS * 0.036f }) }
        val rpm =
            remember(samples) {
                downsample(samples.bike.filter { it.channel == BikeChannel.Rpm }.map { it.value.toFloat() })
            }
        Chart("Speed · km/h", speeds, RaidColors.Accent)
        Chart("RPM", rpm, RaidColors.Warn)
        val split = remember(samples, t) { modeSplit(samples, t.endMs ?: t.startMs) }
        if (split != null) {
            RaidCard {
                MonoLabel("Riding mode")
                Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(10.dp).clip(RoundedCornerShape(5.dp))) {
                    if (split > 0f) Box(Modifier.weight(split).fillMaxSize().background(RaidColors.Connected))
                    if (split < 1f) Box(Modifier.weight(1 - split).fillMaxSize().background(RaidColors.Warn))
                }
                Row(Modifier.padding(top = 8.dp)) {
                    Text(
                        "Eco ${(split * 100).toInt()}%",
                        color = RaidColors.Connected,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Power ${100 - (split * 100).toInt()}%", color = RaidColors.Warn, fontSize = 14.sp)
                }
            }
        }
        Button(
            onClick = { export.launch("raidos-ride-${t.startMs / 1000}.gpx") },
            enabled = samples.gps.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(
                containerColor = RaidColors.Accent,
                contentColor = RaidColors.OnAccent,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(RaidIcons.Download, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text("Export GPX")
        }
        note?.let { Text(it, color = RaidColors.TextMuted, fontSize = 14.sp) }
        Spacer(Modifier.height(24.dp))
    }
}

private fun downsample(values: List<Float>): List<Float> {
    if (values.size <= CHART_POINTS) return values
    val step = values.size / CHART_POINTS.toFloat()
    return List(CHART_POINTS) { i ->
        values.subList((i * step).toInt(), ((i + 1) * step).toInt().coerceAtLeast((i * step).toInt() + 1)).max()
    }
}

/**
 * Share of riding time in Eco, from the change-only mode samples.
 *
 * Returns:
 *     0..1, or null when the ride has no mode readings.
 */
internal fun modeSplit(samples: RideSamples, endMs: Long): Float? {
    val modes = samples.bike.filter { it.channel == BikeChannel.RideMode }
    if (modes.isEmpty()) return null
    var eco = 0L
    var total = 0L
    modes.forEachIndexed { i, s ->
        val until = modes.getOrNull(i + 1)?.tMs ?: endMs
        val span = (until - s.tMs).coerceAtLeast(0)
        total += span
        if (s.value == 0) eco += span
    }
    return if (total == 0L) null else eco.toFloat() / total
}

@Composable
private fun Chart(label: String, values: List<Float>, color: Color) {
    if (values.size < 2) return
    val grid = RaidColors.Outline
    RaidCard {
        Row {
            MonoLabel(label, Modifier.weight(1f))
            MonoLabel("max ${values.max().toInt()}")
        }
        Canvas(
            Modifier.fillMaxWidth().height(90.dp).padding(top = 8.dp).semantics {
                contentDescription = "$label chart"
            },
        ) {
            val top = values.max().coerceAtLeast(1f)
            drawLine(
                grid,
                androidx.compose.ui.geometry.Offset(0f, size.height),
                androidx.compose.ui.geometry.Offset(size.width, size.height),
                2f,
            )
            val step = size.width / (values.size - 1)
            val path = Path().apply {
                values.forEachIndexed { i, v ->
                    val y = size.height * (1 - v / top)
                    if (i == 0) moveTo(0f, y) else lineTo(i * step, y)
                }
            }
            drawPath(path, color, style = Stroke(width = 4f, join = StrokeJoin.Round))
        }
    }
}
