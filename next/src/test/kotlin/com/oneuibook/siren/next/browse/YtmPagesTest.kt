package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * YTM mode's album, playlist and artist pages (docs/YTM_MODE.md "페이지"): what the app's own pages get from YouTube
 * Music's browse answers. The fixtures are written in InnerTube's shape (the cloud's YouTube answers carry no songs or
 * albums, so real ones could not be taken there).
 */
@RunWith(RobolectricTestRunner::class)
class YtmPagesTest {
    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("ytm/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }

    private val asked = ArrayList<String>()
    private val http = object : Http {
        override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            val id = JSONObject(body ?: "{}").optString("browseId")
            asked += id
            return when {
                id.startsWith("MPREb_") -> HttpResponse(200, fixture("album_detail.json"))
                id.startsWith("UC") -> HttpResponse(200, fixture("artist_detail.json"))
                id.startsWith("VL") -> HttpResponse(200, fixture("playlist_songs.json"))
                else -> HttpResponse(404, "")
            }
        }
    }
    private val catalog = YtmCatalog(http, "ko", "KR")

    @After fun forget() = YtmPages.clear()

    @Test fun anAlbumPageFillsItsHeadAndNumbersItsSongs() {
        val opened = Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_LILAC", "LILAC", "앨범 • 아이유 • 2021", thumb = "https://lh3.googleusercontent.com/ALBUM_COVER=w226-h226"))
        val p = YtmPages.load(opened, catalog)
        val h = p.head
        assertEquals(Ytm.TYPE_ALBUM, h.type)
        assertEquals("LILAC", h.title)
        assertEquals("the album's own artist, not its type and year", "아이유", h.subtitle)
        assertEquals("아이유", h.artistName)
        assertEquals("UCIUARTIST", h.artistUri)
        assertEquals("2021", h.releaseDate)
        assertEquals("album", h.albumType)
        assertTrue("the head's cover asked as large as it is drawn", h.bigImage!!.endsWith("=w1080-h1080"))
        assertEquals(listOf("라일락", "Flu"), p.songs.map { it.title })
        assertEquals(listOf(1, 2), p.songs.map { it.trackNumber })
        val s = p.songs[0]
        assertEquals(Ytm.TYPE_SONG, s.type)
        assertEquals("ytm:v7bnOxV4jAc", s.uri)
        assertEquals("the artist is the row's line", "아이유", s.subtitle)
        assertEquals("MPREb_LILAC", s.albumUri)
        assertEquals("2021", s.releaseDate)
        assertEquals(214_000L, s.durationMs)
        // (played as YouTube Music songs, the album and artist along for the player's taps)
        val y = Ytm.ytmItem(s)
        assertEquals(YtmKind.SONG, y.kind)
        assertEquals("v7bnOxV4jAc", y.id)
        assertEquals("MPREb_LILAC", y.albumId)
        assertEquals("UCIUARTIST", y.artistId)
        val t = LocalSong.ofYtm(y.id, y.title, y.artist, y.album, y.durationMs, y.thumb, y.albumId, y.artistId).track()
        assertEquals("ytm:v7bnOxV4jAc", t.id.value)
        assertEquals("MPREb_LILAC", t.albumId)
        assertEquals("UCIUARTIST", t.artistId)
    }

