package dev.yantra.raidos.feature.ride

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yantra.raidos.bridge.sos.SosActivity
import dev.yantra.raidos.core.designsystem.RaidColors

/**
 * Ride screen. For now: links to the parking spot and the SOS button; the map and stats come with
 * the full design.
 *
 * Args:
 *     onParking: Opens "Where did I park".
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RideScreen(onParking: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("Ride", color = RaidColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            "Landing with stats and search, and the live ride map.",
            color = RaidColors.TextMuted,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
        Button(
            onClick = onParking,
            colors = ButtonDefaults.buttonColors(
                containerColor = RaidColors.Accent,
                contentColor = RaidColors.OnAccent,
            ),
            modifier = Modifier.padding(top = 24.dp).heightIn(min = 48.dp),
        ) { Text("Where did I park") }
        // Hold, not tap, so a glove brushing the screen never starts an SOS.
        Box(
            Modifier
                .padding(top = 24.dp)
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .background(RaidColors.Sos, RoundedCornerShape(16.dp))
                .combinedClickable(onClickLabel = null, onLongClickLabel = "Start SOS", onClick = {
                }, onLongClick = { SosActivity.start(context) }),
            contentAlignment = Alignment.Center,
        ) { Text("Hold for SOS", color = RaidColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}
