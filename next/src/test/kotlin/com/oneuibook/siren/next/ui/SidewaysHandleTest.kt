package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * A tablet on its side, the handle between an album's page and the player dragged from one third line to the other: the
 * page has two columns at the one and one at the other, and goes from the one form into the other with the handle, never
 * in one frame (user 12-25 00:25 KST "태블릿 전환이 이상하넹", said of the player's half of the same drag).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class SidewaysHandleTest : SidewaysPages() {
    @Test fun thePageGoesWithTheHandle() {
        begin()
        device("tablet", 1400f, 876f); resize(1400f, 876f)
        openAlbum(); both("album")
        openList(); both("playlist", album = false)
    }

    private fun both(what: String, album: Boolean = true) {
        motion.run(motion.open, 1f); settle(1400)
        val (first, second) = SplitShare.snaps(WindowKind.TABLET_SPLIT, w)
        look(whole); val home = parts(album)
        assertTrue("$what: beside the cover at 1/3 $home", home["song 1"]!!.l > home["cover"]!!.r)
        across("$what, to 2/3", second, album)
        look(whole); val there = parts(album)
        assertTrue("$what: under the cover at 2/3 $there", there["song 1"].let { it == null || it.t > there["cover"]!!.b })
        across("$what, to 1/3", first, album)
        look(whole); val again = parts(album)
        for ((n, b) in home) if (b != null) { assertEquals("$what: $n as it was, $b ${again[n]}", b.l, again[n]!!.l, 0.6f); assertEquals("$what: $n as it was", b.t, again[n]!!.t, 0.6f) }
        motion.run(motion.open, 0f); settle(1200)
        m.back(); settle(900)
    }

    /** The player's left edge as drawn now. */
    private fun edge(): Float = com.oneuibook.siren.next.selftest.SelfTest.playerNow!!().lines().first { it.startsWith("pane: ") }.removePrefix("pane: ").substringBefore(',').toFloat()

    /** A finger takes the handle to the line [share] and lets go there. No part goes further in a frame than the handle has it go. */
    private fun across(what: String, share: Float, album: Boolean) {
        val from = lay().handle!!.let { it.cx to it.cy }
        val dx = (w - (w - SplitShare.BAND) * share) - edge()
        val seen = ArrayList<String>()
        look(whole); var last = parts(album); var at = edge(); var before = 0f
        fun step() {
            look(whole)
            val p = parts(album); val now = edge()
            // (the page is laid out on the frame after the touch)
            val by = maxOf(abs(now - at), before); before = abs(now - at)
            for ((name, a) in last) {
                val b = p[name]
                if (a == null || b == null) continue
                val d = maxOf(abs(a.l - b.l), abs(a.t - b.t))
                if (d > by * 1.6f + 1.6f) seen += "$name by $d, the handle by $by at $at: $a, $b"
            }
            last = p; at = now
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
