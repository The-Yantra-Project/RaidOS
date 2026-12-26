package dev.yantra.raidos.feature.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.bike.link.BikePairing
import dev.yantra.raidos.bike.link.Intercom
import dev.yantra.raidos.bridge.dnd.RideDnd
import dev.yantra.raidos.bridge.notifications.NotificationBridge
import dev.yantra.raidos.core.designsystem.Appearance
import dev.yantra.raidos.core.designsystem.AppearancePrefs
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.IconTile
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.designsystem.Segmented
import dev.yantra.raidos.data.repo.DataLayer
import kotlinx.coroutines.launch

private val pairPermissions = arrayOf(
    Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.POST_NOTIFICATIONS,
)

/**
 * Settings: the bike card, appearance, riding (directions, DND), devices and emergency contacts.
 *
 * Args:
 *     data: Storage.
 *     onBikePaired: Called after the bike is paired, to connect to it.
 *     onEditBike: Opens the bike details step of setup.
 *     onPickIntercom: Opens the intercom step of setup.
 */
@Composable
fun SettingsScreen(
    data: DataLayer,
    onBikePaired: () -> Unit,
    onEditBike: () -> Unit,
    onPickIntercom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(BikePairing.address(context)) }
    var message by remember { mutableStateOf<String?>(null) }
    var notificationsOn by remember { mutableStateOf(NotificationBridge.isEnabled(context)) }
    var dndAccess by remember { mutableStateOf(RideDnd.hasAccess(context)) }
    var dndAuto by remember { mutableStateOf(RideDnd.auto(context)) }
    var phones by remember { mutableStateOf("") }
    var contactsNote by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val name by remember { data.garage.bikeName }.collectAsStateWithLifecycle("Raider")
    val registration by remember { data.garage.registration }.collectAsStateWithLifecycle(null)
    var intercom by remember { mutableStateOf(Intercom.chosen(context)) }
    LaunchedEffect(Unit) { phones = data.emergencyPhones().joinToString(", ") }
    val smsPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted.values.any { !it }) {
                contactsNote =
                    "Without SMS and Phone permission SOS cannot text your contacts."
            }
        }
    LifecycleResumeEffect(Unit) {
        // Re-check after returning from system settings.
        notificationsOn = NotificationBridge.isEnabled(context)
        dndAccess = RideDnd.hasAccess(context)
        intercom = Intercom.chosen(context)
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
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DisplayText("Settings", size = 30.sp, modifier = Modifier.padding(top = 16.dp))
        RaidCard(hero = true, padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(RaidIcons.Bike, if (address != null) RaidColors.Connected else RaidColors.Accent, 52.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    DisplayText(name, size = 22.sp)
                    Text(
                        listOfNotNull("TVS Raider 125", registration).joinToString(" · "),
                        color = RaidColors.TextMuted,
                        fontSize = 13.sp,
                    )
                    MonoLabel(
                        if (address != null) "Paired" else "Not paired",
                        Modifier.padding(top = 4.dp),
                        color = if (address != null) RaidColors.Connected else RaidColors.Warn,
                    )
                }
                TextButton(onClick = onEditBike) { Text("Edit") }
            }
            OutlinedButton(
                onClick = { permissions.launch(pairPermissions) },
                modifier = Modifier.padding(top = 10.dp).heightIn(min = 48.dp),
            ) { Text(if (address == null) "Pair bike" else "Pair again") }
            message?.let {
                Text(it, color = RaidColors.Warn, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }

        MonoLabel("Appearance", Modifier.padding(top = 8.dp), icon = RaidIcons.Moon)
        val appearance by AppearancePrefs.state()
        Segmented(
            listOf("Auto", "Light", "Dark"),
            Appearance.entries.indexOf(appearance),
            onSelect = { AppearancePrefs.set(context, Appearance.entries[it]) },
        )

        MonoLabel("Riding", Modifier.padding(top = 8.dp))
        RaidCard(padding = 0.dp) {
            SettingRow(
                RaidIcons.Nav,
                "Directions and calls",
                if (notificationsOn) "Google Maps and calls go to the cluster" else "Needs notification access",
            ) {
                if (!notificationsOn) {
                    TextButton(onClick = {
                        context.startActivity(NotificationBridge.accessSettings(context))
                    }) { Text("Allow") }
                }
            }
            SettingRow(
                RaidIcons.Dnd,
                "Do not disturb while riding",
                if (dndAccess) "Starred contacts still ring" else "Needs Do Not Disturb access",
                Modifier.toggleable(
                    value = dndAuto && dndAccess,
                    enabled = dndAccess,
                    role = Role.Switch,
                    onValueChange = {
                        RideDnd.setAuto(context, it)
                        dndAuto = it
                    },
                ),
            ) {
                if (dndAccess) {
                    Switch(checked = dndAuto, onCheckedChange = null)
                } else {
                    TextButton(onClick = { context.startActivity(RideDnd.accessSettings()) }) { Text("Allow") }
                }
            }
        }

        MonoLabel("Devices", Modifier.padding(top = 8.dp))
        RaidCard(padding = 0.dp) {
            SettingRow(RaidIcons.Headset, "Helmet intercom", intercom?.name ?: "None picked") {
                TextButton(onClick = onPickIntercom) { Text(if (intercom == null) "Pick" else "Change") }
            }
        }

        MonoLabel("Safety", Modifier.padding(top = 8.dp))
        RaidCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(RaidIcons.Phone, RaidColors.Sos)
                Text(
                    "Emergency contacts get your location by text when you hold SOS.",
                    color = RaidColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            OutlinedTextField(
                value = phones,
                onValueChange = { phones = it },
                label = { Text("Phone numbers, separated by commas") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.padding(top = 10.dp).fillMaxWidth(),
            )
            Button(
                onClick = {
                    scope.launch {
                        data.setEmergencyPhones(phones.split(','))
                        phones = data.emergencyPhones().joinToString(", ")
                        contactsNote = "Saved. SOS texts your location to these numbers."
                        smsPermission.launch(
                            arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE),
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RaidColors.Accent,
                    contentColor = RaidColors.OnAccent,
                ),
                modifier = Modifier.padding(top = 10.dp).heightIn(min = 48.dp),
            ) { Text("Save contacts") }
            contactsNote?.let {
                Text(it, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Spacer(Modifier.height(110.dp))
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, RaidColors.Accent, 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = RaidColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = RaidColors.TextMuted, fontSize = 13.sp)
        }
        trailing()
    }
}
