package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Liked songs first in the search (user 12-27): which likes a term finds, and where they stand among the answers. */
class SearchLikedTest {
    private fun like(title: String, artist: String, id: String = title, src: String = UnifiedPlaylists.SRC_SPOTIFY) =
        Entry(src, id, if (src == UnifiedPlaylists.SRC_YTM) "ytm:$id" else "spotify:track:$id", title, artist, durationMs = 200_000)
    private fun item(e: Entry) = BrowseItem("track", e.id, e.uri, e.title, e.artist, durationMs = e.durationMs)
    private fun find(q: String, vararg l: Entry) = SearchLiked.find(q, l.toList(), ::item).map { it.title }

    @Test fun aTermFindsTitlesAndArtistsTheBestFitFirst() {
        val l = arrayOf(like("Say Lemon", "A"), like("Yellow", "Lemon Tree"), like("Lemonade", "B"), like("Lemon", "米津玄師"), like("Other", "C"))
        assertEquals("title, its start, a word in it, the artist", listOf("Lemon", "Lemonade", "Say Lemon", "Yellow"), find("lemon", *l))
        assertEquals("nothing for a term none has", emptyList<String>(), find("orange", *l))
        assertEquals("the newest like first where they fit alike", listOf("b", "a"), find("Vaundy", like("b", "Vaundy"), like("a", "Vaundy")))
        assertEquals("words of the title and the artist", listOf("Lemon"), find("lemon 米津", *l))
        assertEquals("both words are needed", emptyList<String>(), find("lemon Vaundy", *l))
    }

    @Test fun lettersAreToldAsTheyAreRead() {
        assertEquals("no accent, no case", listOf("Déjà Vu"), find("deja vu", like("Déjà Vu", "x")))
        assertEquals("full width", listOf("ＹＯＡＳＯＢＩ"), find("yoasobi", like("ＹＯＡＳＯＢＩ", "x")))
        assertEquals("spaces do not matter", listOf("밤 편지"), find("밤편지", like("밤 편지", "아이유")))
        assertEquals("inside a 한글 or Japanese name", listOf("怪獣の花唄"), find("花唄", like("怪獣の花唄", "Vaundy")))
        assertEquals("not inside a Latin word", emptyList<String>(), find("art", like("Heart", "x")))
        assertEquals("が is not か", emptyList<String>(), find("か", like("が", "x")))
        assertEquals("only marks find nothing", emptyList<String>(), find("!!", like("!!", "x")))
        assertEquals("only so many", SearchLiked.MAX, SearchLiked.find("song", (1..50).map { like("Song $it", "x") }, ::item).size)
    }

    private val both = listOf(Source.LOCAL, Source.SPOTIFY)
    private fun song(i: Int) = BrowseItem("track", "s$i", "spotify:track:s$i", "Song $i", "Vaundy", durationMs = 200_000L + i * 10_000)
    private fun answer(n: Int, top: String? = null) = Answer(Found("Vaundy", songs = Found.songs(Source.SPOTIFY, (1..n).map(::song)),
        artists = if (top == null) listOf(Hit(Source.SPOTIFY, BrowseItem("artist", "v", "spotify:artist:v", "Vaundy"), SearchKind.ARTISTS)) else emptyList(), top = top), sent = true)
    private fun liked(vararg i: Int) = LikedFound.of("Vaundy", both, i.map(::song))
    private fun ui(sent: Boolean, liked: LikedFound?, s: Answer?, q: String = "Vaundy", kind: SearchKind? = null, picking: Boolean = false, cols: Int = 1) =
        SearchUi.of(SearchAsk(q, sent, SearchScope.ALL, both, kind, picking, cols), emptyList(), liked = liked) { if (it == Source.LOCAL) Answer(Found(q), sent = sent) else s }
    private fun ids(l: List<Hit>) = l.map { it.item.id }

