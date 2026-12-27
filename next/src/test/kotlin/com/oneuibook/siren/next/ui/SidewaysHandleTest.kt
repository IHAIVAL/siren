package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.SplitShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * A tablet on its side, the handle between an album's page and the player dragged from one line to another: the page has two
 * columns beside a player in its own place and one at 2/3, and goes from the one form into the other with the handle, never in one frame
 * (user 12-25 00:25 KST "태블릿 전환이 이상하넹", said of the player's half of the same drag). 12-27: the player
 * alone has the one place and comes back to it, and the page turns to one column between there and 2/3, with the lyrics open.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class SidewaysHandleTest : SidewaysPages() {
    @Test fun thePageGoesWithTheHandle() {
        begin()
        // (a window so low that the player's own place is a third of it: the page beside it has the room for its two columns)
        device("tablet", 1400f, 780f); resize(1400f, 780f)
        openAlbum(); both("album")
        openList(); both("playlist")
    }

    private fun both(what: String) {
        motion.run(motion.open, 1f); settle(1400)
        val (first, second) = SplitShare.lines(kind(), spec())
        look(whole); val home = parts()
        assertTrue("$what: beside the cover $home", home["song 1"]!!.l > home["cover"]!!.r)
        across("$what, pulled out to 1/2 and back", first, at = 0.5f)
        across("$what, pushed in and back", first, at = 0.3f)
        look(whole); val even = parts()
        for ((n, b) in home) if (b != null) assertEquals("$what: $n as it was after the pull, $b ${even[n]}", b.l, even[n]!!.l, 0.6f)
        motion.run(motion.lyrics, 1f); settle(1400)
        look(whole); val there = parts()
        assertEquals("$what: the lyrics have widened the player", w - (w - SplitShare.BAND) * second, edge(), 1f)
        assertTrue("$what: under the cover at 2/3 $there", there["song 1"].let { it == null || it.t > there["cover"]!!.b })
        across("$what, the lyrics open, to the player's own place", first)
        across("$what, the lyrics open, to 2/3", second)
        across("$what, the lyrics open, there again", first)
        motion.run(motion.lyrics, 0f); settle(1400)
        look(whole); val again = parts()
        for ((n, b) in home) if (b != null) { assertEquals("$what: $n as it was, $b ${again[n]}", b.l, again[n]!!.l, 0.6f); assertEquals("$what: $n as it was", b.t, again[n]!!.t, 0.6f) }
        motion.run(motion.open, 0f); settle(1200)
        m.back(); settle(900)
    }

    /** The player's left edge as drawn now. */
    private fun edge(): Float = com.oneuibook.siren.next.selftest.SelfTest.playerNow!!().lines().first { it.startsWith("pane: ") }.removePrefix("pane: ").substringBefore(',').toFloat()

    /** A finger takes the handle to [at] and lets go there, and it rests on the line [share]. No part goes further in a frame than the handle has it go. */
    private fun across(what: String, share: Float, at: Float = share) {
        val from = lay().handle!!.let { it.cx to it.cy }
        val dx = (w - (w - SplitShare.BAND) * at) - edge()
        val seen = ArrayList<String>()
        look(whole); var last = parts(); var stood = edge(); var before = 0f
        fun step() {
            look(whole)
            val p = parts(); val now = edge()
            // (the page is laid out on the frame after the touch)
            val by = maxOf(abs(now - stood), before); before = abs(now - stood)
            for ((name, a) in last) {
                val b = p[name]
                if (a == null || b == null) continue
                val d = maxOf(abs(a.l - b.l), abs(a.t - b.t))
                // (12-27: 3.2 for a step of the handle, was 1.6: the page turned between 1/2 and 2/3 alone, half the way it had)
                if (d > by * 3.2f + 1.6f) seen += "$name by $d, the handle by $by at $stood: $a, $b"
            }
            last = p; stood = now
        }
        down(from); repeat(3) { frame(); step() }
        move(dx, 0f, 60) { step() }
        repeat(6) { frame(); step() }
        up()
        repeat(60) { frame(); step() }
        settle(700); step()
        assertTrue("$what: jumps: ${seen.size}, ${seen.take(4)}", seen.isEmpty())
        assertEquals("$what: on its line", w - (w - SplitShare.BAND) * share, edge(), 1f)
    }
}
