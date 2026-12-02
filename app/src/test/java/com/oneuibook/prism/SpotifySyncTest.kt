package com.oneuibook.prism

import android.content.Context
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** The app's likes and playlist songs gathered and sent to Spotify in batches (user 2026-12-02). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpotifySyncTest {
    private lateinit var c: Context

    /** Records every request; answers a made playlist with an id, fails what [fail] says. */
    private class FakeApi(val fail: (String, String) -> Int = { _, _ -> 0 }) : SpotifySync.Api {
        val calls = ArrayList<String>()
        val bodies = ArrayList<String?>()
        override fun call(method: String, path: String, body: String?): JSONObject {
            calls += "$method $path"
            bodies += body
            val code = fail(method, path)
            if (code > 0) throw Spotify.ApiError(code, "HTTP $code", "")
            if (method == "POST" && path == "/me/playlists") return JSONObject().put("id", "SPNEW")
            return JSONObject()
        }
    }

    private fun track(id: String) = "spotify:track:$id"

    private fun entry(uri: String) = UnifiedPlaylist.Entry().apply {
        this.uri = uri; this.id = uri; title = uri
        source = if (uri.startsWith("content://")) UnifiedPlaylist.SRC_LOCAL else UnifiedPlaylist.SRC_SPOTIFY
    }

    @Before fun setUp() {
        c = RuntimeEnvironment.getApplication()
        File(c.filesDir, "spotify_sync_v1.json").delete()
        File(c.filesDir, "unified_playlists_v1.json").delete()
        SpotifySync.resetForTest()
        UnifiedPlaylist.resetCacheForTest()
        MainActivity.prefs(c).edit().clear().apply()
    }

    @Test fun likesWaitThenGoFortyARequest() {
        for (i in 0 until 45) SpotifySync.liked(c, track("t$i"), true)
        assertEquals(45, SpotifySync.pending(c))
        val api = FakeApi()
        val r = SpotifySync.flush(c, api)
        assertEquals(45, r.sent)
        assertEquals(0, r.left)
        assertEquals(2, api.calls.size)
        assertTrue(api.calls[0].startsWith("PUT /me/library?uris="))
        assertEquals(40, java.net.URLDecoder.decode(api.calls[0].substringAfter("uris="), "UTF-8").split(",").size)
        assertEquals(0, SpotifySync.pending(c))
    }

    @Test fun phoneFilesNeverGo() {
        SpotifySync.liked(c, "content://media/external/audio/media/12", true)
        assertEquals(0, SpotifySync.pending(c))
        assertEquals(0, SpotifySync.addToSpotifyPlaylist(c, "PL1", listOf("content://media/x/1")))
        assertEquals(1, SpotifySync.addToSpotifyPlaylist(c, "PL1", listOf("content://media/x/1", track("a"))))
    }

    @Test fun likeTakenBackBeforeSendingIsForgotten() {
        SpotifySync.liked(c, track("a"), true)
        SpotifySync.liked(c, track("a"), false)
        assertEquals(0, SpotifySync.pending(c))
        // a like already sent and then taken back is taken back on Spotify too
        SpotifySync.liked(c, track("b"), false)
        val api = FakeApi()
        SpotifySync.flush(c, api)
        assertEquals(listOf("DELETE /me/library?uris=spotify%3Atrack%3Ab"), api.calls)
    }

    @Test fun oldSavedTracksEndpointWhenLibraryIsRefused() {
        SpotifySync.liked(c, track("a"), true)
        val api = FakeApi { _, p -> if (p.startsWith("/me/library")) 404 else 0 }
        val r = SpotifySync.flush(c, api)
        assertEquals(1, r.sent)
        assertEquals("PUT /me/tracks?ids=a", api.calls[1])
    }

    @Test fun spotifyWaitKeepsEverything() {
        SpotifySync.liked(c, track("a"), true)
        SpotifySync.addToSpotifyPlaylist(c, "PL1", listOf(track("b")))
        val api = FakeApi { _, _ -> 429 }
        val r = SpotifySync.flush(c, api)
        assertEquals("429", r.error)
        assertEquals(1, api.calls.size)
        assertEquals(2, r.left)
    }

    @Test fun pickedSpotifyPlaylistGetsSongsHundredARequest() {
        SpotifySync.addToSpotifyPlaylist(c, "PL1", (0 until 150).map { track("p$it") })
        val api = FakeApi()
        val r = SpotifySync.flush(c, api)
        assertEquals(150, r.sent)
        assertEquals(listOf("POST /playlists/PL1/items", "POST /playlists/PL1/items"), api.calls)
        assertEquals(100, JSONObject(api.bodies[0]!!).getJSONArray("uris").length())
        assertEquals(0, SpotifySync.pending(c))
    }

    @Test fun appPlaylistIsMadeOnSpotifyWithItsSongsThenOnlyNewOnes() {
        val p = UnifiedPlaylist.create(c, "드라이브", "")!!
        UnifiedPlaylist.addEntries(c, p.id, listOf(entry(track("a")), entry("content://media/x/1"), entry(track("b"))))
        val api = FakeApi()
        SpotifySync.flush(c, api)
        assertEquals(listOf("POST /me/playlists", "POST /playlists/SPNEW/items"), api.calls)
        assertEquals("드라이브", JSONObject(api.bodies[0]!!).getString("name"))
        assertFalse(JSONObject(api.bodies[0]!!).getBoolean("public"))
        assertEquals(2, JSONObject(api.bodies[1]!!).getJSONArray("uris").length())
        assertTrue(SpotifySync.linkedSpotifyIds(c).contains("SPNEW"))

        UnifiedPlaylist.addEntry(c, p.id, entry(track("c")))
        val api2 = FakeApi()
        SpotifySync.flush(c, api2)
        assertEquals(listOf("POST /playlists/SPNEW/items"), api2.calls)
        assertEquals(1, JSONObject(api2.bodies[0]!!).getJSONArray("uris").length())
    }

    @Test fun appLikesAndLikedListRemovalsAreWrittenDown() {
        val t = Player.Track().apply { id = "x"; uri = track("x"); name = "X" }
        assertTrue(UnifiedPlaylist.toggleLiked(c, t))
        assertEquals(listOf(track("x")), SpotifySync.snapshot(c).likeAdd)
        assertFalse(UnifiedPlaylist.toggleLiked(c, t))
        assertEquals(0, SpotifySync.pending(c))
    }

    @Test fun thresholdAndStateSurviveRestart() {
        for (i in 0 until SpotifySync.THRESHOLD - 1) SpotifySync.liked(c, track("t$i"), true)
        SpotifySync.resetForTest()
        assertEquals(SpotifySync.THRESHOLD - 1, SpotifySync.pending(c))
        assertTrue(SpotifySync.snapshot(c).since > 0)
    }

    @Test fun backfillSendsOldLikesOnceOldestFirst() {
        // switched off while the likes were made, so nothing was written down then
        MainActivity.prefs(c).edit().putBoolean(SpotifySync.PREF, false).apply()
        for (id in listOf("old", "mid", "new")) UnifiedPlaylist.toggleLiked(c, Player.Track().apply { this.id = id; uri = track(id); name = id })
        assertEquals(0, SpotifySync.pending(c))
        MainActivity.prefs(c).edit().putBoolean(SpotifySync.PREF, true).apply()
        SpotifySync.backfill(c, false)
        assertEquals(listOf(track("old"), track("mid"), track("new")), SpotifySync.snapshot(c).likeAdd)
        SpotifySync.flush(c, FakeApi())
        SpotifySync.backfill(c, false)
        assertEquals(0, SpotifySync.pending(c))
    }

    @Test fun switchedOffWritesNothing() {
        MainActivity.prefs(c).edit().putBoolean(SpotifySync.PREF, false).apply()
        SpotifySync.liked(c, track("a"), true)
        assertEquals(0, SpotifySync.pending(c))
    }
}
