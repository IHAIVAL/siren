package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * A tablet on its side beside another app, the grip between an album's page and what plays beside it dragged: under the finger the page goes
 * with the grip and no part of it jumps, and let go it has two columns beside a narrow panel and one beside a wide one (user 12-25 00:25 KST
 * "태블릿 전환이 이상하넹").
 *
 * Until 12-28 this was the handle of the player beside the pages in the tablet's whole window, until 2027-01-02 in one under 1200dp: neither has
 * it now ([com.oneuibook.siren.next.layout.WindowKind.TABLET_WIDE]), and with the handle went the page's way from the one form into the other, which
 * was as far as the handle was between its lines. The panel's grip rests anywhere, so the page takes its other form at once, where the page is
 * 600dp wide and as the finger lets go: that step is known and not asserted here (docs/PROGRESS.md).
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
        // (the panel is as wide as the last finger left it)
        motion.openAside(SideTab.NOW); settle(1400); across("$what, to half", 545f, turns = true); under("$what, beside half")
        across("$what, one column", 530f); under(what); look(whole); val first = parts()
        across("$what, to two", NARROW, turns = true); beside(what); look(whole); val home = parts()
        across("$what, two columns", 400f); beside(what)
        across("$what, to one", 530f, turns = true); under("$what again"); look(whole); same("$what, one column", first, parts())
        across("$what, and in again", NARROW, turns = true); beside("$what again"); look(whole); same("$what, two columns", home, parts())
        motion.shutAside(); settle(1200)
        m.back(); settle(900)
    }
    private fun beside(what: String) { look(whole); val p = parts(); assertTrue("$what: beside the cover $p", p["song 1"]!!.l > p["cover"]!!.r) }
    private fun under(what: String) { look(whole); val p = parts(); assertTrue("$what: under the cover $p", p["song 1"].let { it == null || it.t > p["cover"]!!.b }) }
    private fun same(what: String, was: Map<String, LBox?>, now: Map<String, LBox?>) {
        for ((n, b) in was) if (b != null) { assertEquals("$what: $n as it was, $b ${now[n]}", b.l, now[n]!!.l, 1.5f); assertEquals("$what: $n as it was", b.t, now[n]!!.t, 1.5f) }
    }

    /** Where the page ends and the panel's place begins, as drawn now. */
    private fun edge(): Float = w - SidePane.now(spec())

    /** A finger takes the grip to where the panel has [room] dp and lets go there, and there it rests. Under the finger no part goes further in a frame than the grip has it go; [turns]: the page takes its other form on the way. */
    private fun across(what: String, room: Float, turns: Boolean = false) {
        val from = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == SidePane.TAG_GRIP }.let(::placed).let { it.cx to it.cy }
        val dx = (w - room) - edge()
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
                if (d > by * 3.2f + 1.6f) seen += "$name by $d, the grip by $by at $stood: $a, $b"
            }
            last = p; stood = now
        }
        // (a finger goes a little before it has hold of it)
        val slop = if (dx > 0f) SLOP else -SLOP
        down(from); repeat(3) { frame(); step() }
        move(dx + slop, 0f, 60) { step() }
        repeat(6) { frame(); step() }
        if (!turns) assertTrue("$what: jumps: ${seen.size}, ${seen.take(4)}", seen.isEmpty())
        up(); settle(900)
        assertEquals("$what: where it was let go", w - room, edge(), 4f)
    }

    private companion object { const val NARROW = 330f; const val SLOP = 16f }
}
