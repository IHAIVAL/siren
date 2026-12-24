package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.DeferredTransitionState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.CompositingStrategy
import com.oneuibook.siren.next.look.Without

/**
 * Which page the pages' pane shows, and when the way to another one starts (docs/ALBUM_STUTTER_PLAN.md S1, user 12-24:
 * an opening album was first seen 40 % on its way). The page asked for is made first, unseen under the one shown; its way
 * starts once a frame has come on time after that, so that the way's clock runs only over pictures that are shown. Every
 * way goes through here: out of a tile, back into it, from the side, from tab to tab. One per [BrowseHost].
 */
internal class PageFlow(first: Shown, private val grow: TileGrow) {
    val state = DeferredTransitionState(first)
    /** The pages in sight: the one shown and those on their way. */
    var seen by mutableStateOf(setOf(first))
        private set
    /** The page being made ready, unseen; its way starts when it is ([made]). */
    var making by mutableStateOf<Shown?>(null)
        private set
    /** The page under the one a finger is swiping away ([BackPeek]). */
    var peeked by mutableStateOf<Shown?>(null)
        private set
    /** The player comes over the pages, or is there. */
    var paused: () -> Boolean = { false }
    /** Refreshes a second of the display. */
    var hz = 60f
    /** Goes up on each frame of the wait: the page made ready is drawn on every one, so that a late one shows. */
    var beat by mutableIntStateOf(0)
        private set

    private var wanted = first
    /** The pages made and drawn in time: a way to one of them starts at once. */
    private val ready = hashSetOf(first)
    /** Which page is over which: one grown out of a tile stays over the page the tile is on, both ways. */
    private val over = HashMap<Shown, Float>()

    /** The page to be shown is [key]; called as the pane is composed. */
    fun want(key: Shown) {
        if (key == wanted) return
        wanted = key
        when {
            // (turned back before the way began: nothing has moved)
            state.targetState == key -> making = null
            key in ready -> go(key)
            else -> make(key)
        }
    }

    private fun make(key: Shown) { making = key; state.defer(key) }

    /** Waits until [making] is ready, and starts its way where it is still the page wanted. */
    suspend fun made() {
        val key = making ?: return
        val asked = grow.askedAt()
        // (it was composed, laid out and drawn within the frame before the first one here; all is done on the frames
        // themselves, so that the way begins on the very one that came on time)
        var last = 0L; var gap = 0L
        while (making == key) withFrameNanos { now ->
            if (making != key) return@withFrameNanos
            if (last != 0L && (onTime(now - last, gap, hz) || now - asked >= LIMIT_NS)) {
                ready += key; making = null
                if (wanted == key) go(key)
            } else {
                if (last != 0L) gap = now - last
                last = now; beat++
            }
        }
    }

    /** The way to [to], which is ready, begins where the pages are now. */
    private fun go(to: Shown) {
        val from = state.targetState
        making = null; peeked = null
        val out = to.depth > from.depth
        val grows = grow.choose(from, to)
        over[to] = (over[from] ?: 0f) + (if (!grows) 0f else if (out) 1f else -1f)
        seen = seen + to
        if (grows) grow.began(out)
        state.animateTo(to)
    }

    /** A finger begins to swipe back to [under]: it is in sight from now on, behind the page on top. */
    fun peek(under: Shown) { peeked = under; seen = seen + under; if (under !in ready) make(under) }

    /** The finger took it back. */
    fun unpeek(under: Shown) { if (peeked == under) { peeked = null; if (making == under) making = null } }

    /** Whether nothing is on its way and no finger holds a page. */
    val still get() = state.currentState == state.targetState && peeked == null

    /** Whether [s] is the page shown while nothing is on its way, nor about to be. */
    fun stands(s: Shown) = still && making == null && s == state.targetState

    /**
     * How the page [s] is drawn (docs/ALBUM_STUTTER_PLAN.md S2): standing, as it is; on its way, under one, or made ready
     * for one, as one picture of its own size, which is then moved, grown and faded without its letters, covers and glass
     * being drawn again. The picture is made in the wait, before the way starts.
     */
    fun picture(s: Shown): CompositingStrategy =
        if (!PAGES_AS_PICTURES || Without.PAGE_PICTURE.now || stands(s)) CompositingStrategy.Auto else CompositingStrategy.Offscreen

    /** The pages have come to rest. */
    fun rest() {
        val top = state.targetState
        seen = setOf(top)
        ready.retainAll(seen); ready += top
        over.keys.retainAll(seen)
        grow.rest()
    }

    /** Whether [s] is composed: a page left behind is empty until it is asked for again. */
    fun live(s: Shown) = s in seen || s == making

    /** How far up [s] lies; one made ready is under all others. */
    fun height(s: Shown): Float = if (s == state.pendingTargetState) UNDER_ALL else over[s] ?: 0f

    /** The strength of a page made ready: just enough to be drawn, too little to be seen, another on each frame. */
    fun faint(): Float = if (beat % 2 == 0) FAINT else FAINT * 1.1f

    companion object {
        /** The longest wait after the tap; then the page goes as it is (docs/ALBUM_STUTTER_PLAN.md S1, our pick). */
        const val LIMIT_NS = 250_000_000L
        private const val UNDER_ALL = -1000f
        private const val FAINT = 1f / 255f

        /** Whether a frame [gap] ns after the one before came on time at [hz] a second; [before]: the gap before that. A display that runs slower for the moment sends its frames evenly. */
        fun onTime(gap: Long, before: Long, hz: Float): Boolean =
            gap <= 1.5e9 / hz || (gap <= 25_000_000L && kotlin.math.abs(gap - before) <= 2_000_000L)
    }
}
