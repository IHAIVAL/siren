package com.oneuibook.siren.next.ytm

import com.metrolist.innertubex.extraction.ExtractedStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Instant

/** An InnerTubeX answer (user card 12-13 "InnerTubeX 라이브러리 추가") read as the player's audio, and what it never carries. */
class YtmItxTest {
    private fun stream(url: String = "https://rr2---sn-test.googlevideo.com/videoplayback?itag=774", bytes: Long? = 7_340_032L) = ExtractedStream(
        videoId = "abcdefghijk", audioUrl = url,
        headers = mapOf("User-Agent" to "Mozilla/5.0 test", "Origin" to "https://music.youtube.com", "Referer" to "https://music.youtube.com/",
            "Cookie" to "SAPISID=secret", "Authorization" to "SAPISIDHASH x"),
        loudnessDb = -6.0, expiresAt = Instant.fromEpochMilliseconds(9_000_000L), contentLengthBytes = bytes, itag = 774,
        mimeType = "audio/webm", codecs = "opus", bitrate = 256_000, sampleRate = 48_000, clientName = "WEB_REMIX",
        profileId = "WEB_REMIX", requireBoundedRange = true, rangeChunkSizeBytes = 1_048_576L)

    @Test fun aPremiumAnswerIsReadAsTheAccountsOwnAudio() {
        val a = YtmItx.audioOf(stream(), signedIn = true, now = 1_000L)!!
        assertEquals(774, a.itag)
        assertEquals("Opus", a.codec)
        assertEquals(256, a.kbps)
        assertEquals(48f, a.khz, 0.01f)
        assertEquals(7_340_032L, a.bytes)
        assertEquals(9_000_000L, a.expiresAtMs)
        assertEquals("InnerTubeX WEB_REMIX (signed in)", a.client)
        assertEquals("WEB_REMIX", YtmItx.profileOf(a.client))
        assertEquals("Mozilla/5.0 test", a.ua)
        // (the account's cookie and its hash never go with the media fetch)
        assertEquals(setOf("User-Agent", "Origin", "Referer"), a.headers.keys)
        assertFalse(a.describe().contains("googlevideo"))
        assertTrue(a.describe(), a.describe().startsWith("itag 774 Opus 256kbps 48kHz"))
    }

    @Test fun whatThePlayerCannotReadIsNotTaken() {
        assertNull("another host", YtmItx.audioOf(stream(url = "https://example.com/v?x"), true, 0))
        assertNull("plain http", YtmItx.audioOf(stream(url = "http://rr2---sn-test.googlevideo.com/v?x"), true, 0))
        assertNull("no length: ranges cannot be planned", YtmItx.audioOf(stream(bytes = null), true, 0))
        assertNull(YtmItx.profileOf("ANDROID_VR 1.65.10"))
    }
}
