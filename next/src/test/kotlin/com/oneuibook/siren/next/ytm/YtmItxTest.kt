package com.oneuibook.siren.next.ytm

import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.StreamAttemptDiagnostic
import com.metrolist.innertubex.extraction.StreamDiagnostics
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.strategy.ClientSelectionRequest
import com.metrolist.innertubex.extraction.strategy.ContentAwareFallbackStrategy
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Instant

/** An InnerTubeX answer (user card 12-13 "InnerTubeX 라이브러리 추가") read as the player's audio, and what it never carries. */
class YtmItxTest {
    private fun stream(url: String = "https://rr2---sn-test.googlevideo.com/videoplayback?itag=774", bytes: Long? = 7_340_032L, profile: String = "WEB_REMIX") = ExtractedStream(
        videoId = "abcdefghijk", audioUrl = url,
        headers = mapOf("User-Agent" to "Mozilla/5.0 test", "Origin" to "https://music.youtube.com", "Referer" to "https://music.youtube.com/",
            "Cookie" to "SAPISID=secret", "Authorization" to "SAPISIDHASH x"),
        loudnessDb = -6.0, expiresAt = Instant.fromEpochMilliseconds(9_000_000L), contentLengthBytes = bytes, itag = 774,
        mimeType = "audio/webm", codecs = "opus", bitrate = 256_000, sampleRate = 48_000, clientName = "WEB_REMIX",
        profileId = profile, requireBoundedRange = true, rangeChunkSizeBytes = 1_048_576L)

    @Test fun aPremiumAnswerIsReadAsTheAccountsOwnAudio() {
        val a = YtmItx.audioOf(stream(), signedIn = true, now = 1_000L)!!
        assertEquals(774, a.itag)
        assertEquals("Opus", a.codec)
        assertEquals(256, a.kbps)
        assertEquals("how loud it is", -6f, a.loudnessDb!!, 0f)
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

    private fun film(url: String? = "https://rr2---sn-test.googlevideo.com/videoplayback?itag=247&pot=t", mime: String = "video/webm", codecs: String = "vp9",
        bytes: Long? = 20_000_000L, width: Int? = 1280, height: Int? = 720, profile: String = "WEB_REMIX__po") = ExtractedStream(
        videoId = "abcdefghijk", audioUrl = "https://rr2---sn-test.googlevideo.com/videoplayback?itag=251",
        headers = mapOf("User-Agent" to "Mozilla/5.0 test", "Origin" to "https://music.youtube.com", "cookie" to "SAPISID=secret", "Authorization" to "SAPISIDHASH x", "Range" to "bytes=0-"),
        loudnessDb = null, expiresAt = Instant.fromEpochMilliseconds(9_000_000L), contentLengthBytes = 1L, itag = 251, mimeType = "audio/webm", codecs = "opus",
        bitrate = 130_000, sampleRate = 48_000, clientName = "WEB_REMIX", profileId = profile, requireBoundedRange = true, rangeChunkSizeBytes = 1_048_576L,
        videoUrl = url, videoWidth = width, videoHeight = height, videoMimeType = mime, videoCodecs = codecs, videoBitrate = 700_000, videoItag = 247, videoContentLengthBytes = bytes)

    /** 2027-01-02 17:45 KST "있음-1분만 됨": a video's picture from the account's own request. */
    @Test fun theAccountsPictureIsReadWithoutWhatTellsTheAccount() {
        val f = YtmItx.filmOf(film(), 1_000L)!!
        val a = f.at!!
        assertEquals(1280 to 720, f.width to f.height)
        assertEquals(247 to 20_000_000L, a.itag to a.bytes)
        assertEquals(700 to 9_000_000L, a.kbps to a.expiresAtMs)
        assertEquals("video/webm; codecs=\"vp9\"", a.mime)
        assertEquals("InnerTubeX WEB_REMIX__po (signed in)", a.client)
        assertEquals("Mozilla/5.0 test", a.ua)
        assertEquals(setOf("User-Agent", "Origin"), a.headers.keys)
        assertFalse("it had a token", f.tokenless)
        assertTrue(YtmItx.filmOf(film(profile = "WEB_REMIX__nopo"), 0)!!.tokenless)
        assertEquals(247, YtmItx.filmOf(film(mime = "video/mp4", codecs = "avc1.4d401f"), 0)!!.at!!.itag)
    }

    @Test fun aPictureThatIsNotPlainRangesIsNotTaken() {
        for ((what, s) in listOf(
            "none" to film(url = null), "SABR" to film(url = "sabr-video://abcdefghijk"),
            "HLS" to film(url = "https://manifest.googlevideo.com/api/manifest/hls_variant/x/file/index.m3u8"),
            "another host" to film(url = "https://example.com/videoplayback?x"), "plain http" to film(url = "http://rr2---sn-test.googlevideo.com/videoplayback?x"),
            "no length" to film(bytes = null), "no size" to film(width = null), "no height" to film(height = 0),
            "AV1" to film(mime = "video/mp4", codecs = "av01.0.05M.08"), "HDR" to film(codecs = "vp09.02.51.10"), "HDR by its old name" to film(codecs = "vp9.2"),
            "the sound in it" to film(mime = "video/mp4", codecs = "avc1.42001E, mp4a.40.2"))) assertNull(what, YtmItx.filmOf(s, 0))
    }

    /** The picture is asked of the clients the sound is: YouTube Music's own first, and none that is signed out before it. */
    @Test fun aPictureIsAskedForAsYouTubeMusic() {
        val h = YtmItx.filmHints(720, vp9 = false)
        assertEquals(listOf<Any?>(true, 720, true, false, false, true, false, false), listOf(h.wantVideo, h.maxVideoHeight, h.premium, h.allowHls, h.allowSabr, h.allowBoundedRange, h.allowProgressive, h.allowWebmVideo))
        fun asked(hints: ContentHints, aside: Set<String>) = ContentAwareFallbackStrategy().selectClients(ClientSelectionRequest(
            hints = hints, authenticated = true, premium = true, availablePoTokenProviders = YtmBotGuard.KINDS, javaScriptRuntimeAvailable = true, webViewAvailable = true,
            excludedClients = aside)).candidates.mapNotNull { it.manifest?.id }
        val sound = ContentHints().withPremium(true).withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true)
        for (aside in listOf(emptySet(), YtmItx.WITHOUT_TOKEN)) {
            val picture = asked(h, aside)
            assertEquals("$picture", "WEB_REMIX", picture.first())
            assertTrue("nobody the sound does not ask: $picture", asked(sound, aside).containsAll(picture))
        }
    }

