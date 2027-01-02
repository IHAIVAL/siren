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
 * A tablet on its side beside another app, the handle between an album's page and the player dragged: the page has two columns
 * beside a narrow player and one beside a wide one, and goes from the one form into the other with the handle, never in one frame
 * (user 12-25 00:25 KST "태블릿 전환이 이상하넹", said of the player's half of the same drag). Until 12-28 in the tablet's whole window,
 * which has the player beside its pages no more ([com.oneuibook.siren.next.layout.WindowKind.TABLET_WIDE]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class SidewaysHandleTest : SidewaysPages() {
    @Test fun thePageGoesWithTheHandle() {
        begin()
        device("tablet", 1400f, 876f); resize(1190f, 780f)
        openAlbum(); both("album")
        openList(); both("playlist")
    }

    private fun both(what: String) {
        motion.run(motion.open, 1f); settle(1400)
        across("$what, pulled in", NARROW)
        look(whole); val home = parts()
        assertTrue("$what: beside the cover $home", home["song 1"]!!.l > home["cover"]!!.r)
        across("$what, pulled out", WIDE)
        look(whole); val there = parts()
        assertTrue("$what: under the cover $there", there["song 1"].let { it == null || it.t > there["cover"]!!.b })
        across("$what, and in again", NARROW)
        look(whole); val again = parts()
        for ((n, b) in home) if (b != null) { assertEquals("$what: $n as it was, $b ${again[n]}", b.l, again[n]!!.l, 1.5f); assertEquals("$what: $n as it was", b.t, again[n]!!.t, 1.5f) }
        motion.run(motion.open, 0f); settle(1200)
        m.back(); settle(900)
    }

    /** The player's left edge as drawn now. */
    private fun edge(): Float = com.oneuibook.siren.next.selftest.SelfTest.playerNow!!().lines().first { it.startsWith("pane: ") }.removePrefix("pane: ").substringBefore(',').toFloat()

    /** A finger takes the handle to the player's share [share] and lets go there, and there it rests. No part goes further in a frame than the handle has it go. */
    private fun across(what: String, share: Float) {
        val from = lay().handle!!.let { it.cx to it.cy }
        val dx = (w - (w - SplitShare.BAND) * share) - edge()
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
        assertEquals("$what: where it was let go", w - (w - SplitShare.BAND) * share, edge(), 2f)
    }

    private companion object { const val NARROW = 0.34f; const val WIDE = 0.62f }
}
