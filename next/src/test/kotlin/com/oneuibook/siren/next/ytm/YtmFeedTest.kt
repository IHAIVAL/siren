package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.browse.YtmHome
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * YouTube Music's Home and Explore as shelves (user 12-12 "유튜브 뮤직 메인 소스"). feed_home_signedout, feed_explore and
 * feed_charts are real InnerTube answers (12-12, signed out, trimmed to three items a shelf); feed_home_signedin,
 * feed_home_next and feed_moods are made in the shapes a signed-in home and the moods page answer.
 */
@RunWith(RobolectricTestRunner::class)
class YtmFeedTest {
    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("ytm/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun json(name: String) = JSONObject(fixture(name))

    private class Call(val url: String, val headers: Map<String, String>, val body: JSONObject)

    private class FakeHttp(val answer: (Call) -> HttpResponse) : Http {
        val calls = ArrayList<Call>()
        override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            val c = Call(url, headers, JSONObject(body ?: "{}"))
            calls += c
            return answer(c)
        }
    }

    private val notFound = HttpResponse(404, """{"error":{"code":404}}""")

    @Test fun signedOutHomeLeavesPodcastsAndTheTasteCardOutAndKeepsTheMoodChips() {
        val f = YtmFeedParse.feed(json("feed_home_signedout.json"))
        // the only shelf was podcast shows, and "pick artists you like" is not music
        assertTrue(f.shelves.isEmpty())
        // the podcast chip goes; the moods stay, each a filter of home
        assertEquals(listOf("에너지 충전", "운동", "행복한 기분"), f.chips.map { it.title })
        assertTrue(f.chips.all { it.browseId == YtmFeeds.HOME && it.params.isNotEmpty() })
    }

    @Test fun signedInHomeReadsQuickPicksAsSongRowsAndTheRestAsCovers() {
        val f = YtmFeedParse.feed(json("feed_home_signedin.json"))
        assertEquals(listOf("빠른 선곡", "나만의 믹스", "추천 앨범"), f.shelves.map { it.title })
        val quick = f.shelves[0]
        assertTrue("quick picks are song rows", quick.rows)
        assertEquals(listOf("QP_SONG_001", "QP_SONG_002"), quick.playable.map { it.id })
        assertEquals("aespa", quick.items[0].artist)
        assertEquals("MPREb_ARMA", quick.items[0].albumId)
        val mixes = f.shelves[1]
        assertFalse(mixes.rows)
        assertEquals(YtmKind.PLAYLIST, mixes.items[0].kind)
        assertEquals(YtmLink("더보기", "FEmusic_mixed_for_you"), mixes.more)
        assertEquals(listOf(YtmKind.ALBUM, YtmKind.ARTIST), f.shelves[2].items.map { it.kind })
        assertEquals(listOf("운동", "휴식"), f.chips.map { it.title })
        assertEquals("CONT_H", f.continuation)
    }

    @Test fun theNextPageJoinsShelvesOfTheSameTitle() {
        val f = YtmFeedParse.feed(json("feed_home_signedin.json")).plus(YtmFeedParse.feed(json("feed_home_next.json")))
        assertEquals(listOf("빠른 선곡", "나만의 믹스", "추천 앨범", "다시 듣기"), f.shelves.map { it.title })
        assertEquals(listOf("MPREb_ARMA", "UCaespa", "MPREb_WHIP"), f.shelves[2].items.map { it.id })
        assertEquals("", f.continuation)
        assertEquals(2, f.chips.size)
    }

    @Test fun exploreReadsItsButtonsSongsAndVideosWithoutPodcasts() {
        val f = YtmFeedParse.feed(json("feed_explore.json"))
        // explore's buttons: new releases and charts; the podcasts button is left out
        assertEquals(1, f.groups.size)
        assertEquals(listOf(YtmFeeds.NEW_RELEASES, YtmFeeds.CHARTS), f.groups[0].second.map { it.browseId })
        // popular episodes are not music; "인기" is song rows; new music videos are covers that play
        assertEquals(listOf("인기", "새 뮤직 비디오"), f.shelves.map { it.title })
        assertTrue(f.shelves[0].rows)
        assertTrue(f.shelves[0].items.all { it.playable })
        assertFalse(f.shelves[1].rows)
        assertTrue(f.shelves[1].items.isNotEmpty() && f.shelves[1].items.all { it.playable })
    }

