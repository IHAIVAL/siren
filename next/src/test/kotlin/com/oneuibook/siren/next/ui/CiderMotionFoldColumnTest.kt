package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.settings.pcView
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PcView

/**
 * The library's column on an unfolded foldable on its side, in the whole app (user 12-28 "섞은 모양", 12:58 KST "사이드 메뉴바
 * 접기를 추가해서 화면 효율적으로 쓰기 어때, 플레이어 올라오면 바로 접히고 치워지고", 14:07 "왜 자꾸 폴드 가로에서 하단바 도로 넣는거야 이거",
 * 14:10 "활성화는 토글로", [ColumnFold]): with the switch on it is there while the player is down, folded and unfolded by the
 * user, its rail as soon as the panel sets out ([SidePane]; user 12-29 12:56 "폴드에서 옆 메뉴 접으면 작은거 보여줘", until then it was gone there), and opened over the page from that. The tabs at the foot are not even
 * made. With the switch off all is as it ever was.
 */
abstract class FoldColumnCases(private val w0: Float, private val h0: Float) : TabletRig() {
    private val named = LibraryColumn.NAMED_W
    private val rail = LibraryColumn.RAIL_W
    private val corner = LBox(0f, 0f, 20f, 20f)

    private fun switch(on: Boolean) { pcView(m.prefs, if (on) PcView.AUTO else null); settle(900) }
    @After fun off() { pcView(m.prefs, null) }
    private fun fold(on: Boolean = true) {
        pcView(RuntimeEnvironment.getApplication().getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), null)
        boot(w0, h0); device("fold", w0, h0)
        Ground.set(m.prefs, Ground.NONE)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        m.select(Tab.HOME); if (on) switch(true) else settle(900)
        assertEquals(if (on) WindowKind.TABLET_WIDE else WindowKind.FOLD_SPLIT, kind())
        if (on) panel(false)
    }
    /** What plays stands beside the page, or goes from there. */
    private fun panel(on: Boolean) { if (on) motion.openAside(SideTab.NOW) else motion.shutAside(); settle(1400) }
    private val beside get() = w - SidePane.room(spec())
    private fun bar(): LBox? = boxes(PlayBar.TAG).singleOrNull()
    /** The tabs are drawn. */
    private fun tabs(): Boolean { Dock.drawnLens = Float.NaN; look(whole); return !Dock.drawnLens.isNaN() }
    /** What [does] never makes the bottom bar, not for a frame of it. */
    private fun <T> noTabs(does: () -> T): T { val n = Composed.bars; return does().also { assertEquals("the tabs were made", n, Composed.bars) } }
    private fun turn() = tapOn(tagged(TAG_COLUMN_FOLD).single())
    private fun open() { turn(); settle(900) }
    private fun title(from: Float = column() ?: 0f) = nodes().lastOrNull { n -> words(n).singleOrNull() == str(NavTabs.label(NavTabs.HOME, m.mode)) && n.children.isEmpty() && box(n).let { it.t < 130f && it.h > 24f && it.l > from } }?.let { box(it).l }

    @Test fun theUserFoldsItAndUnfoldsIt() {
        fold(); at(0f)
        assertEquals("with its names", named, column()!!, 1f)
        assertTrue("the row that plays", bar() != null); assertFalse("no tabs", tabs())
        assertEquals("the page ends at the window's side", w, pageEnd(), 1f)
        val open = title()!!
        for (n in tagged(TAG_COLUMN_FOLD)) assertTrue("a finger has room on it: ${box(n)}", box(n).w >= 48f && box(n).h >= 48f)
        // (one glide, and the pages are laid out once for it)
        val b = box(tagged(TAG_COLUMN_FOLD).single())
        val seen = arrayListOf(column()!!); val made = Composed.pages
        val spots = spots(); inLine("with its names")
        down(b.cx to b.cy); frame(4); up(); repeat(70) { frame(); seen += column()!!; stays("folding", spots) }
        inLine("as a rail")
        assertEquals("a rail", rail, column()!!, 1f)
        assertTrue("one way, no jump: $seen", seen.zipWithNext().all { (x, y) -> y <= x + 0.5f && x - y < 45f } && seen.count { it > rail + 2f && it < named - 2f } >= 6)
        assertTrue("the page is composed for it ${Composed.pages - made} times", Composed.pages - made <= 3)
        settle(600)
        assertEquals("the page goes with it", open - (LibraryColumn.NAMED_W - LibraryColumn.RAIL_W), title()!!, 1.5f)
        assertEquals("and still ends at the window's side", w, pageEnd(), 1f)
        assertTrue("the row stays", bar() != null)
        // (kept: another window, and back; and what the next start reads)
        assertTrue(m.prefs.getBoolean(ColumnFold.PREF, false))
        resize(h0, w0); assertNull("none upright", column()); assertTrue(tabs())
        // (upright the player stood beside the pages: on its side again that is the panel)
        resize(w0, h0); settle(900); at(0f); panel(false); assertEquals("as the user left it", rail, column()!!, 1f)
        // (the rail's own button takes it back)
        turn(); assertEquals(named, column()!!, 1f); stays("out again", spots); inLine("out again"); assertEquals(open, title()!!, 1.5f); assertFalse(m.prefs.getBoolean(ColumnFold.PREF, true))
        done()
    }

    /** Beside the panel the column is its rail, folded or not, the page and the panel have halves of the rest, and the rail opens it over the page. */
    @Test fun besideThePanelItOpensOverThePage() {
        fold()
        noTabs {
            for (folded in listOf(false, true)) {
                panel(false); if (folded) turn()
                panel(true)
                assertEquals("the rail beside the panel", rail, column()!!, 1f); assertTrue("the row stays", bar() != null); assertFalse("no tabs", tabs())
                assertEquals("the page ends at the panel", beside, pageEnd(), 1f); assertEquals("half and half of what the rail leaves", beside - rail, SidePane.box(spec()).w, 1f)
                val b = box(tagged(TAG_COLUMN_FOLD).single()); val at = title(0f)!!
                assertTrue("the title is beside the rail: $at", at >= rail + 4f && at < rail + 40f)
                // (it comes with its names, folded or not, and the page stays where it is)
                val made = Composed.pages; val seen = ArrayList<Float>()
                down(b.cx to b.cy); frame(4); up(); repeat(70) { frame(); seen += column()!! }
                assertEquals(named, column()!!, 12f); assertEquals("under it the page stays", at, title(0f)!!, 1f)
                assertTrue("one way, no jump: $seen", seen.zipWithNext().all { (x, y) -> y >= x - 0.5f && y - x < 75f })
                assertTrue("no page is composed for it: ${Composed.pages - made}", Composed.pages - made <= 1)
                // (a finger beside it shuts it, and does nothing else)
                tap(named + 60f, h / 2f); settle(900)
                assertEquals("shut by a finger on the page", rail, column()!!, 1f); assertEquals(Tab.HOME, m.tab); assertTrue(m.stack().isEmpty())
                open(); back(); settle(900)
                assertEquals("Back shuts it", rail, column()!!, 1f); assertEquals("and nothing else", SideTab.NOW, motion.asideOpen); assertEquals(Tab.HOME, m.tab)
                open(); turn(); settle(900)
                assertEquals("its own button too", rail, column()!!, 1f); assertEquals("folded or not as it was", folded, m.prefs.getBoolean(ColumnFold.PREF, false))
                // (what is picked in it opens, and it goes)
                open(); tapOn(row(TAG_COLUMN_PLACE, str(R.string.tab_explore))); settle(900)
                assertEquals(Tab.EXPLORE, m.tab); assertEquals(rail, column()!!, 1f)
                open(); tapOn(row(TAG_COLUMN_LIST, "Workout")); settle(900)
                assertEquals(Tab.LIBRARY, m.tab); assertEquals(rail, column()!!, 1f)
                val back = nodes().last { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(R.string.a11y_back)) == true }.let(::box)
                assertTrue("the page's own back button is beside it: $back", back.l >= rail)
                tap(back.cx, back.cy); settle(900); assertTrue("and works", m.stack().isEmpty())
                m.select(Tab.HOME); settle(600)
                panel(false); assertEquals("the panel shut it is as it was", if (folded) rail else named, column()!!, 1f); assertFalse(tabs())
            }
        }
        done()
    }

    /** (user 12-29 "커버 열때 메인화면이 유동적으로 움직이지 않는점") As the panel comes and goes the recent tiles go from where the wide page has them to where the narrow one does, no step on the way nor as the page is laid out anew. */
    @Test fun thePagesCardsGoAlong() {
        fold(); settle(900)
        fun tiles() = nodes().filter { n -> words(n).singleOrNull() == "Workout" && n.children.isEmpty() }.map(::box).filter { it.l > (column() ?: 0f) }
        fun avatar() = pageEnd()
        for (on in listOf(true, false)) {
            val ends = arrayListOf(avatar()); val at = arrayListOf(tiles().firstOrNull())
            if (on) motion.openAside(SideTab.NOW) else motion.shutAside()
            repeat(120) { frame(); ends += avatar(); at += tiles().firstOrNull() }; settle(600); ends += avatar()
            assertTrue("one way, no jump: $ends", ends.zipWithNext().all { (x, y) -> (if (on) y <= x + 1f else y >= x - 1f) && abs(x - y) < 90f })
            assertTrue("they are on the way for some frames: $ends", ends.toSet().size >= 6)
            at.filterNotNull().zipWithNext().forEach { (x, y) -> assertTrue("a tile jumps: $x $y", abs(x.l - y.l) < 90f && abs(x.t - y.t) < 60f) }
        }
        done()
    }

    /** (user 12-29 "버그 발견", a tablet's) On a fold too a page's songs end beside the panel: at its first width, which is the half, narrower, and on a page opened while it stands there. */
    @Test fun aPageBesideThePanelEndsBesideIt() {
        fold()
        for ((name, page) in songPages()) {
            fun open() { m.select(Tab.HOME); m.open(page); settle(2000) }
            panel(false); open()
            panel(true); endsBeside("$name at half", false)
            m.back(); settle(1200); open(); endsBeside("$name opened beside it", false)
            boxes(SidePane.TAG_GRIP).single().let { down(it.cx to it.cy) }; frame(2); move(90f, 0f, 20); frame(3); up(); settle(900)
            endsBeside("$name beside a narrower panel", false)
            boxes(SidePane.TAG_GRIP).single().let { down(it.cx to it.cy) }; frame(2); move(-200f, 0f, 20); frame(3); up(); settle(900)
            m.back(); settle(900)
        }
        done()
    }

    /** The panel going finds it open: it stays, and the page goes from under it. */
    @Test fun openAsThePanelGoes() {
        fold()
        for (folded in listOf(false, true)) {
            panel(false); if (folded) turn()
            panel(true); open()
            val rest = if (folded) rail else named; val seen = arrayListOf(column()!!)
            noTabs { motion.shutAside(); repeat(130) { frame(); seen += column() ?: 0f }; settle(600) }
            assertEquals(rest, column()!!, 1f); assertTrue("one way, no jump: $seen", seen.zipWithNext().all { (x, y) -> abs(x - y) < 45f } && seen.all { it >= rest - 1f })
            panel(true); assertEquals("not open when it comes again", rail, column()!!, 1f)
        }
        done()
    }

    /** (user 12-29 "플레이리스트가 재생바 아래 침범") Its lists end over the row that plays, with its names and as a rail. */
    @Test fun itsListsEndOverTheRow() {
        fold()
        for (folded in listOf(false, true)) {
            if (folded) turn()
            val rows = boxes(TAG_COLUMN_ROWS); val top = h - PlayBar.room(spec())
            assertTrue("nothing scrolls in it", rows.isNotEmpty())
            for (r in rows) assertTrue("folded $folded: $r under $top", r.b <= top + 1f)
        }
        done()
    }

    /** The player comes over the whole window, pulled up a little way and let go or flung: the column stays under it as it is, and never the tabs. */
    @Test fun thePlayerComesOverIt() {
        fold()
        for (folded in listOf(false, true)) {
            panel(false); if (folded) turn()
            val rest = if (folded) rail else named; val page = title()!!
            noTabs {
                val b = bar()!!
                down(180f to b.cy); frame(2); move(0f, -70f, 8) { column()?.let { assertEquals("held", rest, it, 0.5f) } }
                assertTrue("a little way up: ${motion.open.value}", motion.open.value in 0.01f..0.35f)
                move(0f, 60f, 20); frame(3); up(); repeat(120) { frame(); column()?.let { assertEquals("let go", rest, it, 0.5f) } }; settle(600)
                assertEquals("the player goes back", 0f, motion.open.value, 0f); assertEquals(page, title()!!, 1f)
                down(180f to b.cy); frame(1); move(0f, -90f, 4); up(); settle(1800)
                assertEquals("flung up", 1f, motion.open.value, 0f); assertEquals("the whole window", w, lay().pane.w, 1f); assertFalse(tabs())
                motion.run(motion.open, 0f, -6f); settle(1800)
                assertEquals(rest, column()!!, 1f); assertEquals(page, title()!!, 1f); assertTrue(bar() != null)
            }
        }
        done()
    }

    /** (user 12-29 "그냥 아래에서 나와야할긋") With the cover's panel open too the player comes up out of the row at the foot, and goes back down into it. */
    @Test fun upFromTheRowBesideThePanel() {
        fold(); panel(true); val row = PlayBar.box(spec())
        fun way(to: Float) { motion.run(motion.open, to); val tops = arrayListOf<Float>()
            repeat(120) { frame(); val o = motion.open.value; if (o > 0f && o < 1f) Layout.opening(lay(), spec(), o, PlayBar.spot(spec())).pane.let { tops += it.t; assertTrue("$o: $it", it.t <= row.t + 1f && it.l <= row.l + 1f && it.r >= row.r - 1f) } }
            settle(900); assertEquals(to, motion.open.value, 0f); assertTrue("one way: $tops", tops.size > 5 && tops.zipWithNext().all { (a, b) -> if (to > 0f) b <= a + 0.5f else b >= a - 0.5f }) }
        way(1f); way(0f); assertEquals(SideTab.NOW, motion.asideOpen)
        done()
    }

    /** A foldable's is half at first and never more; made narrower the page has the rest, and it is as wide after the player has been over it. */
    @Test fun theUserMakesItNarrower() {
        fold(); panel(true); val first = SidePane.room(spec())
        fun grip() = boxes(SidePane.TAG_GRIP).single()
        grip().let { down(it.cx to it.cy) }; frame(2); move(-100f, 0f, 12); up(); settle(900); assertEquals("half at most", first, SidePane.room(spec()), 0f)
        grip().let { down(it.cx to it.cy) }; frame(2); move(90f, 0f, 20); up(); settle(900)
        val now = SidePane.room(spec()); assertTrue("$now of $first", now < first - 40f); assertEquals(w - now, pageEnd(), 1f)
        motion.run(motion.open, 1f); settle(1800); assertEquals(w, lay().pane.w, 1f)
        motion.run(motion.open, 0f); settle(1800); assertEquals(now, SidePane.room(spec()), 0f); assertEquals(w - now, pageEnd(), 1f)
        done()
    }

    /** The panel comes and is turned round on the way: the column never jumps, and never the tabs. */
    @Test fun turnedRound() {
        fold()
        noTabs {
            fun edge() = column()!!
            val out = arrayListOf(edge()); motion.openAside(SideTab.NOW); repeat(120) { frame(); out += edge() }
            assertEquals(rail, column()!!, 1f); assertTrue("goes one way: $out", out.zipWithNext().all { (x, y) -> y <= x + 0.5f && x - y < 60f })
            val back = arrayListOf(edge()); motion.shutAside(); repeat(120) { frame(); back += edge() }; settle(600)
            assertEquals(named, column()!!, 1f); assertTrue("comes one way: $back", back.zipWithNext().all { (x, y) -> y >= x - 0.5f && y - x < 60f })
            for (n in listOf(5, 12, 20)) {
                val way = arrayListOf(edge())
                motion.openAside(SideTab.NOW); repeat(n) { frame(); way += edge() }
                motion.shutAside(); repeat(120) { frame(); way += edge() }; settle(600)
                assertTrue("turned after $n: no jump $way", way.zipWithNext().all { (x, y) -> abs(x - y) < 60f })
                assertEquals("turned after $n", named, column()!!, 1f); assertFalse(tabs())
            }
            panel(true); motion.shutAside(); frame(10); panel(true)
            assertEquals(rail, column()!!, 1f); assertFalse(tabs()); assertEquals(beside, pageEnd(), 1f)
        }
        done()
    }

    /** The search field is the column's, and over the row that plays by the rail and beside the panel: one at a time, and still written in. */
    @Test fun theFieldGoesAlong() {
        fold()
        noTabs {
            val top = box(tagged(TAG_COLUMN_SEARCH).single())
            tap(top.cx, top.cy)
            fun field() = box(tagged(Dock.TAG_SEARCH_FIELD).single())
            fun low() = bar()!!.let { b -> field().b <= b.t && field().b > b.t - 40f }
            assertEquals(Tab.SEARCH, m.tab); assertTrue(focused()); assertTrue("at its top ${field()}", field().b <= top.b + 1f)
            panel(true)
            assertTrue("at the page's foot ${field()}", low() && field().r < beside); assertTrue("still written in", focused())
            panel(false)
            assertTrue("the column's again ${field()}", field().b <= top.b + 1f); assertTrue(focused())
            turn(); settle(900)
            assertTrue("by the rail over the row that plays: ${field()}", low() && field().l > LibraryColumn.RAIL_W); assertTrue(focused())
            val way = arrayListOf(field().cx)
            motion.openAside(SideTab.NOW); repeat(130) { frame(); way += field().cx }; settle(600)
            assertTrue("goes along to the middle of the page ($beside): $way", abs(field().cx - (rail + beside) / 2f) <= 4f && way.zipWithNext().all { (x, y) -> abs(x - y) < 60f })
            // (from the column over the page: it goes, the field at the page's foot is written in)
            m.select(Tab.HOME); settle(900); assertFalse(focused())
            open(); tapOn(tagged(TAG_COLUMN_SEARCH).single()); settle(900)
            assertEquals(Tab.SEARCH, m.tab); assertEquals(rail, column()!!, 1f); assertTrue(focused()); assertTrue("${field()}", low() && field().r < beside)
        }
        done()
    }

    /** The play bar's edges, as on the tablet. */
    @Test fun thePlayBarStandsInLine() { fold(); at(0f); barInLine(); done() }

    /** The figures of the sound are all there in the row, a remote's name too (user 12-28 "flac 옆에 24bit 44.1이런거까지 나오게 하라니까"). */
    @Test fun theRowSaysTheSoundWhole() {
        fold(); at(0f)
        fun inside(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::inside)
        for (folded in listOf(false, true)) {
            if (folded) turn()
            for ((q, says) in listOf(Quality("FLAC", 0, 24, 44.1f) to "FLAC 24bit/44.1kHz", Quality("FLAC", 0, 24, 192f) to "FLAC 24bit/192kHz", Quality("AAC", 256, 0, 44.1f) to "AAC 256kbps 44.1kHz"))
                for (remote in listOf(false, true)) {
                    app.store.update { it.copy(track = it.track!!.copy(id = TrackId("ytm:abcdefghijk")), fileQuality = q, bpm = 124f,
                        output = if (remote) OutputDevice("s1", "로갈리", OutputDevice.Kind.SIREN, "PHONE") else OutputDevice.THIS_PHONE) }
                    settle(900)
                    val n = inside(tagged(PlayBar.TAG).single()).single { it.config.getOrNull(QualitySteps) != null }
                    val steps = n.config[QualitySteps]; val at = box(n)
                    fun wide(t: String) = android.graphics.Paint().apply { textSize = com.oneuibook.siren.next.layout.PlateauRows.LINE_QUALITY_SP }.measureText(t) + QualityLogo.size(com.oneuibook.siren.next.layout.PlateauRows.LINE_QUALITY_SP) + QualityLogo.GAP
                    val fits = steps.first { wide(it) <= at.w }
                    assertTrue("$says, remote $remote: of $steps in $at it says $fits", says in fits)
                    // (under the names, before the buttons, and the other device's name after it)
                    assertTrue("before the buttons $at", at.r <= nodes().filter { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(R.string.a11y_shuffle)) == true }.map(::box).minOf { it.l } + 0.6f)
                    val name = inside(tagged(PlayBar.TAG).single()).filter { "로갈리" in words(it) && it.children.isEmpty() }.map(::box)
                    if (remote) name.single().let { assertTrue("$it after $fits in $at", it.l >= at.l + wide(fits) && it.r <= at.r + 0.6f && it.w >= 30f) } else assertTrue("$name", name.isEmpty())
                }
        }
        done()
    }

    /** Off, as at first, it is the app as it ever was; on and off again it takes at once, whatever the player does. */
    @Test fun theSwitch() {
        fold(on = false)
        assertFalse(m.prefs.contains(Looks.PC_VIEW)); assertEquals(PcView.OFF, Looks.pcView(w, h))
        fun asEver() {
            for (open in listOf(0f, 1f)) {
                at(open); settle(600)
                assertNull(column()); assertNull(bar()); assertTrue("the tabs, open $open", tabs())
            }
            val pill = Dock.drawn!!.pill; val should = this.bar((w - SplitShare.BAND) / 2f, music = false).pill
            assertEquals(should.l, pill.l, 0.5f); assertEquals(should.r, pill.r, 0.5f); assertEquals(should.t, pill.t, 0.5f)
            assertEquals((w - SplitShare.BAND) / 2f, pageEnd(), 1f); assertTrue("the title where it was ${title()}", title()!! < 40f)
        }
        asEver()
        // (with the player open)
        switch(true)
        settle(900)
        assertEquals("what played beside the page is the panel now", SideTab.NOW, motion.asideOpen); assertEquals(0f, motion.open.value, 0f); assertEquals(rail, column()!!, 1f); assertFalse("the tabs are gone at once", tabs())
        open(); assertEquals(named, column()!!, 12f)
        switch(false); settle(900); assertNull("off with the column open", column()); assertTrue(tabs()); assertEquals("the player beside the pages again", 1f, motion.open.value, 0f)
        switch(true); panel(false); assertEquals(named, column()!!, 1f); assertTrue(bar() != null); assertFalse(tabs())
        // (with the player down)
        switch(false); at(0f); assertNull(column()); assertNull(bar()); assertTrue(tabs()); assertEquals(w, pageEnd(), 1f)
        switch(true); settle(900); assertEquals(named, column()!!, 1f); assertFalse(tabs())
        switch(false); asEver()
        done()
    }

    /** Turned, folded together, in half of the screen and with a page of its own open: the tabs come back in no window that has the column, and are where they were in those that have none. */
    @Test fun otherWindows() {
        fold(); panel(true)
        resize(h0, w0); at(0f); assertTrue("upright as ever", tabs()); assertNull(column())
        resize(w0, h0); settle(900); assertFalse("on its side again", tabs()); at(0f); panel(true); assertFalse(tabs()); assertEquals(rail, column()!!, 1f)
        resize(w0 / 2f - 5f, h0); at(0f); assertNull(column()); assertTrue("half of the screen", tabs())
        resize(w0, h0); at(0f); panel(true); assertFalse(tabs())
        noTabs {
            for (r in listOf(Route.Settings("navbar"), Route.Settings("main"), Route.Listing("좋아요 표시한 곡", "liked"))) {
                m.open(r); settle(1500); assertFalse("$r", tabs()); assertEquals(rail, column()!!, 1f); m.back(); settle(900)
            }
            m.select(Tab.LIBRARY); settle(900); assertFalse(tabs())
        }
        done()
    }
}

/** 폴드 울트라, as the user's own Fold6 has it on its side. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w960dp-h960dp-night-mdpi")
class CiderMotionFoldColumnTest : FoldColumnCases(873f, 750f)

/** 와이드 폴드. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w960dp-h960dp-night-mdpi")
class CiderMotionFoldColumnWideTest : FoldColumnCases(933f, 704f)
