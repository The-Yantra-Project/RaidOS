package dev.yantra.raidos.data.sync

import android.content.SharedPreferences

/** [SyncState] in shared preferences. */
class PrefsSyncState(private val prefs: SharedPreferences) : SyncState {
    override var pushedUntilMs: Long
        get() = prefs.getLong(PUSHED, 0)
        set(v) = prefs.edit().putLong(PUSHED, v).apply()

    override var seenFiles: Set<String>
        get() = prefs.getStringSet(SEEN, emptySet()).orEmpty()
        set(v) = prefs.edit().putStringSet(SEEN, v).apply()

    override var uploadedRides: Set<String>
        get() = prefs.getStringSet(RIDES, emptySet()).orEmpty()
        set(v) = prefs.edit().putStringSet(RIDES, v).apply()

    /** Forgets all progress, so the next run sends and reads everything again. */
    fun reset() = prefs.edit().remove(PUSHED).remove(SEEN).remove(RIDES).apply()

    private companion object {
        const val PUSHED = "pushed_until_ms"
        const val SEEN = "seen_files"
        const val RIDES = "uploaded_rides"
    }
}
