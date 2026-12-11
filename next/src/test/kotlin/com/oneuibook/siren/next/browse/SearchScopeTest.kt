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

    // (integration 12-11: was noYouTubeMusicChipUntilItHasASearch; YouTube Music now has a signed-out search, so its
    // chip comes last, and "all" still never asks it)
    @Test fun youTubeMusicChipIsLastAndNeverPartOfAll() {
        assertEquals(listOf(SearchScope.ALL, SearchScope.LOCAL, SearchScope.SPOTIFY, SearchScope.APPLE, SearchScope.YTM), SearchScope.entries.toList())
        assertEquals(Source.YTM, SearchScope.YTM.source)
        assertTrue(SearchPlan.sections(SearchScope.ALL, every).none { it == Source.YTM })
        assertEquals("picked: asked even with nothing signed in", listOf(Source.YTM), SearchPlan.sections(SearchScope.YTM, SearchAvail(false, false, false)))
        assertFalse("no Spotify genre tiles under it", SearchPlan.genres(SearchScope.YTM))
        assertEquals(Int.MAX_VALUE, SearchPlan.rows(SearchScope.YTM))
    }

    @Test fun beforeAChipIsPickedSearchFollowsTheBrowseSourceAsBefore() {
        assertEquals(SearchScope.SPOTIFY, SearchScope.effective(null, Source.SPOTIFY))
        assertEquals(SearchScope.LOCAL, SearchScope.effective(null, Source.LOCAL))
        assertEquals(SearchScope.APPLE, SearchScope.effective(null, Source.APPLE))
        assertEquals("the account popup's YouTube Music: all, as 2.5.0 (its chip is picked on its own)", SearchScope.ALL, SearchScope.effective(null, Source.YTM))
    }

    @Test fun aPickedChipStaysWhateverTheBrowseSource() {
        for (b in Source.entries) assertEquals(SearchScope.ALL, SearchScope.effective(SearchScope.ALL, b))
        assertEquals(SearchScope.LOCAL, SearchScope.effective(SearchScope.LOCAL, Source.APPLE))
    }

    @Test fun keptKeysReadBack() {
        for (s in SearchScope.entries) assertEquals(s, SearchScope.of(s.key))
        assertNull(SearchScope.of(null))
        assertNull("an unknown key (a later build's) is no pick", SearchScope.of("tidal"))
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
