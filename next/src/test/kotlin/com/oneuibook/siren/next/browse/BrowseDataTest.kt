package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** N9: reading Spotify's lists, the browse cache, the recent places, the liked ✓. */
@RunWith(RobolectricTestRunner::class)
class BrowseDataTest {
    @Test fun playlistEntriesAreReadUnderItemAndTrack() {
        val t = Fixtures.track("t1", "A", "B")
        val l = Items.of(JSONArray().put(JSONObject().put("item", t)).put(JSONObject().put("track", Fixtures.track("t2", "C", "D"))))
        assertEquals(listOf("t1", "t2"), l.map { it.id })
        assertEquals("B", l[0].subtitle)
        assertEquals("spotify:album:al_t1", l[0].albumUri)
    }

    /**
     * 2.8.2 (user 12-13 "그럼 재생 안되는 곡좀 미리 표기해주라니까"): a song its list says can't play for this account
     * ("is_playable": false, from the web player's playability or the Web API) keeps that; a row that doesn't say is null.
     */
    @Test fun aSongsRowKeepsWhetherItsListSaysItCanPlay() {
        val no = Items.item(Fixtures.track("np1", "il vento d'oro", "Yugo Kanno").put("is_playable", false))
        assertEquals(false, no?.playable)
        assertEquals(true, Items.item(Fixtures.track("np2", "A", "B").put("is_playable", true))?.playable)
        assertEquals(null, Items.item(Fixtures.track("np3", "A", "B"))?.playable)
        assertEquals(true, com.oneuibook.siren.next.ytm.YtmFallback.unplayable("spotify:track:np1"))
    }

    @Test fun savedAlbumsUnwrapAndPlaylistTotalsReadItems() {
        val l = Items.of(JSONArray().put(JSONObject().put("album", Fixtures.album("b1", "X", "Y"))))
        assertEquals("album", l[0].type)
        assertEquals(12, l[0].count)
        assertEquals(24, Items.item(Fixtures.playlist("p1", "P"))!!.count)
    }

    @Test fun distinctByNameDropsTheSameRecordReleasedTwice() {
        val a = Items.item(Fixtures.album("a", "Love", "IVE"))!!
        val b = Items.item(Fixtures.album("b", "LOVE", "IVE"))!!
        assertEquals(listOf("a"), Items.distinctByName(listOf(a, b, a)).map { it.id })
    }

    @Test fun keptAnswerIsUsedWhileFreshAndWhenSpotifyFails() {
        val f = Fixtures("cache1")
        var n = 0
        f.answers["/me/playlists?limit=50"] = { n++; if (n == 1) HttpResponse(200, Fixtures.page(Fixtures.playlist("p1", "A"))) else HttpResponse(429, "{}", mapOf("Retry-After" to "60")) }
        assertEquals(1, f.spotify.page("/me/playlists?limit=50").length())
        f.spotify.page("/me/playlists?limit=50")
        assertEquals("fresh answer: not asked again", 1, n)
        f.clock += SpotifyBrowse.freshMs("/me/playlists?limit=50") + 60_000L
        assertEquals("rate limited: the kept answer", 1, f.spotify.page("/me/playlists?limit=50").length())
        assertEquals(2, n)
    }

    /**
     * 12-25, the home's test in the build now and then counted one request too many: a page looks at what is kept, finds it
     * old, and before it asks another page's question for the same thing is answered. That answer is there: not sent again.
     */
    @Test fun anAnswerThatCameWhileAnotherPageLookedIsNotAskedForAgain() {
        val f = Fixtures("cache_two")
        val path = "/me/playlists?limit=50"
        f.ok(path, Fixtures.page(Fixtures.playlist("p1", "A")))
        val looked = java.util.concurrent.CountDownLatch(1); val answered = java.util.concurrent.CountDownLatch(1)
        val held = java.util.concurrent.atomic.AtomicBoolean(true)
        // (the second page stands still at its first look at the clock: how old is what is kept)
        val s = SpotifyBrowse(f.api, f.dir) {
            val now = f.clock
            if (Thread.currentThread().name == "second" && held.compareAndSet(true, false)) { looked.countDown(); answered.await(20, java.util.concurrent.TimeUnit.SECONDS) }
            now
        }
        s.get(path)
        f.clock += SpotifyBrowse.freshMs(path) + 60_000L
        f.sent.clear()
        val second = kotlin.concurrent.thread(name = "second") { s.get(path) }
        assertTrue(looked.await(20, java.util.concurrent.TimeUnit.SECONDS))
        s.get(path); answered.countDown(); second.join(20_000)
        assertEquals(listOf("GET $path"), f.sent.toList())
    }

    @Test fun savedOnlyNeverTouchesTheNetwork() {
        val f = Fixtures("cache2")
        f.ok("/me/albums?limit=50", Fixtures.saved(Fixtures.album("b1", "X", "Y"), key = "album"))
        assertTrue(runCatching { f.spotify.fromSaved { f.spotify.get("/me/albums?limit=50") } }.isFailure)
        assertTrue(f.sent.isEmpty())
        f.spotify.get("/me/albums?limit=50")
        assertEquals(1, f.spotify.fromSaved { f.spotify.page("/me/albums?limit=50") }.length())
        assertEquals(1, f.sent.size)
    }

    /**
     * Found with docs/ALBUM_STUTTER_PLAN.md S3 (user 12-24, 100–454 ms of nothing as an album closes): the recent row reads
     * from memory while home is composed, and within that looks names up in the kept lists; after the first of these it
     * was asking Spotify, on the main thread.
     */
    @Test fun aReadingWithinAReadingDoesNotEndIt() {
        val f = Fixtures("cache2b")
        val seen = listOf(SeenPlace("spotify:playlist:p8", "Mix 8", "https://i.scdn.co/image/p8"), SeenPlace("spotify:playlist:p9", "Mix 9", "https://i.scdn.co/image/p9"))
        fun recent() = HomeRows.recentPlaces(f.spotify, JSONArray(), seen, 8, "Liked").map { it.title }
        f.sent.clear()
        assertEquals(listOf("Mix 8", "Mix 9"), f.spotify.fromMemory { recent() })
        assertEquals(listOf("Mix 8", "Mix 9"), f.spotify.fromSaved { recent() })
        assertEquals("asked while only what is kept was to be read", emptyList<String>(), f.sent)
        recent()
        assertTrue("and asked again after it", f.sent.any { "p8" in it } && f.sent.any { "p9" in it })
    }

    @Test fun keptAnswersSurviveARestart() {
        val f = Fixtures("cache3")
        f.ok("/albums/x", Fixtures.album("x", "X", "Y").toString())
        f.spotify.get("/albums/x")
        val again = com.oneuibook.siren.next.spotify.SpotifyBrowse(f.api, f.dir) { f.clock + 3 * 24 * 3600_000L }
        again.get("/albums/x")
        assertEquals("an album is kept a week", 1, f.sent.size)
    }

