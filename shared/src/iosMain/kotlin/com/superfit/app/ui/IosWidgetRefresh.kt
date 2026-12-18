package com.superfit.app.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Apple Health wakes Superfit when new steps, calories or a workout are saved (HealthKit background
 * delivery, set up in Swift). This reads them and updates the widget's second line, using the
 * signed-in account's Today while it's in memory; with none, the next app open catches up.
 */
object IosWidgetRefresh {
    private var refresh: (suspend () -> Unit)? = null

    internal fun attach(block: (suspend () -> Unit)?) {
        refresh = block
    }

    /** Called by Swift from the health observer; [done] must always be called (Apple's rule). */
    fun run(done: () -> Unit) {
        val block = refresh ?: return done()
        MainScope().launch {
            try {
                // Apple gives a background wake about 30 seconds.
                withTimeout(25_000) { block() }
            } catch (e: CancellationException) {
                // Timed out: the next wake or app open tries again.
            } catch (e: Exception) {
                com.superfit.app.data.UsageEvents.error(e)
            } finally {
                done()
            }
        }
    }
}
