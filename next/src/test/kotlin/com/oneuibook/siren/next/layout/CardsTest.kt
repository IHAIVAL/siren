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

    /** The player is no card beside the page: over the whole window, whatever is open in it (user 12-28 "아니지 이제 플레이어를 펼 필요가 없지..?"). */
    @Test fun thePlayerIsOverTheWholeWindow() {
        for (w in tablets) for (p in listOf(Progress(open = 1f), Progress(open = 1f, lyrics = 1f), Progress(open = 1f, sheet = 1f), Progress(open = 1f, lyrics = 1f, pane2 = 1f))) {
            val l = Layout.compute(w, p); val what = "${w.w} x ${w.h}, ${w.insets}, $p"
            assertEquals(what, WindowKind.TABLET_WIDE, l.kind); assertEquals(what, w.box, l.pane)
            assertEquals("$what: nothing beside it", null, l.band); assertEquals(what, null, l.handle); assertEquals(what, 0f, l.cardR, 0.001f)
            assertTrue("$what: ⋮ under the status bar ${l.more}", l.more.t >= w.insets.top - 0.01f)
            assertTrue("$what: clear of the system's bar ${l.strip} ${l.plateau}", maxOf(l.strip.b, l.plateau.b) <= w.h - w.insets.bottom + 0.01f)
        }
    }

    /** (user 12-29 "그냥 기존대로 큰거") A foldable with the column has the whole window it has without: half and half, the whole card under the cover beside the lyrics. */
    @Test fun aFoldablesWholeWindowIsAsWithoutTheColumn() {
        for ((a, b) in listOf(872.7f to 749.9f, 933f to 704f, 982f to 843f)) for (volume in listOf(false, true))
            for (p in listOf(Progress(open = 1f), Progress(open = 1f, lyrics = 1f), Progress(open = 1f, sheet = 1f), Progress(open = 1f, lyrics = 0.5f))) {
                val off = WindowSpec(a, b, bars, density = 2.2f, sideForms = true); val on = off.copy(foldColumn = true)
                val was = Layout.compute(off, p.copy(expand = 1f), volume = volume); val now = Layout.compute(on, p, volume = volume); val what = "$a x $b $volume $p"
                assertEquals(WindowKind.FOLD_SPLIT, was.kind); assertEquals(WindowKind.TABLET_WIDE, now.kind)
                assertEquals(what, listOf(was.cover, was.plateau, was.strip, was.lyrics, was.chips, was.more, was.stage), listOf(now.cover, now.plateau, now.strip, now.lyrics, now.chips, now.more, now.stage))
                assertEquals(what, was.form, now.form); assertEquals("$what: not the small card", 0f, now.plateauCompact, 0f)
                assertEquals("$what: half and half", a / 2f, now.cover.w, 1f); assertEquals(what, 0f, now.cover.l, 0.5f)
            }
    }

    /** (user 12-29 "옆으로 펴지는것도 있던거 쓰면 되지 않나") On a foldable the player widens out of the cover's panel, that cover on it, with no step. */
    @Test fun aFoldablesPlayerWidensOutOfThePanel() {
        for ((a, b) in listOf(872.7f to 749.9f, 933f to 704f)) {
            val w = WindowSpec(a, b, bars, density = 2.2f, sideForms = true, foldColumn = true)
            val from = com.oneuibook.siren.next.ui.SidePane.spot(w); val open = Layout.compute(w, Progress(open = 1f))
            val way = (1..500).map { Layout.opening(open, w, it / 500f, from) }
            fun near(x: Box, y: Box, by: Float) = maxOf(abs(x.t - y.t), abs(x.l - y.l), abs(x.r - y.r), abs(x.b - y.b)) < by
            way.first().let { assertTrue("${it.pane} from ${from.bar}", near(it.pane, from.bar, 3f)); assertTrue("${it.shown(it.cover)} from ${from.art}", near(it.shown(it.cover), from.art, 3f)) }
            way.zipWithNext().forEach { (x, y) ->
                assertTrue("only to the left", y.pane.l <= x.pane.l && y.pane.h >= x.pane.h - 0.01f)
                assertTrue("a step: ${x.pane} ${y.pane}", near(x.pane, y.pane, 6f)); assertTrue("a step: ${x.cover} ${y.cover}", near(x.shown(x.cover), y.shown(y.cover), 6f))
            }
        }
    }

    /** (user 12-29 "펼땨는 괜찮은데 접을때가") Back in the panel the player's cover column is all of it, middle on middle, for a Canvas as for a cover; no controls beside it, nothing bare, no fade before that. */
    @Test fun aFoldablesPlayerEndsAsThePanel() {
        for ((a, b) in listOf(872.7f to 749.9f, 933f to 704f)) for (ly in listOf(0f, 1f)) {
            val w = WindowSpec(a, b, bars, density = 2.2f, sideForms = true, foldColumn = true)
            val from = com.oneuibook.siren.next.ui.SidePane.spot(w); val open = Layout.compute(w, Progress(open = 1f, lyrics = ly))
            for (i in 1..500) Layout.opening(open, w, i / 500f, from).let { g ->
                val all = g.shown(g.content); val col = g.shown(g.clipStage!!); val c = g.shown(g.cover)
                assertTrue("bare: $all in ${g.pane}", all.t <= g.pane.t + 0.1f && all.b >= g.pane.b - 0.1f && all.r >= g.pane.r - 0.1f)
                assertTrue("the cover $c off its column $col", abs(c.l - col.l) < 2f && abs(c.r - col.r) < 2f)
                if (i >= if (ly == 0f) 10 else 50) assertEquals(1f, g.paneAlpha, 0.001f)
                if (i == 1) { assertEquals(from.bar.r, col.r, 2f); assertEquals(from.bar.l, col.l, 2f); assertEquals(from.bar.cy, col.cy, 2f)
                    if (ly == 0f) assertTrue("controls: ${g.shown(g.plateau)}", g.shown(g.plateau).l >= g.pane.r - 2f) }
            }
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
