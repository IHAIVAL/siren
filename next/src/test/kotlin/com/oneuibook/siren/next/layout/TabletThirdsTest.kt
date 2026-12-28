package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.oneuibook.siren.next.state.Progress

/**
 * The tablet with a panel open (user 12-28 "이 상태 삼분할이상하네", "칸 크기", "이 기기 전용으로 비율 맞춘거 아니지?"): the library's
 * column and the gaps go off the window first, and the page, the player and the panel are as wide as each other, in every window.
 */
class TabletThirdsTest {
    private val k = WindowKind.TABLET_SPLIT
    /** [cards]: with the library's column, the pages and the player as cards beside it ([Cards]), as on the tablet itself. */
    private fun win(w: Float, h: Float = w * 0.6257f, cards: Boolean = false) = WindowSpec(w, h, Insets(top = 34.2f), density = 2.25f, sideForms = cards)

    @Test fun thePageThePlayerAndThePanelAreAsWideAsEachOther() {
        for (w in listOf(1200f, 1244.4f, 1280f, 1400f, 1600f, 1920f, 2300f, 2560f)) for (sheet in listOf(false, true)) for (cards in listOf(false, true)) {
            val win = win(w, cards = cards)
            val areas = SplitShare.pageWidths(k, win)
            val column = LibraryColumn.width(LibraryColumn.names(areas[1], areas))
            val page = LibraryColumn.page(areas[1], column)
            val l = Layout.compute(win, if (sheet) Progress(open = 1f, sheet = 1f) else Progress(open = 1f, lyrics = 1f), SplitShare.lines(k, win)[1])
            val panel = l.sheetPanel.w; val player = l.pane.w - panel
            val what = "$w dp, ${if (sheet) "the queue" else "the lyrics"}: page $page, player $player, panel $panel beside a column of $column"
            assertEquals(what, player, page, 0.5f); assertEquals(what, panel, player, 0.5f)
            assertEquals("$what: all of the window", w, column + page + SplitShare.BAND + player + panel + Cards.side(win), 0.5f)
            assertTrue(what, page >= SplitShare.SIDE_MIN)
            // (nothing of the player, its cover's soft edge neither, reaches into the panel)
            assertTrue("$what: the cover ${l.cover}, ${l.stage}", l.cover.l >= l.pane.l - 0.5f && l.cover.r <= l.sheetPanel.l + 0.5f && l.stage!!.r <= l.sheetPanel.l + 0.5f)
            assertTrue("$what: the block ${l.plateau}", l.plateau.l >= l.pane.l && l.plateau.r <= l.sheetPanel.l && l.cover.b <= win.h)
        }
    }

    /** Alone the player has the place it had, and its lyrics are laid out for the width they have beside it. */
    @Test fun aloneThePlayerStandsWhereItStood() {
        for (w in listOf(1200f, 1244.4f, 1400f, 1920f)) for (cards in listOf(false, true)) {
            val win = win(w, cards = cards); val (own, two) = SplitShare.lines(k, win); val side = Cards.side(win)
            assertEquals(((Classic.wideCover(win.h - side, 34.2f, 0f) + side) / (w - SplitShare.BAND)).coerceIn(1f / 3f, 1f / 2f), own, 2e-3f)
            assertTrue("$own $two", two > own + 0.02f)
            val beside = Layout.compute(win, Progress(open = 1f, lyrics = 1f), two); val whole = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = 1f, pane2 = 1f), two)
            assertEquals("$w: the lyrics as wide in the whole window's three", beside.lyrics.w, whole.lyrics.w, 0.1f)
        }
    }

    /** No column, no lines: the folds and a tablet under 1200dp are as they were. */
    @Test fun nowhereElse() {
        assertTrue(SplitShare.lines(k, win(1199f)).isEmpty())
        assertTrue(SplitShare.lines(WindowKind.FOLD_SPLIT, win(872f)).isEmpty())
        val fold = WindowSpec(872.7f, 749.9f, Insets(top = 29.9f), density = 2.5f)
        val l = Layout.compute(fold, Progress(open = 1f, expand = 1f, lyrics = 1f), 0.5f)
        assertTrue("the 폴드 울트라's cover still melts out past its half ${l.stage} ${l.cover}", l.stageMelt == 0f || l.stage!!.r > l.cover.r)
    }
}
