package com.oneuibook.siren.next.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How many cards of an artist's popular songs stand side by side (user 12-27, "이런 화면은 인기곡 타일 두개씩 띄워도 되잖아"). */
class PopularAcrossTest {
    @Test fun byTheRoomOfThePage() {
        // the PC's page in the user's picture, a tablet lying down; the inner fold screen, a tablet's page beside the player
        for (w in listOf(1152f, 1280f)) assertEquals("$w", 2, popularAcross(w, 207f, 10))
        for (w in listOf(600f, 750f, 853f, 1000f)) assertEquals("$w", 1, popularAcross(w, 207f, 10))
    }

    /** Before the card is measured the cover is 240dp: the number does not change on the second frame, at any width. */
    @Test fun theFirstFrameHasTheSameNumber() {
        for (w in 600..1700) assertEquals("$w", popularAcross(w.toFloat(), 240f, 10), popularAcross(w.toFloat(), 207f, 10))
    }

    @Test fun oneCardOfSongsKeepsTheWholeWidth() = assertEquals(1, popularAcross(1400f, 207f, 3))

    /** Cover, cards and gaps fill the page but for the next card's edge; two are never narrower than a small phone's row. */
    @Test fun theNextCardShowsAtTheEdge() {
        for (w in 600..1700) {
            val n = popularAcross(w.toFloat(), 207f, 10)
            val card = popularCardW(w.toFloat(), 207f, n)
            assertEquals("$w", w - 28f, 20 + 207 + 12 + n * (card + 12), 0.1f)
            if (n == 2) assertTrue("$w: $card", card >= POPULAR_TWO_MIN)
        }
    }
}
