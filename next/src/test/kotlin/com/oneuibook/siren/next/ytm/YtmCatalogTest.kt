package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * YouTube Music's signed-out catalogue brought back from the old YouTubeMusic.java (user 12-11): the old parsing cases
 * (PrismUiTest's ytm blocks deleted in M1 ae3091df) and the limits of what comes back (no stream, no account).
 */
@RunWith(RobolectricTestRunner::class)
class YtmCatalogTest {
    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("ytm/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }

    private class Call(val method: String, val url: String, val headers: Map<String, String>, val body: JSONObject)

    /** Answers by the request's browse id / search params; records every call. */
    private class FakeHttp(val answer: (Call) -> HttpResponse) : Http {
        val calls = ArrayList<Call>()
        override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            val c = Call(method, url, headers, JSONObject(body ?: "{}"))
            calls += c
            return answer(c)
        }
    }

    private fun searchHttp() = FakeHttp { c ->
        if (c.body.optString("params") == YtmCatalog.PARAMS_SONGS) HttpResponse(200, fixture("search_songs.json"))
        else HttpResponse(200, fixture("search_all.json"))
    }

    @Test fun searchKeepsSongsVideosAndCardsApartAndSkipsPodcasts() {
        val r = YtmCatalog(searchHttp(), "ko", "KR").search("IVE")
        val top = r.top
        assertNotNull(top)
        assertEquals("IVE", top!!.title)
        assertEquals(YtmKind.ARTIST, top.kind)
        assertEquals(listOf("UCIVEARTIST01"), r.artists.map { it.id })
        // the top card's own song, the Songs shelf, then the Songs-filtered search; each video id once
        assertEquals(listOf("6ZUIwj3FgUY", "Y8JFxS1HlDo", "KkW4bJ9C0eA"), r.songs.map { it.id })
        // the official audio upload is the song already listed: only the MV stays a video
        assertEquals(listOf("MVVID123456"), r.videos.map { it.id })
        assertTrue(r.videos.all { it.kind == YtmKind.VIDEO })
        assertFalse("episodes are not music", (r.songs + r.videos).any { it.id == "POD12345678" })
        assertEquals(listOf("MPREb_IVE01"), r.albums.map { it.id })
        assertEquals(YtmKind.ALBUM, r.albums[0].kind)
        assertEquals(listOf("VLPLabc123"), r.playlists.map { it.id })
    }

    @Test fun aSongRowKeepsItsArtistAlbumAndLength() {
        val r = YtmCatalog(searchHttp(), "ko", "KR").search("IVE")
        val s = r.songs.first { it.id == "Y8JFxS1HlDo" }
        assertEquals("LOVE DIVE", s.title)
        assertEquals("IVE", s.artist)
        assertEquals("MPREb_LOVEDIVE", s.albumId)
        assertEquals("LOVE DIVE", s.album)
        assertEquals("UCIVEARTIST01", s.artistId)
        assertEquals(177_000L, s.durationMs)
        assertEquals("https://i.ytimg.com/vi/Y8JFxS1HlDo/hqdefault.jpg", s.thumb)
        // "노래 • IVE • 3:04": the kind word is not the artist
        assertEquals("IVE", r.songs.first { it.id == "6ZUIwj3FgUY" }.artist)
        assertEquals("STARSHIP", r.videos[0].artist)
    }

    @Test fun anAlbumWithAPlayButtonIsStillAnAlbum() {
        val two = JSONObject("""{"title":{"runs":[{"text":"LILAC"}]},"subtitle":{"runs":[{"text":"앨범 • 아이유"}]},
            "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_YSzaOfn5zXc","browseEndpointContextSupportedConfigs":
            {"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ALBUM"}}}},
            "thumbnailOverlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":
            {"playNavigationEndpoint":{"watchEndpoint":{"videoId":"v7bnOxV4jAc"}}}}}}}""")
        val a = YtmParse.twoRowItem(two)!!
        assertEquals(YtmKind.ALBUM, a.kind)
        assertEquals("MPREb_YSzaOfn5zXc", a.id)
        assertFalse(a.playable)
    }

    @Test fun anAlbumPageTakesItsOwnCoverAndGivesItsSongsTheAlbumAndArtist() {
        val http = FakeHttp { HttpResponse(200, fixture("album_detail.json")) }
        val d = YtmCatalog(http, "ko", "KR").detail("MPREb_LILAC", YtmKind.ALBUM)
        assertEquals("LILAC", d.title)
        assertTrue("the artist's strapline picture never replaces the cover", d.image.contains("ALBUM_COVER"))
        assertTrue(d.image.endsWith("=w544-h544"))
        assertEquals("library artist ids become the public channel", "UCIUARTIST", d.artistId)
        assertEquals("아이유 · 앨범 • 2021", d.subtitle)
        assertEquals("10곡 • 35분", d.meta)
        assertEquals(listOf("라일락", "Flu"), d.tracks.map { it.title })
        val lilac = d.tracks[0]
        assertEquals("아이유", lilac.artist)
        assertEquals("LILAC", lilac.album)
        assertEquals("MPREb_LILAC", lilac.albumId)
        assertEquals("UCIUARTIST", lilac.artistId)
        assertEquals(214_000L, lilac.durationMs)
        assertTrue(lilac.thumb.contains("ALBUM_COVER"))
    }

    @Test fun homeReadsShelvesByTheirOwnTitleAndFollowsOnePage() {
        val http = FakeHttp { c ->
            when {
                c.url.contains("continuation=CONT_A") -> HttpResponse(200, fixture("home_next.json"))
                c.body.optString("browseId") == "FEmusic_home" -> HttpResponse(200, fixture("home.json"))
                else -> HttpResponse(200, "{}")
            }
        }
        val home = YtmCatalog(http, "ko", "KR").home()
        assertEquals(listOf("빠른 선곡", "새 앨범 및 싱글"), home.keys.toList())
        val quick = home.getValue("빠른 선곡")
        assertEquals(YtmKind.ALBUM, quick[0].kind)
        assertEquals(YtmKind.SONG, quick[1].kind)
        assertEquals("아이유", quick[1].artist)
        // Home was thin: Explore was asked too
        assertTrue(http.calls.any { it.body.optString("browseId") == "FEmusic_explore" })
    }

    @Test fun shelfTitlesDropTheAccountNameAndSeeAll() {
        val shelf = JSONObject("""{"header":{"musicCarouselShelfBasicHeaderRenderer":{"strapline":{"runs":[{"text":"Jiho"}]},
            "title":{"runs":[{"text":"다시 듣기"}]},"moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"더보기"}]}}}}}}""")
        assertEquals("다시 듣기", YtmParse.shelfTitle(shelf))
        assertEquals("UC1234567890", YtmParse.normalizeArtistId("MPLAUC1234567890"))
    }

    @Test fun requestsAreSignedOutSearchAndBrowseOnly() {
        val http = searchHttp()
        YtmCatalog(http, "ko", "KR").search("IVE")
        assertEquals(2, http.calls.size)
        for (c in http.calls) {
            assertEquals("POST", c.method)
            assertTrue(c.url, c.url.startsWith("https://music.youtube.com/youtubei/v1/search?"))
            val keys = c.headers.keys.map { it.lowercase() }
            assertFalse("no cookie", "cookie" in keys)
            assertFalse("no authorization", "authorization" in keys)
            assertFalse("no account index", "x-goog-authuser" in keys)
            val client = c.body.getJSONObject("context").getJSONObject("client")
            assertEquals("WEB_REMIX", client.getString("clientName"))
            assertEquals("KR", client.getString("gl"))
        }
        assertTrue(YtmCatalog.isAllowedUrl("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"))
        assertFalse("stream URLs are never asked for", YtmCatalog.isAllowedUrl("https://music.youtube.com/youtubei/v1/player?prettyPrint=false"))
        // (YTM mode, docs/YTM_MODE.md: the up-next list is asked now; `player` still never is)
        assertTrue(YtmCatalog.isAllowedUrl("https://music.youtube.com/youtubei/v1/next?prettyPrint=false"))
        assertFalse(YtmCatalog.isAllowedUrl("https://music.youtube.com/youtubei/v1/get_watch?prettyPrint=false"))
        assertFalse(YtmCatalog.isAllowedUrl("https://www.youtube.com/youtubei/v1/search"))
        assertFalse(YtmCatalog.isAllowedUrl("https://music.youtube.com.evil.example/youtubei/v1/search"))
    }

    @Test fun accountPagesAreNotAskedFor() {
        val http = FakeHttp { HttpResponse(200, "{}") }
        val cat = YtmCatalog(http, "ko", "KR")
        for (id in listOf("FEmusic_liked_videos", "FEmusic_library_landing", "FEmusic_history", "FEmusic_listening_review", "VLLM")) {
            try { cat.detail(id); fail("$id needs an account") } catch (_: IllegalArgumentException) {}
        }
        assertTrue(http.calls.isEmpty())
    }

    @Test fun aSearchFailsOnlyWhenBothRequestsFail() {
        val half = FakeHttp { c ->
            if (c.body.optString("params") == YtmCatalog.PARAMS_SONGS) HttpResponse(200, fixture("search_songs.json")) else HttpResponse(403, "")
        }
        assertEquals(listOf("Y8JFxS1HlDo", "KkW4bJ9C0eA"), YtmCatalog(half, "ko", "KR").search("IVE").songs.map { it.id })
        val none = FakeHttp { HttpResponse(429, "") }
        try { YtmCatalog(none, "ko", "KR").search("IVE"); fail() } catch (e: YtmError) { assertEquals(429, e.code) }
        val offline = FakeHttp { throw java.io.IOException("offline") }
        try { YtmCatalog(offline, "ko", "KR").search("IVE"); fail() } catch (e: YtmError) { assertEquals(-1, e.code) }
        assertTrue(YtmCatalog(none, "ko", "KR").search("   ").isEmpty)
    }

    @Test fun videosStandInWhenThereAreNoSongs() {
        val b = YtmParse.SearchBuilder()
        b.add(YtmItem(YtmKind.SONG, "MVVID123456", "LOVE DIVE MV"), asVideo = true)
        val r = b.build()
        assertEquals(listOf("MVVID123456"), r.songs.map { it.id })
        assertTrue(r.videos.isEmpty())
    }

    @Test fun lengthsAndSubtitles() {
        assertEquals(177_000L, YtmParse.duration("IVE • 2:57"))
        assertEquals(3_723_000L, YtmParse.duration("1:02:03"))
        assertEquals(0L, YtmParse.duration("IVE"))
        assertEquals("IVE", YtmParse.subtitleArtist("Song • IVE • I've IVE • 2:57"))
        assertEquals("STARSHIP", YtmParse.subtitleArtist("동영상 • STARSHIP • 조회수 3.1억회 • 2:59"))
        assertEquals("", YtmParse.subtitleArtist(""))
    }
}
