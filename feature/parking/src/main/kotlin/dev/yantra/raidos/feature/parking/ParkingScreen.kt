package dev.yantra.raidos.feature.parking

import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.location.FusedLocationSource
import dev.yantra.raidos.core.location.SamplingProfile
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.data.repo.DataLayer
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Where did I park: the latest spot, a walking route to it, and a button to save the spot by hand.
 *
 * Args:
 *     data: Storage.
 *     map: Map to show the spot on.
 */
@Composable
fun ParkingScreen(data: DataLayer, map: MapSurface, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spot by remember { data.latestParking() }.collectAsStateWithLifecycle(null)
    var message by remember { mutableStateOf<String?>(null) }
    val buttons = ButtonDefaults.buttonColors(containerColor = RaidColors.Accent, contentColor = RaidColors.OnAccent)

    Column(modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("Where did I park", color = RaidColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        val s = spot
        if (s == null) {
            Text(
                "No spot yet. RaidOS saves one when a ride ends.",
                color = RaidColors.TextMuted,
                fontSize = 16.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            Text(
                "Saved ${DateUtils.getRelativeTimeSpanString(s.savedAtMs)}, within ${s.accuracyM.toInt()} m",
                color = RaidColors.Text,
                fontSize = 16.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            map.Map(
                MapContent(markers = listOf(s.position)),
                Modifier.padding(top = 16.dp).fillMaxWidth().height(280.dp).clip(RoundedCornerShape(16.dp)),
            )
            Button(
                onClick = {
                    val url =
                        "https://www.google.com/maps/dir/?api=1&travelmode=walking" +
                            "&destination=${s.position.lat},${s.position.lng}"
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                },
                colors = buttons,
                modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp),
            ) { Text("Walk there") }
        }
        Button(
            onClick = {
                val location = FusedLocationSource(context)
                if (!location.hasPermission()) {
                    message = "Allow location in Settings to save the spot."
                    return@Button
                }
                message = "Getting your location…"
                scope.launch {
                    val fix = withTimeoutOrNull(20_000) { location.fixes(SamplingProfile.Ride).firstOrNull() }
                    message =
                        if (fix == null) {
                            "No GPS fix. Try again in the open."
                        } else {
                            data.saveParking(fix.position, fix.accuracyM, fix.atMs)
                            null
                        }
                }
            },
            colors = buttons,
            modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp),
        ) { Text("Park here") }
        message?.let {
            Text(it, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
