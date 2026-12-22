package com.oneuibook.siren.next.browse

import android.database.MatrixCursor
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executor

/**
 * 0.0.17 recent-local L1–L4 (user "최근 재생 수정은 잘 먹혔다. 근데 로컬음악 재생한것도 뜨면 좋겠네"): on-device albums and
 * artists played go into home's 최근 재생, mixed with Spotify's places by when they played; a song played without a place
 * goes in as its album; an album gone from the phone or music that may not be read makes no tile.
 */
@RunWith(RobolectricTestRunner::class)
class RecentLocalTest {

    private fun library(f: Fixtures, permitted: () -> Boolean = { true }): LocalLibrary {
        // id, title, artist, album, album id, duration, added, track, album artist
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "strobo", 10L, 200_000L, 300L, 1, "Vaundy"))
            addRow(arrayOf<Any?>(2L, "東京フラッシュ", "Vaundy", "strobo", 10L, 200_000L, 300L, 2, "Vaundy"))
            addRow(arrayOf<Any?>(3L, "Solo", "Other", "Other", 12L, 90_000L, 100L, 1, null))
        } }
        return PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = permitted).also { it.load(); f.model.local = it }
    }

    private fun state(id: TrackId, uri: String?, name: String = "", kind: ContextKind = ContextKind.ALBUM) = PlayerState(
        track = Track(id, "Song", "Vaundy", "strobo", 200_000, "content://art/$id"),
        context = PlayContext(kind, name, null, uri), playback = Playback(playing = true, positionMs = 0, reportedAtMs = 0, durationMs = 200_000))

    @Test fun deviceAlbumAndSpotifyPlaylistMixByWhenTheyPlayed() {
        val f = Fixtures("recent_local1")
        f.library()
        val lib = library(f)
        val m = f.model
        m.onState(state(TrackId("spotify:t1"), "spotify:playlist:p1", "드라이브", ContextKind.PLAYLIST), now = 0)
        m.onState(state(TrackId("local:1"), "lalbum:10", "strobo"), now = 1000)
        m.onState(state(TrackId("local:3"), "lartist:Other", "Other", ContextKind.ARTIST), now = 2000)
        assertEquals(listOf("lartist:Other", "lalbum:10", "spotify:playlist:p1"), m.seen().map { it.uri })
        val l = HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), m.seen(), 8, "Liked", m::localPlace)
        assertEquals("newest first, then Spotify's history", listOf("lartist:Other", "lalbum:10", "p1"), l.take(3).map { it.id })
        assertEquals(LocalLibrary.TYPE_ARTIST, l[0].type)
        assertEquals(LocalLibrary.TYPE_ALBUM, l[1].type)
        assertEquals("strobo", l[1].title)
        assertEquals("the picture kept when it played (no reading)", m.seen()[1].image, l[1].image)
        assertTrue(lib.tracksFor("lalbum:10").size == 2)
        assertTrue("eight at most in all", l.size <= 8)
        // (a tap on the device album from the Spotify home opens its page)
        m.openItem(l[1], null)
        assertEquals(Route.Detail(l[1]), m.stack().last())
    }

    @Test fun aSongPlayedWithoutAPlaceGoesInAsItsAlbum() {
        val f = Fixtures("recent_local2")
        library(f)
        val m = f.model
        m.onState(state(TrackId("local:2"), null, kind = ContextKind.NONE), now = 0)
        assertEquals("lalbum:10", m.seen().first().uri)
        assertEquals("strobo", m.seen().first().title)
        val v = m.seenVersion
        m.onState(state(TrackId("local:2"), null, kind = ContextKind.NONE), now = 500)
        assertEquals("the same song: not again", v, m.seenVersion)
    }

    @Test fun aGoneAlbumOrNoPermissionMakesNoTile() {
        val f = Fixtures("recent_local3")
        f.library()
        var allowed = true
        library(f) { allowed }
        val m = f.model
        m.notePlaying("lalbum:99", "Deleted album", null)
        m.notePlaying("lalbum:10", "strobo", null)
        fun tiles() = HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), m.seen(), 8, "Liked", m::localPlace).map { it.id }
        assertFalse("gone from the phone", "lalbum:99" in tiles())
        assertTrue("lalbum:10" in tiles())
        allowed = false
        m.local!!.reload()
        assertFalse("no permission: no device tiles", "lalbum:10" in tiles())
    }

    /**
     * 2.11.1 (user 12-15 "메인 홈에 통합 플리 안나오는거 아직도 그러네"): a shared playlist played goes into 최근 재생 (0.20.0's
     * RecentSeen kept "upl:"; Next dropped it), with its name and cover as they are now; a tap opens its page; deleted, no tile.
     */
    @Test fun aSharedPlaylistPlayedIsARecentTile() {
        val f = Fixtures("recent_shared")
        f.library()
        val m = f.model
        val dir = java.io.File(f.ctx.filesDir, "recent_shared").also { it.deleteRecursively(); it.mkdirs() }
        val pls = com.oneuibook.siren.next.playlist.UnifiedPlaylists(dir, { "Liked" })
        m.playlists = pls
        val p = pls.create("괴꽃", "")!!
        val uri = com.oneuibook.siren.next.playlist.UnifiedPlaylists.URI_PREFIX + p.id
        m.onState(state(TrackId("spotify:t1"), "spotify:playlist:p1", "드라이브", ContextKind.PLAYLIST), now = 0)
        m.onState(state(TrackId("spotify:t2"), uri, "괴꽃", ContextKind.PLAYLIST), now = 1000)
        assertEquals("kept as it played", uri, m.seen().first().uri)
        pls.rename(p.id, "괴꽃 2", null)
        fun tiles() = HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), m.seen(), 8, "Liked", m::localPlace, m::sharedPlace)
        val l = tiles()
        assertEquals("newest first", uri, l[0].uri)
        assertEquals("its name as it is now", "괴꽃 2", l[0].title)
        m.openItem(l[0], null)
        assertEquals("a tap opens the shared playlist's own page", Route.Shared(p.id), m.stack().last())
        pls.delete(p.id)
        assertFalse("deleted: no tile", tiles().any { it.uri == uri })
    }

    @Test fun applePlacesStayOffTheSpotifyHome() {
        val f = Fixtures("recent_apple")
        f.library()
        // (Apple Music playback removed 12-12: an Apple place is no longer kept, and one kept from before is left out)
        f.model.notePlaying("apple:album:l.A1", "strobo", null)
        assertTrue(f.model.seen().none { it.uri.startsWith("apple:") })
        f.prefs.edit().putString("home_seen", "[[\"apple:album:l.A1\",\"strobo\",\"\"]]").apply()
        val again = BrowseModel(f.spotify, f.prefs, { true }, f.now)
        val l = HomeRows.recentPlaces(f.spotify, f.spotify.page(HomeRows.RECENT), again.seen(), 8, "Liked")
        assertFalse(l.any { it.uri.startsWith("apple:") || it.id == "l.A1" })
        assertTrue("and Spotify was not asked for it", f.sent.none { it.contains("l.A1") })
    }
}
