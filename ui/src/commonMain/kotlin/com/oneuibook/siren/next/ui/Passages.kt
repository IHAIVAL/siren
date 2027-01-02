package com.oneuibook.siren.next.ui

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos

/**
 * Puts the player where it belongs as the window becomes another ([Passage]): at once, in the first frame of the new window.
 * It never runs a way: the system has just shown its own (the turn, the fold), and the player sliding in after it was a second movement (2027-01-02).
 *
 * The shell tells it of each window as it is composed for it ([window]), before anything that goes by the player's place, and keeps
 * [settle] running. The display and the window's size can arrive a frame apart, either first: what comes within [SETTLE_FRAMES] of the
 * last change is one passage with it, worked out again from what stood before the first.
 */
class Passages(private val motion: PlayerMotion) {
    /** What stood in a window. */
    private class Stood(val shape: Passage.Shape, val place: Standing)
    /** As all was before the window began to change; [origin] as it was then. */
    private class Before(val stood: Stood, val display: Pair<Float, Float>, val origin: Stood?)

    private var shape: Passage.Shape? = null
    private var display = 0f to 0f
    /** What stood before this window was the last of another shape, and how it was put as it came: the user has moved nothing while it stands so. */
    private var origin: Stood? = null
    private var put = Standing(Seen.PAGES)
    private var moves = 0
    private var before: Before? = null
    /** How many there have been. */
    var count = 0
        private set

    /** The window is now one of [now] on a [display]. [song]: there is one; [coming]: or one is being opened. */
    fun window(now: Passage.Shape, display: Pair<Float, Float>, song: Boolean, coming: Boolean, unfoldWhole: () -> Boolean) = Snapshot.withoutReadObservation {
        val was = shape
        if (was == null) { shape = now; this.display = display; put = place(now); moves = motion.moves; return@withoutReadObservation }
        if (was == now && display == this.display) return@withoutReadObservation
        count++
        val from = before?.takeIf { motion.moves == moves } ?: Before(Stood(was, place(was)), this.display, origin?.takeIf { stands(was) })
        before = from
        shape = now; this.display = display
        if (was == now && from.stood.shape == now && from.origin == origin) return@withoutReadObservation
        val a = from.stood; val back = a.shape == now
        val to = Passage.carry(a.shape, now, a.place, from.origin?.takeIf { it.shape == now }?.place, if (now == Passage.Shape.SIDE) coming else song, display != from.display, unfoldWhole())
        origin = if (back) from.origin else a
        // (what the panel showed is open in the player now; else that has open what it had)
        val handed = to.seen != Seen.PAGES && a.place.seen == Seen.PAGES && (a.shape == Passage.Shape.SIDE && a.place.panel)
        motion.stand(to, now, coming, handed)
        put = if (to.seen == Seen.PAGES || handed) to else to.copy(tab = motion.ownTab, info = motion.ownInfo)
        moves = motion.moves
    }

    /** A song has come: beside the pages of a split that is where the player stands, as if it had from the start. */
    fun songCame() {
        if (shape != Passage.Shape.SPLIT || motion.open.targetValue >= 1f) return
        val still = stands(Passage.Shape.SPLIT)
        motion.run(motion.open, 1f)
        if (still) { put = put.copy(seen = Seen.BESIDE, tab = motion.ownTab, info = motion.ownInfo); moves = motion.moves }
    }

    /** Runs anew with each [count]: the window has stood still since, and what comes next is another passage. */
    suspend fun settle() { repeat(SETTLE_FRAMES) { withFrameNanos { } }; before = null }

    /** The user has moved nothing since [put]. Another panel opened in a player that is, or was before, over the whole window moves nothing of this. */
    private fun stands(s: Passage.Shape): Boolean {
        val now = place(s)
        if (motion.moves != moves || now.seen != put.seen) return false
        val same = now.tab == put.tab && now.info == put.info
        return when (now.seen) {
            Seen.WHOLE -> true
            Seen.BESIDE -> same || origin?.place?.seen == Seen.WHOLE
            Seen.PAGES -> s != Passage.Shape.SIDE || now.panel == put.panel && (!now.panel || same)
        }
    }

    /** What stands in a window [s] now. */
    private fun place(s: Passage.Shape): Standing = when {
        !motion.up -> Standing(Seen.PAGES, motion.asideHas, motion.asideWanted, motion.asideWanted && motion.asideInfo)
        else -> Standing(if (s == Passage.Shape.SPLIT && !motion.wide) Seen.BESIDE else Seen.WHOLE, motion.ownTab, info = motion.ownInfo)
    }

    companion object { const val SETTLE_FRAMES = 8 }
}