    @Test fun aDropOutlivesARestart() {
        val f = Fixtures("cache5")
        f.ok("/albums/x", Fixtures.album("x", "X", "Y").toString())
        f.spotify.get("/albums/x")
        f.clock += 1000
        // a fresh process that never read /albums/x still must not draw it from disk after a pull to refresh
        com.oneuibook.siren.next.spotify.SpotifyBrowse(f.api, f.dir) { f.clock }.forget("/")
        val again = com.oneuibook.siren.next.spotify.SpotifyBrowse(f.api, f.dir) { f.clock + 1000 }
        assertEquals(null, again.saved("/albums/x"))
        again.get("/albums/x")
        assertEquals(2, f.sent.size)
    }

    @Test fun pullToRefreshKeepsWhatWasKeptWhileSpotifyAsksToWait() {
        val f = Fixtures("cache6")
        f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("p1", "A")))
        f.spotify.get("/me/playlists?limit=50")
        f.answers["/me/playlists?limit=50"] = { HttpResponse(429, "{}", mapOf("Retry-After" to "60")) }
        f.clock += SpotifyBrowse.freshMs("/me/playlists?limit=50") + 60_000L
        f.spotify.get("/me/playlists?limit=50")
        val r = f.model.refresh
        f.model.pullRefresh()
        assertEquals(r + 1, f.model.refresh)
        assertTrue(f.spotify.saved("/me/playlists?limit=50") != null)
    }

    /**
     * 0.0.14 b63 ("spotify 계정에 있는 좋아요랑 플리 가져오기는 해야할거아니야", "Your Top Songs 2026" empty): my own lists
     * came from the web player first and its empty answers were kept for hours. Now the developer API first; the web
     * player only when it asks to wait, and an empty web list is no answer (nothing kept, the error stands).
     */
    /** b63 self test: "Your Top Songs 2026", refused by the developer API, is said to be unreadable, never an empty list. */
    @Test fun spotifysOwnRefusedPlaylistIsSaidUnreadable() {
        val f = Fixtures("cache10")
        val e = runCatching { DetailLoad.playlist(f.spotify, BrowseItem("playlist", "37i9dQZF1E8M8Sru8zCiPq", "spotify:playlist:37i9dQZF1E8M8Sru8zCiPq", "Your Top Songs 2026")) }
            .exceptionOrNull() as? com.oneuibook.siren.next.spotify.ApiError
        assertEquals("not_own_playlist", e?.reason)
    }

    @Test fun myListsAskTheApiFirstAndAnEmptyWebListIsNoAnswer() {
        val f = Fixtures("cache9")
        val asked = ArrayList<String>()
        val hollow = JSONObject().put("items", JSONArray()).put("total", 120)
        f.spotify.web = object : com.oneuibook.siren.next.spotify.WebCatalog {
            override fun handles(path: String) = true
            override fun usable() = true
            override fun ask(path: String, quick: Boolean): JSONObject? { asked += path; return hollow }
            override fun radio(seedUri: String): String? = null
        }
        f.ok("/me/tracks?limit=50", Fixtures.page(JSONObject().put("track", Fixtures.track("t1", "S", "A"))))
        assertEquals("the developer API's answer", 1, f.spotify.page("/me/tracks?limit=50").length())
        assertTrue("the web player not asked first: $asked", asked.isEmpty())
        // the API asks to wait: the web player's empty list is not taken, nothing kept
        f.answers["/me/playlists?limit=50"] = { HttpResponse(429, "{}", mapOf("Retry-After" to "60")) }
        assertTrue(runCatching { f.spotify.get("/me/playlists?limit=50") }.isFailure)
        assertEquals(1, asked.size)
        assertEquals(null, f.spotify.saved("/me/playlists?limit=50"))
        assertEquals(1, f.spotify.webEmpty)
        // a catalog answer still comes from the web player first
        val album = JSONObject(Fixtures.album("x", "X", "Y").toString())
        f.spotify.web = object : com.oneuibook.siren.next.spotify.WebCatalog {
            override fun handles(path: String) = true
            override fun usable() = true
            override fun ask(path: String, quick: Boolean): JSONObject? { asked += path; return album }
            override fun radio(seedUri: String): String? = null
        }
        val sent = f.sent.size
        f.spotify.get("/albums/x")
        assertEquals("the catalog from the web player", sent, f.sent.size)
    }

    /**
     * Fable 0.0.13 b62 analysis, fix 2 (the recording: every pull turned rows 1–8 into grey cards until they loaded
     * again): a page's first draw after a pull uses the answers it had, the fresh ones replace them; and a second pull
     * while the first one's lists still load asks nothing again.
     */
    @Test fun aPullKeepsTheRowsItHadAndASecondPullWaitsForTheFirst() {
        val f = Fixtures("cache8")
        f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("p1", "A")))
        f.spotify.get("/me/playlists?limit=50")
        assertFalse("nothing pulled yet", f.model.refreshBusy())
        f.model.pullRefresh()
        assertEquals("dropped: asked again before it is used", null, f.spotify.saved("/me/playlists?limit=50"))
        assertEquals("but drawn first from what was there", 1, f.spotify.fromSaved { f.spotify.page("/me/playlists?limit=50") }.length())
        assertTrue("just pulled", f.model.refreshBusy())
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(2))
        assertFalse("nothing loading: a pull may go", f.model.refreshBusy())
        f.spotify.pageLoads.incrementAndGet()
        assertTrue("the rows still load: a pull springs back", f.model.refreshBusy())
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(BrowseModel.REFRESH_BUSY_MS))
        assertFalse("a list that hangs does not hold pulls off for good", f.model.refreshBusy())
        f.spotify.pageLoads.decrementAndGet()
    }

    /**
     * 0.0.12 feedback B/D/D+ (home's 좋아요 and 내 플레이리스트 rows grey cards only, a playlist list "불러오지 못했어요"):
     * a liked song or a playlist change dropped the kept answers from disk, so while Spotify asked to wait there was
     * nothing to show. Dropped answers are asked again first, but stay to fall back on; signing out erases them.
     */
    @Test fun aDroppedAnswerIsStillThereWhileSpotifyAsksToWait() {
        val f = Fixtures("cache7")
        f.ok("/me/tracks?limit=50", Fixtures.page(JSONObject().put("track", Fixtures.track("t1", "S", "A"))))
        f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("p1", "A")))
        f.spotify.get("/me/tracks?limit=50"); f.spotify.get("/me/playlists?limit=50")
        // a like and a playlist change drop both lists
        f.ok("PUT /me/library", "{}")
        f.spotify.change("PUT", "/me/library")
        f.spotify.forget("/me/playlists", "/playlists/")
        f.answers["/me/tracks?limit=50"] = { HttpResponse(429, "{}", mapOf("Retry-After" to "600")) }
        f.answers["/me/playlists?limit=50"] = { HttpResponse(429, "{}", mapOf("Retry-After" to "600")) }
        val before = f.sent.size
        assertEquals("the liked row still has its songs", 1, f.spotify.page("/me/tracks?limit=50").length())
        assertEquals("my playlists still listed", "A", f.spotify.page("/me/playlists?limit=50").getJSONObject(0).optString("name"))
        assertTrue("asked again first", f.sent.size > before)
        // signing out: nothing left to fall back on
        f.spotify.erase("/")
        assertEquals(null, f.spotify.lastKept("/me/tracks?limit=50"))
        assertEquals(null, f.spotify.lastKept("/me/playlists?limit=50"))
    }

    /** API diet A2: one list asked at different sizes is asked once (its largest page), each caller gets its size. */
    @Test fun oneListOneAddress() {
        val f = Fixtures("canon")
        val ts = (1..30).map { Fixtures.track("t$it", "S$it", "A") }
        f.ok("/me/top/tracks?limit=50&time_range=short_term", Fixtures.page(*ts.toTypedArray()))
        assertEquals(20, f.spotify.page("/me/top/tracks?limit=20&time_range=short_term").length())
        assertEquals(30, f.spotify.page("/me/top/tracks?limit=50&time_range=short_term").length())
        assertEquals(listOf("GET /me/top/tracks?limit=50&time_range=short_term"), f.sent)
        assertEquals("/artists/x/albums?include_groups=album,single&limit=10", SpotifyBrowse.canonical("/artists/x/albums?include_groups=album,single&limit=3"))
        assertEquals("/playlists/p1", SpotifyBrowse.canonical("/playlists/p1?fields=id,uri,name"))
        assertEquals("a search is its own", "/search?type=track&limit=10&q=a", SpotifyBrowse.canonical("/search?type=track&limit=10&q=a"))
        f.ok("/me/following?type=artist&limit=50", JSONObject().put("artists", JSONObject(Fixtures.page(Fixtures.artist("a", "A"), Fixtures.artist("b", "B")))).toString())
        assertEquals(1, f.spotify.page("/me/following?type=artist&limit=1", "artists").length())
    }

    /** API diet A9, API_MIN_PLAN C5: the 4-week top lists are used a day, the 6-month and all-time ones and the profile 7 days. */
    @Test fun topListsAreKeptADayOrAWeek() {
        assertEquals(24 * 3600_000L, SpotifyBrowse.freshMs("/me/top/artists?limit=50&time_range=short_term"))
        assertEquals(7 * 24 * 3600_000L, SpotifyBrowse.freshMs("/me/top/artists?limit=50&time_range=medium_term"))
        assertEquals(7 * 24 * 3600_000L, SpotifyBrowse.freshMs("/me/top/tracks?limit=50&time_range=long_term"))
        assertEquals("no range is 6 months", 7 * 24 * 3600_000L, SpotifyBrowse.freshMs("/me/top/tracks?limit=50"))
        assertEquals(7 * 24 * 3600_000L, SpotifyBrowse.freshMs("/me"))
        assertTrue("kept past its freshness", SpotifyBrowse.keepMs("/me/top/tracks?limit=50") > SpotifyBrowse.freshMs("/me/top/tracks?limit=50"))
    }

    /**
     * API diet A12: a playlist past its 30 minutes is not asked again while my playlists list the same snapshot_id (my
     * playlists asked again after their 6 h, C4).
     */
    @Test fun aPlaylistIsAskedAgainOnlyWhenItsSnapshotChanged() {
        val f = Fixtures("snap")
        fun mine(snap: String) = Fixtures.page(Fixtures.playlist("p1", "A").put("snapshot_id", snap))
        f.ok("/me/playlists?limit=50", mine("s1"))
        f.ok("/playlists/p1", Fixtures.playlist("p1", "A").put("snapshot_id", "s1").toString())
        f.ok("/playlists/p1/items?limit=50", Fixtures.page(JSONObject().put("item", Fixtures.track("t1", "S", "A"))))
        f.spotify.get(SpotifyBrowse.MY_PLAYLISTS); f.spotify.get("/playlists/p1"); f.spotify.page("/playlists/p1/items?limit=50")
        assertEquals(3, f.sent.size)
        f.clock += SpotifyBrowse.freshMs(SpotifyBrowse.MY_PLAYLISTS) + 60_000L
        f.spotify.get(SpotifyBrowse.MY_PLAYLISTS)
        f.spotify.get("/playlists/p1"); f.spotify.page("/playlists/p1/items?limit=50")
        assertEquals("only my playlists asked again", 4, f.sent.size)
        f.clock += SpotifyBrowse.freshMs(SpotifyBrowse.MY_PLAYLISTS) + 60_000L
        f.ok("/me/playlists?limit=50", mine("s2"))
        f.spotify.get(SpotifyBrowse.MY_PLAYLISTS)
        f.spotify.get("/playlists/p1"); f.spotify.page("/playlists/p1/items?limit=50")
        assertEquals("changed: both asked again", 7, f.sent.size)
    }

    /** API diet A5: pull to refresh drops my own lists only; an album kept a week stays. */
    @Test fun pullToRefreshDropsOnlyMyLists() {
        val f = Fixtures("pull")
        f.ok("/albums/x", Fixtures.album("x", "X", "Y").toString())
        f.ok("/me/albums?limit=50", Fixtures.saved(Fixtures.album("b1", "X", "Y"), key = "album"))
        f.spotify.get("/albums/x"); f.spotify.get("/me/albums?limit=50")
        f.model.pullRefresh()
        f.spotify.get("/albums/x"); f.spotify.get("/me/albums?limit=50")
        assertEquals(listOf("GET /albums/x", "GET /me/albums?limit=50", "GET /me/albums?limit=50"), f.sent)
    }

    @Test fun queueStandInIsTheRestOfTheAlbumOrPlaylist() {
        val f = Fixtures("ctxq")
        f.library()
        assertEquals(listOf("t3", "t4"), ContextQueue.after(f.spotify, "spotify:album:al_t1", "t2")!!.map { it.id })
        assertEquals("by title when the id differs (relinked song)", listOf("t4"), ContextQueue.after(f.spotify, "spotify:album:al_t1", "x", "アイドル")!!.map { it.id })
        assertEquals(null, ContextQueue.after(f.spotify, "spotify:album:al_t1", "t4"))
        assertEquals(null, ContextQueue.after(f.spotify, "spotify:user:me:collection", "t1"))
    }

    @Test fun chosenSourceIsKeptAndOnlySpotifyHasAProfileYet() {
        val f = Fixtures("src")
        assertEquals(com.oneuibook.siren.next.state.Source.SPOTIFY, f.model.source)
        f.model.pickSource(com.oneuibook.siren.next.state.Source.YTM)
        val again = BrowseModel(f.spotify, f.prefs, { true }, f.now)
        assertEquals(com.oneuibook.siren.next.state.Source.YTM, again.source)
        assertEquals(null, again.profileFor(com.oneuibook.siren.next.state.Source.YTM))
        assertEquals(listOf("local", "spotify", "ytm"), again.sources.map { it.prefix })
    }

    /** Apple Music playback removed (user 12-12): its source kept from before opens Spotify; its places drop from 최근 재생. */
    @Test fun appleMusicKeptFromBeforeIsLeftOut() {
        val f = Fixtures("src-apple")
        f.prefs.edit().putString("source", "apple")
            .putString("home_seen", "[[\"apple:album:1440\",\"A\",\"\"],[\"spotify:album:al_t1\",\"B\",\"\"],[\"apple:playlist:pl.x\",\"C\",\"\"]]").apply()
        val again = BrowseModel(f.spotify, f.prefs, { true }, f.now)
        assertEquals(com.oneuibook.siren.next.state.Source.SPOTIFY, again.source)
        assertEquals(listOf("spotify:album:al_t1"), again.seen().map { it.uri })
        assertEquals(null, com.oneuibook.siren.next.state.Source.ofPrefix("apple"))
        assertTrue(runCatching { com.oneuibook.siren.next.state.TrackId("apple:songs:1") }.isFailure)
    }

    @Test fun wrappedSeasonIsDecemberAndTheFirstWeekOfJanuary() {
        fun day(y: Int, m: Int, d: Int) = java.util.Calendar.getInstance().apply { set(y, m, d) }
        assertTrue(Wrapped.inSeason(day(2026, java.util.Calendar.DECEMBER, 1)))
        assertTrue(Wrapped.inSeason(day(2027, java.util.Calendar.JANUARY, 7)))
        assertFalse(Wrapped.inSeason(day(2027, java.util.Calendar.JANUARY, 8)))
        assertFalse(Wrapped.inSeason(day(2026, java.util.Calendar.NOVEMBER, 30)))
        assertEquals(2026, Wrapped.year(day(2027, java.util.Calendar.JANUARY, 3)))
    }

    /**
     * API_MIN_PLAN C3 (was "a like drops the kept liked songs"): a like puts the song at the top of the kept liked list
     * (the song's own answer taken from what is kept), an unlike takes it out; neither the liked songs nor the saved
     * albums are read again. A song with no kept answer: the first page is asked again.
     */
    @Test fun aLikePutsItselfInTheKeptLikedSongs() {
        val f = Fixtures("cache4")
        f.ok("/me/tracks?limit=50", JSONObject(Fixtures.saved(Fixtures.track("t1", "A", "B"))).put("total", 1).toString())
        f.ok("/me/albums?limit=50", Fixtures.saved(Fixtures.album("b1", "One", "X"), key = "album"))
        f.ok("/albums/al9", Fixtures.album("al9", "Nine", "C").put("tracks", JSONObject(Fixtures.page(Fixtures.track("t9", "Nine", "C")))).toString())
        f.ok("PUT /me/library?uris=spotify%3Atrack%3At9", "{}")
        f.ok("DELETE /me/library?uris=spotify%3Atrack%3At1", "{}")
        f.ok("PUT /me/library?uris=spotify%3Atrack%3Ax0", "{}")
        f.spotify.get("/me/tracks?limit=50")
        f.spotify.get("/me/albums?limit=50")
        f.spotify.get("/albums/al9")
        f.model.liked.set("t9", true)
        assertTrue(f.model.liked.isLiked("t9"))
        val l = f.spotify.get("/me/tracks?limit=20").getJSONArray("items")
        assertEquals("t9", l.getJSONObject(0).getJSONObject("track").getString("id"))
        assertEquals(2, f.spotify.get("/me/tracks?limit=50").getInt("total"))
        f.model.liked.set("t1", false)
        assertEquals(listOf("t9"), (0 until f.spotify.get("/me/tracks?limit=50").getJSONArray("items").length())
            .map { f.spotify.get("/me/tracks?limit=50").getJSONArray("items").getJSONObject(it).getJSONObject("track").getString("id") })
        f.spotify.get("/me/albums?limit=50")
        assertEquals("not read again", 1, f.sent.count { it == "GET /me/tracks?limit=50" })
        assertEquals(1, f.sent.count { it == "GET /me/albums?limit=50" })
        // a song nothing kept knows: the first page is asked again
        f.model.liked.set("x0", true)
        f.spotify.get("/me/tracks?limit=50")
        assertEquals(2, f.sent.count { it == "GET /me/tracks?limit=50" })
    }

    /** A like made while the whole list is being read (its first time takes a minute and more) is not undone by that list. */
    @Test fun aLikeMadeWhileTheListIsReadStays() {
        val f = Fixtures("like_meanwhile")
        for (w in listOf("PUT" to "new", "DELETE" to "old")) f.ok("${w.first} /me/library?uris=spotify%3Atrack%3A${w.second}", "{}")
        var once = true
        f.answers["/me/tracks?limit=50"] = {
            // (Spotify has made its page; the finger is faster than the page)
            if (once) { once = false; f.model.liked.set("new", true); f.model.liked.set("old", false) }
            com.oneuibook.siren.next.spotify.HttpResponse(200, Fixtures.saved(Fixtures.track("old", "Old", "X"), Fixtures.track("t1", "One", "X")))
        }
        f.model.liked.check(listOf("t1"))
        assertTrue("the list was read", f.model.liked.isLiked("t1") && f.model.liked.whole.value)
        assertTrue("liked meanwhile", f.model.liked.isLiked("new"))
        assertFalse("taken back meanwhile", f.model.liked.isLiked("old"))
    }

    /** An album saved on its page is saved wherever else it is asked about, and is in the library's list. */
    @Test fun anAlbumSavedOnItsPageIsSavedEverywhere() {
        val f = Fixtures("save2")
        val a = Fixtures.album("b9", "Nine", "C")
        f.ok(SavedLists.ALBUMS, Fixtures.saved(Fixtures.album("b1", "One", "X"), key = "album"))
        f.ok("/albums/b9", a.toString())
        for (w in listOf("PUT", "DELETE")) f.ok("$w /me/library?uris=spotify%3Aalbum%3Ab9", "{}")
        assertFalse(SavedLists.albumSaved(f.spotify, "b9"))
        f.spotify.get("/albums/b9")
        // (Spotify's own list has it from then on, for the page that asks again)
        f.ok(SavedLists.ALBUMS, Fixtures.saved(a, Fixtures.album("b1", "One", "X"), key = "album"))
        f.spotify.change("PUT", "/me/library?uris=spotify%3Aalbum%3Ab9")
        assertTrue(SavedLists.albumSaved(f.spotify, "b9"))
        f.ok(SavedLists.ALBUMS, Fixtures.saved(Fixtures.album("b1", "One", "X"), key = "album"))
        f.spotify.change("DELETE", "/me/library?uris=spotify%3Aalbum%3Ab9")
        assertFalse(SavedLists.albumSaved(f.spotify, "b9"))
    }

    @Test fun refusedLikeIsPutBack() {
        val f = Fixtures("like2")
        f.model.liked.set("t9", true)
        assertFalse(f.model.liked.isLiked("t9"))
    }

    /** The liked list's page [offset] of [all] (Spotify's shape, with its total and next). */
    private fun likedPage(all: List<String>, offset: Int): String {
        val items = org.json.JSONArray()
        all.drop(offset).take(50).forEach { items.put(JSONObject().put("track", Fixtures.track(it, "Song $it", "A"))) }
        val next = if (offset + 50 < all.size) "https://api.spotify.com/v1/me/tracks?offset=${offset + 50}&limit=50" else null
        return JSONObject().put("items", items).put("total", all.size).put("next", next ?: JSONObject.NULL).toString()
    }

    /**
     * API_MIN_PLAN C1 (was A3, "asked once per song"): the ✓ comes from the liked list itself; no song is asked about
     * (`/contains`), however many lists and songs are shown.
     */
    @Test fun likedTicksComeFromTheLikedListNotAskedPerSong() {
        val f = Fixtures("like3")
        f.library()
        f.ok(LikedSongs.FIRST, likedPage(listOf("t1", "t3", "t6"), 0))
        val ids = listOf("t1", "t2", "t3", "t4", "t5", "t6")
        f.model.liked.check(ids)
        f.model.liked.check(listOf("t7", "t8"))
        f.model.liked.check(ids)
        assertEquals(setOf("t1", "t3", "t6"), f.model.liked.ids.value)
        assertEquals(0, f.sent.count { it.contains("/contains") })
        assertEquals(1, f.sent.count { it.startsWith("GET /me/tracks") })
    }

    /**
     * C1: the whole list is read at most once a day, kept across restarts; a day later only its first page when the count
     * and the newest song are the same; all of it again when they changed (a song unliked elsewhere goes).
     */
    @Test fun theLikedListIsReadOnceADayAndWholeOnlyWhenItChanged() {
        val f = Fixtures("like4")
        val all = (1..120).map { "s$it" }
        for (o in listOf(0, 50, 100)) f.ok(if (o == 0) LikedSongs.FIRST else "/me/tracks?limit=50&offset=$o", likedPage(all, o))
        // (2.0.0 item 9, F3: the list kept in a file across restarts, as the app's; the pages paced, the waits recorded)
        val file = java.io.File(f.dir, "liked_list.json")
        val slept = ArrayList<Long>()
        LikedSongs(f.spotify, f.now, f.prefs, file, sleep = { slept += it }) { f.clock }.check(listOf("s1"))
        assertEquals("three pages", 3, f.sent.count { it.startsWith("GET /me/tracks") })
        assertEquals("no web player: the developer API's pages 30 s apart", 2, slept.count { it == com.oneuibook.siren.next.spotify.LikedList.DEV_GAP_MS })
        val again = LikedSongs(f.spotify, f.now, f.prefs, file, sleep = { slept += it }) { f.clock + 3_600_000L }
        assertEquals("kept across a restart", all.toSet(), again.ids.value)
        again.check(listOf("s200"))
        assertEquals("within the day: nothing asked", 3, f.sent.count { it.startsWith("GET /me/tracks") })
        f.clock += LikedSongs.LIST_MS + 1
        val nextDay = LikedSongs(f.spotify, f.now, f.prefs, file, sleep = { slept += it }) { f.clock }
        nextDay.check(listOf("s1"))
        assertEquals("the same count and newest song: the first page only", 4, f.sent.count { it.startsWith("GET /me/tracks") })
        f.clock += LikedSongs.LIST_MS + 1
        val fewer = all - "s70"
        for (o in listOf(0, 50, 100)) f.ok(if (o == 0) LikedSongs.FIRST else "/me/tracks?limit=50&offset=$o", likedPage(fewer, o))
        val changed = LikedSongs(f.spotify, f.now, f.prefs, file, sleep = { slept += it }) { f.clock }
        changed.check(listOf("s1"))
        assertEquals(7, f.sent.count { it.startsWith("GET /me/tracks") })
        assertFalse("unliked elsewhere: gone", changed.isLiked("s70"))
        assertTrue(changed.isLiked("s120"))
        assertEquals(0, f.sent.count { it.contains("/contains") })
    }

    /**
     * 2.5.2 review R2 (one ✓): a like taken back in the app (＋'s sheet) leaves the ✓ at once, and a read of the list
     * before the take-back has gone to Spotify does not bring it back.
     */
    @Test fun aTakeBackLeavesTheTickAtOnceAndAReadBeforeItIsSentDoesNotUndoIt() {
        val f = Fixtures("like6")
        val all = listOf("s1", "s2", "s3")
        f.ok(LikedSongs.FIRST, likedPage(all, 0))
        val file = java.io.File(f.dir, "liked_list.json")
        val l = LikedSongs(f.spotify, f.now, f.prefs, file, sleep = {}) { f.clock }
        l.check(listOf("s1"))
        assertEquals(all.toSet(), l.ids.value)
        val waiting = mutableMapOf("s2" to false)
        l.held = { waiting[it] }
        l.drop("s2")
        assertFalse("gone at once", l.isLiked("s2"))
        f.clock += LikedSongs.LIST_MS + 1
        f.ok(LikedSongs.FIRST, likedPage(listOf("s1", "s2", "s3", "s4"), 0))
        l.check(listOf("s1"))
        assertFalse("Spotify still lists it, the take-back waits: not back", l.isLiked("s2"))
        assertTrue(l.isLiked("s4"))
        waiting.clear()
        f.clock += LikedSongs.LIST_MS + 1
        f.ok(LikedSongs.FIRST, likedPage(listOf("s1", "s3", "s4"), 0))
        l.check(listOf("s1"))
        assertFalse(l.isLiked("s2"))
    }

    /**
     * Audit BROWSE1-3: a page of the liked list read while a take-back still waits to go to Spotify (the library, the liked
     * page, home's shelf) does not bring the ✓ back; nor does such a page read before, once the take-back went.
     */
    @Test fun aPageOfTheLikedListDoesNotBringATakenBackTickBack() {
        val f = Fixtures("like7")
        f.ok(LikedSongs.FIRST, likedPage(listOf("s1", "s2", "s3"), 0))
        val l = LikedSongs(f.spotify, f.now, f.prefs, java.io.File(f.dir, "liked_list.json"), sleep = {}) { f.clock }
        val waiting = mutableMapOf<String, Boolean>("s2" to false, "s4" to true)
        l.held = { waiting[it] }
        l.learn(listOf("s1", "s2", "s3", "s4"))
        assertEquals("not shown before: the take-back counts all the same", setOf("s1", "s3", "s4"), l.ids.value)
        waiting["s3"] = false
        l.drop("s3")
        l.learn(listOf("s1", "s2", "s3"))
        assertEquals(setOf("s1", "s4"), l.ids.value)
        waiting.clear()
        l.learn(listOf("s1", "s3"))
        assertFalse("sent; the page is still the old one", l.isLiked("s3"))
        // liked once more in Spotify's own app: the whole list read anew says so, and its pages are believed again
        l.check(listOf("s1"))
        assertEquals(setOf("s1", "s2", "s3"), l.ids.value)
        // the ♡'s own waiting take-backs count too
        val q = com.oneuibook.siren.next.spotify.LikeQueue(f.prefs, { _, _ -> }, { 60_000L }, io = { it() }, later = { _, _ -> })
        l.waiting = q
        l.set("s1", false)
        l.learn(listOf("s1", "s5"))
        assertEquals(setOf("s2", "s3", "s5"), l.ids.value)
    }

    /**
     * 2.0.0 item 9, F4 (first connect used up the API): just connected, the first page's ✓ come at once and the rest of
     * the list is asked a minute later; the next day's check does not wait.
     */
    @Test fun justConnectedTheFirstPageAtOnceTheRestAMinuteLater() {
        val f = Fixtures("like5")
        val all = (1..120).map { "s$it" }
        for (o in listOf(0, 50, 100)) f.ok(if (o == 0) LikedSongs.FIRST else "/me/tracks?limit=50&offset=$o", likedPage(all, o))
        var liked: LikedSongs? = null
        val atRest = ArrayList<Pair<Int, Int>>()
        liked = LikedSongs(f.spotify, f.now, f.prefs, java.io.File(f.dir, "liked_list.json"), sleep = { ms ->
            if (ms == LikedSongs.FIRST_REST_MS) atRest += f.sent.count { it.startsWith("GET /me/tracks") } to liked!!.ids.value.size
        }) { f.clock }
        liked.check(listOf("s1"))
        assertEquals("one wait of a minute, after the first page only, its ✓ already there", listOf(1 to 50), atRest)
        assertEquals(all.toSet(), liked.ids.value)
        f.clock += LikedSongs.LIST_MS + 1
        f.clock += 7 * 24 * 3600_000L
        liked.check(listOf("s1"))
        assertEquals("no minute's wait after the first time", 1, atRest.size)
    }

    /** API_MIN_PLAN C6: explore's filtered shelf searches are kept 7 days ("new" a day), a typed search 6 h. */
    @Test fun filteredShelfSearchesAreKeptLonger() {
        fun q(t: String) = "/search?type=track&limit=10&q=" + SpotifyBrowse.enc(t)
        assertEquals(7 * 24 * 3600_000L, SpotifyBrowse.freshMs(q("genre:\"k-pop\" year:2024-2026")))
        assertEquals(7 * 24 * 3600_000L, SpotifyBrowse.freshMs(q("year:1990-1999")))
        assertEquals(24 * 3600_000L, SpotifyBrowse.freshMs("/search?type=album&limit=10&q=" + SpotifyBrowse.enc("tag:new")))
        assertEquals(6 * 3600_000L, SpotifyBrowse.freshMs(q("night dancer")))
    }

    /** API_MIN_PLAN C2: a saved album and a followed artist come from the kept lists (every page), never `/contains`. */
    @Test fun savedAndFollowedComeFromTheKeptLists() {
        val f = Fixtures("saved_lists")
        f.ok(SavedLists.ALBUMS, JSONObject(Fixtures.saved(Fixtures.album("b1", "One", "X"), key = "album"))
            .put("next", "https://api.spotify.com/v1/me/albums?offset=50&limit=50").toString())
        f.ok("/me/albums?offset=50&limit=50", Fixtures.saved(Fixtures.album("b2", "Two", "Y"), key = "album"))
        f.ok(SavedLists.ARTISTS, JSONObject().put("artists", JSONObject(Fixtures.page(Fixtures.artist("ar1", "IVE")))
            .put("next", "https://api.spotify.com/v1/me/following?type=artist&after=ar1&limit=50")).toString())
        f.ok("/me/following?type=artist&after=ar1&limit=50", JSONObject().put("artists", JSONObject(Fixtures.page(Fixtures.artist("ar2", "YOASOBI")))
            .put("next", JSONObject.NULL)).toString())
        assertTrue(SavedLists.albumSaved(f.spotify, "b1"))
        assertTrue("on the second page", SavedLists.albumSaved(f.spotify, "b2"))
        assertFalse(SavedLists.albumSaved(f.spotify, "b3"))
        assertTrue(SavedLists.artistFollowed(f.spotify, "ar2"))
        assertFalse(SavedLists.artistFollowed(f.spotify, "ar3"))
        assertEquals(0, f.sent.count { it.contains("/contains") })
        assertEquals("each page read once, then kept", 4, f.sent.size)
    }

    @Test fun recentPlacesLeadWithSeenThenHistoryEachOnce() {
        val f = Fixtures("recent1")
        f.library()
        f.model.notePlaying("spotify:album:zz", "Seen Album", "https://i.scdn.co/image/zz")
        f.model.notePlaying("spotify:playlist:p1", "드라이브", null)
        val l = HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), f.model.seen(), 8, "Liked")
        assertEquals(listOf("p1", "zz", "liked", "al_t3", "al_t4", "al_t5", "al_t6"), l.map { it.id })
        assertEquals("the playlist's name from Spotify", "드라이브", l[0].title)
        assertEquals("a place Spotify won't read: what was seen", "Seen Album", l[1].title)
    }

    /**
     * 2.11.3 (user 12-15 "웹 플리를 가져오나 커버 실종", J-Pop Mix from home: King Gnu's album as its head, the English
     * name, no line under it): a playlist the player gives no picture for keeps none (not the playing song's cover), and a
     * playlist's tile takes Spotify's own name and picture, even over a song's cover kept before this build.
     */
    @Test fun aPlaylistTileIsSpotifysNotThePlayingSongsCover() {
        val f = Fixtures("recent_mix")
        f.library()
        val m = f.model
        fun state(uri: String, kind: com.oneuibook.siren.next.state.ContextKind) = com.oneuibook.siren.next.state.PlayerState(
            track = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("spotify:t1"), "CHAMELEON", "King Gnu", "THE GREATEST UNKNOWN",
                200_000, "https://i.scdn.co/image/song", albumId = "al1"),
            context = com.oneuibook.siren.next.state.PlayContext(kind, "J-Pop Mix", null, uri),
            playback = com.oneuibook.siren.next.state.Playback(playing = true, positionMs = 0, reportedAtMs = 0, durationMs = 200_000))
        m.onState(state("spotify:playlist:p2", com.oneuibook.siren.next.state.ContextKind.PLAYLIST), now = 0)
        assertNull("no picture for the playlist from its song", m.seen().first().image)
        m.onState(state("spotify:album:al1", com.oneuibook.siren.next.state.ContextKind.ALBUM), now = 1000)
        assertEquals("an album's songs carry its picture", "https://i.scdn.co/image/song", m.seen().first().image)
        // (a tile kept by an earlier build with the song's cover and the player's name)
        m.notePlaying("spotify:playlist:p1", "Drive Mix", "https://i.scdn.co/image/song")
        val l = HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), m.seen(), 8, "Liked")
        val tile = l.first { it.id == "p1" }
        assertEquals("Spotify's name", "드라이브", tile.title)
        assertNotEquals("Spotify's picture, not the song's", "https://i.scdn.co/image/song", tile.image)
        assertNotNull(tile.image)
    }

    // ---- 3.7.1 album tile (user 12-21 "앨범 이미지 잘못나옴": 僕らの事にさせて's tile and page showed the autoplay
    // song's cover, a Vaundy live photo; docs/ALBUM_TILE_COVER_PLAN.md)

    private fun songState(id: String, place: String, placeName: String = "", placeArt: String? = null, albumId: String = "",
                          album: String = "Album of $id", art: String = "https://i.scdn.co/image/$id") = com.oneuibook.siren.next.state.PlayerState(
        track = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId(id), "Song $id", "Artist", album, 200_000, art, albumId = albumId),
        context = com.oneuibook.siren.next.state.PlayContext(com.oneuibook.siren.next.state.ContextKind.ALBUM, placeName, placeArt, place),
        playback = com.oneuibook.siren.next.state.Playback(playing = true, positionMs = 0, reportedAtMs = 0, durationMs = 200_000))

    /** Autoplay after a single: the place is still the album, the song is another album's. Neither its picture nor its album name is kept. */
    @Test fun anotherAlbumsSongLeavesNoPictureOnTheAlbumTile() {
        val f = Fixtures("album_tile_other")
        val m = f.model
        m.notePlaying("spotify:playlist:p1", "Drive", null)
        m.onState(songState("spotify:hana", "spotify:album:single", "僕らの事にさせて", albumId = "dome", album = "DOME TOUR"), now = 0)
        val tile = m.seen().first()
        assertEquals("spotify:album:single", tile.uri)
        assertEquals("the place's own name", "僕らの事にさせて", tile.title)
        assertNull("not the autoplay song's cover", tile.image)
        m.onState(songState("spotify:hana2", "spotify:album:other", albumId = "dome", album = "DOME TOUR"), now = 1000)
        assertEquals("spotify:album:other", m.seen().first().uri)
        assertEquals("no name: not the song's album name", "", m.seen().first().title)
        assertNull(m.seen().first().image)
    }

    /** The album's own song still gives the tile its picture and, when the place has no name, its album name. */
    @Test fun theAlbumsOwnSongGivesItsPictureAndName() {
        val f = Fixtures("album_tile_own")
        val m = f.model
        m.onState(songState("spotify:s1", "spotify:album:single", albumId = "single", album = "僕らの事にさせて"), now = 0)
        val tile = m.seen().first()
        assertEquals("僕らの事にさせて", tile.title)
        assertEquals("https://i.scdn.co/image/spotify:s1", tile.image)
    }

    /** 폴백 모드: a YouTube stand-in under a Spotify album place; the place's name and picture come late. The thumbnail is never kept. */
    @Test fun aYouTubeStandInNeverGivesTheAlbumTileItsThumbnail() {
        val f = Fixtures("album_tile_standin")
        val m = f.model
        val thumb = "https://i.ytimg.com/vi/abc/hqdefault.jpg"
        m.onState(songState("ytm:abc", "spotify:album:al1", album = "", art = thumb), now = 0)
        assertNull("no thumbnail while the place has no picture", m.seen().first().image)
        m.onState(songState("ytm:abc", "spotify:album:al1", "Real Album", "https://i.scdn.co/image/real", album = "", art = thumb), now = 1000)
        assertEquals(SeenPlace("spotify:album:al1", "Real Album", "https://i.scdn.co/image/real"), m.seen().first())
        assertTrue(m.seen().none { it.image == thumb })
    }

    /** A tile moved to the front again with no name or picture keeps the ones it had. */
    @Test fun aTileMovedToTheFrontAgainKeepsItsPicture() {
        val f = Fixtures("album_tile_refront")
        val m = f.model
        m.notePlaying("spotify:album:a", "Album A", "https://i.scdn.co/image/a")
        m.notePlaying("spotify:playlist:p1", "Drive", null)
        m.notePlaying("spotify:album:a", "", null)
        assertEquals(SeenPlace("spotify:album:a", "Album A", "https://i.scdn.co/image/a"), m.seen().first())
        assertEquals(2, m.seen().size)
    }

    /**
     * A tile kept wrong by 3.7.0 is mended by the update: home's tile is Spotify's own name and picture, asked once at the
     * album page's address and kept; an album Spotify can't read stays as kept ("Seen Album" in recentPlacesLeadWithSeen…).
     */
    @Test fun anAlbumTileIsSpotifysOwnAndAskedOnce() {
        val f = Fixtures("album_tile_spotify")
        f.library()
        f.ok("/albums/al1", Fixtures.album("al1", "僕らの事にさせて (Prod. Vaundy)", "Jeremy Quartus", "single").toString())
        f.model.notePlaying("spotify:album:al1", "僕らの事にさせて", "https://i.scdn.co/image/live_photo")
        f.model.notePlaying("spotify:album:zz", "Seen Album", "https://i.scdn.co/image/zz")
        val l = HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), f.model.seen(), 8, "Liked")
        val tile = l.first { it.id == "al1" }
        assertEquals("Spotify's name", "僕らの事にさせて (Prod. Vaundy)", tile.title)
        assertEquals("Spotify's picture, not the kept one", "https://i.scdn.co/image/al1", tile.image)
        val zz = l.first { it.id == "zz" }
        assertEquals("Spotify can't read it: the kept tile", "Seen Album", zz.title)
        assertEquals("https://i.scdn.co/image/zz", zz.image)
        HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), f.model.seen(), 8, "Liked")
        assertEquals("asked once, then kept", 1, f.sent.count { it == "GET /albums/al1" })
    }

    /**
     * 0.0.15 home-recent R1 ("홈탭 최근 재생은 새로 뜨질 않음"): the wiring, not notePlaying called by hand. The player's
     * states, the place going from A to B, put B in front of the recent grid and bump its version; a name that comes late
     * fills the front tile; a play from a list of songs (no place) adds nothing.
     */
    @Test fun playerStatesPutThePlaceInFrontOfTheRecentGrid() {
        val f = Fixtures("recent_wire")
        val m = f.model
        fun track(id: String) = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("spotify:$id"), "Song $id", "Artist", "Album $id",
            200_000, "https://i.scdn.co/image/$id")
        fun state(id: String, uri: String?, name: String = "", playing: Boolean = true, pos: Long = 0) = com.oneuibook.siren.next.state.PlayerState(
            track = track(id), context = com.oneuibook.siren.next.state.PlayContext(com.oneuibook.siren.next.state.ContextKind.PLAYLIST, name, null, uri),
            playback = com.oneuibook.siren.next.state.Playback(playing = playing, positionMs = pos, reportedAtMs = 0, durationMs = 200_000))
        val v0 = m.seenVersion
        m.onState(state("t1", "spotify:playlist:A", "A list"), now = 0)
        assertEquals("spotify:playlist:A", m.seen().first().uri)
        m.onState(state("t2", "spotify:playlist:B"), now = 1000)
        assertEquals("B in front", listOf("spotify:playlist:B", "spotify:playlist:A"), m.seen().map { it.uri })
        assertTrue("the grid's key moves", m.seenVersion > v0 + 1)
        m.onState(state("t2", "spotify:playlist:B", "B list"), now = 2000)
        assertEquals("the late name fills the front tile", "B list", m.seen().first().title)
        m.onState(state("t3", null), now = 3000)
        assertEquals("a list of songs adds no place", "spotify:playlist:B", m.seen().first().uri)
        // (R2: a song heard 30 s or more goes in front of "최근·많이 들은 곡" when the next comes; a skipped one does not)
        m.onState(state("t4", "spotify:playlist:B", pos = 40_000), now = 4000)
        m.onState(state("t5", "spotify:playlist:B", pos = 5_000, playing = false), now = 4100)
        m.onState(state("t6", "spotify:playlist:B"), now = 4200)
        assertEquals("heard: t4 only", listOf("t4"), m.heardByApp().map { it.id })
        val heard = HomeRows.heard(f.spotify, m.heardByApp())
        assertEquals("first in the row, no request for it", "t4", heard.firstOrNull()?.id)
    }

    /** R3: Spotify's history is asked again once a song has played and 30 minutes have passed, never without a play. */
    @Test fun historyIsAskedAgainOnlyAfterAPlayAndHalfAnHour() {
        val f = Fixtures("recent_again")
        val m = f.model
        assertFalse("the first look takes what is kept", m.historyDue(now = 1_000))
        assertFalse("no play: not asked again", m.historyDue(now = 1_000 + BrowseModel.HISTORY_AGAIN_MS + 1))
        m.onState(com.oneuibook.siren.next.state.PlayerState(
            track = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("spotify:x"), "X", "Y"),
            playback = com.oneuibook.siren.next.state.Playback(playing = true)), now = 2_000)
        assertFalse("a play, but not half an hour", m.historyDue(now = 1_000 + 60_000))
        assertTrue("a play and half an hour: asked again", m.historyDue(now = 1_000 + BrowseModel.HISTORY_AGAIN_MS + 1))
        assertFalse("once", m.historyDue(now = 1_000 + BrowseModel.HISTORY_AGAIN_MS + 2))
    }

    /** API diet A7: a tile's playlist or artist found in the lists already here is not asked again. */
    @Test fun recentTilesUseTheListsAlreadyHere() {
        val f = Fixtures("recent2")
        f.library()
        f.spotify.get(SpotifyBrowse.MY_PLAYLISTS)
        f.sent.clear()
        val l = HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), emptyList(), 8, "Liked")
        assertEquals("드라이브", l[0].title)
        assertEquals("no lookup of the playlist", listOf("GET /me/player/recently-played?limit=50"), f.sent)
    }

    /** Spotify's home as it listed its rows until 3.19 (homeSpecs then): the five had their places in the order set for them, the rest stood fixed. */
    private fun homeBefore(five: List<String>?): List<String> {
        val user = (five?.takeIf { it.size == 5 && it.toSet() == HomePrefs.USER_ROWS.toSet() } ?: HomePrefs.USER_ROWS).iterator()
        return listOf(null, "made", "again", "today", "newforyou", null, null, "liked", "savedalbums", null, "artistrecords", "newalbums", null).map { it ?: user.next() }
    }

    /** User 12-26 (the board of home's rows): every row can be moved, and nobody's home changes by the update alone. */
    @Test fun homeStandsAsItDidUntilItsRowsAreMoved() {
        val f = Fixtures("prefs1")
        val p = HomePrefs(f.prefs)
        // (but for the preview feed's card, which comes under the recent row wherever that stands: docs/PREVIEW_FEED_PLAN.md 2.3)
        fun rows(why: String, five: List<String>?) {
            assertEquals(why, homeBefore(five), p.order() - "preview")
            assertEquals(why, "recent", p.order().let { it[it.indexOf("preview") - 1] })
        }
        rows("at first", null)
        for (five in listOf(listOf("charts", "recent", "foryou", "artists", "playlists"), HomePrefs.USER_ROWS.reversed(), listOf("recent", "playlists", "charts", "foryou", "artists"),
            HomePrefs.USER_ROWS, /* neither whole nor right */ listOf("charts", "recent"), listOf("a", "b", "c", "d", "e"), listOf("recent", "recent", "foryou", "artists", "charts"))) {
            f.prefs.edit().putString("home_order", five.joinToString(",")).commit()
            rows(five.toString(), five)
        }
        val m = f.model
        fun specs() = homeSpecs(m, f.ctx).map { when (it) { is Shelf -> it.key; is MixRow -> it.id; else -> it as String } }
        f.prefs.edit().putString("home_order", "charts,recent,foryou,artists,playlists").commit()
        val rows = homeBefore(listOf("charts", "recent", "foryou", "artists", "playlists")).flatMap { if (it == "artistrecords") listOf("artistrecords0", "artistrecords1") else if (it == "recent") listOf(it, "preview") else listOf(it) }
        assertEquals("home lists them so", rows, specs())
        m.homePrefs.set("today", false); m.homePrefs.set("recent", false)
        assertEquals("but for those switched off", rows - "today" - "recent", specs())
    }

    @Test fun homeOrderHasEveryRowOnceWhateverWasKept() {
        val f = Fixtures("prefs2")
        val p = HomePrefs(f.prefs)
        val moved = listOf("charts") + (HomePrefs.FIRST - "charts")
        p.setOrder(moved)
        assertEquals(moved, p.order())
        for (kept in listOf("charts,recent", "", "nonsense,charts,charts,liked", HomePrefs.FIRST.reversed().joinToString(","))) {
            f.prefs.edit().putString("home_order_all", kept).commit()
            assertEquals(kept, HomePrefs.FIRST.size, p.order().size)
            assertEquals(kept, HomePrefs.FIRST.toSet(), p.order().toSet())
        }
        // (one the order doesn't know comes after the one it follows at first)
        f.prefs.edit().putString("home_order_all", (listOf("charts") + (HomePrefs.FIRST - "charts" - "again")).joinToString(",")).commit()
        assertEquals("made", p.order().let { it[it.indexOf("again") - 1] })
        f.prefs.edit().putString("home_order", "charts,recent,foryou,artists,playlists").commit()
        p.resetOrder()
        assertEquals("as at first, the old order gone too", HomePrefs.FIRST, p.order())
    }

    @Test fun searchHistoryKeepsTenNewestFirst() {
        val f = Fixtures("search1")
        val s = SearchState(f.prefs)
        for (i in 1..12) s.submit("q$i")
        s.submit("q5")
        assertEquals(10, s.history().size)
        assertEquals("q5", s.history()[0])
        assertEquals(listOf("a", "b"), SearchState.suggest("x") { """["x",["a","b","a"," "]]""" })
    }
}
