package com.oneuibook.siren.next.settings

import androidx.activity.compose.setContent
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.selftest.SelfTest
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
        assertEquals("no card twice", Tour.CARDS.size, Tour.CARDS.map { it.title }.toSet().size)
    }

    /** The three design cards after what the app does (3.15.0's guide), before the last two cards; the same three alone. */
    @Test fun theDesignCardsFollowWhatTheAppDoes() {
        val wide = Tour.CARDS.indexOfFirst { it.title == com.oneuibook.siren.next.R.string.tour_wide_t }
        assertEquals("the watch app beside the other devices", com.oneuibook.siren.next.R.string.tour_watch_t, Tour.CARDS[wide + 1].title)
        val picks = Tour.CARDS.subList(wide + 2, wide + 5)
        assertEquals(DesignPick.Kind.entries.toList(), picks.map { it.pick })
        assertEquals("nothing else to choose", 3, Tour.CARDS.count { it.pick != null })
        assertEquals(listOf(com.oneuibook.siren.next.R.string.tour_more_t, com.oneuibook.siren.next.R.string.tour_test_t), Tour.CARDS.takeLast(2).map { it.title })
        assertEquals(picks, Tour.DECOR.cards)
        assertEquals(Tour.CARDS, Tour.FULL.cards)
        assertFalse(Tour.DECOR.signIn)
        assertEquals("not bumped: those who saw it get the 새 기능 page", "tour_seen_v2", Tour.PREF_SEEN)
    }

    /**
     * 3.15.0 (user 12-23 "자가진단 안내도 함 넣어줘"): the self test's card opens the self test, and says in every language that
     * the result goes out on a tap and where to; nothing goes by itself until the person turns that on (user's card 17:09 KST).
     */
    @Test fun theSelfTestsCardOpensItAndSaysWhenItSends() {
        val card = Tour.FULL.cards.single { it.title == com.oneuibook.siren.next.R.string.tour_test_t }
        val f = Fixtures("tour_test"); val m = f.model
        assertFalse("a run sends nothing by itself", SelfTest.sendsByItself(f.prefs))
        f.prefs.edit().putBoolean(SelfTest.PREF_AUTO, true).commit()
        assertTrue("until it is turned on", SelfTest.sendsByItself(f.prefs))
        m.open(Route.Settings("tour"))
        card.button!!.open(m)
        assertEquals(listOf<Route>(Route.Settings("tour"), Route.Settings("selftest")), m.stack())
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        for (l in listOf("en", "ko", "ja")) {
            val c = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(l)) })
            val body = c.getString(card.body)
            for (s in listOf(c.getString(com.oneuibook.siren.next.R.string.selftest_run), c.getString(com.oneuibook.siren.next.R.string.selftest_send), "GitHub")) assertTrue("$l: $s", s in body)
        }
    }

    /**
     * 3.6.0 item 7: the 새 기능 page once after an update (the tour seen before, this version's page not); a first install
     * has the tour and this version's page as seen; its first card opens the design cards.
     */
    @Test fun theNewsPageShowsOnceAfterAnUpdate() {
        assertEquals("3.6", News.key("3.6.0"))
        assertEquals("3.6", News.key("3.6.0-b160"))
        assertEquals("3.10", News.key("3.10.2"))
        val f = Fixtures("news")
        assertFalse("never by itself in tests", News.shouldAutoShow(f.prefs, "3.6"))
        News.autoInTests = true
        try {
            assertFalse("a first install: the tour, not this", News.shouldAutoShow(f.prefs, "3.6"))
            Tour.markSeen(f.prefs)
            assertTrue("an update from before 3.6", News.shouldAutoShow(f.prefs, "3.6"))
            News.markSeen(f.prefs, "3.6")
            assertFalse(News.shouldAutoShow(f.prefs, "3.6"))
            assertTrue("the next version's page", News.shouldAutoShow(f.prefs, "3.7"))
            // (dates since 12-27: a January's cards come after a December's)
            for ((was, now) in listOf("3.15" to "26.1227", "26.1227" to "26.1231", "26.1231" to "27.0105", "27.0105" to "27.1001")) {
                News.markSeen(f.prefs, was); assertTrue("$now after $was", News.shouldAutoShow(f.prefs, now))
                News.markSeen(f.prefs, now); assertFalse("not $was after $now", News.shouldAutoShow(f.prefs, was))
            }
            // (the cards have a version of their own, not the app's: who has seen them is not shown them again by a
            // build without new ones)
            assertEquals("the cards' version", "26.1228", News.CURRENT)
            for (seen in listOf("3.6", "3.7", "3.8", "3.15", "26.1227")) { News.markSeen(f.prefs, seen); assertTrue("seen at $seen", News.shouldAutoShow(f.prefs)) }
            for (seen in listOf("26.1228", "26.1229", "27.0101")) { News.markSeen(f.prefs, seen); assertFalse("seen at $seen", News.shouldAutoShow(f.prefs)) }
            News.markSeen(f.prefs, "3.9")
            assertTrue("3.10 is after 3.9", News.shouldAutoShow(f.prefs, "3.10"))
        } finally { News.autoInTests = false }
        // (the looks first: the button below opens the player's)
        assertEquals(com.oneuibook.siren.next.R.string.news_look_t, News.DECK.cards.first().title)
        assertEquals("no card twice", News.DECK.cards.size, News.DECK.cards.map { it.title }.toSet().size)
        val m = f.model
        m.open(Route.Settings("news"))
        News.DECK.cards.first().button!!.open(m)
        assertEquals(listOf<Route>(Route.Settings("news"), Route.Settings("look_player")), m.stack())
        News.DECK.done(m)
        assertEquals(News.CURRENT, f.prefs.getString(News.PREF_SEEN, null))
    }

    /**
     * 3.15.0: the watch app's cards are there only in a build that has the watch app inside (a debug build has none); they open
     * Settings > 워치 and name its row as it is there.
     */
    @Test fun theWatchAppIsToldOfOnlyWhereItIsInside() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val title = mapOf(Tour.FULL to com.oneuibook.siren.next.R.string.tour_watch_t, News.DECK to com.oneuibook.siren.next.R.string.news_watch_t)
        for ((deck, t) in title) {
            assertFalse(deck.shown(app).any { it.watch || it.title == t })
            assertEquals("nothing else goes", deck.cards.size - 1, deck.shown(app).size)
        }
        Tour.watchInTests = true
        try {
            for ((deck, t) in title) {
                val card = deck.shown(app).single { it.watch }
                assertEquals(t, card.title)
                val m = Fixtures("tour_watch").model
                card.button!!.open(m)
                assertEquals(Route.Settings("watch"), m.stack().last())
            }
        } finally { Tour.watchInTests = false }
        for (l in listOf("en", "ko", "ja")) {
            val c = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(l)) })
            for (s in listOf(com.oneuibook.siren.next.R.string.watch_title, com.oneuibook.siren.next.R.string.watch_install)) assertTrue("$l: ${c.getString(s)}", c.getString(s) in c.getString(com.oneuibook.siren.next.R.string.tour_watch_b))
        }
    }

    /** 통합 모드 has a card of its own (UNIFIED_MODE_PLAN U8), which names the place to pick and the setting as they are called there. */
    @Test fun theUnifiedModesCardNamesWhereItIs() {
                val at = Tour.CARDS.indexOfFirst { it.title == com.oneuibook.siren.next.R.string.tour_unified_t }
        assertEquals("after finding music", com.oneuibook.siren.next.R.string.tour_find_t, Tour.CARDS[at - 1].title)
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        for (l in listOf("en", "ko", "ja")) {
            val c = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(l)) })
            for (s in listOf(com.oneuibook.siren.next.R.string.nav_source_all, com.oneuibook.siren.next.R.string.play_order)) assertTrue("$l: ${c.getString(s)}", c.getString(s) in c.getString(Tour.CARDS[at].body))
        }
    }

    /** 26.1228: what the news and the guide send the user to goes by the name it has there, in each language. */
    @Test fun theCardsNameTheSettingsAsTheyAre() {
        val r = com.oneuibook.siren.next.R.string::class.java
        fun id(name: String) = r.getField(name).getInt(null)
        val named = mapOf(
            "news_look_b" to "ground set_appearance cover_look cover_look_lp set_player_screen set_text",
            "news_home_b" to "home_mixes home_again set_content", "news_preview_b" to "preview_title nav_bar",
            "news_video_b" to "video_chip set_look_cover video_setting", "news_own_b" to "link_title give_title link_looks",
            "news_words_b" to "set_lyrics", "news_try_b" to "feedback_title sol_title wired_lossless sound_title handover_title set_account",
            // (26.1229.5: the sideways look's card names the foldable's switch and where it is)
            "news_wide_b" to "fold_column nav_bar",
            "tour_find_b" to "preview_title net_title", "tour_wide_b" to "link_title",
            "tour_more_b" to "ground set_appearance set_player_screen set_text set_content my_motion set_widget tour_title")
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        for (l in listOf("en", "ko", "ja")) {
            val c = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(l)) })
            for ((card, names) in named) for (n in names.split(' ')) assertTrue("$l $card: ${c.getString(id(n))}", c.getString(id(n)) in c.getString(id(card)))
        }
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

    /** 3.16.0 (UNIFIED_GAPS_PLAN 1, item 9): in 통합 the page says so, and no one service is the main one. */
    @Test fun theMainOfUnifiedIsEverySource() {
        // (what an earlier test's screen left waiting would keep the second name off the screen: CI run 191)
        com.oneuibook.siren.next.ui.Frames.fresh(); com.oneuibook.siren.next.ui.Frames.pace()
        val f = Fixtures("acc_unified")
        val m = f.model
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        var name = ""
        val act = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
        act.setContent { name = Accounts.mainName(m) }
        com.oneuibook.siren.next.ui.Frames.run(64)
        assertEquals("Spotify", name)
        m.pickMode(com.oneuibook.siren.next.browse.BrowseMode.UNIFIED)
        act.setContent { name = Accounts.mainName(m) }
        com.oneuibook.siren.next.ui.Frames.run(64)
        assertEquals(app.getString(com.oneuibook.siren.next.R.string.nav_source_all), name)
        // (a service picked there leaves 통합 for it)
        Accounts.choose(m, Source.YTM)
        assertFalse(m.unified)
        assertEquals(Source.YTM, Accounts.main(m))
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
