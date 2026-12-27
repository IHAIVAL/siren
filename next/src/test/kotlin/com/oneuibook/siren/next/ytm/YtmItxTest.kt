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
        // (12-27: the words 0.14.0 has for a visitor id that YouTube does not take, tried with it against a made-up YouTube)
        assertTrue(YtmItx.visitorRefused(failed(attempt("VISIONOS", null, "request:InnerTubeHttpException"), attempt("WEB_KIDS", null, "playability:UNPLAYABLE"))))
        assertTrue(YtmItx.visitorRefused(failed(attempt("VISIONOS", null, "no_playable_response"))))
        assertFalse("the song", YtmItx.visitorRefused(failed(attempt("VISIONOS", null, "playability:UNPLAYABLE"), attempt("WEB_REMIX", null, "request:InnerTubeHttpException"))))
        assertFalse(YtmItx.visitorRefused(failed()))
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
