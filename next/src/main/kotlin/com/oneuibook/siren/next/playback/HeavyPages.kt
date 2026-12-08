package com.oneuibook.siren.next.playback

/**
 * When the app may make a new hidden web page beside the in-app player (Google's lyrics search, the lyric video's
 * YouTube page). 2.0.1 b69 L4 (b): the lyrics measurement's "웹 조회" probe holds them all while it is on (Google's
 * search answers null and the caller asks Naver and Daum; a video is not watched).
 */
object HeavyPages {
    /** The measurement holds new pages ([com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_WEB_HOLD]). */
    @Volatile var probeHold = false

    /** True when a new hidden page may be made now. */
    fun mayOpen(): Boolean = !probeHold
}
