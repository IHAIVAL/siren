package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the pages show (UNIFIED_MODE_PLAN U4): one source as before, or every source as one. */
@RunWith(RobolectricTestRunner::class)
class BrowseModeTest {
    private fun model(f: Fixtures) = BrowseModel(f.spotify, f.prefs, { true }, f.now)

    @Test fun oneSourceAsBeforeUntilUnifiedIsPicked() {
        val m = model(Fixtures("browse_mode_default"))
        assertFalse(m.unified)
        assertEquals(BrowseMode.SPOTIFY, m.mode)
        assertEquals(listOf(BrowseMode.UNIFIED, BrowseMode.LOCAL, BrowseMode.SPOTIFY, BrowseMode.YTM), m.modes)
    }

    @Test fun unifiedIsKeptAndShowsTheLastStreamingSourcesHome() {
        val f = Fixtures("browse_mode_kept")
        val m = model(f)
        m.pickMode(BrowseMode.YTM)
        m.pickMode(BrowseMode.LOCAL)
        m.pickMode(BrowseMode.UNIFIED)
        assertEquals(BrowseMode.UNIFIED, m.mode)
        assertEquals("the device has no home for it", Source.YTM, m.source)
        val again = model(f)
        assertEquals(BrowseMode.UNIFIED, again.mode)
        assertEquals(Source.YTM, again.source)
    }

    @Test fun theSourceAlreadyShownIsPickedOutOfUnified() {
        val m = model(Fixtures("browse_mode_out"))
        m.pickMode(BrowseMode.UNIFIED)
        m.pickMode(BrowseMode.SPOTIFY)
        assertEquals(BrowseMode.SPOTIFY, m.mode)
    }

    @Test fun theBarsSwitchComesBackToWhatWasShown() {
        val m = model(Fixtures("browse_mode_switch"))
        m.pickMode(BrowseMode.UNIFIED)
        m.go(NavTabs.SOURCE)
        assertEquals(BrowseMode.LOCAL, m.mode)
        m.go(NavTabs.SOURCE)
        assertEquals(BrowseMode.UNIFIED, m.mode)
        m.pickMode(BrowseMode.YTM)
        m.go(NavTabs.SOURCE)
        m.go(NavTabs.SOURCE)
        assertEquals(BrowseMode.YTM, m.mode)
    }

    @Test fun unifiedSearchesEverywhereUntilAPlaceIsPicked() {
        val m = model(Fixtures("browse_mode_search"))
        assertEquals(SearchScope.SPOTIFY, m.search.scope(m.mode))
        m.pickMode(BrowseMode.UNIFIED)
        assertEquals(SearchScope.ALL, m.search.scope(m.mode))
        m.search.pick(SearchScope.YTM)
        assertTrue(m.search.scope(m.mode) == SearchScope.YTM)
    }

    /** 3.16.0 (UNIFIED_GAPS_PLAN 1, item 10): a place picked while the pages were one source's does not stay in 통합. */
    @Test fun unifiedStartsItsSearchesEverywhere() {
        val f = Fixtures("browse_mode_search_all")
        val m = model(f)
        m.search.pick(SearchScope.SPOTIFY)
        m.pickMode(BrowseMode.UNIFIED)
        assertEquals(SearchScope.ALL, m.search.scope(m.mode))
        assertEquals("nor after a new start", SearchScope.ALL, model(f).let { it.search.scope(it.mode) })
        m.search.pick(SearchScope.YTM)
        m.pickMode(BrowseMode.UNIFIED)
        assertEquals("one picked in 통합 stays there", SearchScope.YTM, m.search.scope(m.mode))
    }
}
