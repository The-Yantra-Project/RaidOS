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
import dev.yantra.raidos.bike.link.BikeLink
import dev.yantra.raidos.bike.link.BikeLive
import dev.yantra.raidos.bike.link.BikePairing
import dev.yantra.raidos.bike.link.ClusterTest
import dev.yantra.raidos.bike.link.LinkState
import dev.yantra.raidos.bike.link.TimedFrame
import dev.yantra.raidos.bike.protocol.BikeFrame
import dev.yantra.raidos.bike.protocol.ClusterArrow
import dev.yantra.raidos.bike.protocol.callerFrame
import dev.yantra.raidos.bike.protocol.clusterText
import dev.yantra.raidos.bike.protocol.navControlFrame
import dev.yantra.raidos.bike.protocol.navTextFrame
import dev.yantra.raidos.bridge.dnd.RideDnd
import dev.yantra.raidos.bridge.notifications.NotificationBridge
import dev.yantra.raidos.core.location.FusedLocationSource
import dev.yantra.raidos.core.location.SamplingProfile
import dev.yantra.raidos.core.location.toGpsSample
import dev.yantra.raidos.core.map.Maneuver
import dev.yantra.raidos.core.map.ManeuverType
import dev.yantra.raidos.data.repo.DataLayer
import dev.yantra.raidos.domain.trip.TripEffect
import dev.yantra.raidos.domain.trip.TripEvent
import dev.yantra.raidos.domain.trip.TripMachine
import dev.yantra.raidos.domain.trip.TripState
import dev.yantra.raidos.domain.trip.decodeTripState
import dev.yantra.raidos.domain.trip.encode
import dev.yantra.raidos.nav.notify.liveManeuvers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service that holds the bike link and records trips.
 *
 * It connects to the paired bike, turns link and engine changes into [TripEvent]s for
 * [TripMachine], records GPS and bike readings while a trip is open, and ends the trip when the
 * grace or engine-off window expires or the rider taps End ride (in the app or the notification). It stops once no trip is open and the bike is out of reach; Android starts
 * it again through [BikePresenceService] when the bike comes back. The trip state is saved after
 * every event, so a restart after Android kills the process resumes the same trip.
 */
