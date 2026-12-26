package dev.yantra.raidos

import android.app.Application
import android.content.Context
import com.google.android.play.core.splitcompat.SplitCompat

/** Holds the [AppGraph] and schedules background upkeep; nothing heavy runs at startup. */
class RaidOsApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Makes classes of an on-demand module installed after launch loadable without a restart.
        SplitCompat.install(this)
    }

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.data.scheduleMaintenance()
    }
}
