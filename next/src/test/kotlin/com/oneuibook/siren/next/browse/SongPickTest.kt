package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * User 12-13 "공용플리 직접 곡추가 기능 => 바로 검색메뉴 호출해서 체크후 추가하기" (+ "영상으로 올라오는 라이브 버전도
 * 추가 가능하게"): a shared playlist's "곡 추가" opens search in pick mode; songs of every source, YouTube Music videos
 * included, are checked and go in with one Add, in the order checked; a song already there is not added twice; leaving
 * search ends the pick.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SongPickTest {
    private fun setup(name: String): Pair<Fixtures, UnifiedPlaylists> {
        val f = Fixtures(name)
        val pls = UnifiedPlaylists(File(f.ctx.filesDir, name).also { it.deleteRecursively(); it.mkdirs() }, { "Liked" })
        f.model.playlists = pls
        return f to pls
    }

    private val spotify = BrowseItem("track", "sp1", "spotify:track:sp1", "Spotify song", "A", "https://i.scdn.co/image/x", albumName = "Alb")
    private val local = BrowseItem(LocalLibrary.TYPE_TRACK, "local:7", "content://media/external/audio/media/7", "Phone song", "B")
    /** A live performance uploaded as a video (a YouTube Music search row). */
    private val video = BrowseItem(YTM_ROW, "abcDEF12345", "ytm:abcDEF12345", "Song (Live at Budokan)", "C • 1.2M views", durationMs = 300_000L, artistName = "C")

    private fun entry(it: BrowseItem) = UnifiedPlaylists.Entry.fromItem(it)!!

    @Test fun addSongsOpensSearchWithThePickAndAddsEverySourceInOrder() {
        val (f, pls) = setup("song_pick_add")
        val m = f.model
        val p = pls.create("Mix", "")!!
        m.select(Tab.LIBRARY)
        m.open(Route.Shared(p.id))
        m.pickSongsFor(p)
        assertEquals("search opens at once", Tab.SEARCH, m.tab)
        val pick = m.songPick
        assertNotNull(pick)
        assertEquals(p.id, pick!!.playlistId)
        assertEquals("Mix", pick.name)

        assertTrue(pick.toggle(entry(video)))
        assertTrue(pick.toggle(entry(spotify)))
        assertTrue(pick.toggle(entry(local)))
        assertTrue("checked again: unchecked", pick.toggle(entry(spotify)))
        assertFalse(pick.has(spotify.uri))
        assertTrue(pick.toggle(entry(spotify)))
        assertEquals(3, pick.count)

        assertEquals(3, m.finishPick())
        val got = pls.get(p.id)!!.tracks
        assertEquals("in the order checked", listOf(video.uri, local.uri, spotify.uri), got.map { it.uri })
        assertEquals("the video is a YouTube Music entry", UnifiedPlaylists.SRC_YTM, got[0].source)
        assertTrue(got[0].ytm)
        assertTrue(got[1].local)
        assertNull("the pick ends", m.songPick)
        assertEquals("back to the tab the playlist was on", Tab.LIBRARY, m.tab)
        assertEquals("its page still open", Route.Shared(p.id), m.stack().lastOrNull())
        assertEquals(R.string.upl_pick_done, m.menu.notice)
        assertEquals("3", m.menu.noticeArg)
        assertEquals("", m.search.text)
    }

    @Test fun aSongAlreadyInThePlaylistIsNotCheckedOrAddedTwice() {
        val (f, pls) = setup("song_pick_dup")
        val m = f.model
        val p = pls.create("Mix", "")!!
        pls.addEntries(p.id, listOf(entry(spotify)))
        m.pickSongsFor(pls.get(p.id)!!)
        val pick = m.songPick!!
        assertTrue(pick.inPlaylist(spotify.uri))
        assertFalse("not checkable", pick.toggle(entry(spotify)))
        assertEquals(0, pick.count)
        assertEquals("nothing checked: nothing added", 0, m.finishPick())
        assertEquals(1, pls.get(p.id)!!.tracks.size)
    }

    @Test fun leavingSearchEndsThePick() {
        val (f, pls) = setup("song_pick_leave")
        val m = f.model
        val p = pls.create("Mix", "")!!
        m.pickSongsFor(p)
        m.songPick!!.toggle(entry(spotify))
        m.closeSearch()
        assertNull("the search field's ✕", m.songPick)
        assertTrue("nothing added", pls.get(p.id)!!.tracks.isEmpty())

        m.pickSongsFor(p)
        m.select(Tab.SEARCH)
        assertNotNull("search tapped again keeps it", m.songPick)
        m.select(Tab.HOME)
        assertNull("another tab ends it", m.songPick)
    }

    @Test fun onlySongsAndVideosAreCheckable() {
        assertNotNull(UnifiedPlaylists.Entry.fromItem(video))
        assertNull("an album row opens its page", UnifiedPlaylists.Entry.fromItem(BrowseItem("album", "al", "spotify:album:al", "Album")))
        assertNull("an artist row opens its page", UnifiedPlaylists.Entry.fromItem(BrowseItem("artist", "ar", "spotify:artist:ar", "Artist")))
    }
}
