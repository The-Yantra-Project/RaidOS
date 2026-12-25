package dev.yantra.raidos.feature.history

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.data.repo.DataLayer

/**
 * History: every finished ride on one map, then the list. Filters and ride detail come with the
 * full design.
 *
 * Args:
 *     data: Storage.
 *     map: Map to draw the rides on.
 */
@Composable
fun HistoryScreen(data: DataLayer, map: MapSurface, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val rides by remember { data.finishedRides() }.collectAsStateWithLifecycle(emptyList())
    val content = remember(rides) { MapContent(routes = rides.map { it.route }) }

    Column(modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("History", color = RaidColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        map.Map(content, Modifier.padding(top = 16.dp).fillMaxWidth().height(320.dp).clip(RoundedCornerShape(16.dp)))
        if (rides.isEmpty()) {
            Text(
                "No rides yet. They appear here when a ride ends.",
                color = RaidColors.TextMuted,
                fontSize = 16.sp,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        LazyColumn(Modifier.padding(top = 8.dp)) {
            items(rides, key = { it.trip.meta.id }) { ride ->
                val t = ride.trip
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Text(
                        DateUtils.formatDateTime(
                            context,
                            t.startMs,
                            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME,
                        ),
                        color = RaidColors.Text,
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                    val minutes = ((t.endMs ?: t.startMs) - t.startMs) / 60_000
                    Text(
                        String.format(locale, "%.1f km · %d min", t.distanceM / 1000, minutes),
                        color = RaidColors.TextMuted,
                        fontSize = 16.sp,
                    )
                }
            }
        }
    }
}