    /** Audit SRCA-1: an album longer than YouTube Music's first page is read to its end. */
    @Test fun aLongAlbumsSongsAreAllThereAndNumbered() {
        val p = YtmPages.load(Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_LILAC", "LILAC")), YtmCatalog(LongYtmAlbum(60), "ko", "KR"))
        assertEquals((1..60).map { "곡 $it" }, p.songs.map { it.title })
        assertEquals((1..60).toList(), p.songs.map { it.trackNumber })
        assertEquals("the album's, those of the next page too", "MPREb_LILAC", p.songs[59].albumUri)
    }

    @Test fun aPageReadOnceShowsAtOnceTheNextTime() {
        val opened = Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_LILAC", "LILAC"))
        assertNull(YtmPages.kept(opened.uri))
        YtmPages.load(opened, catalog)
        assertNotNull(YtmPages.kept(opened.uri))
    }

    @Test fun anArtistPageTakesItsSongsShelfNotItsVideos() {
        val opened = Ytm.item(YtmItem(YtmKind.ARTIST, "UCVAUNDY", "Vaundy"))
        val p = YtmPages.load(opened, catalog)
        assertEquals("Vaundy", p.head.title)
        assertTrue("square photo from the wide header crop", p.head.bigImage!!.contains("=w1080-h1080"))
        assertEquals(listOf("KAIJU00001", "ODORIKO001"), p.songs.map { it.id })
        assertEquals("MPREb_STROBO", p.songs[0].albumUri)
        assertEquals("UCVAUNDY", p.songs[0].artistUri)
        assertEquals("VLOLAK5uy_VAUNDYSONGS", p.moreSongs)
        assertEquals("일본의 싱어송라이터. 2019년 데뷔.", p.about)
    }

    @Test fun anArtistsReleasesAreAlbumsAndSinglesNewestFirstAndItsRelatedAreArtists() {
        val p = YtmPages.load(Ytm.item(YtmItem(YtmKind.ARTIST, "UCVAUNDY", "Vaundy")), catalog)
        assertEquals(listOf("しわあわせ", "replica", "strobo"), p.releases.map { it.title })
        assertEquals(listOf("single", "album", "album"), p.releases.map { it.albumType })
        assertEquals(listOf(1, 0, 0), p.releases.map { ArtistLoad.bucket(it) })
        assertEquals(listOf("2025", "2023", "2020"), p.releases.map { it.releaseDate })
        assertTrue(p.releases.all { it.type == Ytm.TYPE_ALBUM && it.uri == "ytm:" + it.id })
        assertEquals("playlists are not artists", listOf("Yorushika"), p.related.map { it.title })
        assertEquals(Ytm.TYPE_ARTIST, p.related[0].type)
    }

    @Test fun anArtistsAllSongsListIsReadAsAPlaylistOnceAndKept() {
        val l = YtmPages.moreSongs("VLOLAK5uy_VAUNDYSONGS", 20, catalog)
        assertEquals(listOf("怪獣の花唄", "踊り子", "東京フラッシュ"), l.map { it.title })
        assertEquals(listOf("VLOLAK5uy_VAUNDYSONGS"), asked)
        YtmPages.moreSongs("VLOLAK5uy_VAUNDYSONGS", 20, catalog)
        assertEquals("kept: not asked again", 1, asked.size)
        assertEquals(2, YtmPages.moreSongs("VLOLAK5uy_OTHER", 2, catalog).size)
    }

    @Test fun aPlaylistIsBrowsedWithItsVLName() {
        assertEquals("VLPLabc", YtmPages.playlistId("PLabc"))
        assertEquals("VLPLabc", YtmPages.playlistId("VLPLabc"))
        assertEquals("VLOLAK5uy_x", YtmPages.playlistId("OLAK5uy_x"))
        YtmPages.load(Ytm.item(YtmItem(YtmKind.PLAYLIST, "PLsomething", "Mix")), catalog)
        assertEquals(listOf("VLPLsomething"), asked)
    }

    @Test fun cardsAndHeadersAreReadForYearTypeAndArtist() {
        assertEquals("2023", YtmPages.year("앨범 • 2023"))
        assertEquals("2021", YtmPages.year("Single • Vaundy • 2021"))
        assertEquals("", YtmPages.year("구독자 450만명"))
        assertEquals("single", YtmPages.releaseType("싱글 • 2025"))
        assertEquals("single", YtmPages.releaseType("EP • 2024"))
        assertEquals("album", YtmPages.releaseType("앨범 • 2023"))
        assertEquals("album", YtmPages.releaseType("2023"))
        assertEquals("Vaundy", YtmPages.cardArtist("앨범 • Vaundy • 2023"))
        assertTrue(YtmPages.isSinglesShelf("싱글"))
        assertTrue(YtmPages.isSinglesShelf("Singles & EPs"))
        assertFalse(YtmPages.isSinglesShelf("앨범"))
        assertEquals("https://lh3.googleusercontent.com/x=w1080-h1080-l90-rj", YtmPages.bigThumb("https://lh3.googleusercontent.com/x=w60-h60-l90-rj"))
        assertEquals("https://yt3.googleusercontent.com/y=s1080", YtmPages.bigThumb("https://yt3.googleusercontent.com/y=s192"))
        assertEquals("not a video's address: as it is", "https://i.ytimg.com/vi/a/hqdefault.jpg", YtmPages.bigThumb("https://i.ytimg.com/vi/a/hqdefault.jpg"))
        // (b106, user 12-13 "썸네일로 만든 앨범커버 화질은 이게 최선이야?": a video's picture is asked at its largest)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg", YtmPages.bigThumb("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg?sqp=x"))
    }

    /** 3.16.0 (UNIFIED_GAPS_PLAN 1, item 5): kept in the account's library by the album's own list, and read back from the page. */
    @Test fun anAlbumIsKeptAndLetGoAndItsPageSaysSo() {
        val sent = ArrayList<Pair<String, JSONObject>>()
        var kept = false
        val account = object : Http {
            override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
                val path = url.substringAfter("/youtubei/v1/").substringBefore('?')
                sent += path to JSONObject(body ?: "{}")
                if (path == "like/like") kept = true
                if (path == "like/removelike") kept = false
                if (path != "browse") return HttpResponse(200, "{}")
                val page = JSONObject(fixture("song_album.json"))
                fun mark(o: Any?) {
                    if (o is JSONObject) {
                        o.optJSONObject("toggleButtonRenderer")?.put("isToggled", kept)
                        o.keys().forEach { mark(o.opt(it)) }
                    } else if (o is org.json.JSONArray) for (i in 0 until o.length()) mark(o.opt(i))
                }
                mark(page)
                return HttpResponse(200, page.toString())
            }
        }
        val c = YtmCatalog(account, "ko", "KR", auth = { mapOf("Cookie" to "SAPISID=test/ONLY", "Authorization" to "SAPISIDHASH 1_x") })
        val opened = Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_J5zKmRO4m3x", "strobo"))
        val p = YtmPages.load(opened, c)
        assertTrue("the album's own list: ${p.listId}", p.listId.startsWith("OLAK5uy_"))
        assertEquals(false, p.saved)
        assertTrue(YtmPages.saveAlbum(opened, p, true, c))
        assertEquals(p.listId, sent.single { it.first == "like/like" }.second.getJSONObject("target").getString("playlistId"))
        assertEquals("the page as it stands", true, YtmPages.kept(opened.uri)!!.saved)
        assertFalse(YtmPages.saveAlbum(opened, p, false, c))
        assertEquals(1, sent.count { it.first == "like/removelike" })
        assertEquals(false, YtmPages.kept(opened.uri)!!.saved)
    }

