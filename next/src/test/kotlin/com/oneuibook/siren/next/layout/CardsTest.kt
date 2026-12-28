package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The tablet's pages and player as cards on the ground (user 12-28 "상단바 영역 비우면 더 좋을지도", "비움 + 옅은 테두리"), and nowhere else. */
class CardsTest {
    private val bars = Insets(top = 34.2f, bottom = 24f, gesture = 32f)
    private val tablets = listOf(WindowSpec(1244.4f, 778.7f, bars, density = 2.25f, sideForms = true), WindowSpec(1400f, 876f, bars, density = 2f, sideForms = true),
        // (Android's taskbar at the foot; a window with no bars of its own; a low one)
        WindowSpec(1244.4f, 778.7f, bars.copy(bottom = 56f, gesture = 56f), density = 2.25f, sideForms = true), WindowSpec(1244.4f, 778.7f, Insets(), density = 2.25f, sideForms = true),
        WindowSpec(1400f, 700f, bars, displayLong = 1400f, displayShort = 876f, density = 2f, sideForms = true))

    @Test fun thePlayerStandsUnderTheStatusBar() {
        for (w in tablets) for (p in listOf(Progress(open = 1f), Progress(open = 1f, lyrics = 1f), Progress(open = 1f, sheet = 1f))) {
            val l = Layout.compute(w, p, if (p.lyrics + p.sheet > 0f) SplitShare.lines(WindowKind.TABLET_SPLIT, w)[1] else SplitShare.default(WindowKind.TABLET_SPLIT, w))
            val what = "${w.w} x ${w.h}, ${w.insets}, $p"
            assertEquals(what, maxOf(w.insets.top, Cards.SIDE), l.pane.t, 0.01f)
            assertEquals(what, w.w - Cards.SIDE, l.pane.r, 0.01f); assertEquals(what, w.h - Cards.SIDE, l.pane.b, 0.01f)
            assertEquals("$what: the gap as high", l.pane.t, l.band!!.t, 0.01f); assertEquals(what, l.pane.b, l.band!!.b, 0.01f)
            assertEquals("$what: the cover from the card's top", l.pane.t, l.cover.t, if (w.h > 750f) 0.6f else 60f)
            assertTrue("$what: ⋮ on it ${l.more}", l.more.t >= l.pane.t - 0.01f && l.more.r <= l.pane.r)
            assertTrue("$what: clear of the system's bar ${l.strip} ${l.plateau}", maxOf(l.strip.b, l.plateau.b) <= w.h - w.insets.bottom + 0.01f)
            assertEquals("$what: four round corners", l.bandR, l.cardR, 0.001f)
        }
    }

    /** To the whole window, which goes from edge to edge as ever, everything is on its way in one go: no step in it. */
    @Test fun theWayToTheWholeWindowHasNoStep() {
        for (w in tablets) {
            val whole = Layout.compute(w, Progress(open = 1f, expand = 1f))
            assertEquals(w.box, whole.pane); assertEquals(0f, whole.cardR, 0.001f)
            val plain = Layout.compute(w.copy(sideForms = false), Progress(open = 1f, expand = 1f))
            assertEquals("the whole window is as it was", plain.cover, whole.cover); assertEquals(plain.plateau, whole.plateau); assertEquals(plain.more, whole.more)
            (0..500).map { Layout.compute(w, Progress(open = 1f, expand = it / 500f)) }.zipWithNext().forEach { (a, b) ->
                for ((x, y) in listOf(a.pane to b.pane, a.cover to b.cover, a.plateau to b.plateau, a.more to b.more))
                    assertTrue("$x to $y", maxOf(abs(x.t - y.t), abs(x.l - y.l), abs(x.r - y.r), abs(x.b - y.b)) < 6f)
            }
        }
    }

    @Test fun nowhereElse() {
        for (w in listOf(WindowSpec(411f, 891f, bars, sideForms = true), WindowSpec(823f, 707f, bars, sideForms = true), WindowSpec(876f, 1400f, bars, sideForms = true), WindowSpec(1199f, 750f, bars, sideForms = true),
            WindowSpec(1400f, 876f, bars))) {
            assertTrue("$w", !Cards.on(w) && Cards.top(w) == 0f && Cards.side(w) == 0f && Cards.within(w) === w)
            val l = Layout.compute(w, Progress(open = 1f))
            assertEquals("$w", 0f, l.pane.t, 0f); assertEquals(w.w, l.pane.r, 0.01f); assertEquals(w.h, l.pane.b, 0.01f); assertEquals(0f, l.cardR, 0f)
        }
    }
}
