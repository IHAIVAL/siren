package com.oneuibook.siren.next.settings

import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P1: the app tour (old TourTest): first launch only, sideways swipes, the end leads into the setup guide without a Client ID. */
@RunWith(RobolectricTestRunner::class)
class TourTest {
    @Test fun opensOnTheFirstLaunchOnly() {
        val f = Fixtures("tour")
        assertFalse("never by itself in tests", Tour.shouldAutoShow(f.prefs))
        Tour.autoInTests = true
        try {
            assertTrue(Tour.shouldAutoShow(f.prefs))
            Tour.markSeen(f.prefs)
            assertFalse(Tour.shouldAutoShow(f.prefs))
        } finally { Tour.autoInTests = false }
        assertEquals(Tour.TITLES.size, Tour.BODIES.size)
        assertEquals(Tour.TITLES.size, Tour.ICONS.size)
    }

    @Test fun aSidewaysSwipeTurnsThePage() {
        assertEquals("left: next", 1, Tour.turn(-60f, 10f))
        assertEquals("right: back", -1, Tour.turn(60f, -10f))
        assertEquals("too short", 0, Tour.turn(-40f, 0f))
        assertEquals("mostly up and down", 0, Tour.turn(-60f, 50f))
    }

    @Test fun theEndLeadsIntoTheGuideWithoutAClientId() {
        val f = Fixtures("tour_end")
        val m = f.model   // (no sign-in on this model: no Client ID)
        m.open(Route.Settings("tour"))
        Tour.finish(m)
        assertEquals(listOf<Route>(Route.Settings("guide")), m.stack())
        assertTrue(f.prefs.getBoolean(Tour.PREF_SEEN, false))
    }

    // (2.8.0, user 12-12: pick the main service; with Spotify, 폴백 모드 then YouTube Music's sign-in; with YouTube Music,
    // its sign-in straight away; YouTube Music main needs no Spotify guide at the end)
    @Test fun theSignInStepsFollowTheMainService() {
        assertEquals(listOf(Tour.Step.MAIN, Tour.Step.FALLBACK, Tour.Step.YTM), Tour.steps(Source.SPOTIFY))
        assertEquals(listOf(Tour.Step.MAIN, Tour.Step.YTM), Tour.steps(Source.YTM))
        val f = Fixtures("tour_ytm")
        val m = f.model
        Accounts.choose(m, Source.YTM)
        m.open(Route.Settings("tour"))
        Tour.finish(m)
        assertEquals(emptyList<Route>(), m.stack())
    }

    @Test fun theMainServiceIsTheLastStreamingOneWhileThisDevicesMusicIsShown() {
        val f = Fixtures("acc_main")
        val m = f.model
        Accounts.choose(m, Source.YTM)
        m.pickSource(Source.LOCAL)
        assertEquals(Source.YTM, Accounts.main(m))
        Accounts.choose(m, Source.SPOTIFY)
        assertEquals(Source.SPOTIFY, m.source)
        assertEquals(Source.SPOTIFY, Accounts.main(m))
    }

    /**
     * User 12-13 ("그럼 지금 사이렌 구현은 유튜브 무직 로그인이 필수가 아니야?", then "ㅇㅇ" to making it so): 폴백 모드 needs
     * YouTube Music's sign-in. Switched on signed out it asks for the sign-in and stays off until then; signing out
     * later stops it and says so.
     */
    @Test fun fallbackModeNeedsYouTubeMusicsSignIn() {
        val f = Fixtures("fallback_sign_in")
        val fb = com.oneuibook.siren.next.ytm.YtmFallback
        val auth = com.oneuibook.siren.next.ytm.YtmAuth
        var said = 0
        val before = fb.onStopped
        fb.onStopped = { said++ }
        try {
            auth.init(f.prefs)
            assertFalse(auth.signedIn)
            // (never touched: the switch is as it was left, on; signed out it does not work)
            assertTrue(fb.chosen(f.prefs))
            assertFalse(fb.on(f.prefs))
            // (turned on signed out: the sign-in has to come first, and it is still off)
            assertTrue("the sign-in is asked for", fb.turn(f.prefs, true))
            assertFalse(fb.on(f.prefs))
            // (signed in: on by itself)
            assertTrue(auth.save("SID=a; SAPISID=b"))
            assertTrue(fb.on(f.prefs))
            assertFalse("signed in: nothing more to ask", fb.turn(f.prefs, true))
            // (signed out later: stopped, and said once)
            auth.signOut()
            assertFalse(fb.on(f.prefs))
            assertEquals(1, said)
            auth.signOut()
            assertEquals("already signed out: nothing to say", 1, said)
            // (switched off: a sign-out has nothing to stop)
            assertTrue(auth.save("SID=a; SAPISID=b"))
            assertFalse(fb.turn(f.prefs, false))
            assertFalse(fb.on(f.prefs))
            auth.signOut()
            assertEquals(1, said)
        } finally { auth.signOut(); fb.onStopped = before }
    }
}
