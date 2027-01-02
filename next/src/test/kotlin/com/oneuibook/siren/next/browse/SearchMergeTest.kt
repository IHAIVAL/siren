package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Search redesign S3: "전체" with YouTube Music in it. The same song is one row whatever sources have it, and what
 * YouTube Music brings after the others moves nothing that is on the page.
 */
class SearchMergeTest {
    private val q = "Vaundy"
    private fun file(id: String, title: String, artist: String = "Vaundy", sec: Int = 200) = BrowseItem("ltrack", "local:$id", "content://$id", title, artist, artistName = artist, durationMs = sec * 1000L)
    private fun track(id: String, title: String, artist: String = "Vaundy", sec: Int = 200) = BrowseItem("track", id, "spotify:track:$id", title, artist, artistName = artist, durationMs = sec * 1000L)
    private fun yt(id: String, title: String, artist: String = "Vaundy", sec: Int = 200) = YtmItem(YtmKind.SONG, id, title, "노래 • $artist", artist, durationMs = sec * 1000L, videoType = "MUSIC_VIDEO_TYPE_ATV")
    private fun card(src: Source, id: String, title: String, kind: SearchKind) = Hit(src, BrowseItem(kind.name.lowercase(), id, src.prefix + ":x:$id", title, "x"), kind)

    private fun local(vararg l: BrowseItem) = Found.ofLocal(q, l.toList())
    private fun spotify(l: List<BrowseItem>, shelves: Boolean = true, top: String? = null) = Found(q, songs = Found.songs(Source.SPOTIFY, l),
        albums = if (shelves) listOf(card(Source.SPOTIFY, "a1", "strobo", SearchKind.ALBUMS), card(Source.SPOTIFY, "a2", "replica", SearchKind.ALBUMS)) else emptyList(),
        artists = if (shelves) listOf(card(Source.SPOTIFY, "v", "Vaundy", SearchKind.ARTISTS)) else emptyList(), top = top)
    private fun ytm(vararg l: YtmItem) = Found(q, songs = Found.ytm(l.toList(), SearchKind.SONGS), videos = Found.ytm(listOf(yt("mv1", "MV").copy(kind = YtmKind.VIDEO)), SearchKind.VIDEOS),
        albums = listOf(card(Source.YTM, "y1", "strobo+", SearchKind.ALBUMS)), artists = listOf(card(Source.YTM, "yv", "Vaundy", SearchKind.ARTISTS)),
        playlists = listOf(card(Source.YTM, "yp", "Vaundy mix", SearchKind.PLAYLISTS)), top = "ytm:x:yv")

    private val here = SearchAvail(local = true, spotify = true, ytm = true)
    private fun ui(l: Answer?, s: Answer?, y: Answer?, kind: SearchKind? = null, picking: Boolean = false, sent: Boolean = true, ytmFirst: Boolean = false, avail: SearchAvail = here, cols: Int = 1, kindList: Found? = null): SearchUi =
        SearchUi.of(SearchAsk(q, sent, SearchScope.ALL, SearchPlan.order(SearchPlan.sections(SearchScope.ALL, avail), ytmFirst), kind, picking, cols), emptyList(), kindList = kindList) {
            when (it) { Source.LOCAL -> l; Source.SPOTIFY -> s; Source.YTM -> y }
        }
    private fun ok(f: Found) = Answer(f, sent = true)
    private val wait = Answer(null, asking = true)

    private fun pairOf(a: BrowseItem, b: YtmItem) = SearchMerge.of(listOf(Found.songs(Source.SPOTIFY, listOf(a)), Found.ytm(listOf(b), SearchKind.SONGS))).let { it[0][0].song === it[1][0].song }

    @Test fun theSameSongIsOneAndAnotherTakeIsNot() {
        assertTrue(pairOf(track("1", "踊り子", sec = 229), yt("a", "踊り子", sec = 230)))
        assertTrue("a length YouTube Music did not give", pairOf(track("1", "踊り子", sec = 229), yt("a", "踊り子", sec = 0)))
        assertTrue("the artist in another script (the core's rule)", pairOf(track("1", "チーム友達", "千葉雄喜", 150), yt("a", "チーム友達", "Yuki Chiba", 151)))
        assertFalse("a live take", pairOf(track("1", "怪獣の花唄", sec = 225), yt("a", "怪獣の花唄 (Live)", sec = 225)))
        assertFalse("a cover", pairOf(track("1", "怪獣の花唄", sec = 225), yt("a", "怪獣の花唄 (Cover)", "someone", 225)))
        assertFalse("another song", pairOf(track("1", "怪獣の花唄", sec = 225), yt("a", "Tokyo Flash", sec = 225)))
        assertFalse("the name alone, far apart in length", pairOf(track("1", "Tokyo Flash", sec = 225), yt("a", "Tokyo Flash", sec = 330)))
    }

