package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.settings.Ground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import com.oneuibook.siren.next.layout.Box as LBox

/**
 * The library's column on an unfolded foldable on its side, in the whole app (user 12-28 "섞은 모양", 12:58 KST "사이드 메뉴바
 * 접기를 추가해서 화면 효율적으로 쓰기 어때, 플레이어 올라오면 바로 접히고 치워지고", [ColumnFold]): there while the player is down, folded and
 * unfolded by the user, and gone as soon as the player sets out.
 */
abstract class FoldColumnCases(private val w0: Float, private val h0: Float) : TabletRig() {
    private val named = LibraryColumn.NAMED_W - 6f
    private val rail = LibraryColumn.RAIL_W - 6f
    private val corner = LBox(0f, 0f, 20f, 20f)

    private fun fold() {
        boot(w0, h0); device("fold", w0, h0)
        Ground.set(m.prefs, Ground.NONE)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        m.select(Tab.HOME); settle(900)
        assertEquals(WindowKind.FOLD_SPLIT, kind())
    }
    private fun bar(): LBox? = boxes(PlayBar.TAG).singleOrNull()
    /** The tabs are drawn. */
    private fun tabs(): Boolean { Dock.drawnLens = Float.NaN; look(whole); return !Dock.drawnLens.isNaN() }
    /** Its right edge while there is anything of it to see: the last of its way out is less than a pixel a frame. */
    private fun seen(): Float? = column()?.takeIf { it > 2f }
    private fun turn() = tapOn(tagged(TAG_COLUMN_FOLD).single())
    private fun title() = nodes().lastOrNull { n -> words(n).singleOrNull() == str(NavTabs.label(NavTabs.HOME, m.mode)) && n.children.isEmpty() && box(n).t < 130f && box(n).h > 24f && box(n).let { it.l > (column() ?: 0f) } }?.let { box(it).l }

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

    @Test fun besideThePlayerItIsAsEver() {
        fold()
        for (folded in listOf(false, true)) {
            at(0f); if (folded) turn()
            at(1f); settle(900)
            assertNull("no column beside the player", column()); assertNull("no row", bar())
            assertTrue("the tabs are there", tabs())
            val pill = Dock.drawn!!.pill; val should = this.bar((w - SplitShare.BAND) / 2f, music = false).pill
            assertEquals("in their place", should.l, pill.l, 0.5f); assertEquals(should.r, pill.r, 0.5f); assertEquals(should.t, pill.t, 0.5f)
            assertEquals("the page has its whole half", (w - SplitShare.BAND) / 2f, pageEnd(), 1f); assertTrue("${title()}", title()!! < 40f)
            val x = tabAt(Dock.drawn!!, 1, m.nav.places.value.size + 1); m.select(Tab.HOME); settle(300); tap(x.first, x.second)
            assertTrue("they take a finger", m.tab != Tab.HOME); m.select(Tab.HOME); settle(300)
            at(0f); assertEquals("down again it is as it was", if (folded) rail else named, column()!!, 1f)
            assertFalse(tabs())
            // (nor do they take one where they are not)
            tap(x.first, h - 4f); assertEquals(Tab.HOME, m.tab); at(0f)
        }
        done()
    }

    /** A finger pulls the player a little way up and holds it: the column is cleared away at once, and let go it comes back. */
    @Test fun heldAndLetGo() {
        fold()
        for (folded in listOf(false, true)) {
            at(0f); if (folded) turn()
            val rest = if (folded) rail else named
            val b = bar()!!
            down(180f to b.cy); frame(2); move(0f, -70f, 8)
            val seen = ArrayList<Float?>(); val page = ArrayList<Float?>()
            repeat(50) { frame(); look(corner); seen += seen(); page += title() }
            assertTrue("held a little way up: ${motion.open.value}", motion.open.value in 0.01f..0.35f)
            assertNull("the column is gone: $seen", seen())
            assertTrue("within a third of a second: $seen", seen.indexOfFirst { it == null } in 0..41)
            assertTrue("the tabs are there", tabs())
            assertTrue("the page has gone to the side: $page", title()!! < 40f)
            assertTrue("one way: $seen", seen.filterNotNull().zipWithNext().all { (x, y) -> y <= x + 0.5f })
            val made = Composed.pages
            move(0f, -40f, 20); frame(5)
            assertTrue("the page is not composed for each step of the finger's: ${Composed.pages - made}", Composed.pages - made <= 4); assertNull(seen())
            assertTrue("the row that plays has gone with the column: the tabs do not come up through it", tagged(PlayBar.TAG).single().children.none { it.layoutInfo.isPlaced })
            // (and back down with it, and let go)
            move(0f, 60f, 20); frame(3); up()
            val back = ArrayList<Float?>(); repeat(120) { frame(); look(corner); back += seen() }; settle(600)
            assertEquals("the player goes back", 0f, motion.open.value, 0f)
            assertEquals("the column is as it was: $back", rest, column()!!, 1f)
            assertTrue("one way, no jump: $back", back.filterNotNull().zipWithNext().all { (x, y) -> y >= x - 0.5f && y - x < 60f })
            assertFalse(tabs()); assertTrue(bar() != null)
        }
        done()
    }

    /** Flung up, flung down, and turned round on the way: never two jumps, never both or neither at rest. */
    @Test fun flungAndTurnedRound() {
        fold(); at(0f)
        val b = bar()!!
        down(180f to b.cy); frame(1); move(0f, -90f, 4); up()
        repeat(40) { frame() }
        assertEquals("flung up", 1f, motion.open.targetValue, 0f); assertNull("the column is gone on the way", seen())
        settle(1200); assertEquals(1f, motion.open.value, 0f); assertTrue(tabs())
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
        assertNull(column()); assertTrue(tabs()); assertEquals((w - SplitShare.BAND) / 2f, pageEnd(), 1f)
        done()
    }

    /** The search field is the column's, over the row that plays by the rail, and the tabs' beside the player: one at a time, and still written in. */
    @Test fun theFieldGoesAlong() {
        fold(); at(0f)
        val top = box(tagged(TAG_COLUMN_SEARCH).single())
        tap(top.cx, top.cy)
        fun field() = box(tagged(Dock.TAG_SEARCH_FIELD).single())
        assertEquals(Tab.SEARCH, m.tab); assertTrue(focused()); assertTrue("at its top ${field()}", field().b <= top.b + 1f)
        motion.run(motion.open, 1f); settle(1500)
        assertTrue("in the tabs' place ${field()}", field().t > h - 110f && field().r < w / 2f); assertTrue("still written in", focused())
        motion.run(motion.open, 0f); settle(1500)
        assertTrue("the column's again ${field()}", field().b <= top.b + 1f); assertTrue(focused())
        turn(); settle(900)
        val b = bar()!!
        assertTrue("by the rail over the row that plays: ${field()} $b", field().b <= b.t && field().b > b.t - 40f && field().l > LibraryColumn.RAIL_W); assertTrue(focused())
        // (left, and come back to by 🔍; not written in, the player's way does not bring the keyboard)
        m.select(Tab.HOME); settle(900); assertFalse(focused())
        tapOn(tagged(TAG_COLUMN_FIND).single()); settle(600)
        assertEquals(Tab.SEARCH, m.tab); assertTrue(focused())
        act.currentFocus?.clearFocus(); settle(300)
        if (!focused()) { motion.run(motion.open, 1f); settle(1500); assertFalse("nobody asked to write", focused()) }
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
