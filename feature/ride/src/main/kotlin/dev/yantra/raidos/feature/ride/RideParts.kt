package dev.yantra.raidos.feature.ride

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yantra.raidos.bike.link.Intercom
import dev.yantra.raidos.bridge.sos.SosActivity
import dev.yantra.raidos.core.designsystem.DisplayText
import dev.yantra.raidos.core.designsystem.IconTile
import dev.yantra.raidos.core.designsystem.MonoLabel
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.location.Fix
import dev.yantra.raidos.core.location.FusedLocationSource
import dev.yantra.raidos.core.location.SamplingProfile
import dev.yantra.raidos.data.repo.RideOnMap
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Duration.Companion.milliseconds

/** The phone's position while the screen is shown; null without permission or before the first fix. */
@Composable
internal fun rememberFix(profile: SamplingProfile = SamplingProfile.Idle): Fix? {
    val context = LocalContext.current
    val source = remember { FusedLocationSource(context) }
    val fix by produceState<Fix?>(null, source) {
        if (source.hasPermission()) source.fixes(profile).collect { value = it }
    }
    return fix
}

/**
 * Starts two-wheeler navigation in the Google Maps app, which RaidOS reads turn by turn.
 *
 * Args:
 *     query: Place name or address as the rider typed or said it.
 */
internal fun navigateTo(context: Context, query: String) {
    val q = Uri.encode(query.trim())
    val maps = Intent(Intent.ACTION_VIEW, "google.navigation:q=$q&mode=l".toUri()).setPackage(MAPS)
    try {
        context.startActivity(maps)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Intent.ACTION_VIEW, "geo:0,0?q=$q".toUri()))
    }
}

private const val MAPS = "com.google.android.apps.maps"

internal fun kmText(m: Double) = String.format(java.util.Locale.ROOT, "%.1f", m / 1000)

internal fun durationText(ms: Long): String = ms.milliseconds.toComponents { h, m, _, _ ->
    if (h > 0) "$h h $m min" else "$m min"
}

/** Card for the latest finished ride. */
@Composable
internal fun LastRideCard(ride: RideOnMap?, onClick: () -> Unit) {
    val locale = LocalLocale.current.platformLocale
    val fmt =
        remember(locale) {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)
        }
    RaidCard(onClick = if (ride != null) onClick else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(RaidIcons.History, RaidColors.Accent)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                MonoLabel("Last ride")
                if (ride == null) {
                    Text("No rides yet. Start the bike to record one.", color = RaidColors.TextMuted, fontSize = 14.sp)
                } else {
                    val t = ride.trip
                    DisplayText("${kmText(t.distanceM)} km", size = 20.sp, modifier = Modifier.padding(top = 2.dp))
                    Text(
                        Instant.ofEpochMilli(t.startMs).atZone(ZoneId.systemDefault()).format(fmt) + " · " +
                            durationText((t.endMs ?: t.startMs) - t.startMs) + " · top ${t.topSpeedKmh.toInt()} km/h",
                        color = RaidColors.TextMuted,
                        fontSize = 12.sp,
                    )
                }
            }
            if (ride != null) Icon(RaidIcons.Chevron, contentDescription = null, tint = RaidColors.TextMuted)
        }
    }
}

/** Eco or Power, as a filled pill with its icon; "Mode –" until the bike reports one. */
@Composable
internal fun ModePill(rideMode: Int?) {
    val (label, icon, color) = modeLook(rideMode)
    Row(
        Modifier.background(color, RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = RaidColors.Ground, modifier = Modifier.size(16.dp)) }
        Text(
            label,
            color = RaidColors.Ground,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.padding(start = if (icon != null) 6.dp else 0.dp),
        )
    }
}

@Composable
internal fun modeLook(rideMode: Int?) = when (rideMode) {
    0 -> Triple("Eco", RaidIcons.Leaf, RaidColors.Connected)
    1 -> Triple("Power", RaidIcons.Bolt, RaidColors.Warn)
    else -> Triple("Mode –", null, RaidColors.TextMuted)
}

/** Long-press SOS bar: hold, not tap, so a glove brushing the screen never starts an SOS. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HoldForSos(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(RaidColors.Sos, RoundedCornerShape(16.dp))
            .combinedClickable(onLongClickLabel = "Start SOS", onClick = {
            }, onLongClick = { SosActivity.start(context) }),
        contentAlignment = Alignment.Center,
    ) { Text("Hold for SOS", color = RaidColors.OnSos, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}

/** Small status dot with a label, for the link state. */
@Composable
internal fun StatusDot(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, RoundedCornerShape(4.dp)))
        MonoLabel(text, Modifier.padding(start = 6.dp), color = color)
    }
}

/** Helmet intercom status: on, off, or not picked yet in Settings. */
@Composable
internal fun HelmetDot(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val chosen = remember { Intercom.chosen(context) != null }
    val on by remember { Intercom.connected(context) }.collectAsStateWithLifecycle(false)
    Box(modifier) {
        when {
            !chosen -> StatusDot("No helmet", RaidColors.TextMuted)
            on -> StatusDot("Helmet on", RaidColors.Connected)
            else -> StatusDot("Helmet off", RaidColors.TextMuted)
        }
    }
}

/** The bike's data, observed with lifecycle; shared by Home and Ride. */
@Composable
internal fun liveBike() = dev.yantra.raidos.bike.link.BikeLive.bike.collectAsStateWithLifecycle().value
