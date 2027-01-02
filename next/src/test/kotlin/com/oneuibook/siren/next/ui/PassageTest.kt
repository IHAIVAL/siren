package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.ui.Passage.Shape
import com.oneuibook.siren.next.ui.Passage.Shape.FOOT
import com.oneuibook.siren.next.ui.Passage.Shape.SIDE
import com.oneuibook.siren.next.ui.Passage.Shape.SPLIT
import com.oneuibook.siren.next.ui.Seen.BESIDE
import com.oneuibook.siren.next.ui.Seen.PAGES
import com.oneuibook.siren.next.ui.Seen.WHOLE
import com.oneuibook.siren.next.ui.SideTab.LYRICS
import com.oneuibook.siren.next.ui.SideTab.NOW
import com.oneuibook.siren.next.ui.SideTab.QUEUE
import org.junit.Assert.assertEquals
import org.junit.Test

/** What is carried over as the window becomes another ([Passage], docs/DESIGN.md §9 "창이 바뀔 때"), every one of them both ways. */
class PassageTest {
    private fun to(a: Shape, b: Shape, from: Standing, origin: Standing? = null, song: Boolean = true, fold: Boolean = false, whole: Boolean = false) = Passage.carry(a, b, from, origin, song, fold, whole)
    private val pages = Standing(PAGES)
    private val panel = Standing(PAGES, LYRICS, panel = true)
    private val beside = Standing(BESIDE)
    private val over = Standing(WHOLE)

    @Test fun whatEachWindowIs() {
        for (k in WindowKind.entries) assertEquals("$k", when (k) { WindowKind.FOLD_SPLIT, WindowKind.TABLET_SPLIT -> SPLIT; WindowKind.TABLET_WIDE -> SIDE; else -> FOOT }, Passage.shape(k))
    }

    @Test fun fromTheTabsAtTheFoot() {
        for (fold in listOf(false, true)) for (set in listOf(false, true)) {
            assertEquals("something plays", beside, to(FOOT, SPLIT, pages, fold = fold, whole = set))
            assertEquals("nothing does", pages, to(FOOT, SPLIT, pages, song = false, fold = fold, whole = set))
            for (p in listOf(pages, panel)) assertEquals("the panel as it was left", p, to(FOOT, SIDE, p, fold = fold, whole = set))
            for (tab in SideTab.entries) {
                assertEquals("unfolded as the setting says, turned beside the pages", Standing(if (fold && set) WHOLE else BESIDE, tab), to(FOOT, SPLIT, Standing(WHOLE, tab), fold = fold, whole = set))
                assertEquals(Standing(WHOLE, tab), to(FOOT, SIDE, Standing(WHOLE, tab), fold = fold, whole = set))
            }
        }
    }

    @Test fun fromASplit() {
        for (fold in listOf(false, true)) for (tab in SideTab.entries) {
            assertEquals("the pages (user 12-06)", pages, to(SPLIT, FOOT, Standing(BESIDE, tab), fold = fold))
            assertEquals("what stood there is the panel's", Standing(PAGES, tab, panel = true), to(SPLIT, SIDE, Standing(BESIDE, tab), fold = fold))
            assertEquals("the song's info too", Standing(PAGES, tab, panel = true, info = true), to(SPLIT, SIDE, Standing(BESIDE, tab, info = true), fold = fold))
            for (b in listOf(FOOT, SIDE)) assertEquals("the whole window stays", Standing(WHOLE, tab), to(SPLIT, b, Standing(WHOLE, tab), fold = fold))
            for (b in listOf(FOOT, SIDE)) for (p in listOf(pages, panel)) assertEquals("the player pushed away stays away", p, to(SPLIT, b, p, fold = fold))
        }
    }

    @Test fun fromTheLibrarysColumn() {
        for (fold in listOf(false, true)) {
            for (tab in SideTab.entries) {
                val open = Standing(PAGES, tab, panel = true)
                assertEquals("hidden and remembered", open, to(SIDE, FOOT, open, fold = fold))
                assertEquals("open in the player", Standing(BESIDE, tab), to(SIDE, SPLIT, open, fold = fold))
                assertEquals("nothing plays", open, to(SIDE, SPLIT, open, song = false, fold = fold))
                for (b in listOf(FOOT, SPLIT)) assertEquals(Standing(WHOLE, tab), to(SIDE, b, Standing(WHOLE, tab), fold = fold))
            }
            assertEquals(pages, to(SIDE, FOOT, pages, fold = fold)); assertEquals(beside, to(SIDE, SPLIT, pages, fold = fold)); assertEquals(pages, to(SIDE, SPLIT, pages, song = false, fold = fold))
        }
    }

    /** There and back shows what was there, whatever it was; not once the user has moved it, and a fold out of the split keeps its own rule. */
    @Test fun thereAndBack() {
        val all = mapOf(FOOT to listOf(pages, panel, over, Standing(WHOLE, LYRICS), Standing(WHOLE, QUEUE)), SPLIT to listOf(pages, beside, Standing(BESIDE, LYRICS), Standing(BESIDE, QUEUE), over, Standing(WHOLE, LYRICS)),
            SIDE to listOf(pages, panel, Standing(PAGES, NOW, panel = true), Standing(PAGES, QUEUE, panel = true), over, Standing(WHOLE, LYRICS)))
        for ((a, places) in all) for (b in Shape.entries) if (b != a) for (p in places) for (fold in listOf(false, true)) for (set in listOf(false, true)) {
            val there = to(a, b, p, fold = fold, whole = set)
            val back = to(b, a, there, origin = p, fold = fold, whole = set)
            if (fold && a == FOOT && b == SPLIT && there.seen == BESIDE) assertEquals("$a $b $p", PAGES, back.seen)
            else assertEquals("$a $b $p, $there", p, back)
        }
        // (moved meanwhile: no [origin])
        assertEquals("turned upright the whole player would be back, closed beside the pages it is not", pages, to(SPLIT, FOOT, beside))
        assertEquals("the player's lyrics opened there are the panel's", Standing(PAGES, LYRICS, panel = true), to(SPLIT, SIDE, Standing(BESIDE, LYRICS)))
        // (the lyrics opened in the whole player on the way stay open in it)
        assertEquals(Standing(WHOLE, LYRICS), to(FOOT, SPLIT, Standing(WHOLE, LYRICS), origin = over))
        assertEquals(Standing(WHOLE, LYRICS), to(SPLIT, FOOT, Standing(BESIDE, LYRICS), origin = over))
        // (the song is gone: nothing to stand beside the pages)
        assertEquals(pages, to(FOOT, SPLIT, pages, origin = beside, song = false))
    }

    /** F1, F5 and F6 of the folds (BehaviourTest), as the table has them. */
    @Test fun theFoldsOwnRules() {
        assertEquals("F1: folded out of the split, the pages", pages, to(SPLIT, FOOT, beside, fold = true))
        assertEquals("whatever was on the cover screen before", pages, to(SPLIT, FOOT, beside, origin = over, fold = true))
        assertEquals("F1: unfolded, the split", beside, to(FOOT, SPLIT, pages, origin = beside, fold = true))
        assertEquals("F5: out of the whole window, the player", over, to(SPLIT, FOOT, over, fold = true))
        assertEquals("F5: and back", over, to(FOOT, SPLIT, over, origin = over, fold = true))
        assertEquals("F6: opened on the cover screen", beside, to(FOOT, SPLIT, over, fold = true)); assertEquals(over, to(FOOT, SPLIT, over, fold = true, whole = true))
    }
}
