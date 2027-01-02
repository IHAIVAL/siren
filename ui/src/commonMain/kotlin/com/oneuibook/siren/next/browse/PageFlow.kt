package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.DeferredTransitionState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.CompositingStrategy
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.look.Without
import kotlinx.coroutines.delay

/**
 * Which page the pages' pane shows, and when the way to another one starts (docs/ALBUM_STUTTER_PLAN.md S1, user 12-24:
 * an opening album was first seen 40 % on its way). The page asked for is made first, unseen under the one shown; its way
 * starts once a frame has come on time after that, so that the way's clock runs only over pictures that are shown. The
 * page under the one shown stays made ([kept]), so that nothing is composed for the way back. Every way goes through here: out of a
 * tile, back into it, from the side, from tab to tab. One per [BrowseHost].
 */
internal class PageFlow(first: Shown, private val grow: TileGrow) {
    val state = DeferredTransitionState(first)
    private val sight = mutableStateOf(setOf(first))
    private val under = mutableStateOf<Shown?>(null)
    /** The pages in sight: the one shown and those on their way. */
    var seen: Set<Shown>
        get() = sight.value
        private set(v) { sight.value = v; tell() }
    /** The page being made ready, unseen; its way starts when it is ([made]). */
    var making by mutableStateOf<Shown?>(null)
        private set
    /** The page under the one a finger is swiping away ([BackPeek]). */
    var peeked by mutableStateOf<Shown?>(null)
        private set
    /**
     * The page under the one shown (docs/ALBUM_STUTTER_PLAN.md S3): it stays made though nothing of it is seen, and its
     * picture stays, so that Back composes nothing. Held as the state's pending target, which is what the library keeps.
     */
    var kept: Shown?
        get() = under.value
        private set(v) { under.value = v; tell() }
    /** The page under the one shown where it is not made (two steps back, another tab): made once nothing moves ([fill]). */
    var missing by mutableStateOf<Shown?>(null)
        private set
    /** The pages composed now, the one shown and the one under it, each with what its parts are told. */
    val here = HashMap<Shown, PageLife>()
    private fun tell() = here.values.forEach { it.look() }
    /** The player comes over the pages, or is there. */
    var paused: () -> Boolean = { false }
    /**
     * The player stands open over all of the pages, or is on its way down from there (docs/ALBUM_STUTTER_PLAN.md S6): they
     * stay made under it, and the page shown rests as one under another page does ([PageLife.covered]).
     */
    var beneath = false
        set(v) { if (field != v) { field = v; tell() } }
    /** The pages stand beside the tablet's column: none of them moves, and what is on one goes before the other's comes ([PageTurn]). */
    var beside = false
    /** They do so on the way now: but for a page that grows out of its tile or goes back into it. */
    val turns: Boolean get() = beside && grow.move?.spot?.lost != false
    /** Refreshes a second of the display. */
    var hz = 60f
    /** Goes up on each frame of the wait: the page made ready is drawn on every one, so that a late one shows. */
    var beat by mutableIntStateOf(0)
        private set

    private var wanted = first
    init { grow.shown = first }
    /** The pages made and drawn in time. */
    private val ready = hashSetOf(first)
    /** Which page is over which: one grown out of a tile stays over the page the tile is on, both ways. */
    private val over = HashMap<Shown, Float>()
    /** The page let go of when memory ran short: not made ahead again. */
    private var refused: Shown? = null
    /** Something has come for the page being made ready since the last frame: it is composed on this one. */
    private var stirred = false

    /** The page to be shown is [key]; called as the pane is composed. */
    fun want(key: Shown) {
        if (key == wanted) return
        wanted = key
        when {
            // (turned back before the way began: nothing has moved)
            state.targetState == key -> { making = null; grow.nearNoMore(); moves() }
            // (one in sight, on its way or under a finger's swipe, goes from where it is)
            key in ready && key in seen -> go(key)
            // (one kept under the page shown has nothing to be composed; but the pictures of the two are made now, and the
            // way waits for them as well)
            else -> make(key)
        }
    }

    /** [key] lies over the pages in sight, or under them: known before it is made, and the same until it is gone again. */
    private fun rank(key: Shown) {
        if (key in seen && key in over) return
        val from = state.targetState
        val now = seen.map { over[it] ?: 0f }
        over[key] = if (key.tab == from.tab && key.depth < from.depth) now.min() - 1f else now.max() + 1f
    }

    private fun make(key: Shown) { if (beside) rank(key); making = key; state.defer(key); grow.near(state.targetState, key); moves() }

    /**
     * [under] is the page under the one to be shown (null: it is a tab's first). Called as the pane is composed, after
     * [want]: where a way has just ended the page is held on to in that same composition, else the library lets go of it.
     */
    fun keep(under: Shown?) {
        if (!still || making != null) return
        val on = under.takeUnless { Without.PAGE_UNDER.now }
        when {
            on != null && on == kept -> state.defer(on)
            on != null && on in seen && on in here -> { kept = on; missing = null; state.defer(on) }
            else -> { kept = null; missing = on.takeIf { it != refused } }
        }
    }

    /** Makes the page that is [missing] under the one shown, once nothing has moved for a while. */
    suspend fun fill() {
        val under = missing ?: return
        while (missing == under) {
            Moving.rest()
            if (!Moving.resting || !still || making != null) { delay(LOOK_MS); continue }
            kept = under; state.defer(under)
            // (composed in the first of the two frames, drawn by the second)
            repeat(2) { withFrameNanos { } }
            if (kept == under) ready += under
            return
        }
    }

