package dev.yantra.raidos.feature.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.yantra.raidos.bike.link.BikePairing
import dev.yantra.raidos.bridge.notifications.NotificationBridge
import dev.yantra.raidos.core.designsystem.RaidColors

private val pairPermissions = arrayOf(
    Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.POST_NOTIFICATIONS,
)

/**
 * Settings screen. For now it pairs the bike and grants notification access; the other sections
 * come with the full design.
 *
 * Args:
 *     onBikePaired: Called after the bike is paired, to connect to it.
 */
@Composable
fun SettingsScreen(onBikePaired: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(BikePairing.address(context)) }
    var message by remember { mutableStateOf<String?>(null) }
    var notificationsOn by remember { mutableStateOf(NotificationBridge.isEnabled(context)) }
    LifecycleResumeEffect(Unit) {
        notificationsOn = NotificationBridge.isEnabled(context) // re-check after returning from system settings
        onPauseOrDispose { }
    }
    val chooser =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted[Manifest.permission.BLUETOOTH_CONNECT] != true) {
                message = "Bluetooth permission is needed to talk to the bike."
                return@rememberLauncherForActivityResult
            }
            BikePairing.pair(
                context,
                onChooser = { chooser.launch(IntentSenderRequest.Builder(it).build()) },
                onPaired = {
                    address = it
                    message = null
                    onBikePaired()
                },
                onFailed = { message = "Pairing failed: $it" },
            )
        }

    Column(
        modifier
            .fillMaxSize()
            .background(RaidColors.Ground)
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text("Settings", color = RaidColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Bike", color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 24.dp))
        Text(
            address?.let { "Paired: $it" } ?: "No bike paired yet",
            color = RaidColors.Text,
            fontSize = 16.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        Button(
            onClick = { permissions.launch(pairPermissions) },
            colors = ButtonDefaults.buttonColors(
                containerColor = RaidColors.Accent,
                contentColor = RaidColors.OnAccent,
            ),
            modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp),
        ) {
            Text(if (address == null) "Pair bike" else "Pair again")
        }
        message?.let {
            Text(it, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Text(
            "Directions and calls",
            color = RaidColors.TextMuted,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            if (notificationsOn) "Google Maps and calls go to the cluster" else "Needs notification access",
            color = RaidColors.Text,
            fontSize = 16.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (!notificationsOn) {
            Button(
                onClick = { context.startActivity(NotificationBridge.accessSettings(context)) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RaidColors.Accent,
                    contentColor = RaidColors.OnAccent,
                ),
                modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp),
            ) {
                Text("Allow notification access")
            }
        }
    }
}
