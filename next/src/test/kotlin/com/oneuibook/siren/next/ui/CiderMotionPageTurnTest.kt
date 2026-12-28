package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_COLUMN_GROUND
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * One page into another beside the tablet's column (user 12-28 "태블릿 설정여는거 이상한데", "좌측은..."): the column and what it
 * stands on stay still, the window's black is seen nowhere but in the band, and never the words of both pages at once.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-notnight-mdpi")
class CiderMotionPageTurnTest : TabletRig() {
    private val faults = ArrayList<String>()
    private fun must(ok: Boolean, what: () -> String) { if (!ok) faults += what() }
    private fun light(c: Int) = ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3f

    /** Every frame of the way [go] begins, looked at against where it began and where it ends. */
    private fun turn(name: String, go: () -> Unit) {
        val start = LibraryColumn.NAMED_W
        val from = look(whole)
        go()
        val way = ArrayList<Look>(); repeat(90) { frame(); way += look(whole) }
        settle(900)
        val to = look(whole)
        // (words are dark on these pages: the places dark in the one and light in the other)
        val old = ArrayList<Pair<Float, Float>>(); val new = ArrayList<Pair<Float, Float>>(); val all = ArrayList<Pair<Float, Float>>()
        var y = 40f
        while (y < h - 110f) { var x = start + 4f; while (x < w - 4f) {
            val a = light(from.at(x, y)); val b = light(to.at(x, y)); val p = x to y
            all += p; if (a < 110f && b > 200f) old += p; if (b < 110f && a > 200f) new += p
            x += 2f }; y += 2f }
        must(old.size > 100 && new.size > 100) { "$name: the two pages are another: ${old.size}, ${new.size}" }
        fun ink(l: Look, at: List<Pair<Float, Float>>, there: Look) = at.sumOf { (x, y) -> ((255f - light(l.at(x, y))) / (255f - light(there.at(x, y)))).toDouble() }.toFloat() / at.size
        val still = listOf(LBox(0f, 0f, PlayBar.SIDE - 1f, h), LBox(start - SplitShare.BAND - PlayBar.SIDE + 1f, 0f, start - SplitShare.BAND - 1f, h))
        var between = 0
        for ((i, l) in way.withIndex()) {
            val dark = all.count { (x, y) -> light(l.at(x, y)) < minOf(light(from.at(x, y)), light(to.at(x, y))) - 12f }
            must(dark <= all.size / 500) { "$name, frame $i: darker than both pages in $dark of ${all.size} places" }
            val a = ink(l, old, from); val b = ink(l, new, to)
            must(minOf(a, b) < 0.12f) { "$name, frame $i: the words of both pages, $a of the one and $b of the other" }
            if (a < 0.9f && b < 0.9f) between++
            for (s in still) { var off = 0; var yy = 2f; while (yy < h - 2f) { var x = s.l + 0.5f; while (x < s.r) { if (apart(l.at(x, yy), from.at(x, yy)) > 9) off++; x += 2f }; yy += 4f }
                must(off == 0) { "$name, frame $i: under the column another in $off places at ${s.l}" } }
            band(l, "$name, frame $i")
        }
        must(between >= 8) { "$name: only $between frames of the way are seen" }
    }

    /** The band before the pages: black from the window's top to its foot, opening into round corners at both. */
    private fun band(l: Look, what: String) {
        val r = LibraryColumn.NAMED_W; val c = Layout.splitR(spec())
        for (y in listOf(1f, h * 0.3f, h * 0.5f, h - 1f)) must(light(l.at(r - SplitShare.BAND / 2f, y)) < 3f) { "$what: no band at $y" }
        must(light(l.at(r + 1.5f, 1.5f)) < 40f && light(l.at(r - SplitShare.BAND - 1.5f, 1.5f)) < 40f) { "$what: no corner at its head" }
        must(light(l.at(r + c + 2f, 1.5f)) > 60f && light(l.at(r + 2f, c + 6f)) > 60f) { "$what: the page begins past its corner" }
    }

    // (one test: a UI test after another in one JVM gets no more frames of its own, next/build.gradle.kts)
    @Test fun onlyThePageChanges() {
        tablet(); at(0f); settle(900)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        assertEquals("a ground of its own", 1, tagged(TAG_COLUMN_GROUND).size)
        turn("settings open") { m.open(Route.Settings("main")) }
        turn("a page of theirs") { m.open(Route.Settings("sound")) }
        turn("and back") { m.back() }
        turn("settings shut") { m.back() }
        turn("another tab") { m.select(Tab.EXPLORE) }
        turn("home again") { m.select(Tab.HOME) }
        // (turned round half way it goes back from where it is)
        m.open(Route.Settings("main")); frame(30); m.back()
        val back = look(whole); repeat(60) { frame() }; settle(900)
        must(m.stack().isEmpty() && light(back.at(700f, 400f)) > 100f) { "turned round" }
        assertTrue("${faults.size} faults:\n" + faults.take(40).joinToString("\n"), faults.isEmpty())
        done()
    }
}