    /** The system runs short of memory: the page nothing is seen of goes; Back makes it again, as [want] does. */
    fun letGo() { val u = kept?.takeIf { it !in seen } ?: return; refused = u; kept = null }

    /** [s] is composed no more. */
    fun gone(s: Shown) { here -= s; ready -= s; if (s == kept) kept = null }

    /** Waits until [making] is ready, and starts its way where it is still the page wanted. */
    suspend fun made() {
        val key = making ?: return
        val asked = grow.askedAt()
        // (it was composed, laid out and drawn within the frame before the first one here; all is done on the frames
        // themselves, so that the way begins on the very one that came on time)
        var last = 0L; var gap = 0L
        while (making == key) withFrameNanos { now ->
            if (making != key) return@withFrameNanos
            if (last != 0L && (!stirred && onTime(now - last, gap, hz) || now - asked >= LIMIT_NS)) {
                ready += key; making = null
                if (wanted == key) go(key)
            } else {
                if (last != 0L) gap = now - last
                last = now; stirred = false; beat++
            }
        }
    }

    /** The way to [to], which is ready, begins where the pages are now. */
    private fun go(to: Shown) {
        val from = state.targetState
        making = null; peeked = null
        val out = to.depth > from.depth
        val grows = grow.choose(from, to)
        if (!beside || to !in over) over[to] = (over[from] ?: 0f) + (if (!grows) 0f else if (out) 1f else -1f)
        seen = seen + to; grow.shown = to
        if (grows) grow.began(out)
        state.animateTo(to)
        moves()
    }

    /** A finger begins to swipe back to [under]: it is in sight from now on, behind the page on top. */
    fun peek(under: Shown) { if (beside) rank(under); peeked = under; seen = seen + under; if (under !in ready) make(under) else moves() }

    /** The finger took it back. */
    fun unpeek(under: Shown) { if (peeked == under) { peeked = null; if (making == under) making = null; moves() } }

    /** The page a keyboard was last at ([keysInto]). */
    internal var keysAt: Shown? = null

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
        if (kept == top) kept = null
        seen = setOf(top)
        ready.retainAll { it == top || it == kept }; ready += top
        over.keys.retainAll(seen)
        grow.rest()
        moves()
    }

    // ---- what waits for the way's end (docs/ALBUM_STUTTER_PLAN.md S4)

    /** A page is on its way, under a finger, or made ready to go. */
    val busy get() = making != null || !still

    /** [busy], as the parts of the pages are told of it: a state of its own, for the reason said at [PageLife]. */
    var moving by mutableStateOf(false)
        private set
    /** Other work is told whether a page moves ([Moving]). */
    private fun moves() { val b = busy; moving = b; Moving.page(this, b) }

    /** The pane goes: nothing of it moves any more. */
    fun left() = Moving.page(this, false)

    /** Something to be put on the screen: [soon] also while the page is only made ready, [write] once it may, then [done]. */
    class Held internal constructor(internal val soon: Boolean, internal val write: () -> Unit, internal val done: () -> Unit) { internal var since = 0L }
    private val held = ArrayList<Held>()

    /**
     * Puts on the screen what has come for a page, with [write]: now, or, while one is on its way, in the frame in which it
     * comes to rest. A list put there half way is composed and drawn whole while the page moves. What comes while the page
     * is only made ready goes on it at once, so that it is there from the start, and nothing is held back longer than
     * [HOLD_NS]; [soon] false: not then either, and for as long as it takes (nobody waits for it).
     */
    fun put(soon: Boolean = true, write: () -> Unit, done: () -> Unit = {}): Held? {
        if (if (soon) still else !busy) { stirred = making != null; write(); done(); return null }
        return Held(soon, write, done).also { held += it }
    }

    /** Whoever wanted it is gone. */
    fun drop(h: Held) { held -= h }

    /** Runs while [busy]. Begun after the way's own clock, so that on each frame it is looked at after the page has moved. */
    suspend fun land() {
        while (busy || held.isNotEmpty()) withFrameNanos { now ->
            for (h in held.toList()) {
                if (h.since == 0L) h.since = now
                if (if (h.soon) still || now - h.since >= HOLD_NS else !busy) { held -= h; h.write(); h.done() }
            }
        }
    }

    /** Whether [s] is composed: a page left behind is empty until it is asked for again. */
    fun live(s: Shown) = s in seen || s == making || s == kept

    /** How far up [s] lies; one made ready is under all others. */
    fun height(s: Shown): Float = if (s == state.pendingTargetState) UNDER_ALL else over[s] ?: 0f

    /** The strength of the page [s], which is not in sight: made ready, just enough to be drawn, too little to be seen, another on each frame; only kept, none. */
    fun faint(s: Shown): Float = if (s != making) 0f else if (beat % 2 == 0) FAINT else FAINT * 1.1f

    companion object {
        /** The longest wait after the tap; then the page goes as it is (docs/ALBUM_STUTTER_PLAN.md S1, our pick). */
        const val LIMIT_NS = 250_000_000L
        /** The longest an answer is held back for a page on its way (the plan's pick). */
        const val HOLD_NS = 500_000_000L
        private const val UNDER_ALL = -1000f
        private const val FAINT = 1f / 255f
        private const val LOOK_MS = 100L

        /** Whether a frame [gap] ns after the one before came on time at [hz] a second; [before]: the gap before that. A display that runs slower for the moment sends its frames evenly. */
        fun onTime(gap: Long, before: Long, hz: Float): Boolean =
            gap <= 1.5e9 / hz || (gap <= 25_000_000L && kotlin.math.abs(gap - before) <= 2_000_000L)
    }
}
