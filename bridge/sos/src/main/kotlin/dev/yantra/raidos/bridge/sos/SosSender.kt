package dev.yantra.raidos.bridge.sos

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.util.Log
import dev.yantra.raidos.core.location.FusedLocationSource
import dev.yantra.raidos.core.model.LatLng
import dev.yantra.raidos.data.repo.DataLayer
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val ACTION_SENT = "dev.yantra.raidos.SOS_SENT"
private const val SEND_TIMEOUT_MS = 30_000L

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
 * What the SOS screen shows once sending is over.
 *
 * Args:
 *     sent: Messages the network accepted.
 *     total: Contacts tried.
 *     withLocation: Whether the text carried a location.
 */
fun sosResult(sent: Int, total: Int, withLocation: Boolean): String {
    val head = when {
        sent == total && total == 1 -> "Sent to your emergency contact."
        sent == total -> "Sent to all $total contacts."
        sent == 0 -> "Could not send. Check that your SIM can send SMS and has balance."
        else -> "Sent to $sent of $total contacts. Check your SIM for the rest."
    }
    return if (withLocation || sent == 0) head else "$head Location was not available."
}

/**
 * Sends the SOS text from an app-wide scope, so leaving the SOS screen never cancels it, and
 * reports what the network actually accepted.
 */
object SosSender {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _status = MutableStateFlow<String?>(null)

    /** Null before sending, "Sending…" while sending, then the result. */
    val status: StateFlow<String?> = _status

    /** Clears the last result when a new SOS screen opens. */
    fun reset() {
        if (_status.value != SENDING) _status.value = null
    }

    /**
     * Sends the SOS to every emergency contact.
     *
     * Args:
     *     context: Any context; the application context is kept.
     *     position: The freshest fix from the countdown, or null to fall back to the last known one.
     */
    fun send(context: Context, position: LatLng?) {
        if (_status.value != null) return
        val app = context.applicationContext
        _status.value = SENDING
        scope.launch {
            val phones = DataLayer(app).emergencyPhones()
            _status.value = when {
                phones.isEmpty() -> "No emergency contacts are set. Add them in RaidOS Settings."

                listOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)
                    .any { app.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED } ->
                    "RaidOS is not allowed to send SMS. Allow SMS and Phone for RaidOS in Android settings."

                else -> {
                    val where = position ?: FusedLocationSource(app).lastFix()?.position
                    lastError = null
                    val sent = sendAll(app, phones, sosMessage(where))
                    sosResult(sent, phones.size, where != null) + (lastError?.let { " (code $it)" } ?: "")
                }
            }
        }
    }

    private suspend fun sendAll(context: Context, phones: List<String>, body: String): Int {
        val sms = context.getSystemService(SmsManager::class.java)
        val results = Channel<Int>(phones.size)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                // errorCode is the radio's own reason; SmsManager fills it in only on a mutable intent.
                Log.w(TAG, "SOS sms result=$resultCode errorCode=${i.getIntExtra("errorCode", -1)}")
                results.trySend(resultCode)
            }
        }
        context.registerReceiver(receiver, IntentFilter(ACTION_SENT), Context.RECEIVER_NOT_EXPORTED)
        var sent = 0
        try {
            phones.forEachIndexed { n, phone ->
                val confirm = PendingIntent.getBroadcast(
                    context,
                    n,
                    Intent(ACTION_SENT).setPackage(context.packageName),
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT,
                )
                runCatching { sms.sendTextMessage(phone, null, body, confirm, null) }
                    .onFailure {
                        Log.w(TAG, "SOS sms threw", it)
                        results.trySend(SmsManager.RESULT_ERROR_GENERIC_FAILURE)
                    }
            }
            withTimeoutOrNull(SEND_TIMEOUT_MS) {
                repeat(phones.size) {
                    val code = results.receive()
                    if (code == Activity.RESULT_OK) sent++ else lastError = code
                }
            } ?: Log.w(TAG, "SOS sms: no result within ${SEND_TIMEOUT_MS / 1000} s")
        } finally {
            context.unregisterReceiver(receiver)
        }
        return sent
    }

    private const val SENDING = "Sending…"
    private const val TAG = "RaidOS"

    /** The last failure code from the radio, shown with a failed result. */
    var lastError: Int? = null
        private set
}
