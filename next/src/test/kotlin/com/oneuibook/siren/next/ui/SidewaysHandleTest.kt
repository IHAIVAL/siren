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
 * with the grip and no part of it jumps, and let go it goes to two columns beside a narrow panel and to one beside a wide one (user 12-25 00:25 KST
 * "태블릿 전환이 이상하넹"; 2027-01-02 "걍 모든 전환").
 *
 * Until 12-28 this was the handle of the player beside the pages in the tablet's whole window, until 2027-01-02 in one under 1200dp: neither has
 * it now ([com.oneuibook.siren.next.layout.WindowKind.TABLET_WIDE]). The panel's grip rests anywhere, so the page keeps its form under the finger
 * and has a way of its own once it is let go; until 2027-01-02 it took the other one in one frame as it passed 600dp, and again on letting go.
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
        goes("$what, the panel opens") { motion.openAside(SideTab.NOW) }; settle(900); across("$what, to half", 560f); under("$what, beside half")
        across("$what, one column", 530f); under(what); look(whole); val first = parts()
        across("$what, to two", NARROW); beside(what); look(whole); val home = parts()
        across("$what, two columns", 415f); beside(what)
        across("$what, to one", 530f); under("$what again"); look(whole); same("$what, one column", first, parts())
        across("$what, and in again", NARROW); beside("$what again"); look(whole); same("$what, two columns", home, parts())
        goes("$what, the panel shuts") { motion.shutAside() }; settle(900)
        m.back(); settle(900)
    }
    private fun beside(what: String) { look(whole); val p = parts(); assertTrue("$what: beside the cover $p", p["song 1"]!!.l > p["cover"]!!.r) }
    private fun under(what: String) { look(whole); val p = parts(); assertTrue("$what: under the cover $p", p["song 1"].let { it == null || it.t > p["cover"]!!.b }) }
    private fun same(what: String, was: Map<String, LBox?>, now: Map<String, LBox?>) {
        for ((n, b) in was) if (b != null) { assertEquals("$what: $n as it was, $b ${now[n]}", b.l, now[n]!!.l, 1.5f); assertEquals("$what: $n as it was", b.t, now[n]!!.t, 1.5f) }
    }

    /** Where the page ends and the panel's place begins, as drawn now. */
    private fun edge(): Float = w - SidePane.now(spec())

    // (each [room] is one between the widths the grip catches on, or the widest, [com.oneuibook.siren.next.layout.PaneStops]: there it stays where it is let go)
    /** A finger takes the grip to where the panel has [room] dp and lets go there, and there it rests. Under the finger no part goes further in a frame than the grip has it go, and then each goes to where it will be a little at a time. */
    private fun across(what: String, room: Float) {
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
        assertTrue("$what: jumps under the finger: ${seen.size}, ${seen.take(4)}", seen.isEmpty())
        goes("$what, let go") { up() }
        assertEquals("$what: where it was let go", w - room, edge(), 4f)
    }

    /** What [does] starts is a way: each part of the page goes to where it will be, none of it further in a frame than a quarter of it. */
    private fun goes(what: String, does: () -> Unit) {
        look(whole); val way = arrayListOf(parts()); does()
        repeat(70) { frame(); look(whole); way += parts() }
        settle(600); look(whole); val end = parts()
        val seen = ArrayList<String>()
        for ((name, a) in way[0]) {
            val b = end[name]
            if (a == null || b == null) continue
            val all = maxOf(abs(a.l - b.l), abs(a.t - b.t))
            for ((i, pair) in way.zipWithNext().withIndex()) {
                val (p, q) = (pair.first[name] ?: continue) to (pair.second[name] ?: continue)
                val d = maxOf(abs(p.l - q.l), abs(p.t - q.t), abs(p.r - q.r) / 2f)
                if (d > all * 0.25f + 2f) seen += "$name by $d of $all in frame $i: $p, $q"
            }
            way.last()[name]?.let { z -> if (maxOf(abs(z.l - b.l), abs(z.t - b.t)) > 1.5f) seen += "$name is not there after 70 frames: $z, $b" }
        }
        assertTrue("$what: jumps: ${seen.size}, ${seen.take(4)}", seen.isEmpty())
    }

    private companion object { const val NARROW = 330f; const val SLOP = 16f }
}
