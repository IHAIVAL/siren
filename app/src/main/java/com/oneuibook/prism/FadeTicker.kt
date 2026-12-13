package com.oneuibook.prism

/**
 * F1: a light tick (4 a second) while this device plays, for the crossfade: the on-device player starts the next song
 * near the end ([LocalMusic.crossfadeTick]); the in-app Spotify player fades the song's end out
 * ([SpotifyWeb.endFadeTick]). Stops by itself when nothing of this device plays.
 */
object FadeTicker {
    private const val STEP_MS = 250L
    private var running = false

    private val tick: Runnable = object : Runnable {
        override fun run() {
            if (!Player.playing || !PlaybackGuard.ownsSound()) { running = false; return }
            if (Player.local()) LocalMusic.crossfadeTick() else SpotifyWeb.endFadeTick()
            Spotify.MAIN.postDelayed(this, STEP_MS)
        }
    }

    /** Starts the tick if it isn't running (called when this device starts playing). */
    @JvmStatic
    fun ensure() {
        if (running) return
        running = true
        Spotify.MAIN.postDelayed(tick, STEP_MS)
    }
}
