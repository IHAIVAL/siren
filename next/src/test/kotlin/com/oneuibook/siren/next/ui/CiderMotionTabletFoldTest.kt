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

/**
 * The tablet's library column folded by the user (user 12-28 13:17 KST "옆에 사이드바 접히는건?", [ColumnFold]): a rail that stays
 * one whatever room there is, and else as it was: there beside the player, a rail by itself where its names have no room. In
 * the window of the user's Tab S10+.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionTabletFoldTest : TabletRig() {
    private val named = LibraryColumn.NAMED_W - 6f
    private val rail = LibraryColumn.RAIL_W - 6f
    private val less = LibraryColumn.NAMED_W - LibraryColumn.RAIL_W

    private fun users() { tablet(); resize(1244f, 779f); device("tablet", 1244f, 779f); at(0f); settle(900) }
    private fun bar(): LBox? = boxes(PlayBar.TAG).singleOrNull()
    private fun turn() = tapOn(tagged(TAG_COLUMN_FOLD).single())
    private fun title() = nodes().last { n -> words(n).singleOrNull() == str(NavTabs.label(NavTabs.HOME, m.mode)) && n.children.isEmpty() && box(n).let { it.t < 130f && it.h > 24f && it.l > column()!! } }.let { box(it).l }
    private val folded get() = m.prefs.getBoolean(ColumnFold.PREF, false)

    @Test fun foldedItStaysARail() {
        users()
        val open = title()
        for (player in listOf(0f, 1f)) {
            at(player); assertEquals("open $player", named, column()!!, 1f)
            val b = box(tagged(TAG_COLUMN_FOLD).single()); val end = pageEnd()
            assertTrue("a finger has room on it: $b", b.w >= 48f && b.h >= 48f)
            val seen = arrayListOf(column()!!); val made = Composed.pages
            down(b.cx to b.cy); frame(4); up(); repeat(70) { frame(); seen += column()!! }
            assertTrue("one way, no jump: $seen", seen.zipWithNext().all { (x, y) -> y <= x + 0.5f && x - y < 45f } && seen.count { it > rail + 2f && it < named - 2f } >= 6)
            assertTrue("open $player: the page is composed for it ${Composed.pages - made} times", Composed.pages - made <= 3)
            settle(600)
            assertEquals(rail, column()!!, 1f); assertTrue(folded)
            assertEquals("the page has the room", open - less, title(), 1.5f); assertEquals("and ends where it did", end, pageEnd(), 1f)
            turn(); assertEquals(named, column()!!, 1f); assertFalse(folded); assertEquals(open, title(), 1.5f)
        }
        // (there is room for its names in all of these: the user's word holds)
        at(0f); turn()
        val way = ArrayList<Float>()
        motion.run(motion.open, 1f); repeat(130) { frame(); way += column()!! }; settle(600)
        assertTrue("a rail all the way up: $way", way.all { kotlin.math.abs(it - rail) <= 1f })
        motion.run(motion.lyrics, 1f); settle(1600); assertEquals(rail, column()!!, 1f)
        motion.run(motion.lyrics, 0f); settle(1600); assertEquals(lines()[0], share(), 0.001f); assertEquals("not unfolded by itself", rail, column()!!, 1f)
        motion.run(motion.open, 0f); settle(1200); assertEquals("nor with the player down", rail, column()!!, 1f)
        // (kept: another window, and back)
        resize(779f, 1244f); assertEquals(null, column())
        resize(1244f, 779f); at(0f); assertEquals("as the user left it", rail, column()!!, 1f); assertTrue(folded)
        turn(); assertEquals(named, column()!!, 1f)
        done()
    }

    /** Where the player leaves its names no room it is a rail as ever, and the button there does nothing. */
    @Test fun withNoRoomForItsNames() {
        users(); at(1f)
        motion.run(motion.lyrics, 1f); settle(1600)
        assertEquals(rail, column()!!, 1f)
        turn(); assertFalse("the button has nothing to do", folded); assertEquals(rail, column()!!, 1f)
        motion.run(motion.lyrics, 0f); settle(1600)
        assertEquals("its names again", named, column()!!, 1f)
        turn(); assertTrue(folded)
        motion.run(motion.lyrics, 1f); settle(1600); turn(); assertTrue("nor here", folded)
        motion.run(motion.lyrics, 0f); settle(1600); assertEquals(rail, column()!!, 1f)
        turn(); assertEquals(named, column()!!, 1f)
        done()
    }

    /** By the folded column the search field stands over the row that plays, and at the page's foot beside the player. */
    @Test fun theSearchField() {
        users(); turn()
        tapOn(tagged(TAG_COLUMN_FIND).single()); settle(900)
        fun field() = box(tagged(Dock.TAG_SEARCH_FIELD).single())
        val b = bar()!!
        assertEquals(Tab.SEARCH, m.tab); assertTrue(focused())
        assertTrue("over the row: ${field()} $b", field().b <= b.t && field().b > b.t - 40f && field().l > LibraryColumn.RAIL_W)
        val seen = arrayListOf(field().b)
        motion.run(motion.open, 1f); repeat(130) { frame(); seen += field().b }; settle(600)
        assertTrue("goes down in one way: $seen", seen.zipWithNext().all { (x, y) -> y >= x - 0.5f && y - x < 25f })
        assertTrue("at the page's foot ${field()}", field().b > h - 40f && field().r < (w - SplitShare.BAND) * (1f - share()))
        turn(); settle(900); assertTrue("unfolded: at the column's top ${field()}", field().b < 110f)
        done()
    }
}
