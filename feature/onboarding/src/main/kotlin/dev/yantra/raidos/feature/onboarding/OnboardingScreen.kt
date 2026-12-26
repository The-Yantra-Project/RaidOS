package dev.yantra.raidos.feature.onboarding

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.yantra.raidos.bike.link.BikePairing
import dev.yantra.raidos.bike.link.Intercom
import dev.yantra.raidos.bridge.dnd.RideDnd
import dev.yantra.raidos.bridge.notifications.NotificationBridge
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.IconTile
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.designsystem.Segmented
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.data.repo.DataLayer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Whether first-run setup has been finished; setup shows on launch until it has. */
object Setup {
    private const val PREFS = "setup"
    private const val KEY_DONE = "done"
    private const val KEY_STEP = "step"

    fun done(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DONE, false)

    internal fun step(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_STEP, 1)

    internal fun reached(context: Context, step: Int) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt(KEY_STEP, step) }

    internal fun markDone(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_DONE, true) }
}

private const val STEPS = 5

/**
 * First-run setup in five steps: pair the bike, the bike's details, the intercom, permissions,
 * and emergency contacts. Every step can be skipped and done later in Settings.
 *
 * Args:
 *     data: Storage.
 *     onBikePaired: Called after pairing, to connect.
 *     onDone: Called when the rider finishes.
 *     onlyStep: Shows just this step (2 bike details, 3 intercom), for editing from Settings.
 */
@Composable
fun OnboardingScreen(
    data: DataLayer,
    onBikePaired: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onlyStep: Int? = null,
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(onlyStep ?: Setup.step(context)) }
    // A plain holder, not state: steps set it while composing, and that must not recompose.
    val save = remember { SaveSlot() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(step) { if (onlyStep == null) Setup.reached(context, step) }
    val finish = {
        if (!(onlyStep != null)) Setup.markDone(context)
        onDone()
    }
    val next: () -> Unit = {
        scope.launch {
            save.action()
            save.action = {}
            if ((onlyStep != null) || step == STEPS) finish() else step++
        }
    }

    Column(modifier.fillMaxSize().background(RaidColors.Ground).padding(horizontal = 20.dp)) {
        if (!(onlyStep != null)) {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(STEPS) { i ->
                    Box(
                        Modifier.weight(1f).height(4.dp)
                            .background(
                                if (i <
                                    step
                                ) {
                                    RaidColors.Accent
                                } else {
                                    RaidColors.Outline
                                },
                                RoundedCornerShape(2.dp),
                            ),
                    )
                }
            }
            MonoLabel("Setup · step $step of $STEPS", Modifier.padding(top = 12.dp))
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                1 -> PairStep(onBikePaired)
                2 -> BikeStep(data, save)
                3 -> IntercomStep()
                4 -> PermissionsStep()
                else -> ContactsStep(data, save)
            }
        }
        Row(
            Modifier.navigationBarsPadding().padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if ((onlyStep != null)) {
                TextButton(onClick = onDone) { Text("Cancel") }
            } else if (step > 1) {
                TextButton(onClick = {
                    save.action = {}
                    step--
                }) { Text("Back") }
            }
            Box(Modifier.weight(1f))
            if (!(onlyStep != null) && step < STEPS) {
                TextButton(onClick = {
                    save.action = {}
                    step++
                }) { Text("Skip") }
            }
            Button(
                onClick = next,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RaidColors.Accent,
                    contentColor = RaidColors.OnAccent,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    if ((onlyStep != null)) {
                        "Save"
                    } else if (step == STEPS) {
                        "Done"
                    } else {
                        "Next"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private class SaveSlot {
    var action: suspend () -> Unit = {}
}

@Composable
private fun StepTitle(title: String, text: String) {
    DisplayText(title, size = 26.sp)
    Text(text, color = RaidColors.TextMuted, fontSize = 15.sp)
}

private val LOCATION_PERMISSIONS =
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private val pairPermissions = arrayOf(
    Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.POST_NOTIFICATIONS,
)

@Composable
private fun ColumnScope.PairStep(onBikePaired: () -> Unit) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(BikePairing.address(context)) }
    var message by remember { mutableStateOf<String?>(null) }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }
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
    StepTitle(
        "Pair your bike",
        "Turn the ignition on and keep the phone next to the bike. RaidOS connects to it on every ride.",
    )
    RaidCard(hero = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(RaidIcons.Bike, if (address != null) RaidColors.Connected else RaidColors.Accent)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                MonoLabel(
                    if (address !=
                        null
                    ) {
                        "Paired"
                    } else {
                        "Not paired"
                    },
                    color = if (address !=
                        null
                    ) {
                        RaidColors.Connected
                    } else {
                        RaidColors.TextMuted
                    },
                )
                Text(address ?: "TVS SmartXonnect", color = RaidColors.Text, fontSize = 15.sp)
            }
        }
        OutlinedButton(onClick = {
            permissions.launch(pairPermissions)
        }, modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp)) {
            Text(if (address == null) "Find my bike" else "Pair again")
        }
    }
    message?.let { Text(it, color = RaidColors.Warn, fontSize = 14.sp) }
}

