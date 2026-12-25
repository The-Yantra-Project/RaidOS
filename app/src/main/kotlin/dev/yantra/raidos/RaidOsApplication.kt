package dev.yantra.raidos

import android.app.Application

/** Holds the [AppGraph]; nothing else runs at startup. */
class RaidOsApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}
