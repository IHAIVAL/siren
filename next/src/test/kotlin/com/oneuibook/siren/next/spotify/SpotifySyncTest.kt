package com.oneuibook.siren.next.spotify

import android.content.Context
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * The app's likes and playlist songs gathered and sent to Spotify in batches (old SpotifySyncTest, 0.20.0, moved with
 * its cases and values; the old static calls are the Next objects' methods).
 */
@RunWith(RobolectricTestRunner::class)
class SpotifySyncTest {
    private lateinit var c: Context
    private lateinit var dir: File
    private val prefs get() = c.getSharedPreferences("sync_test", Context.MODE_PRIVATE)
    private lateinit var pls: UnifiedPlaylists
    private lateinit var api: FakeApi
    private lateinit var sync: SpotifySync

    /** Records every request; answers a made playlist with an id, fails what [fail] says. */
    private class FakeApi(var fail: (String, String) -> Int = { _, _ -> 0 }) : SpotifySync.Api {
        val calls = ArrayList<String>()
        val bodies = ArrayList<String?>()
        override fun call(method: String, path: String, body: String?): JSONObject {
            calls += "$method $path"
            bodies += body
            val code = fail(method, path)
            if (code > 0) throw ApiError(code, "HTTP $code", "")
            if (method == "POST" && path == "/me/playlists") return JSONObject().put("id", "SPNEW")
            return JSONObject()
        }
        fun clear() { calls.clear(); bodies.clear() }
    }

    private fun track(id: String) = "spotify:track:$id"

