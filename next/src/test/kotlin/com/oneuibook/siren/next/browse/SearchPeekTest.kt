package com.oneuibook.siren.next.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** b83 round item 2: the search's live preview, what is asked and how its rows are put (no drawing). */
class SearchPeekTest {
    @Test fun onlyTermsLongEnoughAreAskedOverTheNetwork() {
        assertFalse("one Latin letter", SearchPeek.asks("s"))
        assertFalse("spaces only", SearchPeek.asks("   "))
        assertTrue(SearchPeek.asks("so"))
        assertTrue("one Hangul syllable", SearchPeek.asks("가"))
        assertTrue("one kana", SearchPeek.asks("あ"))
        assertTrue("one ideograph", SearchPeek.asks("踊"))
        assertFalse("a lone consonant still being composed", SearchPeek.asks("ㅅ"))
    }

    /** S2: two terms other than the typed one, which is in the field already; it leads only while there are too few. */
    @Test fun suggestionsAreTwoOtherTermsOnceEach() {
        assertEquals(listOf("s.o.s", "sosocamo"), SearchPeek.suggestions(" sos ", listOf("SOS", "s.o.s", "S.O.S", "sosocamo", "sos sza")))
        assertEquals(listOf("sos", "sosocamo"), SearchPeek.suggestions("sos", listOf("sos", "sosocamo")))
        assertEquals(listOf("sos"), SearchPeek.suggestions("sos", emptyList()))
    }

    @Test fun oneSourceShowsMoreThanEachSourceInAll() {
        assertEquals(SearchPeek.Shape(4, 1, 1), SearchPeek.shape(SearchScope.SPOTIFY))
        assertEquals(SearchPeek.Shape(4, 1, 1), SearchPeek.shape(SearchScope.YTM))
        assertEquals(SearchPeek.Shape(2, 1, 0), SearchPeek.shape(SearchScope.ALL))
    }

    @Test fun anArtistOrAlbumNamedAsTypedComesFirst() {
        val songs = listOf("SOS (song)", "sOs", "SOS!", "Kill Bill", "Snooze")
        val shape = SearchPeek.Shape(4, 1, 1)
        assertEquals("the album named as typed is the top hit, the rest in order",
            listOf("sos", "SOS (song)", "sOs", "SOS!", "Kill Bill", "SZA"),
            SearchPeek.order("SOS", songs, listOf("sos", "Ctrl"), listOf("SZA"), shape) { it })
        assertEquals("nothing named as typed: songs, album, artist",
            listOf("SOS (song)", "sOs", "SOS!", "Kill Bill", "Ctrl", "SZA"),
            SearchPeek.order("so", songs, listOf("Ctrl"), listOf("SZA"), shape) { it })
        assertEquals("an artist beats an album of the same name", listOf("Vaundy", "a", "Vaundy "),
            SearchPeek.order("vaundy", listOf("a"), listOf("Vaundy "), listOf("Vaundy"), shape) { it })
        assertEquals("in all no artist row", listOf("a", "b", "Al"),
            SearchPeek.order("x", listOf("a", "b", "c"), listOf("Al"), listOf("x"), SearchPeek.shape(SearchScope.ALL)) { it })
    }

    @Test fun answersAreKeptForAWhileAndOnlyTheNewest() {
        var t = 0L
        val memo = SearchPeek.Memo<String>(max = 2, keepMs = 1000) { t }
        memo.put("a", "1")
        memo.put("b", "2")
        memo.put("c", "3")
        assertNull("the oldest dropped", memo.get("a"))
        assertEquals("3", memo.get("c"))
        t = 1001
        assertNull("too old", memo.get("b"))
    }

    /** Search speed plan R3: the answers kept for the letters before, the longest first, and what of them still fits. */
    @Test fun aLongerTermIsLookedForInWhatIsKept() {
        assertEquals("one Latin letter was never asked", listOf("Vaun", "Vau", "Va"), SearchPeek.shorter("Vaund"))
        assertEquals(listOf("love", "lov", "lo"), SearchPeek.shorter("love d"))
        assertEquals("one syllable is", listOf("怪獣", "怪"), SearchPeek.shorter("怪獣の"))
        assertEquals(emptyList<String>(), SearchPeek.shorter("V"))
        assertEquals(true, SearchPeek.fits("vaun", "怪獣の花唄", "Vaundy"))
        assertEquals("spaces don't tell terms apart", true, SearchPeek.fits("lovedi", "LOVE DIVE", "IVE"))
        assertEquals("one name holds it whole", false, SearchPeek.fits("dive ive", "LOVE DIVE", "IVE"))
    }
}