    @Test fun aSongSeveralSourcesHavePlaysFromTheOneTheUsersOrderGives() {
        val before = SearchMerge.first
        try {
            val row = ui(ok(local(file("1", "踊り子"))), ok(spotify(listOf(track("s1", "踊り子")))), ok(ytm(yt("y1", "踊り子"))), kind = SearchKind.SONGS).rows[0]
            SearchMerge.first = { has -> listOf(Source.YTM, Source.LOCAL, Source.SPOTIFY).first { it in has } }
            assertEquals("ytm:y1", row.plays.item.uri)
            SearchMerge.first = { Source.LOCAL }
            assertSame(row, row.plays)
        } finally { SearchMerge.first = before }
    }

    @Test fun oneRowWithEveryMarkPlaysFromSpotifyThenYouTubeMusicThenThePhone() {
        val l = ok(local(file("1", "踊り子"), file("2", "Only Here")))
        val s = ok(spotify(listOf(track("s1", "踊り子"), track("s2", "Tokyo Flash"))))
        val y = ok(ytm(yt("y1", "踊り子"), yt("y2", "Only Here"), yt("y3", "napori")))
        val rows = ui(l, s, y, kind = SearchKind.SONGS).rows
        assertEquals(listOf("踊り子", "Only Here", "Tokyo Flash", "napori"), rows.map { it.item.title })
        assertEquals(listOf(Source.LOCAL, Source.SPOTIFY, Source.YTM), rows[0].marks)
        assertEquals("the phone's row stays the row", Source.LOCAL, rows[0].src)
        assertEquals("spotify:track:s1", rows[0].plays.item.uri)
        assertEquals("among Spotify's songs", 0, rows[0].plays.at)
        assertEquals("ytm:y2", rows[1].plays.item.uri)
        assertEquals("y2", rows[1].plays.ytm?.id)
        assertSame(rows[3], rows[3].plays)
        assertEquals("no two rows share a key", rows.size, rows.map { it.key }.toSet().size)
    }

    /** Whatever each source has, with one column or three: what stood before YouTube Music's answer stands where it stood. */
    @Test fun youTubeMusicsLateAnswerMovesNothing() {
        val names = listOf("踊り子", "Tokyo Flash", "napori", "不可幸力", "東京フラッシュ", "花占い", "しわあわせ", "怪獣の花唄")
        for (nl in listOf(0, 1, 3)) for (ns in listOf(0, 1, 2, 3, 4, 8)) for (cols in listOf(1, 3)) for (shelves in listOf(true, false)) {
            val l = ok(local(*(0 until nl).map { file("$it", names[it]) }.toTypedArray()))
            val s = ok(spotify((0 until ns).map { track("s$it", names[it + 1 - 1]) }, shelves))
            val y = ok(ytm(*names.reversed().mapIndexed { i, t -> yt("y$i", t) }.toTypedArray(), yt("y9", "Only There")))
            val a = ui(l, s, wait, cols = cols); val b = ui(l, s, y, cols = cols); val f = ui(l, s, Answer(null, sent = true, failed = SearchFailure(SearchProblem.FAILED)), cols = cols)
            val at = "$nl files, $ns songs, $cols, $shelves"
            assertEquals(at, SearchUi.View.RESULTS, a.view)
            if (ns > 0 || shelves) {
                assertFalse("the card does not wait: $at", a.topBone)
                assertEquals("nor change: $at", a.top?.key, b.top?.key)
                assertEquals(at, a.songs.map { it.key }, b.songs.map { it.key }.take(a.songs.size))
                assertEquals("where rows may still come their places are kept: $at", if (cols == 3) 8 else 4, a.songs.size + a.songBones)
            }
            val before = a.shelves.filter { !it.late }; val after = b.shelves.filter { !it.late }
            assertEquals("no shelf between the others: $at", before.map { it.kind }, after.map { it.kind })
            for ((x, z) in before.zip(after)) assertEquals("cards come at the end: $at", x.hits.map { it.key }, z.hits.map { it.key }.take(x.hits.size))
            assertTrue("no bones under shelves: $at", a.shelves.isEmpty() || !a.shelfBone)
            assertEquals("no song twice: $at", b.songs.size, b.songs.distinctBy { it.song }.size)
            assertEquals("and a failure takes nothing away: $at", a.top?.key ?: f.top?.key, f.top?.key)
        }
    }

