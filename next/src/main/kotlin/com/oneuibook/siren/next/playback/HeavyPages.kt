package com.oneuibook.siren.next.playback

import android.os.SystemClock

/**
 * When the app may make a new hidden web page beside the in-app player (Google's lyrics search, the lyric video's
 * YouTube page, open.spotify.com's web player).
 *  - 2.0.1 b69 L4 (b): the lyrics measurement's "웹 조회" probe holds them all while it is on (Google's search answers
 *    null and the caller asks Naver and Daum; a video is not watched).
 *  - 2.0.1 b69 item 3 P2 ("버벅이면 노래가 3초쯤에서 이상해짐"): a song that starts in the in-app player has its page's
 *    script thread, which all the app's web pages share, to itself until it has played [SONG_START_MS]. A new page
 *    waits for that; plain requests (the lyrics sources' answers) are not held. A song paused, or played elsewhere,
 *    holds nothing.
 */
object HeavyPages {
    /** How long a song plays in the in-app player before a new hidden page may start. */
    const val SONG_START_MS = 5_000L
    /** The longest a worker waits for [awaitOpen] (the song start's hold and a little more). */
    const val WAIT_MAX_MS = SONG_START_MS + 1_000L

    /** The measurement holds new pages ([com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_WEB_HOLD]). */
    @Volatile var probeHold = false

    var clock: () -> Long = SystemClock::elapsedRealtime
    @Volatile private var playing = false
    @Volatile private var song = ""
    @Volatile private var playingSince = Long.MIN_VALUE / 2
    /** Pages that waited for a song start, and the longest wait (self test). */
    @Volatile var waited = 0
        private set

    /** The in-app player's state ([trackId], [paused]); a song starting or playing again opens the hold. Any thread. */
    fun onInApp(trackId: String, paused: Boolean) {
        if (paused) { playing = false; return }
        if (!playing || trackId != song) playingSince = clock()
        playing = true
        song = trackId
    }

    /** Playback left the in-app player: nothing held. */
    fun onInAppGone() { playing = false }

    /** ms until a song start lets a new page start (0: now). */
    fun holdLeft(now: Long = clock()): Long = if (!playing) 0L else (SONG_START_MS - (now - playingSince)).coerceAtLeast(0L)

    /** True when a new hidden page may be made now. */
    fun mayOpen(): Boolean = !probeHold && holdLeft() == 0L

    /**
     * A worker thread about to make a page: waits out a song start (at most [WAIT_MAX_MS]); false when the measurement's
     * probe holds pages. Never on the main thread (it answers at once there).
     */
    fun awaitOpen(sleep: (Long) -> Unit = Thread::sleep): Boolean {
        var first = true
        val until = clock() + WAIT_MAX_MS
        while (!probeHold) {
            val left = holdLeft()
            if (left == 0L || android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return true
            if (clock() >= until) return true
            if (first) { waited++; first = false }
            sleep(minOf(left, 250L))
        }
        return false
    }

    fun line(): String = "new web pages held for a song start: $waited" + if (probeHold) " (held by the lyrics measurement)" else ""
}