class RideService : LifecycleService() {
    private val machine = TripMachine()
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private val data by lazy { DataLayer(applicationContext) }
    private val recorder by lazy { data.rideRecorder }
    private val garage by lazy { data.garage }
    private val location by lazy { FusedLocationSource(this) }
    private val link by lazy { BikeLink(this) }
    private val events = Channel<TripEvent>(Channel.UNLIMITED)
    private var state: TripState = TripState.Idle
    private var linkReady = false
    private var engineOn: Boolean? = null
    private val lastValues = HashMap<Int, Int>()
    private var sentNavText: String? = null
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
            launch { link.state.collect(::onLink) }
            launch { link.frames.collect(::onFrame) }
            launch { liveManeuvers.collectLatest { m -> repeatWhile(m, NAV_EVERY_MS) { sendNav(it) } } }
            launch {
                ClusterTest.frames.collectLatest { f ->
                    repeatWhile(f, NAV_EVERY_MS) {
                        it.forEach { frame ->
                            link.send(frame)
                            delay(TEXT_AFTER_MS)
                        }
                    }
                }
            }
            launch {
                NotificationBridge.caller.collectLatest { c ->
                    repeatWhile(c, CALLER_EVERY_MS) { link.send(callerFrame(it)) }
                }
            }
            for (event in events) apply(event)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        val address = BikePairing.address(this)
        if (address == null || !link.hasPermission()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val bike = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        try {
            startForeground(NOTIFICATION_ID, notification(), bike or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (_: SecurityException) {
            // No location access from the background: keep the bike link, record without GPS.
            startForeground(NOTIFICATION_ID, notification(), bike)
        }
        if (intent?.action == ACTION_BIKE_GONE) {
            if (state == TripState.Idle && !linkReady) stop()
        } else {
            if (intent?.action == ACTION_END_RIDE) events.trySend(TripEvent.EndRequested(System.currentTimeMillis()))
            link.connect(address)
            // After a restart, re-check a pending grace window.
            events.trySend(TripEvent.Tick(System.currentTimeMillis()))
        }
        return START_STICKY
    }

    private suspend fun onLink(s: LinkState) {
        BikeLive.onLink(s)
        val now = System.currentTimeMillis()
        if (s == LinkState.Ready && !linkReady) events.send(TripEvent.LinkUp(now))
        if (s != LinkState.Ready && linkReady) {
            engineOn = null
            events.send(TripEvent.LinkDown(now))
        }
        if (s == LinkState.Ready) sentNavText = null // a fresh link has no text on the cluster yet
        linkReady = s == LinkState.Ready
        if (s == LinkState.Waiting && state == TripState.Idle) stop()
    }

    private suspend fun onFrame(f: TimedFrame) {
        val frame = f.frame
        BikeLive.onFrame(frame)
        if (frame is BikeFrame.Ride && frame.odometerTenthKm > 0) garage.setBikeOdometerKm(frame.odometerTenthKm / 10.0)
        if (frame is BikeFrame.Ride) garage.setBikeReadings(frame.fuelBars, null)
        if (frame is BikeFrame.Economy) garage.setBikeReadings(null, frame.tripBTenthKm)
        if (frame is BikeFrame.Ride && engineOn != frame.rpm > 0) {
            engineOn = frame.rpm > 0
            events.send(if (frame.rpm > 0) TripEvent.EngineOn(f.atMs) else TripEvent.EngineOff(f.atMs))
        }
        if (!state.inTrip()) return
        // Frames repeat several times a second; only changes are worth storing.
        frame.samples(f.atMs).filter {
            lastValues.put(it.channelId, it.value) != it.value
        }.forEach { recorder.record(it) }
    }

    private suspend fun apply(event: TripEvent) {
        val transition = machine.reduce(state, event)
        val wasInTrip = state.inTrip()
        state = transition.state
        if (wasInTrip != state.inTrip()) {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification())
        }
        prefs.edit().putString(KEY_STATE, state.encode()).apply()
        for (effect in transition.effects) {
            when (effect) {
                is TripEffect.Started -> {
                    lastValues.clear()
                    if (RideDnd.auto(this)) RideDnd.on(this)
                    recorder.start(effect.startMs)
                    startGps()
                }

                is TripEffect.Ended -> {
                    gps?.cancel()
                    RideDnd.off(this)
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
        if (state == TripState.Idle && link.state.value == LinkState.Waiting) stop()
    }

    // The cluster drops directions and the caller after a few seconds without a resend.
    private suspend fun <T : Any> repeatWhile(value: T?, everyMs: Long, send: suspend (T) -> Unit) {
        if (value == null) return
        while (true) {
            send(value)
            delay(everyMs)
        }
    }

    private suspend fun sendNav(m: Maneuver) {
        val minutes = m.etaMs?.let { ((it - System.currentTimeMillis()) / 60_000).toInt() } ?: 0
        link.send(navControlFrame(m.type.arrow(), m.distanceM, minutes, m.remainingM ?: 0, m.type.name))
        val text = clusterText(m.street ?: m.type.name.replace(Regex("(?<=.)(?=[A-Z])"), " "))
        if (text != sentNavText) {
            delay(TEXT_AFTER_MS)
            link.send(navTextFrame(text))
            sentNavText = text
        }
    }

    private fun ManeuverType.arrow() = when (this) {
        ManeuverType.Straight, ManeuverType.Merge, ManeuverType.Fork -> ClusterArrow.STRAIGHT

        ManeuverType.SlightLeft -> ClusterArrow.SLIGHT_LEFT

        ManeuverType.Left -> ClusterArrow.LEFT

        ManeuverType.SharpLeft -> ClusterArrow.SHARP_LEFT

        ManeuverType.SlightRight -> ClusterArrow.SLIGHT_RIGHT

        ManeuverType.Right -> ClusterArrow.RIGHT

        ManeuverType.SharpRight -> ClusterArrow.SHARP_RIGHT

        ManeuverType.UTurn -> ClusterArrow.UTURN_RIGHT

        // India drives on the left, so U-turns go right
        ManeuverType.RoundaboutEnter, ManeuverType.RoundaboutExit -> ClusterArrow.ROUNDABOUT_STRAIGHT

        ManeuverType.Arrive -> ClusterArrow.ARRIVE
    }

    // Only stops if no newer start arrived meanwhile, so a queued request is never dropped.
    private fun stop() {
        link.disconnect()
        stopSelf(lastStartId)
    }

    private fun startGps() {
        if (gps?.isActive == true || !location.hasPermission()) return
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
            NotificationChannel(CHANNEL, "Bike link and ride recording", NotificationManager.IMPORTANCE_LOW),
        )
        val open =
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
            }
        val builder =
            Notification
                .Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("RaidOS")
                .setContentText(if (state.inTrip()) "Recording ride" else "Bike link active")
                .setContentIntent(open)
                .setOngoing(true)
        if (state.inTrip()) {
            val end =
                PendingIntent.getForegroundService(
                    this,
                    1,
                    Intent(this, RideService::class.java).setAction(ACTION_END_RIDE),
                    PendingIntent.FLAG_IMMUTABLE,
                )
            builder.addAction(Notification.Action.Builder(null, "End ride", end).build())
        }
        return builder.build()
    }

    private fun TripState.inTrip() =
        this is TripState.Riding || this is TripState.EngineAutoOff || this is TripState.Grace

    companion object {
        private const val PREFS = "ride"
        private const val KEY_STATE = "trip_state"
        private const val CHANNEL = "ride"
        private const val NOTIFICATION_ID = 1
        private const val NAV_EVERY_MS = 700L
        private const val TEXT_AFTER_MS = 100L
        private const val CALLER_EVERY_MS = 2_500L
        private const val ACTION_CONNECT = "dev.yantra.raidos.CONNECT"
        private const val ACTION_BIKE_GONE = "dev.yantra.raidos.BIKE_GONE"
        private const val ACTION_END_RIDE = "dev.yantra.raidos.END_RIDE"

        /**
         * Starts the service and connects to the paired bike; does nothing before pairing.
         *
         * Args:
         *     context: Any context. From the background this needs the bike's companion
         *         association, which exempts the start.
         */
        fun connect(context: Context) = start(context, ACTION_CONNECT)

        /**
         * Tells the service the bike left range; it stops if no trip is open.
         *
         * Args:
         *     context: Any context.
         */
        fun bikeGone(context: Context) = start(context, ACTION_BIKE_GONE)

        /**
         * Ends the ride being recorded; the next engine start begins a new one.
         *
         * Args:
         *     context: Any context.
         */
        fun endRide(context: Context) = start(context, ACTION_END_RIDE)

        // Android kills an app whose foreground service stops before startForeground, so the checks
        // that make onStartCommand give up are repeated here.
        private fun start(context: Context, action: String) {
            if (BikePairing.address(context) == null || !BikeLink(context).hasPermission()) return
            context.startForegroundService(Intent(context, RideService::class.java).setAction(action))
        }
    }
}
