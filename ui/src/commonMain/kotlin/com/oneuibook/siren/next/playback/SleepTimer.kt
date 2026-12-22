package com.oneuibook.siren.next.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.TrackId

/**
 * Sleep timer (old SleepTimer.kt, F1): stops the music after a number of minutes, or when the playing song ends. The
 * last [FADE_MS] fade out when the sound is this phone's (the in-app player, through [setLevel]); another device is
 * simply paused. Lives in the process.
 */
class SleepTimer(
    private val store: PlayerStore,
    private val pause: () -> Unit,
    private val setLevel: (Float) -> Unit,
    private val main: Handler = Handler(Looper.getMainLooper()),
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    companion object {
        /** The minutes offered, in the menu's order (old MINUTES). */
        val MINUTES = intArrayOf(15, 30, 45, 60, 90)
        const val FADE_MS = 8_000L
        private const val STEP_MS = 100L

        /** The level over the fade, given the time left (1 = full, 0 = silent). */
        fun fadeLevel(leftMs: Long): Float = (leftMs.toFloat() / FADE_MS).coerceIn(0f, 1f)
    }

    /** When the music stops (elapsedRealtime), 0 = no timed stop. */
    var endsAt = 0L
        private set
    /** Stop when the song playing now ends. */
    var endOfSong = false
        private set
    private var songId: TrackId? = null
    private var fading = false

    fun active(): Boolean = endsAt > 0L || endOfSong

    fun remainingMs(): Long = if (endsAt > 0L) maxOf(0L, endsAt - clock()) else 0L

    /** "23 min left", "End of this song", or null when off (minutes rounded up). */
    fun status(c: Context): String? = when {
        endOfSong -> c.getString(R.string.sleep_end_track)
        endsAt > 0L -> c.getString(R.string.sleep_left, ((remainingMs() + 59_999L) / 60_000L).toInt())
        else -> null
    }

    fun start(c: Context, minutes: Int) {
        cancelQuietly()
        endsAt = clock() + minutes * 60_000L
        main.postDelayed(fadeTick, maxOf(0L, endsAt - FADE_MS - clock()))
        toast(c, c.getString(R.string.sleep_set, minutes))
    }

    /** "End of this song" was set: the on-device player forgets a next song it prepared (gapless). */
    var onHoldNext: () -> Unit = {}

    fun stopAtEndOfSong(c: Context) {
        cancelQuietly()
        endOfSong = true
        songId = store.value.track?.id
        main.postDelayed(songWatch, 1000L)
        // (a song already handed to the player to follow gaplessly would start: dropped)
        onHoldNext()
        toast(c, c.getString(R.string.sleep_set_end))
    }

    /**
     * A song of a player that knows its own end (on-device music) just ended: true when the timer waits for that, and
     * the timer is over (old consumeEndOfSong: nothing of the next song plays).
     */
    fun consumeEndOfSong(): Boolean {
        if (!endOfSong) return false
        cancelQuietly()
        return true
    }

    fun cancel(c: Context) {
        val was = active()
        cancelQuietly()
        if (was) toast(c, c.getString(R.string.sleep_cancelled))
    }

    private fun cancelQuietly() {
        main.removeCallbacks(fadeTick)
        main.removeCallbacks(songWatch)
        if (fading) setLevel(1f)
        fading = false
        endsAt = 0L
        endOfSong = false
        songId = null
    }

    /** The song changed while waiting for the end of the one that played: stop now (old onTrack). */
    private val songWatch: Runnable = object : Runnable {
        override fun run() {
            if (!endOfSong) return
            val id = store.value.track?.id
            if (id != null && id != songId) {
                cancelQuietly()
                if (store.value.playback.playing) pause()
                return
            }
            main.postDelayed(this, 1000L)
        }
    }

    private val fadeTick: Runnable = object : Runnable {
        override fun run() {
            if (endsAt <= 0L) return
            val left = remainingMs()
            if (left > 0L) {
                fading = true
                // only this phone's sound can fade; another device's volume stays as the user set it
                if (store.value.output.kind != OutputDevice.Kind.CONNECT) setLevel(fadeLevel(left))
                main.postDelayed(this, STEP_MS)
                return
            }
            val wasFading = fading
            endsAt = 0L
            fading = false
            if (store.value.playback.playing) pause()
            // back to full level once paused, so the next play isn't silent
            if (wasFading) main.postDelayed({ setLevel(1f) }, 600L)
        }
    }

    private fun toast(c: Context, s: String) {
        runCatching { Toast.makeText(c.applicationContext, s, Toast.LENGTH_SHORT).show() }
    }
}
