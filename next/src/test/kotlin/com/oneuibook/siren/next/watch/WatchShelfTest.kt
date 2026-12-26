package com.oneuibook.siren.next.watch

import android.database.MatrixCursor
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

/** 워치 탐색: the watch's lists are the phone's own pages' lists, and a tap on the watch plays what the same tap plays there. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ko")
class WatchShelfTest {
    private val did = ArrayList<String>()
    private val acts = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { did += "context $contextUri $offsetUri ${fallbackUris.size} $fallbackIndex" }
        override fun playUris(uris: List<String>, index: Int) { did += "uris ${uris.sorted().joinToString(",") { it.substringAfterLast(':') }} $index" }
        override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) { did += "local ${ids.size} $index $sourceKey $sourceTitle $shuffle" }
        override fun playYtm(songs: List<YtmItem>, index: Int, placeUri: String?, placeTitle: String?) { did += "ytm ${songs.size} $index" }
        override fun playShared(id: String, index: Int, shuffle: Boolean) { did += "shared $index $shuffle" }
        override fun openPlayer() { error("the phone's screen stays as it is") }
        override fun login() { error("the phone's screen stays as it is") }
    }
    private fun made(name: String) = Fixtures(name).also { it.library() }
    private fun shelf(f: Fixtures) = WatchShelf(f.ctx, f.model, acts) { false }
    private fun WatchShelf.Shelf.titles() = rows.map { it.shown.title }
    private fun WatchShelf.Shelf.open(title: String) = rows.first { it.shown.title == title }.shown.open
    private fun WatchShelf.Shelf.play(i: Int, sh: Boolean = false) = play(rows.map { it.item }, i, sh)
    private fun device(f: Fixtures, ok: Boolean = true) {
        f.model.local = PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, permitted = { ok }, rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "strobo", 10L, 200_000L, 300L, 1, "Vaundy"))
            addRow(arrayOf<Any?>(2L, "東京フラッシュ", "Vaundy", "strobo", 10L, 200_000L, 300L, 2, "Vaundy"))
        } })
    }

    @Test fun theFirstListIsThePhonesSource() {
        val f = made("ws1"); val s = shelf(f)
        val l = s.load(s.first())
        assertEquals(listOf(false, true, false), l.sources.map { it.on }); assertEquals("Spotify", l.sources[1].name)
        assertEquals(0xFF1ED760.toInt(), l.sources[1].back)
        assertEquals(listOf("좋아요", "플레이리스트", "드라이브"), l.titles().take(3))
        assertEquals("최근 재생", l.rows[2].shown.head); assertTrue(l.rows.drop(3).all { it.shown.head.isEmpty() })
        assertTrue(l.rows.all { it.shown.open.isNotEmpty() })
        // (looking at another source on the watch leaves the phone's pages where they are)
        s.load(l.sources[0].open); assertEquals(Source.SPOTIFY, f.model.source)
    }

    @Test fun likedSongsPlayAsTheLikedSongs() {
        val f = made("ws2"); f.model.loadProfile(); val s = shelf(f)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val l = s.load(s.load(s.first()).open("좋아요"))
        assertTrue(l.playable); assertEquals(6, l.rows.size); assertEquals("IVE", l.rows[0].shown.sub); assertEquals("", l.rows[0].shown.open)
        l.play(2); assertEquals("context spotify:user:me:collection spotify:track:t3 6 2", did.last())
        l.play(0, true); assertEquals("uris t1,t2,t3,t4,t5,t6 0", did.last())
    }

    @Test fun aPlaylistAndAnAlbumPlayAsPlaces() {
        val f = made("ws3"); val s = shelf(f)
        f.ok("/playlists/p2", Fixtures.playlist("p2", "Workout").put("items", org.json.JSONObject(Fixtures.saved(Fixtures.track("t1", "A", "x"), Fixtures.track("t2", "B", "y")))).toString())
        val all = s.load(s.load(s.first()).open("플레이리스트"))
        assertEquals(listOf("드라이브", "Workout", "Chill"), all.titles()); assertTrue(!all.playable)
        val l = s.load(all.open("Workout"))
        assertEquals("Workout", l.title); assertEquals(listOf("A", "B"), l.titles())
        l.play(1); assertEquals("context spotify:playlist:p2 spotify:track:t2 2 1", did.last())
        val al = s.load(WatchShelf.key("item", "album", "al_t1", "spotify:album:al_t1", "Album Supernova Love"))
        assertEquals(4, al.rows.size); assertTrue(al.rows.all { it.image != null })
        al.play(0); assertEquals("context spotify:album:al_t1 spotify:track:t1 4 0", did.last())
    }

    /** The user, 12-26, "아티스트 둘인데 하나만 뜨넹": a song by two names both here too. */
    @Test fun aSongByTwoNamesBoth() {
        val f = made("ws8"); val s = shelf(f)
        f.ok("/playlists/p2", Fixtures.playlist("p2", "Workout").put("items", org.json.JSONObject(Fixtures.saved(
            Fixtures.track("t1", "A", "x").put("artists", Fixtures.by("Jeremy Quartus", "n-buna")), Fixtures.track("t2", "B", "y")))).toString())
        val l = s.load(s.load(s.load(s.first()).open("플레이리스트")).open("Workout"))
        assertEquals(listOf("Jeremy Quartus, n-buna", "y"), l.rows.map { it.shown.sub })
    }

    @Test fun thePlaylistsAreFollowedByTheirNextPage() {
        val f = made("ws4"); val s = shelf(f)
        f.ok("/me/playlists?limit=50", org.json.JSONObject(Fixtures.page(Fixtures.playlist("p1", "하나"))).put("next", "https://api.spotify.com/v1/me/playlists?offset=50&limit=50").toString())
        f.ok("/me/playlists?offset=50&limit=50", Fixtures.page(Fixtures.playlist("p9", "둘")))
        val l = s.load(WatchShelf.key("lists", Source.SPOTIFY.prefix))
        val n = l.next!!()
        assertEquals(listOf("둘"), n.titles()); assertEquals(null, n.next)
    }

    @Test fun sharedPlaylistsStandFirstAndPlayFromTheirOwnQueue() {
        val f = made("ws5"); val s = shelf(f)
        val p = UnifiedPlaylists(java.io.File(f.ctx.filesDir, "ws5").apply { deleteRecursively(); mkdirs() }, { "Liked" })
        f.model.playlists = p
        val mine = p.create("섞은 것", null)!!
        p.addEntry(mine.id, UnifiedPlaylists.Entry.fromTrack(com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("spotify:t1"), "A", "x", "", 1000), "spotify:track:t1"))
        val l = s.load(WatchShelf.key("lists", Source.SPOTIFY.prefix))
        assertEquals(listOf("섞은 것", "드라이브"), l.titles().take(2)); assertEquals(listOf("공용 플레이리스트", "Spotify"), l.rows.map { it.shown.head }.filter { it.isNotEmpty() })
        val songs = s.load(l.rows[0].shown.open)
        assertEquals(listOf("A"), songs.titles()); songs.play(0, true); assertEquals("shared 0 true", did.last())
    }

    @Test fun theDevicesOwnMusic() {
        val f = made("ws6"); device(f); val s = shelf(f)
        val root = s.load(WatchShelf.key("root", Source.LOCAL.prefix))
        assertEquals(listOf("모든 노래", "앨범", "strobo"), root.titles()); assertEquals("최근 추가", root.rows[2].shown.head)
        val songs = s.load(root.open("모든 노래")); assertEquals(2, songs.rows.size)
        songs.play(1); assertEquals("local 2 1 null null false", did.last())
        val album = s.load(root.open("strobo")); assertEquals(listOf("踊り子", "東京フラッシュ"), album.titles())
        album.play(0, true); assertEquals("local 2 0 ${album.rows[0].item.albumUri} strobo true", did.last())
    }

    @Test fun itSaysWhyThereIsNothing() {
        val f = made("ws7"); device(f, ok = false); val s = shelf(f)
        val local = s.load(WatchShelf.key("root", Source.LOCAL.prefix))
        assertTrue(local.rows.isEmpty()); assertTrue(local.note.contains("권한")); assertEquals(3, local.sources.size)
        val ytm = s.load(WatchShelf.key("root", Source.YTM.prefix)); assertTrue(ytm.note.contains("로그인")); assertTrue(ytm.sources[2].on)
        assertTrue(s.load(WatchShelf.key("item", "playlist", "gone", "spotify:playlist:gone", "x")).note.isNotEmpty())
        assertTrue(s.load("no key").note.isNotEmpty())
    }
}
