package dev.yantra.raidos.data.repo

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.ConnectivityManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.yantra.raidos.data.sync.DriveAccess
import dev.yantra.raidos.data.sync.DriveAuth
import dev.yantra.raidos.data.sync.DriveAuthException
import dev.yantra.raidos.data.sync.DriveRest
import dev.yantra.raidos.data.sync.PrefsSyncState
import dev.yantra.raidos.data.sync.SyncEngine
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * What Settings shows about Drive sync.
 *
 * Attributes:
 *     on: The rider turned sync on.
 *     lastOkMs: When the last run finished, or null before the first.
 *     problem: Why the last run failed, or null when it worked.
 *     rideFilesOnWifiOnly: Ride sample files wait for an unmetered network.
 */
data class SyncStatus(val on: Boolean, val lastOkMs: Long?, val problem: String?, val rideFilesOnWifiOnly: Boolean)

/** Turning Drive sync on and off, and asking for a run. */
object DriveSync {
    /** Whether this APK can sync; the free APK has no Google sign-in. */
    val available: Boolean get() = DriveAuth.authorizer != null

    private const val PREFS = "drive_sync"
    private const val STATE = "drive_sync_state"
    private const val ON = "on"
    private const val LAST_OK = "last_ok_ms"
    private const val PROBLEM = "problem"
    private const val WIFI_ONLY = "ride_files_wifi_only"
    private const val WORK = "drive-sync"
    private const val DEBOUNCE_S = 30L

    private fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The current status, updated as runs finish. */
    fun status(context: Context): Flow<SyncStatus> = callbackFlow {
        val p = prefs(context)
        fun read() = SyncStatus(
            p.getBoolean(ON, false),
            p.getLong(LAST_OK, 0).takeIf { it > 0 },
            p.getString(PROBLEM, null),
            p.getBoolean(WIFI_ONLY, true),
        )
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
        trySend(read())
        p.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { p.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /**
     * Turns sync on: asks for Drive access and starts a run.
     *
     * Returns:
     *     A Google screen to show first (account pick or consent), or null when access is granted.
     *
     * Raises:
     *     Exception: Play services is missing, or the app is not registered in Google Cloud.
     */
    suspend fun turnOn(context: Context): PendingIntent? = when (val a = authorizer().access(context)) {
        is DriveAccess.NeedsRider -> a.intent

        is DriveAccess.Granted -> {
            enable(context)
            null
        }

        is DriveAccess.Denied -> throw IllegalStateException(a.reason ?: "Drive access was not given")
    }

    private fun authorizer() = checkNotNull(DriveAuth.authorizer) { "Drive sync is not in this APK" }

    /**
     * Finishes [turnOn] after the Google screen it returned.
     *
     * Returns:
     *     Null when access was granted or the rider backed out, otherwise why it failed.
     */
    fun turnOnResult(context: Context, data: Intent?): String? = when (val a = authorizer().fromResult(context, data)) {
        is DriveAccess.Granted -> null.also { enable(context) }
        is DriveAccess.NeedsRider -> "Google asked for more steps; tap Turn on again"
        is DriveAccess.Denied -> a.reason
    }

    private fun enable(context: Context) {
        prefs(context).edit().putBoolean(ON, true).remove(PROBLEM).apply()
        request(context, now = true)
    }

    /** Turns sync off; what is already in Drive stays there. */
    fun turnOff(context: Context) {
        prefs(context).edit().putBoolean(ON, false).remove(PROBLEM).apply()
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    /** Sets whether ride sample files wait for Wi-Fi. */
    fun setRideFilesOnWifiOnly(context: Context, on: Boolean) = prefs(context).edit().putBoolean(WIFI_ONLY, on).apply()

    /**
     * Asks for a run when sync is on; runs close together are merged into one.
     *
     * Args:
     *     now: Run as soon as there is a network, instead of after a short pause for more edits.
     */
    fun request(context: Context, now: Boolean = false) {
        if (!prefs(context).getBoolean(ON, false)) return
        val work = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .apply { if (!now) setInitialDelay(DEBOUNCE_S, TimeUnit.SECONDS) }
            .build()
        // KEEP: edits made while a run waits are picked up by that run anyway.
        WorkManager.getInstance(
            context,
        ).enqueueUniqueWork(WORK, if (now) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, work)
    }

    /** One sync run. */
    class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val p = prefs(applicationContext)
            if (!p.getBoolean(ON, false)) return Result.success()
            return try {
                val auth = DriveAuth.authorizer ?: return Result.success()
                val token = when (val a = auth.access(applicationContext)) {
                    is DriveAccess.Granted -> a.token
                    is DriveAccess.NeedsRider -> return fail("Allow Drive access again")
                    is DriveAccess.Denied -> return fail(a.reason ?: "Allow Drive access again")
                }
                val data = DataLayer(applicationContext)
                val metered = applicationContext.getSystemService(
                    ConnectivityManager::class.java,
                ).isActiveNetworkMetered
                SyncEngine(
                    DriveRest(token),
                    DbSyncStore(data.database, data.rideFiles),
                    PrefsSyncState(applicationContext.getSharedPreferences(STATE, Context.MODE_PRIVATE)),
                    data.deviceId,
                ).run(rideFiles = !(metered && p.getBoolean(WIFI_ONLY, true)))
                p.edit().putLong(LAST_OK, System.currentTimeMillis()).remove(PROBLEM).apply()
                Result.success()
            } catch (_: DriveAuthException) {
                fail("Allow Drive access again")
            } catch (e: IOException) {
                p.edit().putString(PROBLEM, "Network: ${e.message}").apply()
                Result.retry()
            } catch (e: Exception) {
                fail(e.message ?: e.javaClass.simpleName)
            }
        }

        private fun fail(problem: String): Result {
            prefs(applicationContext).edit().putString(PROBLEM, problem).apply()
            return Result.success()
        }
    }
}
