package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The tablet's library column folded by the user (user 12-28 13:17 KST "옆에 사이드바 접히는건?", [ColumnFold]): a rail that stays
 * one whatever stands beside the page and whatever comes over it (the panel and the whole window's player, 12-28).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionTabletFoldTest : TabletRig() {
    private val named = LibraryColumn.NAMED_W
    private val rail = LibraryColumn.RAIL_W
    private val less = LibraryColumn.NAMED_W - LibraryColumn.RAIL_W

    private fun side() { tablet(); at(0f); settle(900) }
    private fun bar(): LBox? = boxes(PlayBar.TAG).singleOrNull()
    private fun panel(on: Boolean) { if (on) motion.openAside(SideTab.LYRICS) else motion.shutAside(); settle(1400) }
    private fun turn() = tapOn(tagged(TAG_COLUMN_FOLD).single())
    private fun title() = nodes().last { n -> words(n).singleOrNull() == str(NavTabs.label(NavTabs.HOME, m.mode)) && n.children.isEmpty() && box(n).let { it.t < 130f && it.h > 24f && it.l > column()!! } }.let { box(it).l }
    private val folded get() = m.prefs.getBoolean(ColumnFold.PREF, false)

    @Test fun foldedItStaysARail() {
        side()
        val open = title()
        for (player in listOf(false, true)) {
            panel(player); assertEquals("panel $player", named, column()!!, 1f)
            val b = box(tagged(TAG_COLUMN_FOLD).single()); val end = pageEnd()
            assertTrue("a finger has room on it: $b", b.w >= 48f && b.h >= 48f)
            val seen = arrayListOf(column()!!); val made = Composed.pages; val spots = spots(); inLine("with its names, panel $player")
            down(b.cx to b.cy); frame(4); up(); repeat(70) { frame(); seen += column()!!; stays("folding, panel $player", spots) }
            assertTrue("one way, no jump: $seen", seen.zipWithNext().all { (x, y) -> y <= x + 0.5f && x - y < 45f } && seen.count { it > rail + 2f && it < named - 2f } >= 6)
            assertTrue("panel $player: the page is composed for it ${Composed.pages - made} times", Composed.pages - made <= 3)
            settle(600)
            assertEquals(rail, column()!!, 1f); assertTrue(folded); inLine("as a rail, panel $player")
            assertEquals("the page has the room", open - less, title(), 1.5f); assertEquals("and ends where it did", end, pageEnd(), 1f)
            // (out again: one way, the button and the icons where they are, the page beside it all the way)
            val out = arrayListOf(column()!!); val pages = Composed.pages
            box(tagged(TAG_COLUMN_FOLD).single()).let { down(it.cx to it.cy) }; frame(4); up()
            repeat(70) { frame(); out += column()!!; stays("unfolding, panel $player", spots); assertEquals("the page at its edge", column()!! + open - named, title(), 2f) }
            assertTrue("out one way, no jump: $out", out.zipWithNext().all { (x, y) -> y >= x - 0.5f && y - x < 45f } && out.count { it > rail + 2f && it < named - 2f } >= 6)
            assertTrue("panel $player: composed for it ${Composed.pages - pages} times", Composed.pages - pages <= 3)
            settle(600); assertEquals(named, column()!!, 1f); assertFalse(folded); assertEquals(open, title(), 1.5f); inLine("out again, panel $player")
        }
        // (there is room for its names in all of these: the user's word holds)
        panel(false); turn()
        val way = ArrayList<Float>()
        motion.run(motion.open, 1f); repeat(130) { frame(); column()?.let { way += it } }; settle(600)
        assertTrue("a rail as long as it is seen under it: $way", way.size > 5 && way.all { kotlin.math.abs(it - rail) <= 1f })
        motion.run(motion.open, 0f); settle(1200)
        panel(true); assertEquals("nor by the panel", rail, column()!!, 1f); panel(false); assertEquals("not unfolded by itself", rail, column()!!, 1f)
        assertEquals("nor with the player down", rail, column()!!, 1f)
        // (kept: another window, and back)
        resize(876f, 1400f); assertEquals(null, column())
        resize(1400f, 876f); at(0f); assertEquals("as the user left it", rail, column()!!, 1f); assertTrue(folded)
        turn(); assertEquals(named, column()!!, 1f)
        done()
    }

    /** In the smallest window that has it, the panel beside the page: its button works there as anywhere, and the page keeps its room. */
    @Test fun inTheSmallestWindow() {
        side(); device("tablet", 1200f, 800f); resize(1200f, 800f); at(0f); panel(true)
        assertEquals(named, column()!!, 1f); val room = pageEnd() - named
        turn(); assertTrue(folded); assertEquals(rail, column()!!, 1f); assertEquals("the page has the room", room + less, pageEnd() - rail, 1f)
        turn(); assertFalse(folded); assertEquals(named, column()!!, 1f)
        done()
    }

    /** By the folded column the search field stands over the row that plays, the panel beside the page or not. */
    @Test fun theSearchField() {
        side(); turn()
        tapOn(tagged(TAG_COLUMN_FIND).single()); settle(900)
        fun field() = box(tagged(Dock.TAG_SEARCH_FIELD).single())
        val b = bar()!!
        assertEquals(Tab.SEARCH, m.tab); assertTrue(focused())
        assertTrue("over the row: ${field()} $b", field().b <= b.t && field().b > b.t - 40f && field().l > LibraryColumn.RAIL_W)
        val seen = arrayListOf(field().b)
        motion.openAside(SideTab.LYRICS); repeat(130) { frame(); seen += field().b }; settle(600)
        assertTrue("stays over the row: $seen", seen.all { abs(it - seen[0]) <= 1f })
        assertTrue("in the page ${field()}", field().r <= w - SidePane.room(spec()) && field().l > LibraryColumn.RAIL_W)
        turn(); settle(900); box(tagged(TAG_COLUMN_FOLD).single()).let { assertTrue("unfolded: at the column's top, under its button ${field()}", field().t >= it.b - 1f && field().b <= it.b + 53f) }
        done()
    }
}
