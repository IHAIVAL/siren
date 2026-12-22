package com.oneuibook.siren.next.playlist

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Shared playlists across a restart, and which files can't play now (roadmap P3). */
@RunWith(RobolectricTestRunner::class)
class UnifiedPlaylistsRestartTest {
    private lateinit var dir: File

    private fun sp(id: String, isrc: String = "", ms: Long = 0) =
        UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, id, "spotify:track:$id", "T$id", "A", isrc = isrc, durationMs = ms)
    private fun file(id: String) = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_LOCAL, id, "content://media/external/audio/media/$id", "F$id", "B")

    @Before fun setUp() {
        dir = File(RuntimeEnvironment.getApplication().filesDir, "upl_restart").also { it.deleteRecursively(); it.mkdirs() }
    }

    @Test fun orderDuplicatesAndBothSourcesSurviveARestart() {
        val a = UnifiedPlaylists(dir, { "Liked" })
        val p = a.create("Mix", "")!!
        val songs = listOf(sp("1", "KRA400000001", 200_000), file("7"), sp("2"), sp("1", "KRA400000001", 200_000), file("7"))
        assertEquals(5, a.addEntries(p.id, songs))
        // (the app is closed and opened again: a new store on the same folder)
        val b = UnifiedPlaylists(dir, { "Liked" })
        assertEquals(songs, b.get(p.id)!!.tracks)
    }

    @Test fun movesAndRemovalsSurviveARestartAndTheSecondCopyStays() {
        val a = UnifiedPlaylists(dir, { "Liked" })
        val p = a.create("Mix", "")!!
        a.addEntries(p.id, listOf(sp("1"), sp("2"), sp("1"), file("7")))
        assertTrue(a.moveTrack(p.id, 3, 0))
        assertTrue("the first copy of 1 goes", a.removeTrack(p.id, 1))
        val b = UnifiedPlaylists(dir, { "Liked" })
        assertEquals(listOf(file("7"), sp("2"), sp("1")), b.get(p.id)!!.tracks)
    }

    @Test fun aGoneFileIsUnplayableAndOnlyOnceTheLibraryIsRead() {
        val t = listOf(sp("1"), file("7"), file("8"), file("9"))
        val ids = setOf("7")
        val uris = setOf("content://media/external/audio/media/9")
        assertEquals("still reading: nothing dims", emptySet<Int>(), UnifiedPlaylists.unplayable(t, true, false, emptySet(), emptySet()))
        assertEquals("8 is gone; 9 is found by its uri", setOf(2), UnifiedPlaylists.unplayable(t, true, true, ids, uris))
    }

    @Test fun withoutTheMusicPermissionEveryFileIsUnplayableAndSpotifySongsAreNot() {
        val t = listOf(sp("1"), file("7"), sp("2"), file("8"))
        assertEquals(setOf(1, 3), UnifiedPlaylists.unplayable(t, false, true, setOf("7", "8"), emptySet()))
    }

    @Test fun spotifysLikesAreTakenInOnceAfterTheAppsOwnAndNotSentBack() {
        val sent = ArrayList<Pair<String, Boolean>>()
        val a = UnifiedPlaylists(dir, { "Liked" })
        a.sync = object : UnifiedPlaylists.Sync {
            override fun liked(uri: String, on: Boolean) { sent += uri to on }
            override fun added(playlistId: String, uris: List<String>) {}
            override fun deleted(playlistId: String) {}
        }
        a.toggleLiked(file("7"))
        a.toggleLiked(sp("2"))
        sent.clear()
        assertEquals(2, a.importLiked(listOf(sp("1"), sp("2"), sp("3"), sp("1"))))
        assertEquals(listOf("spotify:track:2", "content://media/external/audio/media/7", "spotify:track:1", "spotify:track:3"),
            a.get(UnifiedPlaylists.LIKED_ID)!!.tracks.map { it.uri })
        assertTrue("nothing goes to Spotify", sent.isEmpty())
        assertEquals(0, a.importLiked(listOf(sp("1"), sp("3"))))
        val b = UnifiedPlaylists(dir, { "Liked" })
        assertTrue(b.isLiked(sp("3").trackId()))
    }

    @Test fun anOldFileGetsRowIdsAndATombstoneItemIsSkippedByOldReaders() {
        File(dir, UnifiedPlaylists.FILE_NAME).writeText(JSONArray().put(JSONObject().put("id", "upl_a").put("name", "A")
            .put("tracks", JSONArray().put(sp("1").toJson()))).toString())
        val pl = UnifiedPlaylists(dir, { "Liked" })
        val rid = pl.get("upl_a")!!.tracks[0].rid
        assertEquals(10, rid.length)
        assertEquals("kept across a restart", rid, UnifiedPlaylists(dir, { "Liked" }).get("upl_a")!!.tracks[0].rid)
        pl.delete("upl_a")
        val a = JSONArray(File(dir, UnifiedPlaylists.FILE_NAME).readText())
        assertNull("an old Siren reads no playlist from the delete mark", UnifiedPlaylists.Playlist.fromJson(a.getJSONObject(0)))
        assertTrue("when it was deleted is kept", a.getJSONObject(0).getLong("gone") > 0)
    }
}
