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

    fun run(ms: Long = 400) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
}
