package dev.yantra.raidos.core.common

/** Time source, so trip logic can be tested without real time passing. */
fun interface Clock {
    /** Returns the current time in epoch milliseconds. */
    fun nowMs(): Long

    companion object {
        val System = Clock { java.lang.System.currentTimeMillis() }
    }
}
