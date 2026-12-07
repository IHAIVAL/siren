package com.oneuibook.siren.next.spotify

import android.content.Context
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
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
}
