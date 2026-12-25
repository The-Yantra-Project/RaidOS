package dev.yantra.raidos

import android.app.Application

/** Holds the [AppGraph] and schedules background upkeep; nothing heavy runs at startup. */
class RaidOsApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.data.scheduleMaintenance()
    }
}