    @Test fun spotifysRowsShowWithoutYouTubeMusicsAndYouTubeMusicsWaitForSpotifys() {
        val s = ok(spotify((1..8).map { track("s$it", "Song $it") }))
        val y = ok(ytm(yt("y1", "Song 1"), yt("y2", "Other")))
        val first = ui(ok(local()), s, wait)
        assertEquals(4, first.songs.size)
        assertEquals("nothing waits", 0, first.songBones)
        assertTrue("the line to all the songs", first.allSongs)
        val held = ui(ok(local()), wait, y)
        assertTrue("Spotify's places are kept", held.topBone && held.songs.isEmpty() && held.songBones == 4)
        // waited for long enough: YouTube Music leads, and Spotify's rows come after its own
        val led = ui(ok(local()), wait, y, ytmFirst = true)
        assertEquals("ytm:x:yv", led.top?.item?.uri)
        assertEquals(listOf("Song 1", "Other"), led.songs.map { it.item.title })
        val then = ui(ok(local()), s, y, ytmFirst = true)
        assertEquals("ytm:x:yv", then.top?.item?.uri)
        assertEquals(led.songs.map { it.key }, then.songs.map { it.key }.take(2))
        assertEquals("spotify:track:s1", then.songs[0].plays.item.uri)
        // Spotify failed: at once
        val failed = ui(ok(local()), Answer(null, sent = true, failed = SearchFailure(SearchProblem.WAIT, 429, 3000)), y)
        assertEquals("ytm:x:yv", failed.top?.item?.uri)
        assertEquals(listOf(Source.SPOTIFY), failed.failed.map { it.first })
    }

    /** An earlier term's YouTube Music rows never keep the new term's page back, nor stand among its rows. */
    @Test fun anEarlierTermsYouTubeMusicRowsAreLeftOut() {
        val old = ok(Found("Vaund", songs = Found.ytm(listOf(yt("old", "Old")), SearchKind.SONGS))).waiting(q, asking = true, forSent = true)
        val u = ui(ok(local()), ok(spotify(listOf(track("s1", "Song 1")))), old)
        assertEquals(SearchUi.View.RESULTS, u.view)
        assertTrue(u.songs.none { it.src == Source.YTM } && u.faint.isEmpty())
        assertEquals("its new rows' places", 3, u.songBones)
    }

    @Test fun theTopResultWearsItsMarksAndIsNoRowAgain() {
        val s = ok(spotify(listOf(track("s1", "踊り子"), track("s2", "Tokyo Flash")), top = "spotify:track:s1"))
        val u = ui(ok(local(file("1", "踊り子"))), s, ok(ytm(yt("y1", "踊り子"), yt("y2", "napori"))))
        assertEquals("spotify:track:s1", u.top?.item?.uri)
        assertEquals(listOf(Source.LOCAL, Source.SPOTIFY, Source.YTM), u.top?.marks)
        assertEquals(listOf("Tokyo Flash", "napori"), u.songs.map { it.item.title })
    }

    @Test fun videosAndYouTubeMusicsOwnShelvesAreLastAndTheChipIsThereOnlyWithIt() {
        val s = ok(spotify((1..8).map { track("s$it", "Song $it") }))
        val y = ok(ytm(yt("y1", "Song 1")))
        val u = ui(ok(local()), s, y)
        assertEquals(listOf(SearchKind.PLAYLISTS), u.shelves.filter { it.late }.map { it.kind })
        assertEquals(1, u.videos.size)
        assertTrue(SearchKind.VIDEOS in u.kinds)
        assertEquals("a kind's list: YouTube Music's after Spotify's", listOf(Source.SPOTIFY, Source.SPOTIFY, Source.YTM), ui(ok(local()), s, y, kind = SearchKind.ALBUMS).rows.map { it.src })
        val out = ui(ok(local()), s, null, avail = here.copy(ytm = false))
        assertFalse(SearchKind.VIDEOS in out.kinds)
        assertEquals("signed out: nothing waits for it", 0, out.songBones)
        assertFalse(out.shelfBone)
    }

    @Test fun songsPickedForAPlaylistStayOneRowASource() {
        val u = ui(ok(local(file("1", "踊り子"))), ok(spotify(listOf(track("s1", "踊り子")))), ok(ytm(yt("y1", "踊り子"))), picking = true)
        assertEquals(listOf(Source.LOCAL, Source.SPOTIFY, Source.YTM), u.songs.map { it.src })
        assertTrue(u.songs.all { it.plays === it })
        assertNull(u.top)
    }