@Composable
private fun BikeStep(data: DataLayer, save: SaveSlot) {
    val context = LocalContext.current
    val garage = data.garage
    var name by rememberSaveable { mutableStateOf("") }
    var registration by rememberSaveable { mutableStateOf("") }
    var odometer by rememberSaveable { mutableStateOf("") }
    var boughtOn by remember { mutableStateOf<LocalDate?>(null) }
    var lastService by rememberSaveable { mutableIntStateOf(0) }
    var serviceKm by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        name = garage.bikeName.first()
        registration = garage.registration.first().orEmpty()
        boughtOn = garage.soldOn.first()
        odometer = garage.odometerKm.first().takeIf { it > 0 }?.toInt()?.toString().orEmpty()
    }
    save.action = {
        garage.setProfile(name, registration)
        boughtOn?.let(garage::setSoldOn)
        odometer.toDoubleOrNull()?.let { if (garage.bikeOdometerKm() == null) garage.setBikeOdometerKm(it) }
        val km = serviceKm.toDoubleOrNull()
        if (lastService > 0 && km != null) {
            // shortcut: the visit is dated today since setup does not ask its date; date-based dues
            // count from now until the next real visit is logged.
            garage.addService(
                ServiceKind.Scheduled,
                km,
                0,
                System.currentTimeMillis(),
                null,
                "Service $lastService, entered at setup",
            )
        }
    }
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    StepTitle("Your bike", "Name it, and tell RaidOS where it stands today so service reminders are right.")
    Field("Name", name, { name = it })
    Field("Registration number", registration, { registration = it })
    Field("Odometer now (km)", odometer, { odometer = it.filter(Char::isDigit) }, KeyboardType.Number)
    OutlinedButton(
        onClick = {
            val d = boughtOn ?: LocalDate.now()
            DatePickerDialog(
                context,
                { _, y, m, day -> boughtOn = LocalDate.of(y, m + 1, day) },
                d.year,
                d.monthValue - 1,
                d.dayOfMonth,
            )
                .show()
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Icon(RaidIcons.Calendar, contentDescription = null, modifier = Modifier.size(18.dp))
        Text("  Bought on: " + (boughtOn?.format(dateFormat) ?: "set date"))
    }
    MonoLabel("Last service done", Modifier.padding(top = 4.dp))
    Segmented(listOf("None", "1", "2", "3", "4", "5+"), lastService, { lastService = it })
    if (lastService >
        0
    ) {
        Field("Odometer at that service (km)", serviceKm, {
            serviceKm = it.filter(Char::isDigit)
        }, KeyboardType.Number)
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, type: KeyboardType = KeyboardType.Text) =
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = Modifier.fillMaxWidth(),
    )

