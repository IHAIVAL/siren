package com.oneuibook.siren.next.ui

import android.os.Looper
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * Compose screens that read the time every frame (lyrics, wave bar) never go idle when Robolectric hands out vsyncs at
 * once: frames are given only as the test clock moves (16 ms each), and [run] moves it.
 */
object Frames {
    fun pace() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    fun run(ms: Long = 400) {
        // state written outside a composition (a test's snapTo) reaches the recomposer only once applied
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        val looper = shadowOf(Looper.getMainLooper())
        looper.idle()
        repeat((ms / 16).toInt()) { looper.idleFor(Duration.ofMillis(16)) }
    }

    /**
     * Lets work on other threads finish and its results reach the screen: the lyrics library (Accompanist lyrics-ui)
     * lays its lines out off the main thread, so a page shot straight after it is composed is still empty.
     */
    fun work(rounds: Int = 12) = repeat(rounds) { Thread.sleep(30); run(64) }
}