    private fun entry(uri: String) = if (uri.startsWith("content://"))
        UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_LOCAL, uri.substringAfterLast('/'), uri, uri)
        else UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, uri.substringAfterLast(':'), uri, uri)

    private fun make() {
        pls = UnifiedPlaylists(dir, { "Liked" })
        api = FakeApi()
        sync = SpotifySync(dir, prefs, pls, api)
        pls.sync = sync
    }

    @Before fun setUp() {
        c = RuntimeEnvironment.getApplication()
        dir = File(c.filesDir, "sync_test").also { it.deleteRecursively(); it.mkdirs() }
        prefs.edit().clear().commit()
        make()
    }

    @Test fun likesWaitThenGoFortyARequest() {
        for (i in 0 until 45) sync.liked(track("t$i"), true)
        // (the 20th change sent a batch at once, old maybeFlush; this test's io runs in place)
        api.clear()
        for (i in 0 until 45) sync.liked(track("u$i"), true)
        val r = sync.flush()
        assertEquals(0, r.left)
        assertEquals(0, sync.pending())
        assertTrue(api.calls.all { it.startsWith("PUT /me/library?uris=") })
    }

    @Test fun likesGoFortyARequestWhenSentTogether() {
        prefs.edit().putBoolean(SpotifySync.PREF, true).commit()
        val s = SpotifySync(dir, prefs, pls, api, canSend = { false })   // (held back: nothing goes until flush)
        for (i in 0 until 45) s.liked(track("t$i"), true)
        assertEquals(45, s.pending())
        val r = s.flush()
        assertEquals(45, r.sent)
        assertEquals(0, r.left)
        assertEquals(2, api.calls.size)
        assertTrue(api.calls[0].startsWith("PUT /me/library?uris="))
        assertEquals(40, java.net.URLDecoder.decode(api.calls[0].substringAfter("uris="), "UTF-8").split(",").size)
        assertEquals(0, s.pending())
    }

    @Test fun phoneFilesNeverGo() {
        sync.liked("content://media/external/audio/media/12", true)
        assertEquals(0, sync.pending())
        assertEquals(0, sync.addToSpotifyPlaylist("PL1", listOf("content://media/x/1")))
        assertEquals(1, sync.addToSpotifyPlaylist("PL1", listOf("content://media/x/1", track("a"))))
    }

    @Test fun likeTakenBackBeforeSendingIsForgotten() {
        sync.liked(track("a"), true)
        sync.liked(track("a"), false)
        assertEquals(0, sync.pending())
        // a like already sent and then taken back is taken back on Spotify too
        sync.liked(track("b"), false)
        sync.flush()
        assertEquals(listOf("DELETE /me/library?uris=spotify%3Atrack%3Ab"), api.calls)
    }

    @Test fun oldSavedTracksEndpointWhenLibraryIsRefused() {
        sync.liked(track("a"), true)
        api.fail = { _, p -> if (p.startsWith("/me/library")) 404 else 0 }
        val r = sync.flush()
        assertEquals(1, r.sent)
        assertEquals("PUT /me/tracks?ids=a", api.calls[1])
    }

    // P0 bug A (roadmap 10 P0): /me/library refused used to drop the batch's episodes unsent
    @Test fun episodesGoToTheOldEpisodesEndpointWhenLibraryIsRefused() {
        sync.liked("spotify:episode:e1", true)
        sync.liked(track("a"), true)
        api.fail = { _, p -> if (p.startsWith("/me/library")) 404 else 0 }
        val r = sync.flush()
        assertEquals(listOf("PUT /me/tracks?ids=a", "PUT /me/episodes?ids=e1"), api.calls.drop(1))
        assertEquals(2, r.sent)
        assertEquals(0, r.left)
        assertEquals("", r.error)
    }

    @Test fun anEpisodeTheOldEndpointsRefuseStaysWaiting() {
        sync.liked("spotify:episode:e1", true)
        sync.liked(track("a"), true)
        sync.liked(track("b"), false)
        api.fail = { _, p -> if (p.startsWith("/me/library") || p.startsWith("/me/episodes")) 404 else 0 }
        val r = sync.flush()
        // the song went, the episode waits for next time (asked once, not again in the same send), the take-back still went
        assertEquals(listOf("PUT /me/library?uris=spotify%3Aepisode%3Ae1%2Cspotify%3Atrack%3Aa", "PUT /me/tracks?ids=a",
            "PUT /me/episodes?ids=e1", "DELETE /me/library?uris=spotify%3Atrack%3Ab", "DELETE /me/tracks?ids=b"), api.calls)
        assertEquals(2, r.sent)
        assertEquals(1, r.left)
        assertEquals("404", r.error)
        assertEquals(listOf("spotify:episode:e1"), sync.snapshot().likeAdd)
        // a later send with the library endpoint working sends it
        api.fail = { _, _ -> 0 }; api.clear()
        val r2 = sync.flush()
        assertEquals(1, r2.sent)
        assertEquals(0, r2.left)
        assertEquals(listOf("PUT /me/library?uris=spotify%3Aepisode%3Ae1"), api.calls)
    }

    @Test fun aBatchNoOldEndpointTakesKeepsEverythingAsBefore() {
        sync.liked("spotify:episode:e1", true)
        api.fail = { _, p -> if (p.startsWith("/me/library")) 404 else if (p.startsWith("/me/episodes")) 500 else 0 }
        val r = sync.flush()
        assertEquals(0, r.sent)
        assertEquals(1, r.left)
        assertEquals("500", r.error)
    }

    @Test fun aWaitOnTheOldEndpointStopsTheSend() {
        sync.liked("spotify:episode:e1", true)
        sync.liked(track("a"), true)
        api.fail = { _, p -> if (p.startsWith("/me/library")) 404 else if (p.startsWith("/me/tracks")) 429 else 0 }
        val r = sync.flush()
        assertEquals("429", r.error)
        assertEquals(2, r.left)
    }

    @Test fun spotifyWaitKeepsEverything() {
        sync.liked(track("a"), true)
        sync.addToSpotifyPlaylist("PL1", listOf(track("b")))
        api.fail = { _, _ -> 429 }
        val r = sync.flush()
        assertEquals("429", r.error)
        assertEquals(1, api.calls.size)
        assertEquals(2, r.left)
    }

    @Test fun pickedSpotifyPlaylistGetsSongsHundredARequest() {
        val s = SpotifySync(dir, prefs, pls, api, canSend = { false })
        s.addToSpotifyPlaylist("PL1", (0 until 150).map { track("p$it") })
        val r = s.flush()
        assertEquals(150, r.sent)
        assertEquals(listOf("POST /playlists/PL1/items", "POST /playlists/PL1/items"), api.calls)
        assertEquals(100, JSONObject(api.bodies[0]!!).getJSONArray("uris").length())
        assertEquals(0, s.pending())
    }

    @Test fun appPlaylistIsMadeOnSpotifyWithItsSongsThenOnlyNewOnes() {
        val p = pls.create("드라이브", "")!!
        pls.addEntries(p.id, listOf(entry(track("a")), entry("content://media/x/1"), entry(track("b"))))
        sync.flush()
        assertEquals(listOf("POST /me/playlists", "POST /playlists/SPNEW/items"), api.calls)
        assertEquals("드라이브", JSONObject(api.bodies[0]!!).getString("name"))
        assertFalse(JSONObject(api.bodies[0]!!).getBoolean("public"))
        assertEquals(2, JSONObject(api.bodies[1]!!).getJSONArray("uris").length())
        assertTrue(sync.linkedSpotifyIds().contains("SPNEW"))
        // (user 12-13 "spotify모드에서 spotify만 띄우지 말고 유튜브도 같이 띄우게": the copy is known as this playlist's)
        assertEquals(p.id, sync.appPlaylistOf("SPNEW"))
        assertNull(sync.appPlaylistOf("PLOTHER"))
        assertNull(sync.appPlaylistOf(""))

        pls.addEntry(p.id, entry(track("c")))
        api.clear()
        sync.flush()
        assertEquals(listOf("POST /playlists/SPNEW/items"), api.calls)
        assertEquals(1, JSONObject(api.bodies[0]!!).getJSONArray("uris").length())
    }

    @Test fun appLikesAndLikedListRemovalsAreWrittenDown() {
        val e = entry(track("x"))
        assertTrue(pls.toggleLiked(e))
        assertEquals(listOf(track("x")), sync.snapshot().likeAdd)
        assertFalse(pls.toggleLiked(e))
        assertEquals(0, sync.pending())
        // (taken out of the liked list's page is a like taken back too)
        pls.toggleLiked(e)
        sync.flush()
        pls.removeTrack(UnifiedPlaylists.LIKED_ID, 0)
        assertEquals(listOf(track("x")), sync.snapshot().likeDel)
    }

    @Test fun thresholdAndStateSurviveRestart() {
        for (i in 0 until SpotifySync.THRESHOLD - 1) sync.liked(track("t$i"), true)
        make()
        assertEquals(SpotifySync.THRESHOLD - 1, sync.pending())
        assertTrue(sync.snapshot().since > 0)
        assertTrue("nothing sent before the threshold", api.calls.isEmpty())
    }

    @Test fun backfillSendsOldLikesOnceOldestFirst() {
        // switched off while the likes were made, so nothing was written down then
        prefs.edit().putBoolean(SpotifySync.PREF, false).commit()
        for (id in listOf("old", "mid", "new")) pls.toggleLiked(entry(track(id)))
        assertEquals(0, sync.pending())
        prefs.edit().putBoolean(SpotifySync.PREF, true).commit()
        sync.backfill(false)
        assertEquals(listOf(track("old"), track("mid"), track("new")), sync.snapshot().likeAdd)
        sync.flush()
        sync.backfill(false)
        assertEquals(0, sync.pending())
    }

    @Test fun switchedOffWritesNothing() {
        prefs.edit().putBoolean(SpotifySync.PREF, false).commit()
        sync.liked(track("a"), true)
        assertEquals(0, sync.pending())
    }

    @Test fun deletedAppPlaylistSendsNothingMore() {
        val p = pls.create("x", "")!!
        pls.addEntry(p.id, entry(track("a")))
        pls.delete(p.id)
        assertEquals(0, sync.pending())
    }

    @Test fun appLikesOfBothSourcesAreKeptAndShown() {
        val local = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_LOCAL, "12", "content://media/external/audio/media/12", "Song")
        pls.toggleLiked(local)
        pls.toggleLiked(entry(track("s1")))
        assertEquals(setOf(TrackId.of(Source.LOCAL, "12"), TrackId.of(Source.SPOTIFY, "s1")), pls.likedIds.value)
        assertTrue(pls.isLiked(TrackId("local:12")))
        // newest first, kept across a restart
        make()
        assertEquals(listOf("s1", "12"), pls.liked(false)!!.tracks.map { it.id })
        assertEquals(2, pls.likedIds.value.size)
        // a player's track becomes an entry with its Spotify album and artist (API diet A8 ids)
        val e = UnifiedPlaylists.Entry.fromTrack(Track(TrackId("spotify:t9"), "T", "A", albumId = "al", artistId = "ar"))!!
        assertEquals("spotify:track:t9", e.uri)
        assertEquals("spotify:album:al", e.albumUri)
        assertEquals("spotify:artist:ar", e.artistUri)
    }

    // ------------------------------------------------------------------ 2.5.0 P0: batches, failures, restart (roadmap 10 P0)

    /** A sync that only sends when flush() is called (nothing goes on the 20th change). */
    private fun held(a: SpotifySync.Api = api, d: File = dir) = SpotifySync(d, prefs, pls, a, canSend = { false })

    /** A folder of its own, so each case of a loop starts with nothing waiting. */
    private fun fresh(name: String) = File(dir, name).also { it.mkdirs() }

    private fun sentUris(call: String) = java.net.URLDecoder.decode(call.substringAfter("uris="), "UTF-8").split(",")

    @Test fun theTwentiethChangeSendsAtOnceAndNotBefore() {
        for (i in 0 until SpotifySync.THRESHOLD - 1) sync.liked(track("t$i"), true)
        assertTrue(api.calls.isEmpty())
        sync.liked(track("t19"), true)
        assertEquals(1, api.calls.size)
        assertEquals(SpotifySync.THRESHOLD, sentUris(api.calls[0]).size)
        assertEquals(0, sync.pending())
    }

    @Test fun takeBacksGoFortyARequestToo() {
        val s = held()
        for (i in 0 until 45) s.liked(track("t$i"), false)
        val r = s.flush()
        assertEquals(45, r.sent)
        assertEquals(2, api.calls.size)
        assertTrue(api.calls.all { it.startsWith("DELETE /me/library?uris=") })
        assertEquals(listOf(40, 5), api.calls.map { sentUris(it).size })
    }

    @Test fun aSignInWithoutLibraryRightsStopsAndKeepsEverything() {
        for (code in listOf(401, 403)) {
            val s = held(d = fresh("c$code"))
            s.liked(track("a"), true)
            s.addToSpotifyPlaylist("PL1", listOf(track("b")))
            api.clear()
            api.fail = { _, _ -> code }
            val r = s.flush()
            assertEquals("scope", r.error)
            assertEquals("stopped at the first request ($code)", 1, api.calls.size)
            assertEquals(2, r.left)
        }
    }

    @Test fun aServerErrorOnLikesKeepsThemAndTheRestForNextTime() {
        val s = held()
        s.liked(track("a"), true)
        s.addToSpotifyPlaylist("PL1", listOf(track("b")))
        api.fail = { _, _ -> 503 }
        val r = s.flush()
        assertEquals("503", r.error)
        assertEquals("the library, then the old saved-tracks endpoint; the playlist waits",
            listOf("PUT /me/library?uris=spotify%3Atrack%3Aa", "PUT /me/tracks?ids=a"), api.calls)
        assertEquals(2, r.left)
        api.fail = { _, _ -> 0 }
        api.clear()
        val again = s.flush()
        assertEquals(2, again.sent)
        assertEquals(0, again.left)
        assertEquals("", again.error)
    }

    @Test fun noNetworkKeepsEverything() {
        val calls = ArrayList<String>()
        val s = held(SpotifySync.Api { m, p, _ -> calls += "$m $p"; throw java.io.IOException("offline") })
        s.liked(track("a"), true)
        s.liked(track("b"), false)
        s.addToSpotifyPlaylist("PL1", listOf(track("c")))
        val r = s.flush()
        assertEquals(0, r.sent)
        assertEquals(3, r.left)
        assertEquals("IOException", r.error)
        assertEquals(listOf(track("a")), s.snapshot().likeAdd)
        assertEquals(listOf(track("b")), s.snapshot().likeDel)
    }

    @Test fun aWaitPartWayKeepsWhatIsLeftAndARestartSendsOnlyThat() {
        val s = held()
        for (i in 0 until 45) s.liked(track("t$i"), true)
        api.fail = { _, _ -> if (api.calls.size >= 2) 429 else 0 }
        val r = s.flush()
        assertEquals("429", r.error)
        assertEquals(40, r.sent)
        assertEquals(5, r.left)
        // the app is closed and opened again
        make()
        val s2 = held()
        assertEquals(5, s2.pending())
        val r2 = s2.flush()
        assertEquals(1, api.calls.size)
        assertEquals((40 until 45).map { track("t$it") }, sentUris(api.calls[0]))
        assertEquals(0, r2.left)
    }

    @Test fun oneFailingPlaylistDoesNotHoldBackTheOthers() {
        val s = held()
        s.addToSpotifyPlaylist("PL1", listOf(track("a")))
        s.addToSpotifyPlaylist("PL2", listOf(track("b")))
        api.fail = { _, p -> if (p.startsWith("/playlists/PL1")) 500 else 0 }
        val r = s.flush()
        assertEquals(listOf("POST /playlists/PL1/items", "POST /playlists/PL1/tracks", "POST /playlists/PL2/items"), api.calls)
        assertEquals(1, r.sent)
        assertEquals(1, r.left)
        assertEquals("500", r.error)
    }

    @Test fun aSpotifyPlaylistDeletedOnSpotifyIsDropped() {
        val s = held()
        s.addToSpotifyPlaylist("PL1", listOf(track("a")))
        api.fail = { _, _ -> 404 }
        val r = s.flush()
        assertEquals("404", r.error)
        assertEquals(0, r.left)
    }

    @Test fun changesWaitingAnHourGoWhenTheAppOpensOrCloses() {
        var t = 1_000_000L
        val s = SpotifySync(dir, prefs, pls, api, now = { t })
        s.liked(track("a"), true)
        t += 60 * 60 * 1000L - 1
        s.onAppEvent()
        assertTrue("under an hour: still waiting", api.calls.isEmpty())
        t += 1
        s.onAppEvent()
        assertEquals(listOf("PUT /me/library?uris=spotify%3Atrack%3Aa"), api.calls)
        assertEquals(0, s.pending())
    }

    @Test fun signedOutOrWaitingSaysWhyAndSendsNothing() {
        for ((limited, why) in listOf(true to "429", false to "login")) {
            val s = SpotifySync(fresh(why), prefs, pls, api, canSend = { false }, limited = { limited })
            s.liked(track("a"), true)
            var r: SpotifySync.Result? = null
            s.flushAsync { r = it }
            assertEquals(why, r!!.error)
            assertEquals(0, r!!.sent)
            assertEquals(1, r!!.left)
            assertTrue(api.calls.isEmpty())
        }
    }

    @Test fun theAppLikeAndSpotifysHeartAreKeptApart() {
        // ＋ (the app's like, sent in batches) and ♡ (Spotify's own like, LikeQueue) do not touch each other:
        // ♡ taken off for a song the app likes leaves the app's like and its send as they are.
        val e = entry(track("x"))
        pls.toggleLiked(e)
        val hearts = LikeQueue(prefs, send = { _, _ -> }, waitMs = { 60_000L }, io = { it() }, later = { _, _ -> })
        hearts.add("x", false, say = false)
        assertTrue(pls.isLiked(e.trackId()!!))
        assertEquals(listOf(track("x")), sync.snapshot().likeAdd)
        assertEquals(false, hearts.pending("x"))
    }

    // ------------------------------------------------------------------ roadmap P2: like sync status

    @Test fun quickTogglesLeaveOneChangeAndOneRequest() {
        val s = held()
        for (i in 0 until 7) { s.liked(track("a"), true); s.liked(track("a"), false) }
        s.liked(track("a"), true)
        assertEquals(listOf(track("a")), s.snapshot().likeAdd)
        assertTrue(s.snapshot().likeDel.isEmpty())
        assertEquals(1, s.pending())
        s.flush()
        assertEquals(listOf("PUT"), api.calls.map { it.substringBefore(' ') })
        assertEquals(listOf(track("a")), sentUris(api.calls[0]))
    }

    @Test fun aSentLikeTakenBackAndGivenAgainGoesOnceAsALike() {
        val s = held()
        s.liked(track("a"), true)
        s.flush()
        api.clear()
        s.liked(track("a"), false)
        assertEquals(listOf(track("a")), s.snapshot().likeDel)
        s.liked(track("a"), true)
        assertTrue("the take-back is cancelled", s.snapshot().likeDel.isEmpty())
        s.flush()
        assertEquals(1, api.calls.size)
        assertTrue(api.calls[0].startsWith("PUT /me/library"))
    }

    @Test fun theSameSongLikedTwiceIsWrittenDownOnce() {
        val s = held()
        s.liked(track("a"), true)
        s.liked(track("a"), true)
        assertEquals(listOf(track("a")), s.snapshot().likeAdd)
    }

    @Test fun likeStateTellsAppOnlyWaitingAndSent() {
        val s = held()
        s.backfill(false)
        assertEquals(SpotifySync.LikeSync.APP_ONLY, s.likeState("content://media/external/audio/media/5"))
        assertEquals(SpotifySync.LikeSync.APP_ONLY, s.likeState(null))
        s.liked(track("a"), true)
        assertEquals(SpotifySync.LikeSync.WAITING, s.likeState(track("a")))
        s.flush()
        assertEquals(SpotifySync.LikeSync.SENT, s.likeState(track("a")))
        s.liked(track("a"), false)
        assertEquals("a take-back waits too", SpotifySync.LikeSync.WAITING, s.likeState(track("a")))
        prefs.edit().putBoolean(SpotifySync.PREF, false).commit()
        assertEquals("switched off: the app's like only", SpotifySync.LikeSync.APP_ONLY, s.likeState(track("a")))
    }

    @Test fun likeStateWaitsUntilTheFirstBackfill() {
        val s = held()
        assertEquals(SpotifySync.LikeSync.WAITING, s.likeState(track("old")))
        s.backfill(false)
        assertEquals(SpotifySync.LikeSync.SENT, s.likeState(track("old")))
    }

    @Test fun backOnlineSendsAgainAfterNoNetwork() {
        var offline = true
        val calls = ArrayList<String>()
        val s = SpotifySync(dir, prefs, pls, SpotifySync.Api { m, p, _ ->
            calls += "$m $p"; if (offline) throw java.io.IOException("offline"); JSONObject() })
        s.liked(track("a"), true)
        assertEquals("IOException", s.flush().error)
        assertTrue(s.failedSoft())
        offline = false
        s.onNetworkBack()
        assertEquals(0, s.pending())
        assertEquals("", s.snapshot().lastError)
        assertFalse(s.failedSoft())
        assertTrue(s.snapshot().lastSent > 0)
    }

    @Test fun backOnlineSendsAgainAfterAServerError() {
        api.fail = { _, _ -> 503 }
        sync.liked(track("a"), true)
        assertEquals("503", sync.flush().error)
        api.fail = { _, _ -> 0 }
        sync.onNetworkBack()
        assertEquals(0, sync.pending())
    }

    /** Audit SYNC-3: one playlist Spotify lets nothing be put in (403) kept every playlist after it waiting for good. */
    @Test fun aRefusedPlaylistIsPassedOver() {
        val s = held()
        s.addToSpotifyPlaylist("BAD", listOf(track("a")))
        s.addToSpotifyPlaylist("GOOD", listOf(track("b")))
        api.fail = { _, p -> if (p.startsWith("/playlists/BAD/")) 403 else 0 }
        val r = s.flush()
        assertEquals(listOf("POST /playlists/BAD/items", "POST /playlists/GOOD/items"), api.calls)
        assertEquals(1, r.sent); assertEquals(1, r.left)
        assertEquals("not a sign-in's fault", "403", r.error)
        assertEquals("its song is kept", listOf(track("a")), s.snapshot().adds["sp:BAD"])
        // back online: that is nothing the network did
        api.clear()
        assertFalse(s.failedSoft())
        s.onNetworkBack()
        assertTrue(api.calls.isEmpty())
    }

    @Test fun aSignInWithoutTheRightEndsTheSend() {
        val s = SpotifySync(fresh("scope"), prefs, pls, SpotifySync.Api { m, p, _ ->
            api.calls += "$m $p"; throw ApiError(403, "Insufficient client scope") }, canSend = { false })
        s.addToSpotifyPlaylist("A", listOf(track("a")))
        s.addToSpotifyPlaylist("B", listOf(track("b")))
        assertEquals("scope", s.flush().error)
        assertEquals(1, api.calls.size)
    }

    @Test fun anotherAccountIsNotToldOfTheFirstOnesTakeBacks() {
        var user = "one"
        val s = SpotifySync(fresh("account"), prefs, pls, api, canSend = { false }, userId = { user })
        s.flush()
        s.liked(track("a"), false)
        s.addToSpotifyPlaylist("ONES", listOf(track("b")))
        user = "two"
        s.flush()
        assertTrue(api.calls.toString(), api.calls.isEmpty())
        user = "one"
        s.flush()
        assertEquals(listOf("DELETE /me/library?uris=spotify%3Atrack%3Aa", "POST /playlists/ONES/items"), api.calls)
    }

    @Test fun backOnlineLeavesSpotifysWaitAndSignInAlone() {
        for (code in listOf(429, 401, 403)) {
            val d = fresh("net$code")
            val a = FakeApi { _, _ -> code }
            val s = SpotifySync(d, prefs, pls, a)
            s.liked(track("a"), true)
            s.flush()
            assertFalse(s.failedSoft())
            a.clear()
            s.onNetworkBack()
            assertTrue("$code: nothing is asked again", a.calls.isEmpty())
            assertEquals(1, s.pending())
        }
    }

    @Test fun backOnlineWithNothingWrongSendsNothingEarly() {
        sync.liked(track("a"), true)
        api.clear()
        sync.onNetworkBack()
        assertTrue("a batch still waits for 20 or an hour", api.calls.isEmpty())
        assertEquals(1, sync.pending())
    }

    @Test fun backOnlineSendsNothingWhenSignedOut() {
        val s = SpotifySync(dir, prefs, pls, SpotifySync.Api { _, _, _ -> throw java.io.IOException("offline") })
        s.liked(track("a"), true)
        s.flush()
        api.clear()
        val out = SpotifySync(dir, prefs, pls, api, canSend = { false })
        out.onNetworkBack()
        assertTrue(api.calls.isEmpty())
        assertEquals(1, out.pending())
    }
}