@Composable
private fun IntercomStep() {
    val context = LocalContext.current
    var canList by remember { mutableStateOf(Intercom.canList(context)) }
    var chosen by remember { mutableStateOf(Intercom.chosen(context)?.address) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canList = it }
    val devices = remember(canList) { Intercom.paired(context) }
    StepTitle(
        "Pick your intercom",
        "Choose the helmet intercom from the phone's paired devices. Android keeps it connected; RaidOS shows its status.",
    )
    if (!canList) {
        OutlinedButton(onClick = {
            ask.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Allow Nearby devices")
        }
    } else if (devices.isEmpty()) {
        Text(
            "No paired devices. Pair the intercom in Android's Bluetooth settings first.",
            color = RaidColors.TextMuted,
        )
    }
    devices.forEach { d ->
        RaidCard(padding = 4.dp) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(chosen == d.address, role = Role.RadioButton) {
                    Intercom.choose(context, d)
                    chosen = d.address
                }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(RaidIcons.Headset, contentDescription = null, tint = RaidColors.Accent)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(d.name, color = RaidColors.Text, fontSize = 15.sp)
                    Text(d.address, color = RaidColors.TextMuted, fontSize = 12.sp)
                }
                RadioButton(selected = chosen == d.address, onClick = null)
            }
        }
    }
}

private fun granted(context: Context, permission: String) =
    context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun PermissionsStep() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val askLocation =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    StepTitle("Permissions", "Each one has a single job. You can change them later in Android's settings.")
    key(tick) {
        PermissionRow(
            RaidIcons.Pin,
            "Location",
            "Records your route and saves where you parked.",
            granted(context, Manifest.permission.ACCESS_FINE_LOCATION),
        ) {
            askLocation.launch(LOCATION_PERMISSIONS)
        }
        PermissionRow(
            RaidIcons.Bike,
            "Nearby devices",
            "Connects to the bike and lists the intercom.",
            granted(context, Manifest.permission.BLUETOOTH_CONNECT),
        ) {
            ask.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
        PermissionRow(
            RaidIcons.Bell,
            "Notifications",
            "Shows the ride notification and garage reminders.",
            granted(context, Manifest.permission.POST_NOTIFICATIONS),
        ) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        PermissionRow(
            RaidIcons.Nav,
            "Notification access",
            "Reads Google Maps turns and calls for the cluster.",
            NotificationBridge.isEnabled(context),
        ) {
            context.startActivity(NotificationBridge.accessSettings(context))
        }
        PermissionRow(
            RaidIcons.Dnd,
            "Do Not Disturb access",
            "Silences the phone while you ride; starred contacts still ring.",
            RideDnd.hasAccess(context),
        ) {
            context.startActivity(RideDnd.accessSettings())
        }
    }
}

@Composable
private fun PermissionRow(icon: ImageVector, title: String, reason: String, on: Boolean, onAllow: () -> Unit) {
    RaidCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, if (on) RaidColors.Connected else RaidColors.Accent)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, color = RaidColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(reason, color = RaidColors.TextMuted, fontSize = 13.sp)
            }
            if (on) {
                Icon(RaidIcons.Check, contentDescription = "Allowed", tint = RaidColors.Connected)
            } else {
                TextButton(onClick = onAllow) { Text("Allow") }
            }
        }
    }
}

@Composable
private fun ContactsStep(data: DataLayer, save: SaveSlot) {
    var phones by rememberSaveable { mutableStateOf("") }
    var saved by remember { mutableStateOf("") }
    val sms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(Unit) {
        saved = data.emergencyPhones().joinToString(", ")
        if (phones.isEmpty()) phones = saved
    }
    save.action = {
        // Unchanged numbers are already saved; re-saving would ask for SMS again for nothing.
        if (phones.isNotBlank() && phones != saved) {
            data.setEmergencyPhones(phones.split(','))
            sms.launch(arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE))
        }
    }
    StepTitle(
        "Emergency contacts",
        "Hold SOS and RaidOS texts these numbers your location after a 10 second countdown.",
    )
    OutlinedTextField(
        value = phones,
        onValueChange = { phones = it },
        label = { Text("Phone numbers, separated by commas") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = Modifier.fillMaxWidth(),
    )
    RaidCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(RaidIcons.Cloud, RaidColors.TextMuted)
            Column(Modifier.padding(start = 12.dp)) {
                Text("Google Drive backup", color = RaidColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Coming in a later version. Your data stays on this phone until then.",
                    color = RaidColors.TextMuted,
                    fontSize = 13.sp,
                )
            }
        }
    }
}
