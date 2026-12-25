package dev.yantra.raidos.feature.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.yantra.raidos.bike.link.BikePairing
import dev.yantra.raidos.bridge.dnd.RideDnd
import dev.yantra.raidos.bridge.notifications.NotificationBridge
import dev.yantra.raidos.core.designsystem.Appearance
import dev.yantra.raidos.core.designsystem.AppearancePrefs
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.designsystem.Segmented
import dev.yantra.raidos.data.repo.DataLayer
import kotlinx.coroutines.launch

private val pairPermissions = arrayOf(
    Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.POST_NOTIFICATIONS,
)

/**
 * Settings screen: bike pairing, notification and DND access, and emergency contacts. The other
 * sections come with the full design.
 *
 * Args:
 *     data: Storage, for emergency contacts.
 *     onBikePaired: Called after the bike is paired, to connect to it.
 */
@Composable
fun SettingsScreen(data: DataLayer, onBikePaired: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(BikePairing.address(context)) }
    var message by remember { mutableStateOf<String?>(null) }
    var notificationsOn by remember { mutableStateOf(NotificationBridge.isEnabled(context)) }
    var dndAccess by remember { mutableStateOf(RideDnd.hasAccess(context)) }
    var dndAuto by remember { mutableStateOf(RideDnd.auto(context)) }
    var phones by remember { mutableStateOf("") }
    var contactsNote by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { phones = data.emergencyPhones().joinToString(", ") }
    val smsPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) contactsNote = "Without SMS permission SOS cannot text your contacts."
        }
    LifecycleResumeEffect(Unit) {
        // Re-check after returning from system settings.
        notificationsOn = NotificationBridge.isEnabled(context)
        dndAccess = RideDnd.hasAccess(context)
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
                onFailed = { message = it },
            )
        }

    Column(
        modifier
            .fillMaxSize()
            .background(RaidColors.Ground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text("Settings", color = RaidColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        val appearance by AppearancePrefs.state()
        MonoLabel("Appearance", Modifier.padding(top = 16.dp), icon = RaidIcons.Moon)
        Segmented(
            listOf("Auto", "Light", "Dark"),
            Appearance.entries.indexOf(appearance),
            onSelect = { AppearancePrefs.set(context, Appearance.entries[it]) },
            modifier = Modifier.padding(top = 8.dp),
        )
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
        Text("Do not disturb", color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 24.dp))
        Row(
            Modifier
                .padding(top = 4.dp)
                .fillMaxWidth()
                .toggleable(
                    value = dndAuto && dndAccess,
                    enabled = dndAccess,
                    role = Role.Switch,
                    onValueChange = {
                        RideDnd.setAuto(context, it)
                        dndAuto = it
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Turn on while riding; starred contacts still ring",
                color = RaidColors.Text,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = dndAuto && dndAccess, enabled = dndAccess, onCheckedChange = null)
        }
        if (!dndAccess) {
            Button(
                onClick = { context.startActivity(RideDnd.accessSettings()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RaidColors.Accent,
                    contentColor = RaidColors.OnAccent,
                ),
                modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp),
            ) {
                Text("Allow Do Not Disturb access")
            }
        }
        Text(
            "Emergency contacts",
            color = RaidColors.TextMuted,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 24.dp),
        )
        OutlinedTextField(
            value = phones,
            onValueChange = { phones = it },
            label = { Text("Phone numbers, separated by commas") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.padding(top = 4.dp).fillMaxWidth(),
        )
        Button(
            onClick = {
                scope.launch {
                    data.setEmergencyPhones(phones.split(','))
                    phones = data.emergencyPhones().joinToString(", ")
                    contactsNote = "Saved. SOS texts your location to these numbers."
                    smsPermission.launch(Manifest.permission.SEND_SMS)
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = RaidColors.Accent,
                contentColor = RaidColors.OnAccent,
            ),
            modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp),
        ) {
            Text("Save contacts")
        }
        contactsNote?.let {
            Text(it, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