    @Test fun sharedLinksAreYouTubeMusicPages() {
        assertEquals("https://music.youtube.com/browse/MPREb_X", YtmPages.webUrl(Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_X", "A"))))
        assertEquals("https://music.youtube.com/channel/UCX", YtmPages.webUrl(Ytm.item(YtmItem(YtmKind.ARTIST, "UCX", "A"))))
        assertEquals("https://music.youtube.com/playlist?list=PLX", YtmPages.webUrl(Ytm.item(YtmItem(YtmKind.PLAYLIST, "VLPLX", "A"))))
        assertEquals("https://music.youtube.com/watch?v=abc", YtmPages.webUrl(Ytm.item(YtmItem(YtmKind.SONG, "abc", "A"))))
        assertNull(YtmPages.webUrl(BrowseItem("album", "x", "spotify:album:x", "A")))
    }

    @Test fun theAboutCardReadsTheDescriptionAsText() {
        val j = YtmPages.aboutJson("a < b & c\nnext")!!
        assertEquals("a &lt; b &amp; c<br>next", j.getString("biography"))
        assertNull(YtmPages.aboutJson("  "))
    }
}

/** A YouTube Music album of [n] songs, the first 25 in its page and the others in one after it ([rest]: it answers). */
internal class LongYtmAlbum(private val n: Int, private val rest: Boolean = true) : Http {
    private fun rows(of: IntRange, more: String = "") = org.json.JSONArray().apply {
        for (i in of) put(JSONObject("""{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"longsong%03d"},"flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"곡 $i"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{}}}],
            "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"3:00"}]}}}]}}""".format(i)))
        if (more.isNotEmpty()) put(JSONObject("""{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"$more"}}}}"""))
    }

    override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        if (JSONObject(body ?: "{}").optString("browseId").isEmpty()) return if (!rest) HttpResponse(500, "") else
            HttpResponse(200, JSONObject().put("onResponseReceivedActions", org.json.JSONArray().put(JSONObject().put("appendContinuationItemsAction", JSONObject().put("continuationItems", rows(26..n))))).toString())
        val o = JSONObject(javaClass.classLoader!!.getResourceAsStream("ytm/album_detail.json")!!.use { it.readBytes().toString(Charsets.UTF_8) })
        o.getJSONObject("contents").getJSONObject("twoColumnBrowseResultsRenderer").getJSONObject("secondaryContents").getJSONObject("sectionListRenderer").getJSONArray("contents")
            .getJSONObject(0).getJSONObject("musicShelfRenderer").put("contents", rows(1..25, "MORE"))
        return HttpResponse(200, o.toString())
    }
}
