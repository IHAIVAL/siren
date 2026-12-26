package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.Playback
import kotlin.math.abs

/**
 * When the session says anew where the song is (12-25, battery). Every controller (the lock screen, the notification, the
 * watch, a car) runs on by itself from the place it was told last, so a song that plays on steadily needs no word. Media3
 * sent the place to all of them every 3 seconds all the same; that is off now ([PlaybackService]), and what it also
 * mended is done here: the players' reports move the place a little each time, too little for Media3 to tell (under a
 * second), and many such steps to the same side would leave the lock screen's bar behind.
 */
internal class SessionPlace {
    private var song: String? = null
    /** The place every controller runs on from. */
    private var told: Playback? = null
    /** The place as Media3 had it last. */
    private var last: Playback? = null

    /** Whether the place of [p] in the song [id] has to be told on its own now: it has gone [DRIFT_MS] from where the controllers have it. */
    fun off(id: String?, p: Playback, now: Long): Boolean {
        val t = told
        val l = last
        val same = id == song
        song = id; last = p
        // (another song, ▶ or ⏸, a jump of a second or more: Media3 tells of these itself, with the place)
        if (!same || t == null || l == null || t.playing != p.playing || abs(l.positionAt(now) - p.positionAt(now)) >= JUMP_MS) { told = p; return false }
        if (abs(t.positionAt(now) - p.positionAt(now)) < DRIFT_MS) return false
        told = p
        return true
    }

    companion object {
        /** Half a second: the bar's own clock counts whole ones. */
        const val DRIFT_MS = 500L
        /** From here on Media3 tells it itself (SimpleBasePlayer's POSITION_DISCONTINUITY_THRESHOLD_MS). */
        const val JUMP_MS = 1000L
    }
}
