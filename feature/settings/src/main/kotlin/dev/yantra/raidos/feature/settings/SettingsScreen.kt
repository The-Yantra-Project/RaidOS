package dev.yantra.raidos.feature.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.text.format.DateUtils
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.bike.link.BikeLive
import dev.yantra.raidos.bike.link.BikePairing
import dev.yantra.raidos.bike.link.ClusterTest
import dev.yantra.raidos.bike.link.Intercom
import dev.yantra.raidos.bike.link.LinkState
import dev.yantra.raidos.bridge.dnd.RideDnd
import dev.yantra.raidos.bridge.notifications.NotificationBridge
import dev.yantra.raidos.bridge.sos.EmergencyContactsCard
import dev.yantra.raidos.core.designsystem.Appearance
import dev.yantra.raidos.core.designsystem.AppearancePrefs
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.IconTile
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.designsystem.Segmented
import dev.yantra.raidos.core.map.GoogleCloudKeys
import dev.yantra.raidos.core.map.NavProviderId
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.data.repo.DriveSync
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
 *     navChoice: The navigation provider in use.
 *     navStatus: Why that provider is not ready, if it is not.
 *     onNavChoice: Switches navigation provider.
 *     onKeysSaved: Called after the Google Cloud keys change.
 */
@Composable
fun SettingsScreen(
    data: DataLayer,
    onBikePaired: () -> Unit,
    onEditBike: () -> Unit,
    onPickIntercom: () -> Unit,
    navChoice: NavProviderId,
    navStatus: String?,
    onNavChoice: (NavProviderId) -> Unit,
    onKeysSaved: () -> Unit,
    modifier: Modifier = Modifier,
    googleNav: Boolean = true,
) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(BikePairing.address(context)) }
    var message by remember { mutableStateOf<String?>(null) }
    var notificationsOn by remember { mutableStateOf(NotificationBridge.isEnabled(context)) }
    var dndAccess by remember { mutableStateOf(RideDnd.hasAccess(context)) }
    var dndAuto by remember { mutableStateOf(RideDnd.auto(context)) }
    var locationAlways by remember { mutableStateOf(granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)) }
    // Android grants "all the time" only after "while using", so each tap asks for the next step.
    val askLocation =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            locationAlways = granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    val scope = rememberCoroutineScope()
    val name by remember { data.garage.bikeName }.collectAsStateWithLifecycle("Raider")
    val registration by remember { data.garage.registration }.collectAsStateWithLifecycle(null)
    var intercom by remember { mutableStateOf(Intercom.chosen(context)) }
    LifecycleResumeEffect(Unit) {
        // Re-check after returning from system settings.
        notificationsOn = NotificationBridge.isEnabled(context)
        dndAccess = RideDnd.hasAccess(context)
        locationAlways = granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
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

        MonoLabel("Navigation", Modifier.padding(top = 8.dp), icon = RaidIcons.Nav)
        // The free APK has no Google in-app navigation, so it offers two choices.
        val providers =
            listOfNotNull(
                NavProviderId.GoogleMapsApp,
                NavProviderId.GoogleInApp.takeIf {
                    googleNav
                },
                NavProviderId.Osm,
            )
        Segmented(
            providers.map {
                when (it) {
                    NavProviderId.GoogleMapsApp -> "Maps app"
                    NavProviderId.GoogleInApp -> "Google"
                    NavProviderId.Osm -> "OSM"
                }
            },
            providers.indexOf(navChoice).coerceAtLeast(0),
            onSelect = { onNavChoice(providers[it]) },
        )
        Text(
            navStatus ?: when (navChoice) {
                NavProviderId.GoogleInApp -> "Google's map and turn-by-turn run inside RaidOS"
                NavProviderId.Osm -> "OpenStreetMap search and bike routes, with RaidOS's own turn-by-turn"
                NavProviderId.GoogleMapsApp -> "Routes open in Google Maps; RaidOS reads its directions"
            },
            color = if (navStatus != null) RaidColors.Warn else RaidColors.TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        if (BikeLive.bike.collectAsStateWithLifecycle().value.link == LinkState.Ready) {
            MonoLabel("Cluster test", Modifier.padding(top = 8.dp))
            ClusterTestCard()
        }

        if (DriveSync.available) {
            MonoLabel("Backup and sync", Modifier.padding(top = 8.dp))
            DriveSyncCard()
        }

        if (googleNav || DriveSync.available) {
            MonoLabel("Google Cloud", Modifier.padding(top = 8.dp))
            GoogleCloudCard(onKeysSaved)
        }

        MonoLabel("Riding", Modifier.padding(top = 8.dp))
        RaidCard(padding = 0.dp) {
            SettingRow(
                RaidIcons.Pin,
                "Location all the time",
                if (locationAlways) {
                    "Rides get a route even with the app closed"
                } else {
                    "Needed for a route when the bike starts with the app closed"
                },
            ) {
                if (!locationAlways) {
                    TextButton(onClick = {
                        askLocation.launch(
                            if (granted(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
                                Manifest.permission.ACCESS_BACKGROUND_LOCATION
                            } else {
                                Manifest.permission.ACCESS_FINE_LOCATION
                            },
                        )
                    }) { Text("Allow") }
                }
            }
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
        EmergencyContactsCard(data)
        Spacer(Modifier.height(110.dp))
    }
}

/** Maps API key and OAuth client ID, typed in so a build needs no local.properties. */
// Expected pictures for our arrow table, PROTOCOL.md section 3.5.
private val ARROWS = listOf(
    0 to "left", 1 to "sharp left", 2 to "slight left", 3 to "right", 4 to "sharp right",
    5 to "slight right", 6 to "U-turn left", 7 to "straight", 8 to "arrive", 15 to "keep left",
    16 to "keep right", 41 to "U-turn right", 66 to "roundabout, exit left",
    68 to "roundabout, exit straight", 70 to "roundabout, exit right", 72 to "rerouting",
)

/** Sends fixed turns to the cluster, so the rider can see which layout and arrows it reads. */
@Composable
private fun ClusterTestCard() {
    val running by ClusterTest.frames.collectAsStateWithLifecycle()
    var test by remember { mutableStateOf("") }
    var arrow by remember { mutableStateOf(0) }
    DisposableEffect(Unit) { onDispose { ClusterTest.frames.value = null } }
    fun run(name: String, frames: List<ByteArray>) {
        test = name
        ClusterTest.frames.value = frames
    }
    RaidCard(padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Each test should show 250 m, 12 min and 4.5 km. Stop any route first.",
                color = RaidColors.TextMuted,
                fontSize = 13.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { run("Ours: left", ClusterTest.ours()) }) { Text("Ours") }
                OutlinedButton(onClick = { run("TVS: left", ClusterTest.tvs()) }) { Text("TVS") }
                TextButton(onClick = { ClusterTest.frames.value = null }) { Text("Stop") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    arrow = (arrow - 1).mod(ARROWS.size)
                    run("Arrow", ClusterTest.ours(ARROWS[arrow].first))
                }) { Text("Prev") }
                Text(
                    "Code ${ARROWS[arrow].first}: ${ARROWS[arrow].second}",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = {
                    arrow = (arrow + 1).mod(ARROWS.size)
                    run("Arrow", ClusterTest.ours(ARROWS[arrow].first))
                }) { Text("Next") }
            }
            Text(
                if (running == null) "Not sending" else "Sending: $test",
                color = if (running == null) RaidColors.TextMuted else RaidColors.Connected,
                fontSize = 12.sp,
            )
        }
    }
}

