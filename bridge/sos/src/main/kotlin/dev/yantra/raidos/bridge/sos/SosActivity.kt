package dev.yantra.raidos.bridge.sos

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yantra.raidos.core.designsystem.AppearancePrefs
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidFonts
import dev.yantra.raidos.core.designsystem.RaidOsTheme
import dev.yantra.raidos.core.designsystem.isDark
import dev.yantra.raidos.core.location.Fix
import dev.yantra.raidos.core.location.FusedLocationSource
import dev.yantra.raidos.core.location.SamplingProfile
import dev.yantra.raidos.data.repo.DataLayer
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay

private const val COUNTDOWN_S = 10

/**
 * Full-screen SOS: a 10-second countdown the rider can cancel or skip, then an SMS with the current
 * location to every emergency contact. Shows over the lock screen.
 */
class SosActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        SosSender.reset()
        setContent {
            val appearance by AppearancePrefs.state()
            RaidOsTheme(isDark(appearance)) { SosScreen(onClose = ::finish) }
        }
    }

    companion object {
        /**
         * Opens the SOS countdown.
         *
         * Args:
         *     context: Any context.
         */
        fun start(context: Context) =
            context.startActivity(Intent(context, SosActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun SosScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val location = remember { FusedLocationSource(context) }
    var seconds by rememberSaveable { mutableIntStateOf(COUNTDOWN_S) }
    var located by remember { mutableStateOf(location.hasPermission()) }
    var fix by remember { mutableStateOf<Fix?>(null) }
    val status by SosSender.status.collectAsState()
    val contacts by produceState(-1) { value = DataLayer(context).emergencyPhones().size }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        located = location.hasPermission()
    }
    val send = { SosSender.send(context, fix?.position) }

    LaunchedEffect(Unit) {
        val missing = listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_PHONE_STATE,
        ).filter { context.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ask.launch(missing.toTypedArray())
    }
    LaunchedEffect(located) {
        if (located) location.fixes(SamplingProfile.Ride).collect { fix = it }
    }
    LaunchedEffect(Unit) {
        while (seconds > 0 && SosSender.status.value == null) {
            delay(1_000)
            seconds--
        }
        send()
    }

    val onSos = RaidColors.OnSos
    Box(Modifier.fillMaxSize().background(RaidColors.Sos)) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("SOS", fontFamily = RaidFonts.Mono, fontSize = 14.sp, letterSpacing = 4.sp, color = onSos)
            Spacer(Modifier.height(72.dp))
            Text(
                if (status == null) "Sending alert in" else "Alert",
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = onSos,
            )
            Box(
                Modifier.padding(top = 20.dp).size(220.dp).border(6.dp, onSos, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                DisplayText(
                    if (status ==
                        null
                    ) {
                        "$seconds"
                    } else {
                        "SOS"
                    },
                    size = if (status == null) 110.sp else 56.sp,
                    color = onSos,
                )
            }
            Text(
                status ?: when (contacts) {
                    -1 -> " "
                    0 -> "No emergency contacts are set. Add them in RaidOS Settings."
                    1 -> "An SMS with your live location goes to your emergency contact."
                    else -> "An SMS with your live location goes to $contacts emergency contacts."
                },
                fontSize = 16.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center,
                color = onSos,
                modifier = Modifier.padding(top = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                fix?.let(::coordinates) ?: if (located) "Finding your location…" else "Location is off",
                fontFamily = RaidFonts.Mono,
                fontSize = 13.sp,
                color = onSos,
                modifier = Modifier.padding(top = 12.dp),
            )
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onClose,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RaidColors.Surface,
                        contentColor = RaidColors.Text,
                    ),
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) {
                    Text(
                        if (status ==
                            null
                        ) {
                            "Cancel SOS"
                        } else {
                            "Close"
                        },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (status == null) {
                    OutlinedButton(
                        onClick = send,
                        shape = CircleShape,
                        border = BorderStroke(2.dp, onSos),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = onSos),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Send now", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

private fun coordinates(f: Fix): String = String.format(
    Locale.ROOT,
    "%.4f° %s, %.4f° %s · ±%d m",
    abs(f.position.lat),
    if (f.position.lat >= 0) "N" else "S",
    abs(f.position.lng),
    if (f.position.lng >= 0) "E" else "W",
    f.accuracyM.toInt().coerceAtMost(9_999),
)
