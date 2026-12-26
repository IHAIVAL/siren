package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.PlayerState

/**
 * Whether the device this phone is only the remote of is live: a Connect device it found playing, or another Siren over
 * Siren 링크. While it is, the media session shows its song ([SessionGate], user 12-25 "위에게 나오고"): the media card,
 * the Now Bar and the lock screen, as for this phone's own sound. (12-23 to 12-25 it was an ordinary notification.)
 *
 * It lives while something is heard of the other device: begun by a playing song, it stays through a pause for
 * [PAUSED_MS]. Another Siren tells of every change by itself. A Connect device's next song is asked for (chosen for the
 * user 12-23, by the coordinator): once as the song ends, only with the phone's screen on and the app off it
 * (on it the activity's poll asks), and not while Spotify wants fewer requests ([canAsk]). With no answer it ends
 * [STALE_MS] after the song's end; with the phone's screen off, where nothing is asked, after [UNSEEN_MS].
 *
 * Everything on the main thread; [later] and [cancel] run and take back a task there, [clock] is elapsedRealtime.
 * [changed]: [live] is another now.
 */
class RemoteCard(
    private val on: () -> Boolean,
    private val clock: () -> Long,
    private val later: (Long, Runnable) -> Unit,
    private val cancel: (Runnable) -> Unit,
    private val canAsk: () -> Boolean,
    private val ask: () -> Unit,
    private val changed: () -> Unit,
) {
    /** The other device's song is the session's to show. */
    var live = false
        private set
    private var state = PlayerState()
    /** The session is this phone's own, the app sleeps, the other Siren is out of reach, a car is connected: none. */
    private var barred = true
    /** Another Siren tells this one what it plays (nothing is asked). */
    private var told = false
    private var appOnScreen = true
    private var screenOn = true
    /** Since when the other device is paused, or -1. */
    private var pausedAt = -1L
    private var askedAt = Long.MIN_VALUE / 2
    private var askedOf = -1L
    private val tick = Runnable { look() }

    /** The player changed. [barred], [told]: as the fields. */
    fun follow(s: PlayerState, barred: Boolean, told: Boolean) {
        state = s; this.barred = barred; this.told = told
        look()
    }
    fun app(onScreen: Boolean) { appOnScreen = onScreen; look() }
    fun screen(on: Boolean) { screenOn = on; look() }

    /** The switch, the time or what is around it changed. */
    fun look() {
        cancel(tick)
        val was = live
        live = judge()
        if (!live) pausedAt = -1L
        // (last: who hears of it may ask again)
        if (live != was) changed()
    }

    private fun judge(): Boolean {
        val s = state
        if (barred || !s.output.remote || s.track == null || !on()) return false
        val now = clock()
        val p = s.playback
        if (!p.playing) {
            // (a device found paused begins nothing: only one already live stays a while)
            if (!live) return false
            if (pausedAt < 0) pausedAt = now
            val left = pausedAt + PAUSED_MS - now
            if (left > 0) lookIn(left)
            return left > 0
        }
        pausedAt = -1L
        if (told) return true
        // when the song is over, counted from its report ([Playback.positionAt] stops at the end); no length known: the
        // report itself, and only [UNSEEN_MS] bounds it
        val over = if (p.durationMs > 0) p.reportedAtMs + ((p.durationMs - p.positionMs) / p.speed.coerceAtLeast(0.1f)).toLong() else p.reportedAtMs
        val askAt = maxOf(over + ASK_MARGIN_MS, askedAt + ASK_GAP_MS)
        val asks = !appOnScreen && screenOn && p.durationMs > 0 && askedOf != p.reportedAtMs
        if (asks && now >= askAt && canAsk()) { askedAt = now; askedOf = p.reportedAtMs; ask() }
        val dies = maxOf(over + (if (screenOn && p.durationMs > 0) STALE_MS else UNSEEN_MS), if (askedOf == p.reportedAtMs) askedAt + ANSWER_MS else 0L)
        if (now >= dies) return false
        lookIn(minOf(dies - now, if (asks && askedOf != p.reportedAtMs && askAt > now) askAt - now else Long.MAX_VALUE))
        return true
    }

    private fun lookIn(ms: Long) = later(ms.coerceAtLeast(MIN_WAIT_MS), tick)

    companion object {
        /** Settings > 재생: the media card for a device only found playing (on as it comes). */
        const val PREF = "remote_card"
        /** A paused card stays this long, as Media3's own playback notification does. */
        const val PAUSED_MS = 10 * 60_000L
        /** Asked this long after the song's end, so the answer names the next one. */
        const val ASK_MARGIN_MS = 2_500L
        /** Two questions are never closer than this, whatever the answers say. */
        const val ASK_GAP_MS = 30_000L
        const val ANSWER_MS = 15_000L
        const val STALE_MS = 60_000L
        const val UNSEEN_MS = 60 * 60_000L
        const val MIN_WAIT_MS = 250L
    }
}
