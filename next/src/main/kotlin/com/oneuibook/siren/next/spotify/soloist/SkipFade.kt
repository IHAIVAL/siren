package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.spotify.SdkState

/**
 * Another song without a click, as the phone's web player has it (its own SpotifyWebDevice.switchTrack), for the other players
 * of Spotify's in this app: the song playing goes out, then the new one is asked for, and the level comes back once that one
 * runs, or after a while.
 * [fade]: the player's level to there in that many ms, told as that word at its end ([quiet] for "out"). On the window's thread.
 */
class SkipFade(private val later: (ms: Long, () -> Unit) -> Unit, private val fade: (to: Float, ms: Int, word: String) -> Unit) {
    private var comesIn = false
    private var seq = 0
    private var from = ""
    /** The skip that waits for the song playing to be quiet. */
    private var waits: (() -> Unit)? = null

    fun skip(currentId: String, send: () -> Unit) {
        val mine = ++seq
        from = currentId
        comesIn = true
        waits?.invoke()
        waits = send
        fade(0f, OUT_MS, "out")
        later(WAIT_MS) { if (mine == seq) quiet() }
        later(WAIT_MS + 900) { if (mine == seq) goIn() }
    }

    /** The song that played is not heard any more, or something else took its level: the new one is asked for. */
    fun quiet() { waits.also { waits = null }?.invoke() }

    /** The level is somebody else's now. */
    fun drop() { comesIn = false }

    /** The player plays [s]: the new song runs (another one, or the same from its top), and the level comes back. */
    fun runs(s: SdkState) { if (comesIn && !s.paused && (s.trackId != from || s.positionMs < 2000)) later(40, ::goIn) }

    private fun goIn() {
        if (!comesIn) return
        comesIn = false
        fade(1f, IN_MS, "in")
    }

    // ---- the phone's (SpotifyWebDevice)
    private companion object {
        const val OUT_MS = 110
        const val IN_MS = 180
        /** The longest a skip waits for the song playing to be quiet. */
        const val WAIT_MS = OUT_MS + 140L
    }
}
