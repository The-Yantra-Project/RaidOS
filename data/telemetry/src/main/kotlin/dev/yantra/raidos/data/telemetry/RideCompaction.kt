package dev.yantra.raidos.data.telemetry

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Default folder for ride files inside the app's private storage. */
fun Context.ridesDir(): File = File(filesDir, "rides")

/** Daily job that compacts rides older than 7 days, only while charging. */
class CompactRidesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            RideFileStore(applicationContext.ridesDir()).compactOlderThan()
            Result.success()
        } catch (_: java.io.IOException) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "compact-rides"

        /**
         * Schedules the daily compaction; safe to call on every app start.
         *
         * Args:
         *     context: Any context.
         */
        fun schedule(context: Context) {
            val request =
                PeriodicWorkRequestBuilder<CompactRidesWorker>(1, TimeUnit.DAYS)
                    .setConstraints(
                        Constraints
                            .Builder()
                            .setRequiresCharging(true)
                            .setRequiresBatteryNotLow(true)
                            .build(),
                    ).build()
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
