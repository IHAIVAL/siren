package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.ytm.Ytm
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a card says under its name, and whom a menu can look for (docs/FULL_SPEC_PLAN.md C4). */
@RunWith(RobolectricTestRunner::class)
class CardLineTest {
    private fun album(type: String, date: String = "2023-05-01", by: String = "Vaundy") = BrowseItem("album", "a", "spotify:album:a", "strobo", by, albumType = type, releaseDate = date)

    @Test fun anAlbumsCardSaysItsKindAndYear() {
        assertEquals(R.string.np_type_album, CardLine.kind(album("album")))
        assertEquals(R.string.np_type_compilation, CardLine.kind(album("compilation")))
        assertEquals("Vaundy · 앨범 · 2023", CardLine.of(album("album"), "앨범"))
        // Spotify gives an EP as a single: six songs of one make no EP of it
        val ep = Items.item(JSONObject("""{"type":"album","id":"e","uri":"spotify:album:e","name":"six songs","album_type":"single","total_tracks":6,"release_date":"2021","artists":[{"name":"A"}]}"""))!!
        assertEquals(R.string.np_type_single, CardLine.kind(ep))
        assertEquals("A · 싱글 · 2021", CardLine.of(ep, "싱글"))
    }

    @Test fun whatTheListDoesNotSayIsNotMadeUp() {
        assertNull(CardLine.kind(album("")))
        assertNull("only appears on it", CardLine.kind(album("appears_on")))
        assertEquals("Vaundy", CardLine.of(album("", ""), null))
        assertEquals("no artist, no stray dot", "앨범 · 2023", CardLine.of(album("album", by = ""), "앨범"))
        assertEquals("", CardLine.of(album("", "", ""), null))
        assertEquals("a date that is none", "Vaundy", CardLine.of(album("", "0"), null))
        val list = BrowseItem("playlist", "p", "spotify:playlist:p", "Mix", "Me", releaseDate = "2023-01-01", albumType = "album")
        assertEquals("another thing keeps its line", "Me", CardLine.of(list, null)); assertNull(CardLine.kind(list))
        assertEquals("YouTube Music's own words", "싱글 • Coda", CardLine.of(BrowseItem(Ytm.TYPE_ALBUM, "m", "ytm:m", "x", "싱글 • Coda", albumType = "single", releaseDate = "2013"), null))
    }

    @Test fun theMakerIsTheFirstOfSeveral() {
        val five = listOf("YOASOBI", "Ado", "Vaundy", "Eve", "imase").map { ByArtist(it, "") }
        assertEquals("YOASOBI", CardLine.maker(BrowseItem("track", "t", "spotify:track:t", "x", five.joinToString(", ") { it.name }, artists = five)))
        assertEquals("비비", CardLine.maker(BrowseItem(LocalLibrary.TYPE_TRACK, "1", "content://1", "밤양갱", "비비", artistName = "비비")))
        assertEquals("Vaundy", CardLine.maker(album("album").copy(artistName = "Vaundy")))
        assertNull("nobody is named", CardLine.maker(BrowseItem("track", "t", "spotify:track:t", "", "")))
        assertNull("nobody is named", CardLine.maker(BrowseItem("track", "t", "spotify:track:t", "x", "", artistName = "  ")))
        assertNull("a playlist", CardLine.maker(BrowseItem("playlist", "p", "spotify:playlist:p", "Mix", "Me", artistName = "Me")))
    }
}
