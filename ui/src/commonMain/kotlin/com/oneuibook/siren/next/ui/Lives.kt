package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * docs/STUTTER_ROUND4_PLAN.md V1-b: what the player's screen works out from its movements ([live]), gone through once a frame,
 * all in one go, as the movement's step is told and before anything is composed, laid out or drawn from it.
 *
 * Each of them was a derivedStateOf. Compose asks such a one again for everyone who reads it, and tells each of them all it hangs
 * on, down to the movement itself: 70 to 118 of them worked out on a frame of the player's ways and 830 to 1,550 such notices,
 * where 3.18.0 had 1 to 10 and 63 to 96, and the frame record of the 폴드 울트라 went from 3.3 to 7 ms a frame. Here one is worked
 * out only if something it read is another now, and who reads it reads one number, told anew only if it came out another.
 *
 * All of it is the screen's own thread. What is written while the screen is being composed reaches the others only after that:
 * what one of them needs of it has to be handed to it as a value.
 */
internal class Lives(private val scope: CoroutineScope) : RememberObserver {
    private val all = ArrayList<Live<*>>()
    private val me = Thread.currentThread()
    private var handle: ObserverHandle? = null
    /** The one being worked out now. */
    internal var on: Live<*>? = null
        private set
    private var changed: Set<Any> = emptySet()
    /** Goes up with each time they are gone through; what [Live.turned] says is one of these. */
    internal var round = 0
        private set
    private var told = 0
    /** They are being gone through. */
    private var going = false

    /**
     * All they read, and maybe some of what those that are gone did ([thin]). A song that plays, a line that is sung: something
     * changes on every frame of a player that stands too, and nearly none of it is theirs. That is told from here, at once.
     */
    private val known = HashSet<Any>()
    private var thin = false

    private val reads: (Any) -> Unit = { o -> on?.leaves?.let { if (o !in it) { it += o; known.add(o) } } }

    /** Something changed: each that read it is worked out, and each that read one of those which came out another. */
    private fun changed(what: Set<Any>) {
        // (what they told themselves comes back as a change of its own)
        if (Thread.currentThread() === me && told > 0 && what.size == told) return
        // (told on another thread, or in the middle of one of them: once that is through)
        if (Thread.currentThread() !== me || on != null) { val kept = what.toSet(); scope.launch { changed(kept) }; return }
        if (what.none { it in known }) return
        if (thin) { thin = false; known.clear(); for (h in all) known.addAll(h.leaves) }
        Snapshot.global {
            Snapshot.observe(reads) {
                changed = what; round++; told = 0; going = true
                // (one that comes in or goes while they are gone through: none does, nothing is composed meanwhile)
                try { for (h in all) look(h) } finally { going = false; changed = emptySet() }
            }
            // (in this frame still: the composer and the layout are told before they begin)
            if (told > 0) { Snapshot.sendApplyNotifications(); told = 0 }
        }
    }

    /**
     * [h] as it is after this round's changes. Between two rounds it is as it was worked out: one made since the last round is
     * not to be worked out again for what turned in that one, and where it is read then nothing may be written.
     */
    internal fun look(h: Live<*>) {
        if (!going || h.seen == round || !h.warm) return
        h.seen = round
        var i = 0; var other = h.reads(changed)
        while (!other && i < h.from.size) { val f = h.from[i++]; look(f); other = f.turned == round }
        if (other) work(h)
    }

    private fun work(h: Live<*>) {
        val was = on
        on = h; worked++
        try { if (h.work(round)) told++ } finally { on = was }
    }

    /** [h] read for the first time, or there from now on: it alone. */
    internal fun alone(h: Live<*>) {
        if (on != null) work(h) else Snapshot.withoutReadObservation { Snapshot.observe(reads) { val t = told; work(h); told = t } }
    }

    internal fun add(h: Live<*>) { all += h; if (h.warm) alone(h) }
    internal fun drop(h: Live<*>) { all -= h; thin = true }

    override fun onRemembered() { handle = Snapshot.registerApplyObserver { what, _ -> changed(what) } }
    override fun onForgotten() { handle?.dispose(); handle = null }
    override fun onAbandoned() = onForgotten()

    companion object {
        /** How many were worked out so far: the frame record's count, and the tests'. */
        var worked = 0L
            internal set
    }
}

/** One value of [Lives]: what [what] gives. Worked out from its first reader on; one nobody reads costs nothing. */
internal class Live<T>(private val lives: Lives, private val what: () -> T) : State<T>, RememberObserver {
    private val told = mutableIntStateOf(0)
    private var now: T? = null
    internal var warm = false
        private set
    /** The round it was looked at in last, and the one it came out another in. */
    internal var seen = -1
    internal var turned = -1
        private set
    /** What it read as it was worked out last: the states, and the others of its kind. */
    internal val leaves = ArrayList<Any>(6)
    internal val from = ArrayList<Live<*>>(4)

    internal fun reads(what: Set<Any>): Boolean { for (i in leaves.indices) if (leaves[i] in what) return true; return false }

    /** Worked out; whether anyone who reads it is told. */
    internal fun work(round: Int): Boolean {
        leaves.clear(); from.clear()
        val v = what()
        if (warm && v == now) return false
        now = v
        if (!warm) { warm = true; return false }
        turned = round
        told.intValue = ++count
        return true
    }
    private var count = 0

    @Suppress("UNCHECKED_CAST")
    override val value: T get() {
        val by = lives.on
        if (by == null) {
            if (!warm) lives.alone(this)
            told.intValue
        } else {
            if (warm) lives.look(this) else lives.alone(this)
            if (this !in by.from) by.from += this
        }
        return now as T
    }

    override fun onRemembered() = lives.add(this)
    override fun onForgotten() = lives.drop(this)
    override fun onAbandoned() {}
}

internal val LocalLives = staticCompositionLocalOf<Lives?> { null }

@Composable
internal fun rememberLives(): Lives { val scope = rememberCoroutineScope(); return remember { Lives(scope) } }
