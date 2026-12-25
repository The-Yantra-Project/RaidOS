package dev.yantra.raidos.bridge.notifications

import android.app.Notification
import android.app.NotificationManager
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Text fields of Google Maps' turn-by-turn notification, as posted. */
data class MapsText(val title: String, val text: String, val subText: String, val bigText: String)

/** What the phone's notifications say right now, for the cluster. */
object NotificationBridge {
    internal val mapsState = MutableStateFlow<MapsText?>(null)
    internal val callerState = MutableStateFlow<String?>(null)

    /** Google Maps' navigation notification, or null when Maps is not navigating. */
    val maps: StateFlow<MapsText?> = mapsState.asStateFlow()

    /** Name or number of the caller while the phone rings, else null. */
    val caller: StateFlow<String?> = callerState.asStateFlow()

    /**
     * Whether the user granted RaidOS notification access.
     *
     * Args:
     *     context: Any context.
     */
    fun isEnabled(context: Context): Boolean = context.getSystemService(
        NotificationManager::class.java,
    ).isNotificationListenerAccessGranted(component(context))

    /**
     * Opens the system page where the user grants notification access.
     *
     * Args:
     *     context: Any context.
     *
     * Returns:
     *     An intent for startActivity.
     */
    fun accessSettings(context: Context): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(context).flattenToString())

    private fun component(context: Context) = ComponentName(context, RaidNotificationListener::class.java)
}

private const val MAPS = "com.google.android.apps.maps"

/** Reads Google Maps navigation and incoming-call notifications into [NotificationBridge]. */
class RaidNotificationListener : NotificationListenerService() {
    private var mapsKey: String? = null
    private var callKey: String? = null

    override fun onListenerConnected() {
        activeNotifications?.forEach(::onNotificationPosted)
    }

    override fun onListenerDisconnected() {
        NotificationBridge.mapsState.value = null
        NotificationBridge.callerState.value = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        when {
            sbn.packageName == MAPS && n.flags and Notification.FLAG_ONGOING_EVENT != 0 -> {
                mapsKey = sbn.key
                val e = n.extras
                NotificationBridge.mapsState.value =
                    MapsText(
                        title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                        text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
                        subText = e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty(),
                        bigText = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty(),
                    )
            }

            n.category == Notification.CATEGORY_CALL -> {
                callKey = sbn.key
                NotificationBridge.callerState.value = if (isRinging(n) && passesDnd(sbn)) callerName(n) else null
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key == mapsKey) NotificationBridge.mapsState.value = null
        if (sbn.key == callKey) NotificationBridge.callerState.value = null
    }

    // A call Do Not Disturb silences on the phone stays off the cluster too.
    private fun passesDnd(sbn: StatusBarNotification): Boolean {
        val r = Ranking()
        return !currentRanking.getRanking(sbn.key, r) || r.matchesInterruptionFilter()
    }

    // CallStyle says ringing directly; older call notifications are judged by their parts.
    private fun isRinging(n: Notification): Boolean {
        val type = n.extras.getInt(Notification.EXTRA_CALL_TYPE, Notification.CallStyle.CALL_TYPE_UNKNOWN)
        if (type != Notification.CallStyle.CALL_TYPE_UNKNOWN) return type == Notification.CallStyle.CALL_TYPE_INCOMING
        if (n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) return false
        val answer = n.actions?.any { a ->
            a.title?.toString()?.lowercase()?.let { "answer" in it || "accept" in it } ==
                true
        }
        return answer == true || n.fullScreenIntent != null
    }

    private fun callerName(n: Notification): String? =
        n.extras.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java)?.name?.toString()
            ?: n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
}
