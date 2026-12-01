package com.oneuibook.prism

import android.content.Context
import android.os.SystemClock
import android.widget.Toast

/**
 * Sleep timer (F1, user 2026-12-01): stops the music after a number of minutes, or when the playing song ends.
 *
 * The last [FADE_MS] fade out when the sound is this device's (on-device songs, Spotify in the in-app player); Spotify on
 * another device or in the Spotify app is simply paused. Lives in the process, so it keeps running with the app closed
 * while the playback service holds the process.
 */
object SleepTimer {
    /** The minutes offered, in the menu's order. */
    @JvmField val MINUTES = intArrayOf(15, 30, 45, 60, 90)
    const val FADE_MS = 8_000L
    private const val STEP_MS = 100L

    /** When the music stops (elapsedRealtime), 0 = no timed stop. */
    @JvmStatic var endsAt = 0L
        private set
    /** Stop when the song playing now ends. */
    @JvmStatic var endOfSong = false
        private set
    private var songId: String? = null
    private var fading = false
    private var fadeStart = 0L

    @JvmStatic fun active(): Boolean = endsAt > 0L || endOfSong

    @JvmStatic fun remainingMs(now: Long = SystemClock.elapsedRealtime()): Long = if (endsAt > 0L) maxOf(0L, endsAt - now) else 0L

    /** "23 min left", "End of this song", or null when off. Minutes are rounded up (0:30 left shows 1 min). */
    @JvmStatic
    fun status(c: Context): String? = when {
        endOfSong -> c.getString(R.string.sleep_end_track)
        endsAt > 0L -> c.getString(R.string.sleep_left, ((remainingMs() + 59_999L) / 60_000L).toInt())
        else -> null
    }

    @JvmStatic
    fun start(c: Context, minutes: Int) {
        cancelQuietly()
        endsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        Spotify.MAIN.postDelayed(fadeTick, maxOf(0L, endsAt - FADE_MS - SystemClock.elapsedRealtime()))
        toast(c, c.getString(R.string.sleep_set, minutes))
        Player.notifyAll0()
    }

    @JvmStatic
    fun stopAtEndOfSong(c: Context) {
        cancelQuietly()
        endOfSong = true
        songId = Player.track?.id
        Player.trackListeners.add(onTrack)
        toast(c, c.getString(R.string.sleep_set_end))
        Player.notifyAll0()
    }

    @JvmStatic
    fun cancel(c: Context) {
        val was = active()
        cancelQuietly()
        if (was) toast(c, c.getString(R.string.sleep_cancelled))
        Player.notifyAll0()
    }

    private fun cancelQuietly() {
        Spotify.MAIN.removeCallbacks(fadeTick)
        Player.trackListeners.remove(onTrack)
        if (fading) setLevel(1f)
        fading = false
        endsAt = 0L
        endOfSong = false
        songId = null
    }

    /**
     * An on-device song just ended: true when the timer wants the music to stop here instead of the next song starting
     * (and the timer is done). The on-device player asks before it moves on, so nothing of the next song plays.
     */
    @JvmStatic
    fun consumeEndOfSong(): Boolean {
        if (!endOfSong) return false
        cancelQuietly()
        Player.notifyAll0()
        return true
    }

    /** The song after this one must not be started early (gapless, crossfade): the timer stops at this song's end. */
    @JvmStatic fun holdsNext(): Boolean = endOfSong

    /** Spotify (or anything not stopped by [consumeEndOfSong]) moved to another song: stop now. */
    private val onTrack = Runnable {
        val id = Player.track?.id
        if (!endOfSong || id == null || id == songId) return@Runnable
        cancelQuietly()
        if (Player.playing) Player.toggle()
        Player.notifyAll0()
    }

    /** The level over the fade's [FADE_MS], given the time left (1 = full, 0 = silent); public for tests. */
    @JvmStatic
    fun fadeLevel(leftMs: Long): Float = (leftMs.toFloat() / FADE_MS).coerceIn(0f, 1f)

    private val fadeTick: Runnable = object : Runnable {
        override fun run() {
            if (endsAt <= 0L) return
            val left = remainingMs()
            if (left > 0L) {
                if (!fading) { fading = true; fadeStart = SystemClock.elapsedRealtime() }
                // only this device's sound can fade; the volume of another device stays as the user set it
                if (PlaybackGuard.ownsSound()) setLevel(fadeLevel(left))
                Spotify.MAIN.postDelayed(this, STEP_MS)
                return
            }
            val wasFading = fading
            endsAt = 0L
            fading = false
            if (Player.playing) Player.toggle()
            // back to full level once paused, so the next play isn't silent
            if (wasFading) Spotify.MAIN.postDelayed({ setLevel(1f) }, 600L)
            Player.notifyAll0()
        }
    }

    private fun setLevel(k: Float) {
        LocalMusic.setLevel(k)
        SpotifyWeb.setLevel(k)
    }

    private fun toast(c: Context, s: String) {
        try { Toast.makeText(c.applicationContext, s, Toast.LENGTH_SHORT).show() } catch (_: Exception) {}
    }
}
