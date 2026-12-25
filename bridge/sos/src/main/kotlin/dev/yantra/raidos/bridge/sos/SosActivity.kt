package dev.yantra.raidos.bridge.sos

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.telephony.SmsManager
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import dev.yantra.raidos.core.location.FusedLocationSource
import dev.yantra.raidos.core.location.SamplingProfile
import dev.yantra.raidos.core.model.LatLng
import dev.yantra.raidos.data.repo.DataLayer
import java.util.Locale
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val COUNTDOWN_S = 10
private const val FIX_TIMEOUT_MS = 30_000L

/**
 * Builds the SOS text.
 *
 * Args:
 *     position: Where the rider is, or null when no fix came in time.
 *
 * Returns:
 *     The SMS body, one part long.
 */
fun sosMessage(position: LatLng?): String = position
    ?.let {
        String.format(
            Locale.ROOT,
            "SOS from RaidOS, I need help. My location: https://maps.google.com/?q=%.6f,%.6f",
            it.lat,
            it.lng,
        )
    }
    ?: "SOS from RaidOS, I need help. My location is not available."

/**
 * Full-screen SOS: a 10-second countdown the rider can cancel, then an SMS with the current
 * location to every emergency contact. Shows over the lock screen.
 */
class SosActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val count = text(120f)
        val status = text(20f).apply { text = "Sending your location to your emergency contacts" }
        val cancel =
            Button(this).apply {
                text = "Cancel SOS"
                textSize = 24f
                isAllCaps = false
                minHeight = 200
                setTextColor(0xFF1A1203.toInt())
                // RaidOS accent pill, matching the app's buttons (core:designsystem RaidColors).
                background = GradientDrawable().apply {
                    setColor(0xFFFFB020.toInt())
                    cornerRadius = 100f
                }
                stateListAnimator = null
                setOnClickListener { finish() }
            }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(0xFFC8322B.toInt())
                setPadding(64, 64, 64, 64)
                addView(count)
                addView(status)
                addView(cancel)
            },
        )
        scope.launch {
            // The fix is fetched during the countdown, so the SMS goes out right after it.
            val fix =
                async {
                    withTimeoutOrNull(FIX_TIMEOUT_MS) {
                        FusedLocationSource(this@SosActivity).fixes(SamplingProfile.Ride).firstOrNull()
                    }
                }
            for (s in COUNTDOWN_S downTo 1) {
                count.text = "$s"
                delay(1_000)
            }
            cancel.isEnabled = false
            count.text = "SOS"
            status.text = "Sending…"
            status.text = send(DataLayer(applicationContext).emergencyPhones(), fix.await()?.position)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun send(phones: List<String>, position: LatLng?): String {
        if (phones.isEmpty()) return "No emergency contacts are set. Add them in RaidOS Settings."
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return "RaidOS is not allowed to send SMS. Allow it in Settings."
        }
        val sms = getSystemService(SmsManager::class.java)
        val body = sosMessage(position)
        val sent =
            phones.count { phone ->
                runCatching { sms.sendTextMessage(phone, null, body, null, null) }.isSuccess
            }
        return "Sent to $sent of ${phones.size} contacts." +
            if (position == null) " Location was not available." else ""
    }

    private fun text(size: Float) = TextView(this).apply {
        textSize = size
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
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