    @Test fun theLikedSongsStandFirstAndEachOnce() {
        val done = ui(true, liked(7, 2), answer(8))
        assertEquals(listOf("s7", "s2"), ids(done.liked))
        assertEquals("the others under them", listOf("s1", "s3", "s4", "s5"), ids(done.songs))
        assertEquals("spotify:artist:v", done.top?.item?.uri)
        val typing = ui(false, liked(7, 2, 5), answer(8))
        assertEquals("fewer while typing", listOf("s7", "s2"), ids(typing.liked))
        assertEquals(listOf("s1", "s3", "s4"), ids(typing.songs))
        assertEquals("three on a phone", 3, ui(true, liked(1, 2, 3, 4, 5), answer(8)).liked.size)
        assertEquals("four on a wide page", 4, ui(true, liked(1, 2, 3, 4, 5), answer(8), cols = 2).liked.size)
        assertTrue("the rest behind the songs' line", ui(true, liked(1, 2, 3, 4), answer(4)).allSongs)
        assertEquals("all of them, then the others", listOf("s6", "s5", "s4", "s3", "s1", "s2"), ids(ui(true, liked(6, 5, 4, 3), answer(6), kind = SearchKind.SONGS).rows))
    }

    @Test fun nothingChangesWithoutAMatch() {
        for (sent in listOf(false, true)) {
            val was = ui(sent, null, answer(8)); val now = ui(sent, LikedFound("Vaundy", both), answer(8))
            assertTrue(now.liked.isEmpty())
            assertEquals(ids(was.songs), ids(now.songs)); assertEquals(was.top?.key, now.top?.key); assertEquals(was.allSongs, now.allSongs)
        }
        assertTrue("songs picked for a shared playlist stay each source's", ui(true, liked(1), answer(8), picking = true).liked.isEmpty())
        assertTrue("another term's are not this one's", ui(true, liked(1), answer(8), q = "Vaund").liked.isEmpty())
    }

    @Test fun aLikedTopResultIsNotTwice() {
        val u = ui(true, liked(3), answer(8, top = "spotify:track:s3"))
        assertEquals(listOf("s3"), ids(u.liked))
        assertEquals("the card is the next best", "s1", u.top?.item?.id)
        assertFalse(u.songs.any { it.item.id in setOf("s3", "s1") })
        val alone = ui(true, liked(1), answer(1, top = "spotify:track:s1"))
        assertNull(alone.top); assertTrue(alone.songs.isEmpty()); assertFalse(alone.nothing)
    }

    /** They are there before the sources are, and no answer moves or changes them. */
    @Test fun anAnswerMovesNoLikedSong() {
        for (sent in listOf(false, true)) {
            val before = ui(sent, liked(7, 2), Answer(null, asking = true, sent = sent))
            val after = ui(sent, liked(7, 2), answer(8))
            assertEquals(listOf("s7", "s2"), ids(before.liked))
            assertEquals(before.liked.map { it.key }, after.liked.map { it.key })
        }
        assertFalse("found although the source has nothing", ui(true, liked(2), Answer(Found("Vaundy"), sent = true)).nothing)
        val faint = ui(false, liked(2), Answer(answer(8).found, asking = true))
        assertFalse(faint.isFaint(faint.liked[0]))
    }

    /** The same song liked on YouTube Music and found on Spotify is one row, with both marks. */
    @Test fun aSongOfTwoSourcesIsOneRow() {
        val yt = like("Song 2", "Vaundy", "yt2", UnifiedPlaylists.SRC_YTM).copy(durationMs = 220_000)
        val l = LikedFound.of("Vaundy", both + Source.YTM, listOf(yt.toItem()))
        val u = ui(true, l, answer(8))
        assertEquals(1, u.liked.size)
        assertEquals(setOf(Source.YTM, Source.SPOTIFY), u.liked[0].marks.map { it }.toSet())
        assertFalse(u.songs.any { it.item.id == "s2" })
        assertTrue("its ✓, by YouTube Music's like alone", SearchParts.isLiked(u.liked[0], setOf("ytm:yt2")))
        assertFalse(SearchParts.isLiked(u.liked[0], setOf("ytm:other")))
    }
}
