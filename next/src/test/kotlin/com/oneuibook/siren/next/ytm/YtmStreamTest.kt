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

    @Before fun setUp() { YtmStream.forget(); YtmStream.clock = { now } }
    @After fun tearDown() { YtmStream.forget(); YtmStream.http = com.oneuibook.siren.next.spotify.UrlHttp; YtmStream.clock = System::currentTimeMillis }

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

    @Test fun theProbeFetchesOneRangeAndReportsNoAddress() {
        YtmStream.http = FakeHttp { HttpResponse(200, answer(formats = full).toString()) }
        var asked: Pair<Long, Long>? = null
        var ua = ""
        val p = YtmStream.probe(vid) { _, agent, from, to -> asked = from to to; ua = agent; ByteArray((to - from + 1).toInt()) }
        assertEquals("PASS", p.status)
        assertEquals(0L to 65_535L, asked)
        assertEquals(YtmStream.CLIENTS[0].ua, ua)
        assertFalse(p.summary.contains("googlevideo") || p.detail.contains("googlevideo"))
        assertTrue(p.detail, p.detail.contains("first range: 65536 bytes"))
        val refused = YtmStream.probe(vid) { _, _, _, _ -> throw YtmFetchError(403) }
        assertEquals("FAIL", refused.status)
        assertTrue(refused.summary.contains("403"))
        YtmStream.http = FakeHttp { HttpResponse(200, answer("LOGIN_REQUIRED", emptyList()).toString()) }
        assertEquals("FAIL", YtmStream.probe(vid) { _, _, _, _ -> fail(); ByteArray(0) }.status)
    }

    @Test fun onlyYouTubeMediaHostsOverHttps() {
        assertTrue(YtmStream.isAllowedMediaUrl("https://rr3---sn-ab12.googlevideo.com/videoplayback?x=1"))
        assertFalse(YtmStream.isAllowedMediaUrl("http://rr3---sn-ab12.googlevideo.com/videoplayback"))
        assertFalse(YtmStream.isAllowedMediaUrl("https://googlevideo.com.evil.example/videoplayback"))
        assertFalse(YtmStream.isAllowedMediaUrl("https://evil.example/?u=.googlevideo.com"))
    }
}
