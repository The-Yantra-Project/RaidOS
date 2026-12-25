package dev.yantra.raidos.service.ride

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import dev.yantra.raidos.core.location.FusedLocationSource
import dev.yantra.raidos.core.location.SamplingProfile
import dev.yantra.raidos.core.location.toGpsSample
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.domain.trip.TripEffect
import dev.yantra.raidos.domain.trip.TripEvent
import dev.yantra.raidos.domain.trip.TripMachine
import dev.yantra.raidos.domain.trip.TripState
import dev.yantra.raidos.domain.trip.decodeTripState
import dev.yantra.raidos.domain.trip.encode
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** What the bike link reports to the ride service. */
enum class BikeEvent { LinkUp, LinkDown, EngineOn, EngineOff }

/**
 * Foreground service that runs while a trip may be in progress.
 *
 * It feeds bike events into [TripMachine], records GPS while a trip is open, ends the trip when the
 * grace window expires, and stops itself once nothing is pending. The trip state is saved after
 * every event, so a restart after Android kills the process resumes the same trip.
 */
class RideService : LifecycleService() {
    private val machine = TripMachine()
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private val recorder by lazy { DataLayer(applicationContext).rideRecorder }
    private val location by lazy { FusedLocationSource(this) }
    private val events = Channel<TripEvent>(Channel.UNLIMITED)
    private var state: TripState = TripState.Idle
    private var gps: Job? = null
    private var tick: Job? = null
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        state = decodeTripState(prefs.getString(KEY_STATE, null))
        lifecycleScope.launch {
            if (state.inTrip()) {
                recorder.resume()
                startGps()
            }
            for (event in events) apply(event)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        if (!location.hasPermission()) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        val now = System.currentTimeMillis()
        val event =
            when (intent?.action?.let { a -> BikeEvent.entries.firstOrNull { it.name == a } }) {
                BikeEvent.LinkUp -> TripEvent.LinkUp(now)
                BikeEvent.LinkDown -> TripEvent.LinkDown(now)
                BikeEvent.EngineOn -> TripEvent.EngineOn(now)
                BikeEvent.EngineOff -> TripEvent.EngineOff(now)
                null -> TripEvent.Tick(now) // restarted by Android: re-check a pending grace window
            }
        events.trySend(event)
        return START_STICKY
    }

    private suspend fun apply(event: TripEvent) {
        val transition = machine.reduce(state, event)
        state = transition.state
        prefs.edit().putString(KEY_STATE, state.encode()).apply()
        for (effect in transition.effects) {
            when (effect) {
                is TripEffect.Started -> {
                    recorder.start(effect.startMs)
                    startGps()
                }

                is TripEffect.Ended -> {
                    gps?.cancel()
                    recorder.finish(effect.endMs, effect.idleMs)
                }
            }
        }
        tick?.cancel()
        machine.deadlineMs(state)?.let { deadline ->
            tick =
                lifecycleScope.launch {
                    delay(deadline - System.currentTimeMillis())
                    events.send(TripEvent.Tick(System.currentTimeMillis()))
                }
        }
        // Only stops if no newer start arrived meanwhile, so a queued event is never dropped.
        if (state == TripState.Idle) stopSelf(lastStartId)
    }

    private fun startGps() {
        if (gps?.isActive == true) return
        gps =
            lifecycleScope.launch {
                // A revoked permission closes the flow; the trip still ends normally, just without a track.
                location
                    .fixes(SamplingProfile.Ride)
                    .catch { }
                    .collect { recorder.record(it.toGpsSample()) }
            }
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ride recording", NotificationManager.IMPORTANCE_LOW),
        )
        val open =
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
            }
        return Notification
            .Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("RaidOS")
            .setContentText("Recording your ride")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun TripState.inTrip() =
        this is TripState.Riding || this is TripState.EngineAutoOff || this is TripState.Grace

    companion object {
        private const val PREFS = "ride"
        private const val KEY_STATE = "trip_state"
        private const val CHANNEL = "ride"
        private const val NOTIFICATION_ID = 1

        /**
         * Reports a bike event to the ride service, starting it if needed.
         *
         * Args:
         *     context: Any context. Starting a location service from the background needs an
         *         exemption, such as a companion-device presence callback.
         *     event: What happened.
         */
        fun report(context: Context, event: BikeEvent) {
            context.startForegroundService(Intent(context, RideService::class.java).setAction(event.name))
        }
    }
}
