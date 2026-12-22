package com.oneuibook.siren.next.watch

import com.oneuibook.siren.next.state.PlayerState

/**
 * Tells a watch whose Siren is closed what plays, for its entry in the watch's Now Bar ([WatchPlaying]): one word when
 * something starts, at a new song, at pause and at the end, and every ten minutes while it plays; none while nothing does.
 */
class WatchNews(private val port: Port, private val clock: () -> Long) {
    interface Port {
        fun put(p: WatchPlaying)
        fun remove()
    }
    private var last: WatchPlaying? = null

    /** The player's state is now [s]; [session]: the app holds a media session for it. */
    fun on(s: PlayerState, session: Boolean) {
        val t = s.track
        val was = last
        if (t == null) { if (was != null) { last = null; port.remove() }; return }
        val n = WatchPlaying(t.id.value, t.title, t.artist, s.playback.playing, session, clock())
        // (a song only lying there after the app's start is no news; the pause of one that played is)
        if (was == null && !n.playing) return
        if (was != null && n.copy(at = was.at) == was && !(n.playing && n.at - was.at >= WatchPlaying.AGAIN_MS)) return
        last = n
        port.put(n)
    }
}
