package dev.yantra.raidos.data.repo

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.yantra.raidos.domain.garage.nextService
import dev.yantra.raidos.domain.garage.reminders
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Once a day, notifies about documents about to expire and a service coming up; each cause once. */
class GarageReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }
        val garage = DataLayer(applicationContext).garage
        val odometer = garage.odometerKm.first()
        val due =
            reminders(
                garage.documents.first(),
                nextService(garage.services.first(), odometer, garage.soldOn.first()),
                odometer,
                LocalDate.now(),
            )
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val shown = prefs.getStringSet(KEY_SHOWN, emptySet()).orEmpty()
        val fresh = due.filter { it.key !in shown }
        if (fresh.isEmpty()) return Result.success()
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Garage reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open =
            applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.let {
                PendingIntent.getActivity(applicationContext, 0, it, PendingIntent.FLAG_IMMUTABLE)
            }
        fresh.forEach { r ->
            manager.notify(
                r.key.hashCode(),
                android.app.Notification
                    .Builder(applicationContext, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("RaidOS garage")
                    .setContentText(r.text)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build(),
            )
        }
        // Keep only keys still due, so the set stays small and a renewed document can warn again.
        prefs.edit().putStringSet(
            KEY_SHOWN,
            (
                shown + fresh.map {
                    it.key
                }
                ).intersect(due.map { it.key }.toSet()),
        ).apply()
        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "garage-reminders"
        private const val PREFS = "reminders"
        private const val KEY_SHOWN = "shown"
        private const val CHANNEL = "garage"

        /**
         * Schedules the daily check; safe to call on every start.
         *
         * Args:
         *     context: Any context.
         */
        fun schedule(context: Context) {
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(
                    UNIQUE_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<GarageReminderWorker>(1, TimeUnit.DAYS).build(),
                )
        }
    }
}