    @Test fun chartsReadPlaylistsAndArtists() {
        val f = YtmFeedParse.feed(json("feed_charts.json"))
        assertEquals(listOf("동영상 차트", "인기 아티스트"), f.shelves.map { it.title })
        assertTrue(f.shelves[0].items.all { it.kind == YtmKind.PLAYLIST })
        assertTrue(f.shelves[1].items.all { it.kind == YtmKind.ARTIST })
        assertFalse("artists in list rows are not songs", f.shelves[1].rows)
    }

    @Test fun moodsAndGenresAreGroupsOfColouredButtons() {
        val f = YtmFeedParse.feed(json("feed_moods.json"))
        assertEquals(listOf("분위기 및 상황", "장르"), f.groups.map { it.first })
        val focus = f.groups[0].second[0]
        assertEquals(YtmLink("집중", "FEmusic_moods_and_genres_category", "MOOD_FOCUS", 4282664004L), focus)
        assertEquals(0L, f.groups[1].second[0].color)
        assertTrue(f.shelves.isEmpty())
    }

    @Test fun aThinHomeIsFilledWithNewReleasesAndTheCharts() {
        val http = FakeHttp { c ->
            when (c.body.optString("browseId")) {
                YtmFeeds.HOME -> HttpResponse(200, fixture("feed_home_signedout.json"))
                YtmFeeds.NEW_RELEASES -> HttpResponse(200, fixture("feed_explore.json"))
                YtmFeeds.CHARTS -> HttpResponse(200, fixture("feed_charts.json"))
                else -> notFound
            }
        }
        val f = YtmFeeds.home(YtmCatalog(http, "ko", "KR"))
        assertEquals(listOf("인기", "새 뮤직 비디오", "동영상 차트", "인기 아티스트"), f.shelves.map { it.title })
        assertEquals(3, f.chips.size)
        // the charts are asked for the phone's country (the web app's own country menu)
        val charts = http.calls.first { it.body.optString("browseId") == YtmFeeds.CHARTS }
        assertEquals(YtmFeeds.country(), charts.body.getJSONObject("formData").getJSONArray("selectedValues").getString(0))
        // browse only; signed out: no cookie
        assertTrue(http.calls.all { it.url.startsWith(YtmCatalog.API_BASE + "browse?") })
        assertTrue(http.calls.none { it.headers.containsKey("Cookie") })
    }

    /** 12-24, the PC: signed out by YouTube, home said it had no music, though what fills it had not come. */
    @Test fun anEmptyHomeWhoseFillDidNotComeFailedAndIsNotEmpty() {
        fun home(answers: Map<String, String>) = runCatching {
            YtmFeeds.home(YtmCatalog(FakeHttp { c -> answers[c.body.optString("browseId")]?.let { HttpResponse(200, fixture(it)) } ?: HttpResponse(503, "") }, "ko", "KR"))
        }
        val empty = "feed_home_signedout.json"
        assertTrue("neither came", home(mapOf(YtmFeeds.HOME to empty)).isFailure)
        // one of them came with music: that is shown
        val one = home(mapOf(YtmFeeds.HOME to empty, YtmFeeds.CHARTS to "feed_charts.json")).getOrThrow()
        assertEquals(listOf("동영상 차트", "인기 아티스트"), one.shelves.map { it.title })
        // all of them came and had none: YouTube Music really has nothing here
        val none = home(mapOf(YtmFeeds.HOME to empty, YtmFeeds.CHARTS to empty, YtmFeeds.NEW_RELEASES to empty)).getOrThrow()
        assertTrue(none.shelves.isEmpty())
        // home's own shelves without the fill stay
        assertTrue(home(mapOf(YtmFeeds.HOME to "feed_home_signedin.json")).getOrThrow().shelves.isNotEmpty())
    }