/** Google Drive sync: on and off, last run, and whether ride files wait for Wi-Fi. */
@Composable
private fun DriveSyncCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by remember { DriveSync.status(context) }.collectAsStateWithLifecycle(null)
    var error by remember { mutableStateOf<String?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        error = DriveSync.turnOnResult(context, r.data)
    }
    val s = status ?: return
    val detail = when {
        error != null -> error!!
        !s.on -> "Off. Rides and garage stay on this phone."
        s.problem != null -> s.problem!!
        s.lastOkMs != null -> "Synced " + DateUtils.getRelativeTimeSpanString(s.lastOkMs!!)
        else -> "Waiting for the first sync"
    }
    RaidCard(padding = 0.dp) {
        SettingRow(RaidIcons.Cloud, "Google Drive", detail) {
            if (s.on) {
                TextButton(onClick = { DriveSync.turnOff(context) }) { Text("Turn off") }
            } else {
                TextButton(onClick = {
                    error = null
                    scope.launch {
                        try {
                            DriveSync.turnOn(context)?.let { consent.launch(IntentSenderRequest.Builder(it).build()) }
                        } catch (e: Exception) {
                            error = "Could not reach Google: ${e.message}"
                        }
                    }
                }) { Text("Turn on") }
            }
        }
        if (s.on) {
            SettingRow(
                RaidIcons.Download,
                "Ride files on Wi-Fi only",
                "GPS and bike data for each ride",
            ) {
                Switch(checked = s.rideFilesOnWifiOnly, onCheckedChange = {
                    DriveSync.setRideFilesOnWifiOnly(context, it)
                })
            }
            TextButton(onClick = {
                DriveSync.request(context, now = true)
            }, Modifier.padding(start = 8.dp)) { Text("Sync now") }
        }
    }
}

@Composable
private fun GoogleCloudCard(onSaved: () -> Unit) {
    val context = LocalContext.current
    // Plain remember: rememberSaveable would copy the key into the saved-state bundle.
    var mapsKey by remember { mutableStateOf(GoogleCloudKeys.mapsApiKey(context).orEmpty()) }
    var clientId by remember { mutableStateOf(GoogleCloudKeys.oauthClientId(context).orEmpty()) }
    var saved by remember { mutableStateOf(false) }
    val secret = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)
    RaidCard(padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = mapsKey,
                onValueChange = {
                    mapsKey = it
                    saved = false
                },
                label = { Text("Maps API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = secret,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = clientId,
                onValueChange = {
                    clientId = it
                    saved = false
                },
                label = { Text("OAuth client ID (Drive sync)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Kept on this phone only. A changed Maps key reaches navigation after RaidOS restarts.",
                color = RaidColors.TextMuted,
                fontSize = 12.sp,
            )
            TextButton(onClick = {
                GoogleCloudKeys.set(context, mapsKey, clientId)
                saved = true
                onSaved()
            }) { Text(if (saved) "Saved" else "Save") }
        }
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

private fun granted(context: Context, permission: String) =
    context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
