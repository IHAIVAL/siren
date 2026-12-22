package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.browse.UnifiedLibrary.Kind
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** The sources' libraries as one (UNIFIED_MODE_PLAN U4): the same thing in one row, copies left out, the order. */
@RunWith(RobolectricTestRunner::class)
class LibraryMergeTest {
    private val order = listOf(Source.SPOTIFY, Source.YTM, Source.LOCAL)

    private fun spAlbum(id: String, name: String, artist: String) = Items.item(Fixtures.album(id, name, artist))!!
    private fun ytAlbum(id: String, name: String, line: String) = Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_$id", name, line))
    private fun myAlbum(name: String, artist: String) = BrowseItem(LocalLibrary.TYPE_ALBUM, "lalbum:$name", "lalbum:$name", name, artist)
    private fun shown(l: List<LibraryRow>) = l.map { r -> r.item.title + " " + r.sources.joinToString("+") { it.prefix } }

    @Test fun theSameAlbumOfThreeSourcesIsOneRowAndTheyStandByName() {
        val sp = listOf(spAlbum("1", "Lilac", "IU"), spAlbum("2", "Bad Girl", "Kroi"))
        val yt = listOf(ytAlbum("1", "LILAC", "앨범 • IU • 2021"), ytAlbum("9", "Lilac", "앨범 • Someone Else • 2010"))
        val my = listOf(myAlbum("Lilac", "IU"), myAlbum("Ants", "B"))
        val rows = UnifiedLibrary.together(listOf(sp, yt, my), Kind.ALBUMS, order)
        assertEquals(listOf("Ants local", "Bad Girl spotify", "Lilac spotify+ytm+local", "Lilac ytm"), shown(rows))
        assertEquals("spotify:album:1", rows[2].item.uri)
    }

    @Test fun aRowOpensTheFirstOfTheUsersOrder() {
        val sp = listOf(spAlbum("1", "Lilac", "IU"))
        val yt = listOf(ytAlbum("1", "Lilac", "Album • IU • 2021"))
        val rows = UnifiedLibrary.together(listOf(sp, yt), Kind.ALBUMS, listOf(Source.YTM, Source.LOCAL, Source.SPOTIFY))
        assertEquals(listOf("Lilac ytm+spotify"), shown(rows))
    }

    @Test fun oneArtistOfTwoSourcesIsOneRow() {
        val sp = listOf(Items.item(Fixtures.artist("a", "IU"))!!, Items.item(Fixtures.artist("b", "Kroi"))!!)
        val yt = listOf(Ytm.item(YtmItem(YtmKind.ARTIST, "UC1", "IU (아이유)")))
        assertEquals(listOf("IU spotify+ytm", "Kroi spotify"), shown(UnifiedLibrary.together(listOf(sp, yt), Kind.ARTISTS, order)))
    }

    @Test fun thePlaylistsAreTheAppsOwnThenTheServicesWithoutTheCopies() {
        val liked = UnifiedPlaylists.Playlist(UnifiedPlaylists.LIKED_ID, "Liked")
        val own = listOf(liked, UnifiedPlaylists.Playlist("upl_z", "Zoo"), UnifiedPlaylists.Playlist("upl_b", "Beach"))
        val sp = listOf(Fixtures.playlist("copy", "Zoo"), Fixtures.playlist("mine", "Night"), Fixtures.playlist("old", "Gone")).map { Items.item(it)!! }
        val yt = listOf(Ytm.item(YtmItem(YtmKind.PLAYLIST, "VLPL1", "Morning")))
        val copies = mapOf("copy" to "upl_z", "old" to "upl_deleted")
        val rows = UnifiedLibrary.playlists(own, listOf(sp, yt)) { copies[it] }
        assertEquals("each in its own order", listOf("Zoo ", "Beach ", "Night spotify", "Gone spotify", "Morning ytm"), shown(rows))
        assertEquals(listOf("upl_z", "upl_b", null, null, null), rows.map { it.shared })
        assertEquals(listOf("Zoo ", "Beach "), shown(UnifiedPages.chosen(rows, UnifiedPages.SHARED)))
        assertEquals(listOf("Morning ytm"), shown(UnifiedPages.chosen(rows, "ytm")))
        assertEquals(rows, UnifiedPages.chosen(rows, ""))
    }

    @Test fun aSourcesChipShowsAndOpensThatSourcesOwn() {
        val rows = UnifiedLibrary.together(listOf(listOf(spAlbum("1", "Lilac", "IU"), spAlbum("2", "Ants", "B")), listOf(ytAlbum("1", "Lilac", "앨범 • IU • 2021"))), Kind.ALBUMS, order)
        val yt = UnifiedPages.chosen(rows, "ytm")
        assertEquals(listOf("Lilac ytm+spotify"), shown(yt))
        assertEquals("ytm:MPREb_1", yt[0].item.uri)
        assertTrue(UnifiedPages.chosen(rows, "local").isEmpty())
    }

    @Test fun aSharedPlaylistSaysHowManySongsEachSourcePlays() {
        val p = UnifiedPlaylists.Playlist("upl_1", "Zoo", tracks = listOf(Entry("ytm", "a"), Entry("spotify", "b"), Entry("spotify", "c"), Entry("local", "4")))
        assertEquals("Spotify 2 · YouTube Music 1 · My music 1", UnifiedLibrary.counts(p, "My music"))
        assertEquals(null, UnifiedLibrary.counts(p.copy(tracks = emptyList()), "My music"))
    }

    @Test fun aLikedSongOfTwoSourcesIsOneRow() {
        val dir = File(RuntimeEnvironment.getApplication().filesDir, "library_merge").also { it.deleteRecursively(); it.mkdirs() }
        val pl = UnifiedPlaylists(dir, { "Liked" })
        fun e(source: String, id: String, uri: String, title: String, ms: Long) = Entry(source, id, uri, title, "Kroi", durationMs = ms)
        pl.addEntries(UnifiedPlaylists.LIKED_ID, emptyList())
        pl.importLiked(listOf(e("ytm", "abcdefghijk", "ytm:abcdefghijk", "SPIN", 215_000), e("spotify", "x", "spotify:track:x", "Other", 200_000),
            e("spotify", "s", "spotify:track:s", "SPIN", 214_000), e("local", "7", "content://media/7", "SPIN", 300_000)))
        val p = pl.get(UnifiedPlaylists.LIKED_ID)!!
        val rows = UnifiedLibrary.songs(p, pl.together(p.id, null), order)
        assertEquals(listOf("SPIN spotify+ytm", "Other spotify", "SPIN local"), shown(rows))
        assertTrue(pl.together("upl_none", null).isEmpty())
    }
}
