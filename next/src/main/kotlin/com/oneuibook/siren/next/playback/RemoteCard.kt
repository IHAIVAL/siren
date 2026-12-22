package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.TrackId

/**
 * The notification while this phone is only the remote of another device (user 12-23 "리모컨 띄우면 위에 알림 안오나?
 * 나우바랑"): a Connect device it found playing, or another Siren over Siren 링크. An ordinary ongoing notification and
 * NOT a media session: a playing local session took the user's Buds to the phone that sounds nothing (b83 item 11,
 * [SessionGate]), and the volume keys stay the phone's own. While a session is held (this phone's own sound, or playback
 * this phone sent to a Connect device) there is no such card, so there is only ever one.
 *
 * It lives while something is heard of the other device: put up by a playing song, it stays through a pause for
 * [PAUSED_MS]. Another Siren tells of every change by itself. A Connect device's next song is asked for (chosen for the
 * user 12-23, by the coordinator): once as the song ends, only with the phone's screen on and the app off it
 * (on it the activity's poll asks), and not while Spotify wants fewer requests ([canAsk]). With no answer the card goes
 * [STALE_MS] after the song's end; with the phone's screen off, where nothing is asked, after [UNSEEN_MS].
 *
 * Everything on the main thread; [later] and [cancel] run and take back a task there, [clock] is elapsedRealtime.
 */
class RemoteCard(
    private val on: () -> Boolean,
    private val clock: () -> Long,
    private val later: (Long, Runnable) -> Unit,
    private val cancel: (Runnable) -> Unit,
    private val hasCover: (TrackId) -> Boolean,
    private val canAsk: () -> Boolean,
    private val ask: () -> Unit,
    private val face: Face,
) {
    /** Where the card is drawn ([RemoteCardFace]; tests: a list). */
    interface Face {
        fun show(c: Card)
        fun hide()
    }

    /** What the card says. [startedAt]: when the song would have begun, on [clock] (a playing song's running time). */
    data class Card(val id: TrackId, val title: String, val artist: String, val device: String, val playing: Boolean,
                    val startedAt: Long, val endsAt: Long, val cover: Boolean)

    /** The card on screen now, or null. */
    var shown: Card? = null
        private set
    private var state = PlayerState()
    /** A media session is held, or the app sleeps: no card. */
    private var barred = true
    /** Another Siren tells this one what it plays (nothing is asked). */
    private var told = false
    private var appOnScreen = true
    private var screenOn = true
    /** The playback the user swiped away: its device. No card for it until something else plays. */
    private var dismissed: String? = null
    /** Since when the other device is paused, or -1. */
    private var pausedAt = -1L
    /** A song whose cover is on its way, and since when: the card waits a moment so both change at once. */
    private var coming: TrackId? = null
    private var comingAt = 0L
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
    /** The user swiped the card away. */
    fun dismiss() { dismissed = state.output.id; look() }
    /** The switch, a cover or the permission changed. */
    fun look() {
        cancel(tick)
        val s = state
        val t = s.track
        val now = clock()
        if (barred || !s.output.remote || t == null) { dismissed = null; pausedAt = -1L; coming = null; hide(); return }
        if (dismissed != null && dismissed != s.output.id) dismissed = null
        if (!on() || dismissed != null) { hide(); return }
        val p = s.playback
        if (!p.playing) {
            // (a device found paused puts nothing up: only a card already there stays a while)
            if (shown == null) return
            if (pausedAt < 0) pausedAt = now
            val left = pausedAt + PAUSED_MS - now
            if (left <= 0) { hide(); return }
            show(card(s, now))
            lookIn(left)
            return
        }
        pausedAt = -1L
        // when the song is over, counted from its report ([Playback.positionAt] stops at the end); no length known: the
        // report itself, and only [UNSEEN_MS] bounds it
        val over = if (p.durationMs > 0) p.reportedAtMs + ((p.durationMs - p.positionMs) / p.speed.coerceAtLeast(0.1f)).toLong() else p.reportedAtMs
        if (told) { put(s, now); return }
        val askAt = maxOf(over + ASK_MARGIN_MS, askedAt + ASK_GAP_MS)
        val asks = !appOnScreen && screenOn && p.durationMs > 0 && askedOf != p.reportedAtMs
        if (asks && now >= askAt && canAsk()) { askedAt = now; askedOf = p.reportedAtMs; ask() }
        val dies = maxOf(over + (if (screenOn && p.durationMs > 0) STALE_MS else UNSEEN_MS), if (askedOf == p.reportedAtMs) askedAt + ANSWER_MS else 0L)
        if (now >= dies) { hide(); return }
        put(s, now)
        lookIn(minOf(dies - now, if (asks && askedOf != p.reportedAtMs && askAt > now) askAt - now else Long.MAX_VALUE))
    }

    /** The playing song on the card; a new one waits up to [COVER_MS] for its cover when another is shown. */
    private fun put(s: PlayerState, now: Long) {
        val c = card(s, now)
        val was = shown
        if (was != null && was.id != c.id && !c.cover) {
            if (coming != c.id) { coming = c.id; comingAt = now }
            val left = comingAt + COVER_MS - now
            if (left > 0) { later(left, coverWait); return }
        }
        coming = null
        cancel(coverWait)
        show(c)
    }
    private val coverWait = Runnable { look() }

    private fun card(s: PlayerState, now: Long): Card {
        val t = s.track!!
        val at = s.playback.positionAt(now)
        return Card(t.id, t.title, t.artist, s.output.name.trim(), s.playback.playing, now - at,
            if (s.playback.durationMs > 0) now - at + s.playback.durationMs else 0L, hasCover(t.id))
    }

    private fun show(c: Card) {
        val was = shown
        // (the time runs by itself: told again only when it really moved)
        if (was != null && was.copy(startedAt = c.startedAt, endsAt = c.endsAt) == c && (!c.playing || kotlin.math.abs(was.startedAt - c.startedAt) < DRIFT_MS)) return
        shown = c
        face.show(c)
    }

    private fun hide() {
        cancel(coverWait)
        pausedAt = -1L
        if (shown == null) return
        shown = null
        face.hide()
    }

    private fun lookIn(ms: Long) = later(ms.coerceAtLeast(MIN_WAIT_MS), tick)

    companion object {
        /** Settings > 재생: the card (on as it comes). */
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
        const val COVER_MS = 1_500L
        const val DRIFT_MS = 2_000L
        const val MIN_WAIT_MS = 250L
    }
}