    /**
     * What is worked out before an answer is shown, at the page's largest (a term that fits thousands of files). The tests
     * run the core unoptimized (about ten times slower than the app's), so the bound only keeps it from growing wild.
     */
    @Test fun mergingTheLargestAnswersStaysBounded() {
        val l = Found.songs(Source.LOCAL, (0 until 3000).map { file("$it", "Song $it (feat. A)", "Artist ${it % 7}") })
        fun s(k: Int) = Found.songs(Source.SPOTIFY, (0 until 8).map { track("s$k$it", "Song ${it * 11}", "Artist ${it * 11 % 7}") })
        fun y(k: Int) = Found.ytm((0 until 40).map { yt("y$k$it", "Song ${it * 3}", "Artist ${it * 3 % 7}") }, SearchKind.SONGS)
        fun ms(from: Int, lists: (Int) -> List<List<Hit>>): Double =
            (from until from + 10).map { k -> val x = lists(k); val t0 = System.nanoTime(); SearchMerge.of(x); (System.nanoTime() - t0) / 1e6 }.sorted()[5]
        repeat(5) { SearchMerge.of(listOf(l, s(it), y(it))) }
        val spotify = ms(10) { listOf(l, s(it)) }
        val far = ms(20) { listOf(s(it), y(it)) }
        val all = ms(30) { listOf(l, s(it), y(it)) }
        println("merge, median: 3000 files + 8 $spotify ms; 8 + 40 $far ms; 3000 files + 8 + 40 $all ms")
        assertTrue("$all", all < 3000)
    }

    private fun artist(src: Source, id: String, name: String) = Hit(src, BrowseItem("artist", id, (if (src == Source.YTM) "ytm:" else "spotify:artist:") + id, name), SearchKind.ARTISTS)
    private fun album(src: Source, id: String, title: String, by: String = "Vaundy", year: String = "2020", type: String = "album") =
        Hit(src, BrowseItem("album", id, (if (src == Source.YTM) "ytm:" else "spotify:album:") + id, title, if (src == Source.YTM) "앨범 • $by • $year" else by, artistName = by, releaseDate = year, albumType = type), SearchKind.ALBUMS)
    /** One song both have, by [sArtist] on [sAlbum] there and [yArtist] on [yAlbum] here. */
    private fun shared(sArtist: String, yArtist: String, sAlbum: String = "", yAlbum: String = ""): List<List<Hit>> = SearchMerge.of(listOf(
        Found.songs(Source.SPOTIFY, listOf(track("1", "踊り子").copy(artistUri = "spotify:artist:$sArtist", albumUri = if (sAlbum.isEmpty()) "" else "spotify:album:$sAlbum"))),
        Found.ytm(listOf(yt("a", "踊り子").copy(artistId = yArtist, albumId = yAlbum)), SearchKind.SONGS)))

    @Test fun anArtistTwoSourcesSurelyHaveIsOneCard() {
        val lists = listOf(listOf(artist(Source.SPOTIFY, "v", "Vaundy"), artist(Source.SPOTIFY, "w", "Vaundy")), listOf(artist(Source.YTM, "UCv", "VAUNDY"), artist(Source.YTM, "UCx", "Other")))
        val one = SearchMerge.cards(lists, shared("v", "UCv"))
        assertEquals("the one the shared song is by, not the other of that name", listOf(listOf(Source.SPOTIFY, Source.YTM), listOf(Source.SPOTIFY)), one[0].map { it.marks })
        assertEquals(listOf("Other"), one[1].map { it.item.title })
        assertSame("a tap opens the first source's", one[0][0], one[0][0].plays)
        assertEquals("no song ties them: a name is not enough", lists.map { it.size }, SearchMerge.cards(lists, listOf(emptyList(), emptyList())).map { it.size })
        assertEquals("the shared song is another's", lists.map { it.size }, SearchMerge.cards(lists, shared("z", "UCz")).map { it.size })
    }

    @Test fun anAlbumTwoSourcesSurelyHaveIsOneCard() {
        val none = listOf(emptyList<Hit>(), emptyList())
        fun left(a: List<Hit>, b: List<Hit>, songs: List<List<Hit>> = none) = SearchMerge.cards(listOf(a, b), songs).map { it.size }
        val a = album(Source.SPOTIFY, "a1", "strobo"); val y = album(Source.YTM, "MPy1", "strobo")
        assertEquals("name, artist, year and kind", listOf(1, 0), left(listOf(a), listOf(y)))
        assertEquals("another year", listOf(1, 1), left(listOf(a), listOf(album(Source.YTM, "MPy1", "strobo", year = "2022"))))
        assertEquals("another artist", listOf(1, 1), left(listOf(a), listOf(album(Source.YTM, "MPy1", "strobo", by = "Other"))))
        assertEquals("the single of that name", listOf(1, 1), left(listOf(a), listOf(album(Source.YTM, "MPy1", "strobo", type = "single"))))
        assertEquals("two of that name: which it is, is not sure", listOf(2, 1), left(listOf(a, album(Source.SPOTIFY, "a2", "strobo")), listOf(y)))
        assertEquals("a longer name", listOf(1, 1), left(listOf(a), listOf(album(Source.YTM, "MPy1", "strobo+"))))
        assertEquals("a song on both says so, whatever the year", listOf(1, 0), left(listOf(a), listOf(album(Source.YTM, "MPy1", "strobo", year = "2022")), shared("v", "UCv", "a1", "MPy1")))
    }
}