    @Test fun aChipAsksHomeWithItsParamsAndIsNotFilled() {
        val http = FakeHttp { c -> if (c.body.optString("browseId") == YtmFeeds.HOME) HttpResponse(200, fixture("feed_home_signedin.json")) else notFound }
        val chip = YtmLink("운동", YtmFeeds.HOME, "P_WORKOUT")
        YtmFeeds.home(YtmCatalog(http, "ko", "KR"), chip)
        assertEquals("P_WORKOUT", http.calls[0].body.optString("params"))
        assertTrue(http.calls.none { it.body.optString("browseId") == YtmFeeds.CHARTS })
    }

    @Test fun aShortHomeFollowsItsNextPageOnce() {
        val http = FakeHttp { c ->
            when {
                c.url.contains("continuation=CONT_H") -> HttpResponse(200, fixture("feed_home_next.json"))
                c.body.optString("browseId") == YtmFeeds.HOME -> HttpResponse(200, fixture("feed_home_signedin.json"))
                else -> notFound
            }
        }
        val f = YtmFeeds.home(YtmCatalog(http, "ko", "KR"))
        assertEquals(4, f.shelves.size)
        assertEquals(2, http.calls.size)
    }

    @Test fun exploreUsesHomeChipsAsMoodsWhenTheMoodsPageDoesNotAnswer() {
        val http = FakeHttp { c ->
            when (c.body.optString("browseId")) {
                YtmFeeds.EXPLORE -> HttpResponse(200, fixture("feed_explore.json"))
                YtmFeeds.HOME -> HttpResponse(200, fixture("feed_home_signedout.json"))
                YtmFeeds.CHARTS -> HttpResponse(200, fixture("feed_charts.json"))
                else -> notFound // FEmusic_moods_and_genres answered 404 signed out on 12-12
            }
        }
        val f = YtmFeeds.explore(YtmCatalog(http, "ko", "KR"))
        assertTrue(f.groups.isEmpty())
        assertEquals(listOf("에너지 충전", "운동", "행복한 기분"), f.chips.map { it.title })
        assertEquals(listOf("인기", "새 뮤직 비디오", "동영상 차트", "인기 아티스트"), f.shelves.map { it.title })
    }

    @Test fun exploreUsesTheMoodsPageWhenItAnswers() {
        val http = FakeHttp { c ->
            when (c.body.optString("browseId")) {
                YtmFeeds.EXPLORE -> HttpResponse(200, fixture("feed_explore.json"))
                YtmFeeds.MOODS -> HttpResponse(200, fixture("feed_moods.json"))
                else -> notFound
            }
        }
        val f = YtmFeeds.explore(YtmCatalog(http, "ko", "KR"))
        assertEquals(listOf("분위기 및 상황", "장르"), f.groups.map { it.first })
        assertTrue(f.chips.isEmpty())
        assertTrue("home is not asked for chips", http.calls.none { it.body.optString("browseId") == YtmFeeds.HOME })
    }

    @Test fun aMoodPageAsksItsCategoryWithParams() {
        val http = FakeHttp { HttpResponse(200, fixture("feed_home_signedin.json")) }
        YtmFeeds.page(YtmCatalog(http, "ko", "KR"), YtmLink("집중", "FEmusic_moods_and_genres_category", "MOOD_FOCUS"))
        assertEquals("FEmusic_moods_and_genres_category", http.calls[0].body.optString("browseId"))
        assertEquals("MOOD_FOCUS", http.calls[0].body.optString("params"))
    }

    @Test fun aKeptFeedReadsBackTheSame() {
        val f = YtmFeedParse.feed(json("feed_home_signedin.json")).copy(groups = YtmFeedParse.feed(json("feed_moods.json")).groups)
        assertEquals(f, YtmFeedParse.saved(YtmFeedParse.written(f)))
    }

    @Test fun aFeedPageRouteCarriesItsLink() {
        val l = YtmLink("집중", "FEmusic_moods_and_genres_category", "MOOD_FOCUS")
        val k = YtmHome.kind(l)
        assertTrue(k.startsWith(YtmHome.KIND))
        assertEquals(l, YtmHome.linkOf(k, "집중"))
        assertEquals(YtmLink("전체", YtmFeeds.HOME, ""), YtmHome.linkOf(YtmHome.KIND + YtmFeeds.HOME + "|", "전체"))
        assertNull(YtmFeedParse.feed(JSONObject("""{"sectionListRenderer":{}}""")).chips.firstOrNull())
    }
}
