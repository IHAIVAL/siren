package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** YouTube Music direct stream (user 12-12 "직접받기"): the player answer read, the audio picked, the limits kept. */
@RunWith(RobolectricTestRunner::class)
class YtmStreamTest {
    private val vid = "abcdefghijk"
    private val gv = "https://rr1---sn-test.googlevideo.com/videoplayback?id=x"

    private fun format(itag: Int, mime: String, kbps: Int, extra: JSONObject.() -> Unit = {}) = JSONObject()
        .put("itag", itag).put("mimeType", mime).put("bitrate", kbps * 1000).put("averageBitrate", kbps * 1000)
        .put("contentLength", "3449447").put("approxDurationMs", "213000").put("audioSampleRate", "44100")
        .put("url", "$gv&itag=$itag").apply(extra)

    private fun answer(status: String = "OK", formats: List<JSONObject>) = JSONObject()
        .put("playabilityStatus", JSONObject().put("status", status).put("reason", if (status == "OK") "" else "Sign in"))
        .put("videoDetails", JSONObject().put("lengthSeconds", "213"))
        .put("streamingData", JSONObject().put("expiresInSeconds", "21540").put("adaptiveFormats", JSONArray(formats)))

    private val full = listOf(
        format(137, "video/mp4; codecs=\"avc1.640028\"", 4000),
        format(139, "audio/mp4; codecs=\"mp4a.40.5\"", 50),
        format(140, "audio/mp4; codecs=\"mp4a.40.2\"", 130),
        format(249, "audio/webm; codecs=\"opus\"", 49),
        format(251, "audio/webm; codecs=\"opus\"", 136),
    )

