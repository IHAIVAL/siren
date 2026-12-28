package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.Looks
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

/**
 * The library's column on an unfolded foldable on its side, in the whole app (user 12-28 "섞은 모양", 12:58 KST "사이드 메뉴바
 * 접기를 추가해서 화면 효율적으로 쓰기 어때, 플레이어 올라오면 바로 접히고 치워지고", 14:07 "왜 자꾸 폴드 가로에서 하단바 도로 넣는거야 이거",
 * 14:10 "활성화는 토글로", [ColumnFold]): with the switch on it is there while the player is down, folded and unfolded by the
 * user, gone as soon as the player sets out, and opened over the page from a button there. The tabs at the foot are not even
 * made. With the switch off all is as it ever was.
 */
abstract class FoldColumnCases(private val w0: Float, private val h0: Float) : TabletRig() {
    private val named = LibraryColumn.NAMED_W - 6f
    private val rail = LibraryColumn.RAIL_W - 6f
    private val corner = LBox(0f, 0f, 20f, 20f)

    private fun switch(on: Boolean) { Looks.set(m.prefs, Looks.FOLD_COLUMN, on); settle(900) }
    @After fun off() { Looks.set(m.prefs, Looks.FOLD_COLUMN, false) }
    private fun fold(on: Boolean = true) {
        Looks.set(RuntimeEnvironment.getApplication().getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), Looks.FOLD_COLUMN, false)
        boot(w0, h0); device("fold", w0, h0)
        Ground.set(m.prefs, Ground.NONE)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        m.select(Tab.HOME); if (on) switch(true) else settle(900)
        assertEquals(WindowKind.FOLD_SPLIT, kind())
    }
    private fun bar(): LBox? = boxes(PlayBar.TAG).singleOrNull()
    /** The tabs are drawn. */
    private fun tabs(): Boolean { Dock.drawnLens = Float.NaN; look(whole); return !Dock.drawnLens.isNaN() }
    /** What [does] never makes the bottom bar, not for a frame of it. */
    private fun <T> noTabs(does: () -> T): T { val n = Composed.bars; return does().also { assertEquals("the tabs were made", n, Composed.bars) } }
    /** Its right edge while there is anything of it to see: the last of its way out is less than a pixel a frame. */
    private fun seen(): Float? = column()?.takeIf { it > 2f }
    private fun turn() = tapOn(tagged(TAG_COLUMN_FOLD).single())
    private fun button(): LBox? = boxes(ColumnButton.TAG).singleOrNull()
    private fun open() { button()!!.let { tap(it.cx, it.cy) }; settle(900) }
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
        down(b.cx to b.cy); frame(4); up(); repeat(70) { frame(); seen += column()!! }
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
        resize(w0, h0); at(0f); assertEquals("as the user left it", rail, column()!!, 1f)
        // (the rail's own button takes it back)
        turn(); assertEquals(named, column()!!, 1f); assertEquals(open, title()!!, 1.5f); assertFalse(m.prefs.getBoolean(ColumnFold.PREF, true))
        done()
    }

    /** Beside the player the page has all of its half, and at its head a button that opens the column over it. */
    @Test fun besideThePlayerItOpensOverThePage() {
        fold()
        noTabs {
            for (folded in listOf(false, true)) {
                at(0f); assertNull("no button while the column is there", button()); if (folded) turn()
                at(1f); settle(900)
                assertNull("no column beside the player", column()); assertNull("no row", bar()); assertFalse("no tabs", tabs())
                assertEquals("the page has its whole half", (w - SplitShare.BAND) / 2f, pageEnd(), 1f)
                val b = button()!!; val at = title()!!
                assertTrue("a finger has room on it: $b", b.w >= 44f && b.h >= 44f)
                assertTrue("the title is beside it: $at, $b", at >= b.r + 4f && at < b.r + 24f)
                // (it comes with its names, folded or not, and the page stays where it is)
                val made = Composed.pages; val seen = ArrayList<Float>()
                down(b.cx to b.cy); frame(4); up(); repeat(70) { frame(); seen += column() ?: 0f }
                assertEquals(named, column()!!, 1f); assertEquals("under it the page stays", at, title(0f)!!, 1f)
                assertTrue("one way, no jump: $seen", seen.zipWithNext().all { (x, y) -> y >= x - 0.5f && y - x < 75f })
                assertTrue("no page is composed for it: ${Composed.pages - made}", Composed.pages - made <= 1)
                // (a finger beside it shuts it, and does nothing else)
                tap(named + 60f, h / 2f); settle(900)
                assertNull("shut by a finger on the page", column()); assertEquals(Tab.HOME, m.tab); assertTrue(m.stack().isEmpty())
                open(); assertEquals(named, column()!!, 1f)
                tap(w - 40f, h * 0.35f); settle(900); assertNull("and by one on the player", column()); assertEquals(1f, motion.open.value, 0f)
                open(); back(); settle(900)
                assertNull("Back shuts it", column()); assertEquals("and nothing else", 1f, motion.open.value, 0f); assertEquals(Tab.HOME, m.tab)
                open(); turn(); settle(900)
                assertNull("its own button too", column()); assertEquals("folded or not as it was", folded, m.prefs.getBoolean(ColumnFold.PREF, false))
                // (what is picked in it opens, and it goes)
                open(); tapOn(row(TAG_COLUMN_PLACE, str(R.string.tab_explore))); settle(900)
                assertEquals(Tab.EXPLORE, m.tab); assertNull(column())
                open(); tapOn(row(TAG_COLUMN_LIST, "Workout")); settle(900)
                assertEquals(Tab.LIBRARY, m.tab); assertNull(column())
                val back = nodes().last { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("back") == true }.let(::box)
                assertTrue("the page's own back button is beside it: $back, ${button()}", back.l >= button()!!.r && back.cy == button()!!.cy)
                tap(back.cx, back.cy); settle(900); assertTrue("and works", m.stack().isEmpty())
                m.select(Tab.HOME); settle(600)
                at(0f); assertEquals("down again it is as it was", if (folded) rail else named, column()!!, 1f); assertNull(button()); assertFalse(tabs())
            }
        }
        done()
    }

    /** The player on its way down finds it open: it stays, and the page goes from under it. */
    @Test fun openAsThePlayerGoesDown() {
        fold()
        for (folded in listOf(false, true)) {
            at(0f); if (folded) turn()
            at(1f); settle(600); open(); assertEquals(named, column()!!, 1f)
            val rest = if (folded) rail else named; val seen = arrayListOf(column()!!)
            noTabs { motion.run(motion.open, 0f); repeat(130) { frame(); seen += column() ?: 0f }; settle(600) }
            assertEquals(rest, column()!!, 1f); assertTrue("one way, no jump: $seen", seen.zipWithNext().all { (x, y) -> y <= x + 0.5f && x - y < 45f } && seen.all { it >= rest - 1f })
            at(1f); settle(600); assertNull("not open when it comes again", column())
        }
        done()
    }

    /** A finger pulls the player a little way up and holds it: the column is cleared away at once, and let go it comes back. */
    @Test fun heldAndLetGo() {
        fold()
        for (folded in listOf(false, true)) {
            at(0f); if (folded) turn()
            val rest = if (folded) rail else named
            val b = bar()!!; val bars = Composed.bars
            down(180f to b.cy); frame(2); move(0f, -70f, 8)
            val seen = ArrayList<Float?>(); val page = ArrayList<Float?>()
            repeat(50) { frame(); look(corner); seen += seen(); page += title() }
            assertTrue("held a little way up: ${motion.open.value}", motion.open.value in 0.01f..0.35f)
            assertNull("the column is gone: $seen", seen())
            assertTrue("within a third of a second: $seen", seen.indexOfFirst { it == null } in 0..41)
            assertFalse("and nothing comes up at the foot", tabs())
            assertTrue("the page has gone to the side: $page", title()!! < 90f)
            assertTrue("one way: $seen", seen.filterNotNull().zipWithNext().all { (x, y) -> y <= x + 0.5f })
            val made = Composed.pages
            move(0f, -40f, 20); frame(5)
            assertTrue("the page is not composed for each step of the finger's: ${Composed.pages - made}", Composed.pages - made <= 4); assertNull(seen())
            // (and back down with it, and let go)
            move(0f, 60f, 20); frame(3); up()
            val back = ArrayList<Float?>(); repeat(120) { frame(); look(corner); back += seen() }; settle(600)
            assertEquals("the player goes back", 0f, motion.open.value, 0f)
            assertEquals("the column is as it was: $back", rest, column()!!, 1f)
            assertTrue("one way, no jump: $back", back.filterNotNull().zipWithNext().all { (x, y) -> y >= x - 0.5f && y - x < 60f })
            assertFalse(tabs()); assertTrue(bar() != null); assertEquals("the tabs were made", bars, Composed.bars)
        }
        done()
    }

    /** Flung up, flung down, and turned round on the way: never two jumps, and never the tabs. */
    @Test fun flungAndTurnedRound() {
        fold(); at(0f)
        noTabs {
            val b = bar()!!
            down(180f to b.cy); frame(1); move(0f, -90f, 4); up()
            repeat(40) { frame() }
            assertEquals("flung up", 1f, motion.open.targetValue, 0f); assertNull("the column is gone on the way", seen())
            settle(1200); assertEquals(1f, motion.open.value, 0f); assertFalse(tabs())
            // (down by the way every close goes)
            fun edge() = column() ?: 0f
            val seen = arrayListOf(edge())
            motion.run(motion.open, 0f, -6f); repeat(120) { frame(); seen += edge() }; settle(600)
            assertEquals(named, column()!!, 1f); assertTrue("comes in one way: $seen", seen.zipWithNext().all { (x, y) -> y >= x - 0.5f && y - x < 60f })
            // (up, and round again before it is gone; and the other way)
            for (n in listOf(5, 12, 20)) {
                val way = arrayListOf(edge())
                motion.run(motion.open, 1f); repeat(n) { frame(); way += edge() }
                motion.run(motion.open, 0f); repeat(120) { frame(); way += edge() }; settle(600)
                assertTrue("turned after $n: no jump $way", way.zipWithNext().all { (x, y) -> abs(x - y) < 60f })
                assertEquals("turned after $n", named, column()!!, 1f); assertFalse(tabs())
            }
            motion.run(motion.open, 1f); settle(1200)
            motion.run(motion.open, 0f); frame(10); motion.run(motion.open, 1f); settle(1200)
            assertNull(column()); assertFalse(tabs()); assertEquals((w - SplitShare.BAND) / 2f, pageEnd(), 1f)
        }
        done()
    }

    /** The search field is the column's, over the row that plays by the rail, and at the page's foot beside the player: one at a time, and still written in. */
    @Test fun theFieldGoesAlong() {
        fold(); at(0f)
        noTabs {
            val top = box(tagged(TAG_COLUMN_SEARCH).single())
            tap(top.cx, top.cy)
            fun field() = box(tagged(Dock.TAG_SEARCH_FIELD).single())
            assertEquals(Tab.SEARCH, m.tab); assertTrue(focused()); assertTrue("at its top ${field()}", field().b <= top.b + 1f)
            motion.run(motion.open, 1f); settle(1500)
            assertTrue("at the page's foot ${field()}", field().t > h - 110f && field().r < w / 2f); assertTrue("still written in", focused())
            motion.run(motion.open, 0f); settle(1500)
            assertTrue("the column's again ${field()}", field().b <= top.b + 1f); assertTrue(focused())
            turn(); settle(900)
            val b = bar()!!
            assertTrue("by the rail over the row that plays: ${field()} $b", field().b <= b.t && field().b > b.t - 40f && field().l > LibraryColumn.RAIL_W); assertTrue(focused())
            val way = arrayListOf(field().cx)
            motion.run(motion.open, 1f); repeat(130) { frame(); way += field().cx }; settle(600)
            assertTrue("goes along to the middle of the page's half: $way", abs(field().cx - (w - SplitShare.BAND) / 4f) <= 1.5f && way.zipWithNext().all { (x, y) -> abs(x - y) < 60f })
            // (from the column over the page: it goes, the field at the page's foot is written in)
            m.select(Tab.HOME); settle(900); assertFalse(focused())
            open(); tapOn(tagged(TAG_COLUMN_SEARCH).single()); settle(900)
            assertEquals(Tab.SEARCH, m.tab); assertNull(column()); assertTrue(focused()); assertTrue("${field()}", field().t > h - 110f && field().r < w / 2f)
        }
        done()
    }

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
                    fun wide(t: String) = android.graphics.Paint().apply { textSize = 11.5f }.measureText(t) + (if (remote) 2 else 1) * (QualityLogo.size(11.5f) + QualityLogo.GAP)
                    val fits = steps.first { wide(it) <= at.w }
                    assertTrue("$says, remote $remote: of $steps in $at it says $fits", says in fits)
                    assertTrue("clear of the buttons $at", at.r < button(R.string.a11y_previous, n).l)
                }
        }
        done()
    }
    private fun button(name: Int, beside: SemanticsNode): LBox = nodes().filter { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(name)) == true }.map(::box).filter { abs(it.cy - box(beside).cy) < 60f }.minBy { it.l }

    /** Off, as at first, it is the app as it ever was; on and off again it takes at once, whatever the player does. */
    @Test fun theSwitch() {
        fold(on = false)
        assertFalse(m.prefs.getBoolean(Looks.FOLD_COLUMN, false))
        fun asEver() {
            for (open in listOf(0f, 1f)) {
                at(open); settle(600)
                assertNull(column()); assertNull(bar()); assertNull(button()); assertTrue("the tabs, open $open", tabs())
            }
            val pill = Dock.drawn!!.pill; val should = this.bar((w - SplitShare.BAND) / 2f, music = false).pill
            assertEquals(should.l, pill.l, 0.5f); assertEquals(should.r, pill.r, 0.5f); assertEquals(should.t, pill.t, 0.5f)
            assertEquals((w - SplitShare.BAND) / 2f, pageEnd(), 1f); assertTrue("the title where it was ${title()}", title()!! < 40f)
        }
        asEver()
        // (with the player open)
        switch(true)
        assertEquals("the player stays", 1f, motion.open.value, 0f); assertNull(column()); assertFalse("the tabs are gone at once", tabs()); assertTrue(button() != null)
        open(); assertEquals(named, column()!!, 1f)
        switch(false); assertNull("off with the column open", column()); assertNull(button()); assertTrue(tabs()); assertEquals(1f, motion.open.value, 0f)
        switch(true); at(0f); assertEquals(named, column()!!, 1f); assertTrue(bar() != null); assertFalse(tabs())
        // (with the player down)
        switch(false); assertNull(column()); assertNull(bar()); assertTrue(tabs()); assertEquals(w, pageEnd(), 1f)
        switch(true); assertEquals(named, column()!!, 1f); assertFalse(tabs())
        switch(false); asEver()
        done()
    }

    /** Turned, folded together, in half of the screen and with a page of its own open: the tabs come back in no window that has the column, and are where they were in those that have none. */
    @Test fun otherWindows() {
        fold(); at(1f)
        resize(h0, w0); at(0f); assertTrue("upright as ever", tabs()); assertNull(button())
        resize(w0, h0); assertFalse("on its side again", tabs()); at(1f); assertFalse(tabs()); assertTrue(button() != null)
        resize(w0 / 2f - 5f, h0); at(0f); assertNull(column()); assertTrue("half of the screen", tabs())
        resize(w0, h0); at(1f); assertFalse(tabs())
        noTabs {
            for (r in listOf(Route.Settings("navbar"), Route.Settings("main"), Route.Listing("좋아요 표시한 곡", "liked"))) {
                m.open(r); settle(1500); assertFalse("$r", tabs()); assertTrue(button() != null); m.back(); settle(900)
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
