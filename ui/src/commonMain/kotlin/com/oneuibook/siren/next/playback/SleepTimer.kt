package com.oneuibook.siren.next.playback

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.PlayBrain
import com.oneuibook.siren.next.core.ffi.sleepFadeLevel

/**
 * Sleep timer (old SleepTimer.kt, F1): stops the music after a number of minutes, or when the playing song ends. The core
 * waits, fades and pauses (siren-play's sleep.rs); this is the menu's side of it.
 */
class SleepTimer(private val brain: PlayBrain, private val clock: () -> Long = SystemClock::elapsedRealtime) {
    companion object {
        /** The minutes offered, in the menu's order (old MINUTES). */
        val MINUTES = intArrayOf(15, 30, 45, 60, 90)

        /** The level over the fade, given the time left (1 = full, 0 = silent). */
        fun fadeLevel(leftMs: Long): Float = sleepFadeLevel(leftMs)
    }

    /** The timer was set, or called off. */
    var changed: () -> Unit = {}

    /** Stop when the song playing now ends. */
    val endOfSong: Boolean get() = brain.sleep().endOfSong

    fun active(): Boolean = brain.sleep().let { it.endsAt > 0L || it.endOfSong }

    fun remainingMs(): Long = brain.sleep().endsAt.let { if (it > 0L) maxOf(0L, it - clock()) else 0L }

    /** "23 min left", "End of this song", or null when off (minutes rounded up). */
    fun status(c: Context): String? = when {
        endOfSong -> c.getString(R.string.sleep_end_track)
        active() -> c.getString(R.string.sleep_left, ((remainingMs() + 59_999L) / 60_000L).toInt())
        else -> null
    }

    fun start(c: Context, minutes: Int) {
        brain.sleepIn(minutes)
        changed()
        toast(c, c.getString(R.string.sleep_set, minutes))
    }

    fun stopAtEndOfSong(c: Context) {
        brain.sleepAtEnd()
        changed()
        toast(c, c.getString(R.string.sleep_set_end))
    }

    fun cancel(c: Context) {
        val was = active()
        brain.sleepOff()
        changed()
        if (was) toast(c, c.getString(R.string.sleep_cancelled))
    }

    private fun toast(c: Context, s: String) {
        runCatching { Toast.makeText(c.applicationContext, s, Toast.LENGTH_SHORT).show() }
    }
}