    private class Call(val url: String, val headers: Map<String, String>, val body: JSONObject)
    /** Player requests in [calls]; visitor id requests apart in [visits], answered with "VD1", "VD2", … */
    private class FakeHttp(val answer: (Call) -> HttpResponse) : Http {
        val calls = ArrayList<Call>()
        val visits = ArrayList<Call>()
        override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            val c = Call(url, headers, JSONObject(body ?: "{}"))
            if (url == YtmStream.VISITOR_URL) {
                visits += c
                return HttpResponse(200, JSONObject().put("responseContext", JSONObject().put("visitorData", "VD" + visits.size)).toString())
            }
            calls += c
            return answer(c)
        }
    }

    private var now = 1_000_000L

    /** The media fetches the 1 MB check made: (User-Agent, from, to). */
    private val fetched = ArrayList<Triple<String, Long, Long>>()
    /** Which fetches are refused (null: the bytes come). */
    private var refuse: (ua: String, from: Long) -> Int? = { _, _ -> null }

    /** The app's own runner of the first range's fetch, put back after each test (off in most: they count the check's fetches). */
    private val headRunner = YtmStream.headRunner

    @Before fun setUp() {
        YtmStream.forget(); YtmStream.clock = { now }; YtmStream.useItx = false; YtmStream.headRunner = null
        YtmStream.fetch = { _, ua, from, to ->
            fetched += Triple(ua, from, to)
            refuse(ua, from)?.let { throw YtmFetchError(it) }
            ByteArray((to - from + 1).toInt())
        }
    }
    @After fun tearDown() {
        YtmStream.forget(); YtmStream.http = com.oneuibook.siren.next.spotify.UrlHttp; YtmStream.clock = System::currentTimeMillis
        YtmStream.fetch = YtmRange::httpsFetch; YtmStream.useItx = true; YtmStream.headRunner = headRunner
    }

    /**
     * 2.8.5, user 12-13 "걍 유튜브 뮤직 컨텐츠를 누르고 재생까지 오래걸림": the song's first range is fetched beside the
     * check of the range past the first megabyte, and both are handed to the player with the address, once: the player's
     * first read waits for no fetch of its own, and the checked range is not fetched twice.
     */
    @Test fun theFirstRangeComesWithTheAddressAndTheCheckedOneIsKept() {
        YtmStream.http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        YtmStream.headRunner = java.util.concurrent.Executor { it.run() }
        val a = YtmStream.resolve(vid)!!
        assertEquals(setOf(0L to YtmRange.CHUNK - 1L, YtmStream.AUTH_BOUNDARY to YtmStream.AUTH_BOUNDARY + YtmRange.CHUNK - 1L), fetched.map { it.second to it.third }.toSet())
        assertTrue("fetched as the client the address is for", fetched.all { it.first == a.ua })
        val head = YtmStream.head(a.url)
        assertEquals(setOf(0L, YtmStream.AUTH_BOUNDARY), head.keys)
        assertTrue(head.values.all { it.isDone && it.get().size == YtmRange.CHUNK })
        assertTrue("handed over once", YtmStream.head(a.url).isEmpty())
        // (the player reads the start and past the megabyte from what came with the address)
        fetched.clear()
        val r = YtmRange(a, YtmStream.fetch, { null }, java.util.concurrent.Executor { }, head = head)
        assertEquals(100, r.read(0, ByteArray(100), 0, 100))
        assertEquals(100, r.read(YtmStream.AUTH_BOUNDARY + 5, ByteArray(100), 0, 100))
        assertTrue("no fetch of its own for those", fetched.none { it.second == 0L || it.second == YtmStream.AUTH_BOUNDARY })
        // (how long it took is kept for the self test, without the address)
        val line = YtmStream.starts.lines().last()
        assertTrue(line, line.contains("video $vid: address from ") && line.contains("range past 1 MB came"))
        assertFalse(line.contains("googlevideo"))
        // (a client refused past the megabyte hands nothing over; the next client's ranges are)
        YtmStream.forget(); fetched.clear()
        refuse = { ua, from -> if (ua == YtmStream.CLIENTS[0].ua && from >= YtmStream.AUTH_BOUNDARY) 403 else null }
        val b = YtmStream.resolve(vid)!!
        assertEquals(YtmStream.CLIENTS[1].label, b.client)
        assertEquals(2, YtmStream.head(b.url).size)
    }

    @Test fun aFirstRangeThatFailedIsFetchedByThePlayerAsAnyOther() {
        YtmStream.http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        YtmStream.headRunner = java.util.concurrent.Executor { it.run() }
        // (the first range's fetch fails once, the check's comes)
        var failFirst = true
        val plain = YtmStream.fetch
        YtmStream.fetch = { u, ua, from, to -> if (from == 0L && failFirst) { failFirst = false; throw java.io.IOException("network") } else plain(u, ua, from, to) }
        val a = YtmStream.resolve(vid)!!
        val head = YtmStream.head(a.url)
        assertTrue(head.getValue(0L).isCompletedExceptionally)
        val r = YtmRange(a, YtmStream.fetch, { null }, java.util.concurrent.Executor { it.run() }, head = head)
        assertEquals(64, r.read(0, ByteArray(64), 0, 64))
    }

    @Test fun aacFirstThenOpusThenHeAac() {
        val a = YtmStream.pick(answer(formats = full), vid, YtmStream.CLIENTS[0], now)
        assertEquals(listOf(140, 251, 249, 139), a.map { it.itag })
        val best = a[0]
        assertEquals("AAC", best.codec)
        assertEquals(130, best.kbps)
        assertEquals(213_000L, best.durationMs)
        assertEquals(44.1f, best.khz, 0.01f)
        assertEquals(now + 21_540_000L, best.expiresAtMs)
        assertEquals(YtmStream.CLIENTS[0].ua, best.ua)
        assertEquals("AAC", best.quality().codec)
    }

    @Test fun formatsThatCannotBePlayedAsTheyAreArePassedOver() {
        val bad = listOf(
            format(140, "audio/mp4; codecs=\"mp4a.40.2\"", 130) { remove("url"); put("signatureCipher", "s=x&url=y") },
            format(141, "audio/mp4; codecs=\"mp4a.40.2\"", 256) { put("drmFamilies", JSONArray().put("WIDEVINE")) },
            format(142, "audio/mp4; codecs=\"mp4a.40.2\"", 200) { put("isDrc", true) },
            format(143, "audio/mp4; codecs=\"mp4a.40.2\"", 190) { put("audioTrack", JSONObject().put("audioIsDefault", false)) },
            format(144, "audio/mp4; codecs=\"mp4a.40.2\"", 180) { put("url", "http://rr1---sn-test.googlevideo.com/videoplayback") },
            format(145, "audio/mp4; codecs=\"mp4a.40.2\"", 170) { put("url", "https://evil.example/videoplayback") },
            format(146, "audio/mp4; codecs=\"mp4a.40.2\"", 160) { put("contentLength", "") },
            format(251, "audio/webm; codecs=\"opus\"", 136),
        )
        assertEquals(listOf(251), YtmStream.pick(answer(formats = bad), vid, YtmStream.CLIENTS[0], now).map { it.itag })
    }

    @Test fun signedOutAndAsTheNativeClient() {
        val http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        YtmStream.http = http
        val a = YtmStream.resolve(vid)
        assertNotNull(a)
        val c = http.calls.single()
        assertEquals(YtmStream.PLAYER_URL, c.url)
        val keys = c.headers.keys.map { it.lowercase() }
        assertFalse("no cookie", "cookie" in keys)
        assertFalse("no token", "authorization" in keys)
        assertFalse("no account index", "x-goog-authuser" in keys)
        assertEquals(YtmStream.CLIENTS[0].ua, c.headers["User-Agent"])
        assertEquals("ANDROID_VR", c.body.getJSONObject("context").getJSONObject("client").getString("clientName"))
        assertEquals(vid, c.body.getString("videoId"))
    }

    @Test fun anAnonymousVisitorIdGoesWithThePlayerRequest() {
        // (b92: without it YouTube asked the user's phone to sign in; user approved sending it, card 12-12 23:39 KST)
        val http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        YtmStream.http = http
        YtmStream.resolve(vid)
        val v = http.visits.single()
        val vkeys = v.headers.keys.map { it.lowercase() }
        assertFalse("no cookie", "cookie" in vkeys)
        assertFalse("no token", "authorization" in vkeys)
        val c = http.calls.single()
        assertEquals("VD1", c.body.getJSONObject("context").getJSONObject("client").getString("visitorData"))
        assertEquals("VD1", c.headers["X-Goog-Visitor-Id"])
        assertEquals("28", c.headers["X-YouTube-Client-Name"])
        // (kept: the next song asks with the same one)
        YtmStream.resolve("abcdefghijz")
        assertEquals(1, http.visits.size)
        now += YtmStream.VISITOR_MS
        YtmStream.resolve("abcdefghijy")
        assertEquals("a new one after it ages", 2, http.visits.size)
    }

    @Test fun askedToSignInANewVisitorIdIsTriedOnce() {
        val http = FakeHttp { c ->
            val vd = c.body.getJSONObject("context").getJSONObject("client").optString("visitorData")
            if (vd == "VD1") HttpResponse(200, answer("LOGIN_REQUIRED", emptyList()).toString())
            else HttpResponse(200, answer(formats = full).toString())
        }
        YtmStream.http = http
        val a = YtmStream.resolve(vid)!!
        assertEquals(YtmStream.CLIENTS[0].label, a.client)
        assertEquals(2, http.visits.size)
        assertEquals(2, http.calls.size)
    }

    /**
     * 3.0.1 (user 12-17 "유튜브 자막을 못가져오던데"): the player answer beside its audio (the caption tracks), asked as a
     * song's audio is: signed out, the visitor id, a new one once when asked to sign in, the next client after that.
     */
    @Test fun thePlayerAnswerBesideItsAudio() {
        val captions = JSONObject().put("playerCaptionsTracklistRenderer", JSONObject().put("captionTracks", JSONArray()
            .put(JSONObject().put("baseUrl", "https://www.youtube.com/api/timedtext?v=$vid&lang=ko&fmt=srv3").put("languageCode", "ko"))))
        val http = FakeHttp { c ->
            val cl = c.body.getJSONObject("context").getJSONObject("client")
            if (cl.optString("visitorData") == "VD1" || cl.getString("clientVersion") == YtmStream.CLIENTS[0].version)
                HttpResponse(200, answer("LOGIN_REQUIRED", emptyList()).toString())
            else HttpResponse(200, answer(formats = full).put("captions", captions).toString())
        }
        YtmStream.http = http
        val p = YtmStream.details(vid)!!
        assertFalse("no address is handed on", p.has("streamingData"))
        assertEquals("213", p.getJSONObject("videoDetails").getString("lengthSeconds"))
        assertEquals("ko", p.getJSONObject("captions").getJSONObject("playerCaptionsTracklistRenderer").getJSONArray("captionTracks").getJSONObject(0).getString("languageCode"))
        // the first client twice (a new visitor id once), then the second
        assertEquals(2, http.visits.size)
        assertEquals(listOf(YtmStream.CLIENTS[0].version, YtmStream.CLIENTS[0].version, YtmStream.CLIENTS[1].version),
            http.calls.map { it.body.getJSONObject("context").getJSONObject("client").getString("clientVersion") })
        assertTrue(http.calls.all { it.url == YtmStream.PLAYER_URL && it.headers["X-Goog-Visitor-Id"] != null })
        assertTrue("signed out", http.calls.none { c -> c.headers.keys.any { it.equals("Cookie", true) || it.equals("Authorization", true) } })
        assertEquals(YtmStream.CLIENTS[0].label + ": LOGIN_REQUIRED; " + YtmStream.CLIENTS[1].label + ": OK", YtmStream.lastDetails)
        // no client says OK, a broken answer, not a video id: nothing
        YtmStream.http = FakeHttp { c -> if (c.headers["User-Agent"] == YtmStream.CLIENTS[2].ua) HttpResponse(500, "") else HttpResponse(200, answer("LOGIN_REQUIRED", emptyList()).toString()) }
        assertNull(YtmStream.details(vid))
        assertTrue(YtmStream.lastDetails, YtmStream.lastDetails!!.endsWith(YtmStream.CLIENTS[2].label + ": HTTP 500"))
        val none = FakeHttp { fail("not asked"); HttpResponse(200, "{}") }
        YtmStream.http = none
        assertNull(YtmStream.details("../player"))
        assertTrue(none.calls.isEmpty() && none.visits.isEmpty())
    }

    @Test fun theIosClientIsTheLastOneAskedAndWhyNothingPlayedIsKept() {
        val http = FakeHttp { c ->
            val name = c.body.getJSONObject("context").getJSONObject("client").getString("clientName")
            if (name == "IOS") HttpResponse(200, answer(formats = full).toString())
            else HttpResponse(200, answer("LOGIN_REQUIRED", emptyList()).toString())
        }
        YtmStream.http = http
        val a = YtmStream.resolve(vid)!!
        assertEquals("IOS 20.10.4", a.client)
        assertEquals(YtmStream.CLIENTS[2].ua, a.ua)
        assertNull(YtmStream.lastMiss)
        YtmStream.http = FakeHttp { HttpResponse(200, answer("LOGIN_REQUIRED", emptyList()).toString()) }
        assertNull(YtmStream.resolve("abcdefghijz"))
        val miss = YtmStream.lastMiss!!
        assertTrue(miss, miss.startsWith("video abcdefghijz, visitor id sent"))
        assertEquals(1 + YtmStream.CLIENTS.size, miss.lines().size)
        assertTrue(miss.contains("LOGIN_REQUIRED"))
        assertFalse(miss.contains("googlevideo"))
    }

    @Test fun theNextClientIsAskedWhenTheFirstGivesNothing() {
        val http = FakeHttp { c ->
            val v = c.body.getJSONObject("context").getJSONObject("client").getString("clientVersion")
            if (v == YtmStream.CLIENTS[0].version) HttpResponse(200, answer("UNPLAYABLE", emptyList()).toString())
            else HttpResponse(200, answer(formats = full).toString())
        }
        YtmStream.http = http
        val a = YtmStream.resolve(vid)!!
        assertEquals(YtmStream.CLIENTS[1].label, a.client)
        assertEquals(YtmStream.CLIENTS[1].ua, a.ua)
        assertEquals(2, http.calls.size)
    }

    @Test fun theAddressIsRememberedUntilCloseToItsExpiry() {
        val http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        YtmStream.http = http
        val a = YtmStream.resolve(vid)!!
        assertSame(a, YtmStream.resolve(vid))
        assertSame(a, YtmStream.known(vid))
        assertEquals(1, http.calls.size)
        now = a.expiresAtMs - YtmStream.EXPIRY_MARGIN_MS + 1
        YtmStream.resolve(vid)
        assertEquals("asked again near the expiry", 2, http.calls.size)
        now += 1_000
        YtmStream.resolve(vid, fresh = true)
        assertEquals("asked again when refused", 3, http.calls.size)
    }

    @Test fun aNewAddressMidSongIsForTheSameFormat() {
        // (the song reads Opus 251; a fresh answer would pick AAC 140 first: the same itag is kept, the bytes line up)
        val http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        YtmStream.http = http
        now += 1_000
        val a = YtmStream.resolve(vid, fresh = true, itag = 251)!!
        assertEquals(251, a.itag)
        assertEquals("Opus", a.codec)
        // (not offered any more: the best one, the stream then checks the length)
        YtmStream.forget(vid)
        assertEquals(140, YtmStream.resolve(vid, fresh = true, itag = 999)!!.itag)
    }

    @Test fun nothingPlayableIsNull() {
        YtmStream.http = FakeHttp { HttpResponse(200, answer("UNPLAYABLE", emptyList()).toString()) }
        assertNull(YtmStream.resolve(vid))
        YtmStream.http = FakeHttp { HttpResponse(403, "") }
        assertNull(YtmStream.resolve(vid))
        assertNull("not a video id: never asked", YtmStream.resolve("../player"))
    }

    @Test fun answerLinesCarryNoAddress() {
        YtmStream.http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        val line = YtmStream.ask(vid, YtmStream.CLIENTS[0]).line()
        assertTrue(line, line.startsWith("ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps"))
        assertFalse(line.contains("googlevideo"))
    }

    @Test fun theProbeFetchesTheFirstRangeAndOnePastTheFirstMegabyteAndReportsNoAddress() {
        YtmStream.http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        val asked = ArrayList<Pair<Long, Long>>()
        val uas = ArrayList<String>()
        val p = YtmStream.probe(vid) { _, agent, from, to -> asked += from to to; uas += agent; ByteArray((to - from + 1).toInt()) }
        assertEquals("PASS", p.status)
        assertEquals(0L to 65_535L, asked[0])
        assertEquals(YtmStream.AUTH_BOUNDARY to YtmStream.AUTH_BOUNDARY + YtmRange.CHUNK - 1, asked[1])
        assertEquals(YtmStream.CLIENTS[0].ua, uas[0])
        assertEquals("each client's best format, two ranges each", 2 * YtmStream.CLIENTS.size, asked.size)
        assertFalse(p.summary.contains("googlevideo") || p.detail.contains("googlevideo"))
        assertTrue(p.detail, p.detail.contains("first range: 65536 bytes"))
        assertTrue(p.detail, p.detail.contains("past 1 MB: OK"))
        val refused = YtmStream.probe(vid) { _, _, _, _ -> throw YtmFetchError(403) }
        assertEquals("FAIL", refused.status)
        assertTrue(refused.detail, refused.detail.contains("first range: HTTP 403"))
        // (b97: the first megabyte comes, nothing after it: the minute-long song)
        val capped = YtmStream.probe(vid) { _, _, from, to -> if (from >= YtmStream.AUTH_BOUNDARY) throw YtmFetchError(403); ByteArray((to - from + 1).toInt()) }
        assertEquals("FAIL", capped.status)
        assertTrue(capped.summary, capped.summary.startsWith("only the first megabyte comes"))
        assertTrue(capped.detail, capped.detail.contains("past 1 MB: HTTP 403"))
        YtmStream.http = FakeHttp { HttpResponse(200, answer("LOGIN_REQUIRED", emptyList()).toString()) }
        assertEquals("FAIL", YtmStream.probe(vid) { _, _, _, _ -> fail(); ByteArray(0) }.status)
    }

    @Test fun anAddressWhoseBytesStopAtTheFirstMegabyteIsPassedOverForTheNextClient() {
        // (b97 "1분 넘어가면 끊기는": the first client's bytes stop at 1 MB, the second's go on)
        val http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        YtmStream.http = http
        refuse = { ua, from -> if (ua == YtmStream.CLIENTS[0].ua && from >= YtmStream.AUTH_BOUNDARY) 403 else null }
        val a = YtmStream.resolve(vid)!!
        assertEquals(YtmStream.CLIENTS[1].label, a.client)
        assertEquals("one full-size range from the first megabyte on",
            Triple(YtmStream.CLIENTS[0].ua, YtmStream.AUTH_BOUNDARY, YtmStream.AUTH_BOUNDARY + YtmRange.CHUNK - 1), fetched[0])
        // (asked again for the same song: the refused client is not asked at all)
        now += 1_000
        val before = http.calls.size
        assertEquals(YtmStream.CLIENTS[1].label, YtmStream.resolve(vid, fresh = true)!!.client)
        assertTrue(http.calls.drop(before).none { it.body.getJSONObject("context").getJSONObject("client").getString("clientVersion") == YtmStream.CLIENTS[0].version })
        // (another song: the refused client is asked last for a while)
        val other = "abcdefghijz"
        val b2 = http.calls.size
        YtmStream.resolve(other)
        assertEquals(YtmStream.CLIENTS[1].version, http.calls[b2].body.getJSONObject("context").getJSONObject("client").getString("clientVersion"))
        // (every client capped: nothing to play, and why is kept)
        refuse = { _, from -> if (from >= YtmStream.AUTH_BOUNDARY) 403 else null }
        assertNull(YtmStream.resolve("abcdefghijy"))
        val miss = YtmStream.lastMiss!!
        assertTrue(miss, miss.contains("bytes past the first megabyte refused (HTTP 403 at 1024 KB)"))
        assertFalse(miss.contains("googlevideo"))
    }

    @Test fun aShortFileIsCheckedFromItsStartAndANetworkFailureTellsNothing() {
        val short = listOf(format(140, "audio/mp4; codecs=\"mp4a.40.2\"", 130) { put("contentLength", "300000") })
        YtmStream.http = FakeHttp { HttpResponse(200, answer(formats = short).toString()) }
        assertNotNull(YtmStream.resolve(vid))
        assertEquals(0L to 299_999L, fetched[0].second to fetched[0].third)
        YtmStream.forget(); fetched.clear()
        YtmStream.fetch = { _, _, _, _ -> throw java.io.IOException("network") }
        assertNotNull("a check the network failed is no refusal: the address is tried", YtmStream.resolve(vid))
    }

    @Test fun aStreamThatBreaksWhilePlayingIsKeptAndItsClientPassedOver() {
        YtmStream.http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        val a = YtmStream.resolve(vid)!!
        assertEquals(YtmStream.CLIENTS[0].label, a.client)
        now += 62_000
        YtmStream.noteBreak(a, 1_048_576, YtmFetchError(403), true)
        val line = YtmStream.lastBreak!!
        assertTrue(line, line.startsWith("video $vid, ANDROID_VR 1.65.10, itag 140: HTTP 403 at 1024 KB of 3368 KB (30%), 62s after"))
        assertTrue(line, line.endsWith("address asked again: yes"))
        assertFalse(line.contains("googlevideo"))
        assertNull("forgotten: the reopen asks again", YtmStream.known(vid))
        assertEquals(YtmStream.CLIENTS[1].label, YtmStream.resolve(vid)!!.client)
        // (a network that went away says nothing about the client)
        val b = YtmStream.resolve("abcdefghijz")!!
        YtmStream.noteBreak(b, 0, java.io.IOException("timed out"), false)
        assertTrue(YtmStream.lastBreak!!.contains("timed out at 0 KB"))
    }

    @Test fun whatYouTubeMusicSaysASongIsIsKept() {
        YtmStream.noteType(vid, "MUSIC_VIDEO_TYPE_UGC")
        YtmStream.noteType("../player", "MUSIC_VIDEO_TYPE_ATV")
        assertEquals("MUSIC_VIDEO_TYPE_UGC", YtmStream.typeOf(vid))
        assertEquals("", YtmStream.typeOf("../player"))
        assertEquals("user upload (YouTube video)", YtmStream.typeWords(YtmStream.typeOf(vid)))
        assertEquals("YouTube Music song (official audio)", YtmStream.typeWords("MUSIC_VIDEO_TYPE_ATV"))
        assertEquals("official music video", YtmStream.typeWords("MUSIC_VIDEO_TYPE_OMV"))
        // (a row's play button carries it)
        val row = JSONObject().put("musicResponsiveListItemRenderer", JSONObject()
            .put("flexColumns", JSONArray().put(JSONObject().put("musicResponsiveListItemFlexColumnRenderer", JSONObject()
                .put("text", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "怪獣の花唄")))))))
            .put("playlistItemData", JSONObject().put("videoId", vid))
            .put("overlay", JSONObject().put("musicItemThumbnailOverlayRenderer", JSONObject().put("content", JSONObject()
                .put("musicPlayButtonRenderer", JSONObject().put("playNavigationEndpoint", JSONObject().put("watchEndpoint", JSONObject()
                    .put("videoId", vid).put("watchEndpointMusicSupportedConfigs", JSONObject().put("watchEndpointMusicConfig",
                        JSONObject().put("musicVideoType", "MUSIC_VIDEO_TYPE_ATV"))))))))))
        val out = ArrayList<YtmItem>()
        YtmParse.items(row, out, 5)
        assertEquals("MUSIC_VIDEO_TYPE_ATV", out.single().videoType)
    }

    @Test fun onlyYouTubeMediaHostsOverHttps() {
        assertTrue(YtmStream.isAllowedMediaUrl("https://rr3---sn-ab12.googlevideo.com/videoplayback?x=1"))
        assertFalse(YtmStream.isAllowedMediaUrl("http://rr3---sn-ab12.googlevideo.com/videoplayback"))
        assertFalse(YtmStream.isAllowedMediaUrl("https://googlevideo.com.evil.example/videoplayback"))
        assertFalse(YtmStream.isAllowedMediaUrl("https://evil.example/?u=.googlevideo.com"))
    }
}
