package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.5.0 roadmap P1: where a search looks, apart from the browse source, and what each source's part of it is. */
class SearchScopeTest {
    private val every = SearchAvail(local = true, spotify = true, apple = true)

    @Test fun allAsksEverySourceThatCanAnswerInTheChipsOrder() {
        assertEquals(listOf(Source.LOCAL, Source.SPOTIFY, Source.APPLE), SearchPlan.sections(SearchScope.ALL, every))
        assertEquals("signed out of Spotify, Apple never used: only this device",
            listOf(Source.LOCAL), SearchPlan.sections(SearchScope.ALL, SearchAvail(local = true, spotify = false, apple = false)))
        assertEquals("no permission for the device's music", listOf(Source.SPOTIFY, Source.APPLE),
            SearchPlan.sections(SearchScope.ALL, SearchAvail(local = false, spotify = true, apple = true)))
        assertTrue(SearchPlan.sections(SearchScope.ALL, SearchAvail(false, false, false)).isEmpty())
    }

    @Test fun oneSourcePickedIsAskedEvenWhenItCantAnswerSoItSaysWhy() {
        val none = SearchAvail(false, false, false)
        assertEquals(listOf(Source.SPOTIFY), SearchPlan.sections(SearchScope.SPOTIFY, none))
        assertEquals(listOf(Source.APPLE), SearchPlan.sections(SearchScope.APPLE, none))
        assertEquals(listOf(Source.LOCAL), SearchPlan.sections(SearchScope.LOCAL, every))
    }

    @Test fun noYouTubeMusicChipUntilItHasASearch() {
        assertEquals(listOf(SearchScope.ALL, SearchScope.LOCAL, SearchScope.SPOTIFY, SearchScope.APPLE), SearchScope.entries.toList())
        assertTrue(SearchScope.entries.none { it.source == Source.YTM })
    }

    @Test fun beforeAChipIsPickedSearchFollowsTheBrowseSourceAsBefore() {
        assertEquals(SearchScope.SPOTIFY, SearchScope.effective(null, Source.SPOTIFY))
        assertEquals(SearchScope.LOCAL, SearchScope.effective(null, Source.LOCAL))
        assertEquals(SearchScope.APPLE, SearchScope.effective(null, Source.APPLE))
        assertEquals("YouTube Music can't be searched: all", SearchScope.ALL, SearchScope.effective(null, Source.YTM))
    }

    @Test fun aPickedChipStaysWhateverTheBrowseSource() {
        for (b in Source.entries) assertEquals(SearchScope.ALL, SearchScope.effective(SearchScope.ALL, b))
        assertEquals(SearchScope.LOCAL, SearchScope.effective(SearchScope.LOCAL, Source.APPLE))
    }

    @Test fun keptKeysReadBack() {
        for (s in SearchScope.entries) assertEquals(s, SearchScope.of(s.key))
        assertNull(SearchScope.of(null))
        assertNull("an unknown key (a later build's) is no pick", SearchScope.of("ytm"))
    }

    @Test fun eachSearchTermScopeAndSourceIsItsOwnLoad() {
        val k = SearchPlan.key(SearchScope.ALL, Source.SPOTIFY, "vaundy", 3)
        assertEquals(k, SearchPlan.key(SearchScope.ALL, Source.SPOTIFY, "vaundy", 3))
        assertNotEquals("a new search of the same term", k, SearchPlan.key(SearchScope.ALL, Source.SPOTIFY, "vaundy", 4))
        assertNotEquals("a new term", k, SearchPlan.key(SearchScope.ALL, Source.SPOTIFY, "yoasobi", 3))
        assertNotEquals("another chip", k, SearchPlan.key(SearchScope.SPOTIFY, Source.SPOTIFY, "vaundy", 3))
        assertNotEquals("another source", k, SearchPlan.key(SearchScope.ALL, Source.LOCAL, "vaundy", 3))
        // (a term holding a colon can't pass for another run)
        assertNotEquals(SearchPlan.key(SearchScope.ALL, Source.SPOTIFY, "1:a", 2), SearchPlan.key(SearchScope.ALL, Source.SPOTIFY, "a", 21))
    }

    @Test fun besideTheOthersEachSourceShowsAFewAloneAllItHas() {
        assertEquals(SearchPlan.ALL_ROWS, SearchPlan.rows(SearchScope.ALL))
        assertEquals(Int.MAX_VALUE, SearchPlan.rows(SearchScope.LOCAL))
    }

    @Test fun genreTilesOnlyWhereSpotifyIsSearched() {
        assertTrue(SearchPlan.genres(SearchScope.ALL))
        assertTrue(SearchPlan.genres(SearchScope.SPOTIFY))
        assertFalse(SearchPlan.genres(SearchScope.LOCAL))
        assertFalse(SearchPlan.genres(SearchScope.APPLE))
    }

    @Test fun aFailedSpotifySearchSaysWhy() {
        assertEquals(SearchProblem.SIGN_IN, SearchPlan.problem(0, "", loggedIn = false))
        assertEquals("sign-in no longer taken", SearchProblem.SIGN_IN, SearchPlan.problem(401, "", loggedIn = true))
        assertEquals(SearchProblem.WAIT, SearchPlan.problem(429, "", loggedIn = true))
        assertEquals(SearchProblem.BUDGET, SearchPlan.problem(429, "budget", loggedIn = true))
        assertEquals("no connection", SearchProblem.FAILED, SearchPlan.problem(0, "", loggedIn = true))
        assertEquals(SearchProblem.FAILED, SearchPlan.problem(500, "", loggedIn = true))
    }
}
