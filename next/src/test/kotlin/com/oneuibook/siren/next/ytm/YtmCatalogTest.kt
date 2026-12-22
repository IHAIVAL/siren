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
            synchronized(calls) { calls += c }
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
        // the Songs-filtered search's songs in its own order, then the top card's own song and the Songs shelf; each video
        // id once (b106, user 12-13 "똑같은 괴꽃 검색시 뜨는 정보 차이": the plain answer's rows stood before the searched song)
        assertEquals(listOf("Y8JFxS1HlDo", "KkW4bJ9C0eA", "6ZUIwj3FgUY"), r.songs.map { it.id })
        // the official audio upload is the song already listed: only the MV stays a video
        assertEquals(listOf("MVVID123456"), r.videos.map { it.id })
        assertTrue(r.videos.all { it.kind == YtmKind.VIDEO })
        assertFalse("episodes are not music", (r.songs + r.videos).any { it.id == "POD12345678" })
        assertEquals(listOf("MPREb_IVE01"), r.albums.map { it.id })
        assertEquals(YtmKind.ALBUM, r.albums[0].kind)
        assertEquals(listOf("VLPLabc123"), r.playlists.map { it.id })
    }

    /** User 12-13 "영상으로 올라오는 라이브 버전도 추가 가능하게": the Videos filter's rows, uploads included, as videos, each once. */
    @Test fun videoSearchAsksTheVideosFilterAndKeepsEachVideoOnce() {
        fun row(id: String, title: String, type: String) = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},
            "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"$id",
            "watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"$type"}}}}}}}},
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"동영상 • IVE • 1.2M views • 3:10"}]}}}]}}"""
        val body = """{"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicShelfRenderer":{"title":{"runs":[{"text":"동영상"}]},"contents":[
            ${row("LIVEUGC0001", "LOVE DIVE (Live)", "MUSIC_VIDEO_TYPE_UGC")},${row("MVVID123456", "LOVE DIVE MV", "MUSIC_VIDEO_TYPE_OMV")},
            ${row("LIVEUGC0001", "LOVE DIVE (Live)", "MUSIC_VIDEO_TYPE_UGC")}]}}]}}}}]}}}"""
        val http = FakeHttp { HttpResponse(200, body) }
        val got = YtmCatalog(http, "ko", "KR").searchVideos("LOVE DIVE live")
        assertEquals(1, http.calls.size)
        assertEquals(YtmCatalog.PARAMS_VIDEOS, http.calls[0].body.optString("params"))
        assertEquals(listOf("LIVEUGC0001", "MVVID123456"), got.map { it.id })
        assertTrue(got.all { it.kind == YtmKind.VIDEO })
        assertTrue("nothing asked for an empty term", YtmCatalog(http, "ko", "KR").searchVideos("  ").isEmpty())
        assertEquals(1, http.calls.size)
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

    /**
     * Search speed plan R4: a search's two requests went out one after the other. Together: it takes as long as one, the
     * first answer is handed on when it comes, and the whole one is what it always was, whichever came first.
     */
    @Test fun aSearchsTwoRequestsGoOutTogether() {
        fun slow(plainMs: Long, songsMs: Long) = Http { m, u, h, b ->
            Thread.sleep(if (b.orEmpty().contains(YtmCatalog.PARAMS_SONGS)) songsMs else plainMs)
            searchHttp().request(m, u, h, b)
        }
        val whole = YtmCatalog(searchHttp(), "ko", "KR").search("IVE")
        val t0 = System.nanoTime()
        assertEquals(whole, YtmCatalog(slow(400, 400), "ko", "KR").search("IVE"))
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("two 400 ms requests took $ms ms", ms in 400..750)
        val firsts = ArrayList<YtmSearch>()
        assertEquals("the songs' answer first", whole, YtmCatalog(slow(500, 0), "ko", "KR").search("IVE") { firsts += it })
        assertEquals("the plain answer first", whole, YtmCatalog(slow(0, 500), "ko", "KR").search("IVE") { firsts += it })
        assertEquals("each handed on once", 2, firsts.size)
        assertEquals("the songs, in the order they keep", listOf("Y8JFxS1HlDo", "KkW4bJ9C0eA"), firsts[0].songs.map { it.id })
        assertTrue("nothing but songs yet", firsts[0].albums.isEmpty())
        assertEquals(whole.albums, firsts[1].albums)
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

    /**
     * User 12-13 on b105 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴" (the app was signed out of YouTube
     * Music): such an answer is known as one ([YtmSearch.lacksSongs]), and its albums' pages give the songs to list,
     * those named as the search first.
     */
    @Test fun anAnswerWithoutSongsGivesItsAlbumsSongs() {
        val r = YtmSearch(artists = listOf(YtmItem(YtmKind.ARTIST, "UCIUARTIST", "아이유")),
            albums = listOf(YtmItem(YtmKind.ALBUM, "MPREb_LILAC", "LILAC"), YtmItem(YtmKind.ALBUM, "MPREb_GONE", "Gone")))
        assertTrue(r.lacksSongs)
        assertFalse(YtmSearch().lacksSongs)
        assertFalse(r.copy(songs = listOf(YtmItem(YtmKind.SONG, "v1", "라일락"))).lacksSongs)
        assertFalse("a top result that plays is a song", r.copy(top = YtmItem(YtmKind.SONG, "v1", "라일락")).lacksSongs)
        val http = FakeHttp { c -> if (c.body.optString("browseId") == "MPREb_LILAC") HttpResponse(200, fixture("album_detail.json")) else HttpResponse(404, "") }
        val songs = YtmCatalog(http, "ko", "KR").albumSongs(r, "Flu 아이유")
        assertEquals("the album that failed is left out; the song searched for first", listOf("Flu", "라일락"), songs.map { it.title })
        assertEquals("아이유", songs[0].artist)
        assertTrue(http.calls.all { it.url.contains("/browse?") })
    }

    /**
     * User 12-13 on b105 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴" (signed in or out) and "ytm 수정은
     * 빗코드 보라고": a row that names its song (playlistItemData, or the play button) is that song even when its title
     * leads to its album, as BitChord reads it; it was listed as an album. A row that is itself a link stays that
     * album, with its play button.
     */
    @Test fun aRowThatNamesItsSongIsThatSongWhateverItsTitleLeadsTo() {
        fun col(text: String, nav: String = "") = """{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$text"$nav}]}}}"""
        val toAlbum = ""","navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_BLOODY","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ALBUM"}}}}"""
        val song = JSONObject("""{"playlistItemData":{"videoId":"uz9NT98_ulk"},"flexColumns":[${col("BLOODY STREAM", toAlbum)},${col("노래 • Coda • 4:22")}]}""")
        val a = YtmParse.listItem(song)!!
        assertEquals(YtmKind.SONG, a.kind)
        assertEquals("uz9NT98_ulk", a.id)
        assertEquals(262_000L, a.durationMs)
        // (named by its play button only)
        val byButton = JSONObject("""{"overlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"uz9NT98_ulk"}}}}}},
            "flexColumns":[${col("BLOODY STREAM", toAlbum)},${col("노래 • Coda • 4:22")}]}""")
        assertEquals(YtmKind.SONG, YtmParse.listItem(byButton)!!.kind)
        // (an album's own row: the row is the link; its play button plays the album and does not make it a song)
        val album = JSONObject("""{"navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_BLOODY","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ALBUM"}}}},
            "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"uz9NT98_ulk"}}}}}},
            "flexColumns":[${col("BLOODY STREAM")},${col("싱글 • Coda • 2013")}]}""")
        val b = YtmParse.listItem(album)!!
        assertEquals(YtmKind.ALBUM, b.kind)
        assertEquals("MPREb_BLOODY", b.id)
        // (a row that names no song and whose title leads to an album is still that album, as before)
        val linkOnly = JSONObject("""{"flexColumns":[${col("BLOODY STREAM", toAlbum)},${col("싱글 • Coda")}]}""")
        assertEquals(YtmKind.ALBUM, YtmParse.listItem(linkOnly)!!.kind)
        // (the self test's line for a row: where it leads, what it names, what was made of it; no id)
        val line = YtmParse.rowShape(song)
        assertEquals("'BLOODY STREAM' / '노래 • Coda • 4:22' row none, title browse ALBUM, item id yes, play none -> SONG", line)
        assertTrue(YtmParse.rowShape(album), YtmParse.rowShape(album).contains("row browse ALBUM, title none, item id no, play watch -> ALBUM"))
    }

    /** The self test's search probe: both answers' shapes and rows, whether an account is behind it, never its headers. */
    @Test fun theSearchProbeTellsTheRowsAsTheyCame() {
        val text = YtmCatalog(searchHttp(), "ko", "KR", auth = { mapOf("Cookie" to "SECRETCOOKIE", "Authorization" to "SAPISIDHASH secret") }).probe("IVE")
        assertTrue(text, text.startsWith("signed in, client WEB_REMIX "))
        assertTrue(text, text.contains("\nplain: ") && text.contains("\nsongs filter: "))
        assertTrue(text, text.lines().any { it.trimStart().startsWith("'") && it.endsWith("-> SONG") })
        assertFalse(text.contains("SECRET") || text.contains("secret"))
        val failed = YtmCatalog(FakeHttp { HttpResponse(403, "") }, "ko", "KR").probe("IVE")
        assertTrue(failed, failed.startsWith("signed out") && failed.contains("plain: failed, HTTP 403"))
    }

    /** What a search answered is kept as counts for the self test: never the words searched. */
    @Test fun theLastSearchIsKeptAsCounts() {
        val cat = YtmCatalog(searchHttp(), "ko", "KR")
        assertEquals("none yet", cat.lastSearch)
        cat.search("IVE secret words")
        assertTrue(cat.lastSearch, cat.lastSearch.startsWith("top ARTIST, songs 3, videos 1, artists 1, albums 1, playlists 1; plain: "))
        assertTrue(cat.lastSearch, cat.lastSearch.endsWith("signed out"))
        assertFalse(cat.lastSearch.contains("secret"))
        assertTrue(YtmCatalog(searchHttp(), "ko", "KR", auth = { mapOf("Cookie" to "c") }).also { it.search("IVE") }.lastSearch.endsWith("signed in"))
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
