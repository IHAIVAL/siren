package com.oneuibook.siren.next.browse

import androidx.compose.runtime.BroadcastFrameClock
import com.oneuibook.siren.next.look.Moving
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

/** docs/STUTTER_ROUND4_PLAN.md V5: as the player ends shut, what the pages read does not all begin anew in one frame. */
class PageStartsTest {
    /** The main thread, its clock moved on by hand. */
    @OptIn(InternalCoroutinesApi::class)
    private class Main : CoroutineDispatcher(), Delay {
        var now = 0L
        private val queue = ArrayDeque<Runnable>()
        private val later = ArrayList<Pair<Long, Runnable>>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue += block }
        override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
            later += now + timeMillis to Runnable { with(continuation) { resumeUndispatched(Unit) } }
        }
        fun drain() { while (true) { (queue.removeFirstOrNull() ?: later.filter { it.first <= now }.minByOrNull { it.first }?.also { later -= it }?.second ?: return).run() } }
    }

    private val main = Main()
    private val frames = BroadcastFrameClock()
    private val scope = CoroutineScope(main + frames + Job())
    private val starts = PageStarts()
    /** Each start: which, and in which frame since [shut]. */
    private val seen = ArrayList<Pair<String, Int>>()
    private var frame = 0

    init { Moving.clock = { main.now }; scope.launch { starts.tend() }; main.drain() }
    @After fun over() { scope.cancel(); main.drain(); Moving.clearForTest() }

    private fun part(name: String, work: suspend () -> Unit = {}) = scope.launch { starts.run(null) { seen += name to frame; work() } }.also { main.drain() }
    private fun frame() { main.now += 8; frame++; main.drain(); frames.sendFrame(main.now * 1_000_000); main.drain() }
    private fun frames(ms: Int, each: () -> Unit = {}) = repeat(ms / 8) { each(); frame() }
    /** The player stands open over the page for a while, then is shut: that is frame 0. */
    private fun shut() {
        starts.look(covered = true, spread = false); frames(2_000)
        Moving.begin(); frames(400); Moving.end()
        seen.clear(); frame = 0
        starts.look(covered = false, spread = true); main.drain()
    }

    @Test fun oneAFrameOnceNothingMoves() {
        val names = List(12) { "part $it" }; names.forEach { part(it) }
        assertEquals("a page opened asks at once", names.map { it to 0 }, seen)
        shut()
        frames(480); assertEquals("none before a rest", emptyList<Any>(), seen)
        frames(300)
        assertEquals("in the order they stand in", names, seen.map { it.first })
        assertEquals("one a frame", 12, seen.map { it.second }.toSet().size)
    }

    /** What had not come yet as the player came over the page does not wait for a rest, nor for the others. */
    @Test fun whatIsMissingComesFirst() {
        part("there"); part("missing") { awaitCancellation() }
        shut(); frames(24) { Moving.scroll() }
        assertEquals(listOf("missing"), seen.map { it.first })
        assertTrue("not in the frame of the end, nor in the next: ${seen[0].second}", seen[0].second == 2)
    }

    @Test fun aListScrolledOnAndOnHoldsNothingUpForLong() {
        repeat(12) { part("part $it") }
        shut()
        frames(2_700) { Moving.scroll() }; assertEquals(emptyList<Any>(), seen)
        frames((Moving.REST_MOST_MS - 2_700).toInt()) { Moving.scroll() }
        assertEquals(12, seen.size); assertEquals("one a frame", 12, seen.map { it.second }.toSet().size)
    }

    @Test fun coveredAgainNoneBegins() {
        repeat(12) { part("part $it") }
        shut(); frames(200)
        starts.look(covered = true, spread = false); frames(4_000)
        assertEquals(emptyList<Any>(), seen)
        // (and shut once more, the wait is counted from there)
        starts.look(covered = false, spread = true); frame = 0
        frames(24) { Moving.scroll() }; assertEquals(emptyList<Any>(), seen)
        frames(800); assertEquals(12, seen.size)
    }

    /** Opened again as the longest wait is over: none begins on the player's way, which covers them; all do where it turns back. */
    @Test fun noneBeginsOnThePlayersOwnWay() {
        repeat(12) { part("part $it") }
        shut(); frames(2_600) { Moving.scroll() }
        Moving.begin(); frames(800); assertEquals(emptyList<Any>(), seen)
        Moving.end(); frames(150); assertEquals(12, seen.size)
        shut(); frames(2_600) { Moving.scroll() }
        Moving.begin(); frames(400); starts.look(covered = true, spread = false); Moving.end(); frames(4_000)
        assertEquals(emptyList<Any>(), seen)
    }

    /** Rows scrolled into, a list's next songs, a pull to refresh: another part, or one that asks for something else. */
    @Test fun whatIsNewWaitsForNothing() {
        repeat(3) { part("part $it") }
        shut(); frame(); val at = frame
        part("row scrolled into")
        assertEquals(listOf("row scrolled into" to at), seen)
    }

    /** Back to a page under another one: as before, all at once. */
    @Test fun aPageComeBackToAsksAtOnce() {
        repeat(3) { part("part $it") }
        starts.look(covered = true, spread = false); frames(500); seen.clear(); frame = 0
        starts.look(covered = false, spread = false); frame()
        assertEquals(List(3) { "part $it" to 1 }, seen)
    }

    /** Covered and uncovered before the next frame: nothing has been on it. */
    @Test fun aPageNeverSeenCoveredGoesOn() {
        part("there"); seen.clear()
        starts.look(covered = true, spread = false); starts.look(covered = false, spread = false); frames(100)
        assertEquals(emptyList<Any>(), seen)
    }

    /** A page that goes as it is uncovered asks for nothing any more. */
    @Test fun aPageThatGoesAsksForNothing() {
        val p = part("there"); starts.look(covered = true, spread = false); frames(100); seen.clear()
        starts.look(covered = false, spread = false); p.cancel(); frames(100)
        assertEquals(emptyList<Any>(), seen)
    }

    /** Under the player nothing goes on. */
    @Test fun coveredTheyStop() {
        var beats = 0
        part("clock") { while (true) { beats++; delay(100) } }
        frames(1_000); assertTrue(beats >= 9)
        starts.look(covered = true, spread = false); frame(); val had = beats
        frames(1_000); assertEquals(had, beats)
    }
}
