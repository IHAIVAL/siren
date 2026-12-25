package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.core.ffi.NetRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

/**
 * YouTube Music's direct stream (user 12-12 "직접받기") as the app calls it. Who is asked, what is picked and how the
 * bytes come is tested in the core (core/siren-sources/tests/ytm_stream.rs and ytm_range.rs).
 */
@RunWith(RobolectricTestRunner::class)
class YtmStreamTest {
    /** (a song's first range is asked for beside its address, on a thread of its own, while a test reads this) */
    private val asked = java.util.concurrent.CopyOnWriteArrayList<NetRequest>()
    /** What the media host does with a range; null: it gives it. */
    private var refuse: (from: Long) -> Int? = { null }

    /** YouTube with one song of [BYTES] bytes, each byte telling its place. */
    private fun web(status: String = "OK") = CoreNet.madeUp { r ->
        asked.add(r)
        fun json(o: JSONObject) = NetAnswer(200, emptyList(), o.toString().toByteArray())
        when {
            r.method == "GET" -> {
                val (from, to) = r.url.substringAfter("&range=").split('-').map { it.toLong() }
                refuse(from)?.let { NetAnswer(it, emptyList(), ByteArray(0)) }
                    ?: NetAnswer(200, emptyList(), ByteArray((to - from + 1).toInt()) { at(from + it) })
            }
            r.url.contains("/visitor_id") -> json(JSONObject().put("responseContext", JSONObject().put("visitorData", "VD")))
            else -> json(JSONObject().put("playabilityStatus", JSONObject().put("status", status).put("reason", ""))
                .put("videoDetails", JSONObject().put("lengthSeconds", "213"))
                .put("streamingData", JSONObject().put("expiresInSeconds", "21540").put("adaptiveFormats", JSONArray().put(JSONObject()
                    .put("itag", 140).put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"").put("bitrate", 130_000).put("contentLength", "$BYTES")
                    .put("approxDurationMs", "213000").put("audioSampleRate", "44100").put("url", "https://r1.googlevideo.com/videoplayback?id=x")))))
        }
    }

    private fun at(i: Long) = (i % 251).toByte()

    @After fun tearDown() = YtmStream.startOver()

    @Test fun aSongsAddressAndItsBytesComeThroughTheCore() {
        YtmStream.startOver(web(), premium = false)
        assertFalse(YtmStream.ready(VID))
        val a = YtmStream.resolve(VID)!!
        assertEquals("AAC", a.codec)
        assertEquals("AAC 130kbps 44.1kHz", listOf(a.quality().codec, "${a.quality().kbps}kbps", "${a.quality().khz}kHz").joinToString(" "))
        assertEquals("itag 140 AAC 130kbps 44.1kHz, $BYTES bytes, ANDROID_VR 1.65.10", a.describe())
        assertTrue(YtmStream.ready(VID))
        assertEquals(a, YtmStream.known(VID))
        val s = YtmStream.open(VID)!!
        assertEquals(BYTES, s.size)
        val b = ByteArray(1010)
        assertEquals(1000, s.readAt(700_000, b, 10, 1000))
        assertArrayEquals(ByteArray(1000) { at(700_000L + it) }, b.copyOfRange(10, 1010))
        assertEquals("the end", -1, s.readAt(BYTES, b, 0, 10))
        s.close()
        try { s.readAt(0, b, 0, 10); fail("closed") } catch (e: IOException) {}
        // signed out, always
        assertTrue(asked.none { r -> r.headers.any { it.name.equals("Cookie", true) || it.name.equals("Authorization", true) } })
        assertTrue(YtmStream.starts.lines().any { it.contains("video $VID: address from ANDROID_VR 1.65.10") && !it.contains("googlevideo") })
        YtmStream.forget(VID)
        assertNull(YtmStream.known(VID))
    }

    @Test fun whyNothingPlayedIsKeptForTheSelfTest() {
        YtmStream.startOver(web("UNPLAYABLE"), premium = false)
        assertNull(YtmStream.resolve(VID))
        assertNull(YtmStream.open(VID))
        assertTrue(YtmStream.lastMiss!!.startsWith("video $VID, visitor id sent"))
        assertNull(YtmStream.details(VID))
        assertTrue(YtmStream.lastDetails!!.contains("UNPLAYABLE"))
        assertEquals("FAIL", YtmStream.probe(VID).status)
        YtmStream.startOver(web(), premium = false)
        assertEquals("213", YtmStream.details(VID)!!.getJSONObject("videoDetails").getString("lengthSeconds"))
        assertEquals("PASS", YtmStream.probe(VID).status)
        assertNull(YtmStream.lastMiss)
    }

    /** docs/VIDEO_PLAN.md V0: the self test's look at a video's picture, which names neither the video nor an address. */
    @Test fun thePictureProbeNamesNoVideo() {
        YtmStream.startOver(web(), premium = false)
        val p = YtmStream.probePicture(VID)
        assertEquals("FAIL", p.status)
        assertEquals("no client gave a picture that can be shown", p.summary)
        assertTrue(p.detail.contains("ANDROID_VR 1.65.10: OK, no picture formats"))
        assertFalse(p.detail.contains(VID) || p.detail.contains("googlevideo"))
    }

    /** b97: the first megabyte comes, nothing after it while it plays: the reading fails as a stream's does, and why is kept. */
    @Test fun aStreamRefusedWhilePlayingFailsTheRead() {
        YtmStream.startOver(web(), premium = false)
        val s = YtmStream.open(VID)!!
        refuse = { 403 }
        assertNotNull(s)
        try { s.readAt(BYTES - 1000, ByteArray(100), 0, 100); fail("refused") } catch (e: IOException) { assertEquals("HTTP 403", e.message) }
        assertTrue(YtmStream.lastBreak!!.contains("HTTP 403") && !YtmStream.lastBreak!!.contains("googlevideo"))
        s.close()
    }

    @Test fun whatYouTubeMusicSaysASongIsIsKept() {
        YtmStream.noteType(VID, "MUSIC_VIDEO_TYPE_UGC")
        YtmStream.noteType("../player", "MUSIC_VIDEO_TYPE_ATV")
        assertEquals("MUSIC_VIDEO_TYPE_UGC", YtmStream.typeOf(VID))
        assertEquals("", YtmStream.typeOf("../player"))
        assertEquals("user upload (YouTube video)", YtmStream.typeWords(YtmStream.typeOf(VID)))
        assertEquals("YouTube Music song (official audio)", YtmStream.typeWords("MUSIC_VIDEO_TYPE_ATV"))
        assertEquals("official music video", YtmStream.typeWords("MUSIC_VIDEO_TYPE_OMV"))
    }

    @Test fun onlyYouTubeMediaHostsOverHttps() {
        assertTrue(YtmStream.isAllowedMediaUrl("https://rr3---sn-ab12.googlevideo.com/videoplayback?x=1"))
        assertFalse(YtmStream.isAllowedMediaUrl("http://rr3---sn-ab12.googlevideo.com/videoplayback"))
        assertFalse(YtmStream.isAllowedMediaUrl("https://googlevideo.com.evil.example/videoplayback"))
        assertFalse(YtmStream.isAllowedMediaUrl("https://evil.example/?u=.googlevideo.com"))
    }

    private companion object {
        const val VID = "abcdefghijk"
        const val BYTES = 3_449_447L
    }
}