    /** 3.15.0: with what goes without a token set aside, InnerTubeX still has YouTube Music's own player to ask, with one. */
    @Test fun anAccountThatNeedsATokenIsStillAskedForAsYouTubeMusic() {
        assertTrue(YtmItx.WITHOUT_TOKEN.toString(), YtmItx.WITHOUT_TOKEN.containsAll(listOf("WEB_REMIX__nopo", "WEB_CREATOR__nopo")))
        assertTrue(YtmItx.WITHOUT_TOKEN.toString(), YtmItx.WITHOUT_TOKEN.all { it.endsWith("__nopo") })
        fun tokenless(profile: String, signedIn: Boolean) = YtmItx.tokenless(YtmItx.audioOf(stream(profile = profile), signedIn, 0)!!)
        assertTrue(tokenless("WEB_REMIX__nopo", true))
        assertFalse("it had one", tokenless("WEB_REMIX__po", true))
        assertFalse("it takes none", tokenless("VISIONOS_0_1__nopo", true))
        assertFalse("nobody's account", tokenless("WEB_REMIX__nopo", false))
        fun asked(aside: Set<String>, tokens: Set<PoTokenProviderKind>) = ContentAwareFallbackStrategy().selectClients(ClientSelectionRequest(
            hints = ContentHints().withPremium(true).withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true),
            authenticated = true, premium = true, availablePoTokenProviders = tokens, javaScriptRuntimeAvailable = true, webViewAvailable = true,
            excludedClients = aside)).candidates.mapNotNull { it.manifest?.id }
        // (the kind the app's page makes: with another the library would not ask it)
        assertTrue("WEB_REMIX" in asked(YtmItx.WITHOUT_TOKEN, YtmBotGuard.KINDS))
        assertEquals("a Premium account's order does not go by it", asked(emptySet(), setOf(PoTokenProviderKind.WEB_BOTGUARD)), asked(emptySet(), YtmBotGuard.KINDS))
        assertFalse("no page to make one", "WEB_REMIX" in asked(YtmItx.WITHOUT_TOKEN, emptySet()))
        assertTrue("Premium needs none", "WEB_REMIX" in asked(emptySet(), emptySet()))
    }

    @Test fun whyNothingCameNamesTheLastClientsAsked() {
        fun attempt(client: String, profile: String?, outcome: String) = StreamAttemptDiagnostic(client, profile, "Mozilla/5.0 test", outcome)
        fun failed(vararg attempts: StreamAttemptDiagnostic) = StreamResolveException(StreamResolveException.Reason.NO_PLAYABLE_STREAM,
            "Unable to resolve stream data.", diagnostics = StreamDiagnostics(attempts.toList(), usedAuthenticatedWatchPage = true))
        assertEquals("NO_PLAYABLE_STREAM: WEB_REMIX__nopo playability:UNPLAYABLE, WEB_REMIX cipher:IllegalStateException", YtmItx.why(failed(
            attempt("TVHTML5", null, "selection:login_required"),
            attempt("WEB_REMIX", "WEB_REMIX__nopo", "playability:UNPLAYABLE"),
            attempt("WEB_REMIX", null, "cipher:IllegalStateException"))))
        assertEquals("NO_PLAYABLE_STREAM", YtmItx.why(failed()))
    }

    /** 12-23: the table named before was on a host path InnerTubeX refuses, so it was never read. A kept, fresh table from
     *  the address the app names answers without a request; from a refused one it is not looked at. */
    @Test fun theTableOfYouTubesPlayersIsOneTheLibraryReads() {
        val table = """{"schemaVersion":1,"players":{"0a1b2c3d":{"sig":"Zk(1,1941,INPUT)","nClass":"ur","sts":20802}}}"""
        fun kept(from: String) = object : PlayerConfigRepository {
            override val enabled = true
            override val sourceUrl = from
            override val defaultSourceUrl = from
            override var cachedJson = table
            override var cachedAtMs = System.currentTimeMillis()
            override var cachedSourceUrl = from
            override var cachedEtag = ""
        }
        val player = "https://www.youtube.com/s/player/0a1b2c3d/player_ias.vflset/en_US/base.js"
        HttpClient(Android).use { http ->
            assertEquals(20802, runBlocking { RemotePlayerConfigStore(http, kept(YtmItx.PLAYER_CONFIG_URL)).getSignatureTimestamp(player) })
        }
    }
}
