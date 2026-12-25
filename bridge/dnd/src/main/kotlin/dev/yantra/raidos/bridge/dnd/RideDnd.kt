package dev.yantra.raidos.bridge.dnd

import android.app.NotificationManager
import android.app.NotificationManager.Policy
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Do Not Disturb while riding: only calls from starred contacts (and repeat callers) ring.
 *
 * On Android 15+ these calls run RaidOS's own DND mode, so turning it off never ends a DND the
 * rider switched on themselves. The cluster follows the same rule, because the notification
 * listener only forwards calls that pass the current DND filter.
 */
object RideDnd {
    private const val PREFS = "dnd"
    private const val KEY_AUTO = "auto"

    /**
     * Whether DND turns on by itself when a trip starts.
     *
     * Args:
     *     context: Any context.
     */
    fun auto(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO, false)

    /**
     * Sets whether DND turns on by itself when a trip starts.
     *
     * Args:
     *     context: Any context.
     *     on: The new setting.
     */
    fun setAuto(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_AUTO, on).apply()

    /**
     * Whether the user let RaidOS change Do Not Disturb.
     *
     * Args:
     *     context: Any context.
     */
    fun hasAccess(context: Context): Boolean = manager(context).isNotificationPolicyAccessGranted

    /** The system page where the user grants DND access. */
    fun accessSettings(): Intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    /**
     * Turns riding DND on; does nothing without access.
     *
     * Args:
     *     context: Any context.
     */
    fun on(context: Context) {
        val m = manager(context)
        if (!m.isNotificationPolicyAccessGranted) return
        m.notificationPolicy =
            Policy(
                Policy.PRIORITY_CATEGORY_CALLS or Policy.PRIORITY_CATEGORY_REPEAT_CALLERS,
                Policy.PRIORITY_SENDERS_STARRED,
                Policy.PRIORITY_SENDERS_STARRED,
            )
        m.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    }

    /**
     * Turns riding DND off; does nothing without access.
     *
     * Args:
     *     context: Any context.
     */
    fun off(context: Context) {
        val m = manager(context)
        if (m.isNotificationPolicyAccessGranted) m.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
