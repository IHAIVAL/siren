package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** YouTube Music songs in the shared playlists and the app's likes (user 12-12 "＋ / ♡ for YTM songs"). */
@RunWith(RobolectricTestRunner::class)
class UnifiedPlaylistsYtmTest {
    private lateinit var dir: File

    @Before fun setUp() {
        dir = File(RuntimeEnvironment.getApplication().filesDir, "upl_ytm").also { it.deleteRecursively(); it.mkdirs() }
    }

    private val song = Track(TrackId("ytm:ABCDEFGHIJ1"), "夜に駆ける", "YOASOBI", "THE BOOK", 261_000L, "https://lh3.googleusercontent.com/a=w544-h544")

    @Test fun thePlayersYouTubeMusicSongIsAnEntry() {
        val e = UnifiedPlaylists.Entry.fromTrack(song)!!
        assertTrue(e.ytm); assertTrue(e.phone); assertFalse(e.local)
        assertEquals("ABCDEFGHIJ1", e.id)
        assertEquals("ytm:ABCDEFGHIJ1", e.uri)
        assertEquals(song.id, e.trackId())
        assertEquals(Source.YTM, e.toTrack()?.id?.source)
        val row = e.toItem()
        assertEquals(Ytm.TYPE_SONG, row.type)
        assertTrue(Ytm.isYtmSong(row))
        assertEquals("ytm:ABCDEFGHIJ1", row.uri)
    }

    @Test fun aYouTubeMusicRowIsAnEntryAndOtherRowsOfItAreNot() {
        val row = Ytm.item(com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.SONG, "ABCDEFGHIJ1", "夜に駆ける", artist = "YOASOBI", durationMs = 261_000L))
        val e = UnifiedPlaylists.Entry.fromItem(row)!!
        assertEquals(UnifiedPlaylists.SRC_YTM, e.source)
        assertEquals("YOASOBI", e.artist)
        assertEquals(261_000L, e.durationMs)
        // (an album or a playlist of YouTube Music is no song)
        assertNull(UnifiedPlaylists.Entry.fromItem(BrowseItem(Ytm.TYPE_ALBUM, "MPREb_x", "ytm:MPREb_x", "Album")))
        // (the search's own song rows too)
        assertEquals("ABCDEFGHIJ1", UnifiedPlaylists.Entry.fromItem(BrowseItem(com.oneuibook.siren.next.browse.YTM_ROW, "ABCDEFGHIJ1", "ytm:ABCDEFGHIJ1", "t"))?.id)
    }

    @Test fun likedAndListedYouTubeMusicSongsSurviveARestartAndTheirLikeIsTold() {
        val told = ArrayList<Pair<String, Boolean>>()
        val a = UnifiedPlaylists(dir, { "Liked" })
        a.sync = object : UnifiedPlaylists.Sync {
            override fun liked(uri: String, on: Boolean) { told += uri to on }
            override fun added(playlistId: String, uris: List<String>) {}
            override fun deleted(playlistId: String) {}
        }
        val e = UnifiedPlaylists.Entry.fromTrack(song)!!
        assertTrue(a.toggleLiked(e))
        val p = a.create("Mix", "")!!
        assertEquals(1, a.addEntries(p.id, listOf(e)))
        assertEquals(listOf("ytm:ABCDEFGHIJ1" to true), told)
        val b = UnifiedPlaylists(dir, { "Liked" })
        assertTrue(b.isLiked(song.id))
        assertEquals(listOf("ytm:ABCDEFGHIJ1"), b.get(p.id)!!.tracks.map { it.uri })
    }

    @Test fun aSavedYouTubeMusicSongWithoutAWholeVideoIdIsLeftOut() {
        val ok = org.json.JSONObject().put("source", "ytm").put("id", "ABCDEFGHIJ1").put("uri", "ytm:ABCDEFGHIJ1").put("title", "t")
        assertEquals("ytm:ABCDEFGHIJ1", UnifiedPlaylists.Entry.fromJson(ok)?.uri)
        // (an old entry of the removed source with only its uri)
        assertEquals("ABCDEFGHIJ1", UnifiedPlaylists.Entry.fromJson(org.json.JSONObject().put("uri", "ytm:ABCDEFGHIJ1"))?.id)
        assertNull(UnifiedPlaylists.Entry.fromJson(org.json.JSONObject().put("source", "ytm").put("uri", "ytm:short")))
    }
}
