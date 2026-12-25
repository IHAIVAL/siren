package com.oneuibook.siren.next.playback

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import com.oneuibook.siren.next.state.PlayerState

/**
 * Keeps the phone's processor up while the sleep timer runs over a song that plays on another device (audit 12-25 PLAY-5).
 * A song sounding here keeps it up by itself; one on a speaker does not, and the timer, which waits on the main thread's
 * clock, stood still for as long as the phone slept. A paused song needs nothing: the timer looks at the time again as the
 * phone wakes (the core's sleep.rs).
 */
class SleepAwake(c: Context, private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val power = c.getSystemService(PowerManager::class.java)
    private var lock: PowerManager.WakeLock? = null
    private var on = false
    private var since = 0L

    /** On every state and when the timer is set: [timer], it runs; [leftMs] of it, 0 when it waits for the song's end. */
    fun look(timer: Boolean, leftMs: Long, s: PlayerState) {
        val now = clock()
        val was = on
        on = timer && s.playback.playing && s.output.elsewhere
        // (never held for good: a while longer each time something is heard of the song)
        if (on && (!was || now - since >= AGAIN_MS)) {
            since = now
            hold(if (leftMs > 0) leftMs + AFTER_MS else END_MS)
        } else if (was && !on) {
            // (long enough for the pause to reach the other device)
            hold(AFTER_MS)
        }
    }

    /** From now on for [ms], in place of what was asked before: the new one is there before the old one goes. */
    private fun hold(ms: Long) {
        val old = lock
        runCatching {
            lock = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "siren:sleep")?.apply { setReferenceCounted(false); acquire(ms) }
            if (old?.isHeld == true) old.release()
        }
    }

    private companion object {
        const val AGAIN_MS = 60_000L
        const val AFTER_MS = 15_000L
        const val END_MS = 30 * 60_000L
    }
}
