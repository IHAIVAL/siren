package com.oneuibook.siren.next.browse

import androidx.compose.runtime.withFrameNanos
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.look.Moving
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * What the parts of one page read, ask for or wait for ([PageEffect]): each goes on while the page stands on top and stops
 * while something is on it. Once the player over it is shut they do not all begin anew in the frame after that: home has
 * twelve, and beginning them held that frame up (docs/STUTTER_ROUND4_PLAN.md V5). They begin one a frame, from the second
 * frame after it on ([look]): first those that had not come to their end, since somebody waits for what they bring, then,
 * once nothing has moved for a while ([Moving.rest]), those that had, which only bring up to date what is there. Where
 * nothing ever rests they have all begun [Moving.REST_MOST_MS] after it, but none on the player's own way. What is new on
 * the page, or asks for something else than before, waits for nothing.
 *
 * All on the main thread.
 */
internal class PageStarts {
    /** One of them, with what is done as the page is uncovered and as it is covered. */
    private class One(val begin: () -> Unit, val stop: () -> Unit) {
        /** It has begun, and was not stopped since. */
        var on = false
        /** It came to its end when it last went. */
        var done = false
    }
    /** In the order they came: the page's own, then its rows from the top. */
    private val all = LinkedHashSet<One>()
    private var covered = false
    private var spread = false
    /** Goes up each time the page is covered or uncovered. */
    private val turn = MutableStateFlow(0)
    /** The tests are told of each that begins. */
    internal var began: () -> Unit = {}

    /** One of the page's, for as long as it is there: [work] while the page stands on top, [under] while something is on it. */
    suspend fun run(under: (suspend () -> Unit)?, work: suspend () -> Unit): Unit = coroutineScope {
        var job: Job? = null
        lateinit var me: One
        me = One({ job?.cancel(); me.on = true; me.done = false; began(); job = launch { work(); me.done = true } },
            { job?.cancel(); me.on = false; job = under?.let { launch { it() } } })
        all += me
        try { if (covered) me.stop() else me.begin(); awaitCancellation() } finally { all -= me }
    }

    /** The page is [covered] or on top again; [spread]: by the player, shut just now. Told while the pane is composed, too: seen to in the next frame ([tend]). */
    fun look(covered: Boolean, spread: Boolean) {
        if (covered == this.covered) return
        this.covered = covered; this.spread = spread
        turn.value++
    }

    /** Runs while the page is there: stops and begins its parts as it is covered and uncovered. */
    suspend fun tend(): Unit = turn.collectLatest { times ->
        if (times == 0) return@collectLatest
        val from = Moving.clock()
        // (the page's parts that go in this frame are gone after it)
        withFrameNanos { }
        if (covered || !spread) { all.filter { it.on == covered }.forEach { if (covered) it.stop() else it.begin() }; return@collectLatest }
        // (once nothing is waited for any more the last ones begin a frame each, and are to be in time as well)
        val until = from + Moving.REST_MOST_MS - all.size * FRAME_MS
        var n = 0
        while (true) {
            val next = all.firstOrNull { !it.on && !it.done } ?: all.firstOrNull { !it.on } ?: break
            if (next.done) Moving.rest((until - Moving.clock()).coerceAtLeast(0L))
            // (the player comes over them once more: they are covered in a moment)
            do withFrameNanos { } while (Moving.now)
            if (next in all && !next.on) { next.begin(); n++ }
        }
        FrameStats.moveLeft("player close", "$n page effects started, the last ${Moving.clock() - from} ms after it")
    }

    private companion object { const val FRAME_MS = 17L }
}
