package com.oneuibook.siren.next.ytm

import android.content.Context
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.extraction.strategy.PlaybackClientCatalog
import com.metrolist.innertubex.models.YouTubeLocale
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.io.File

/**
 * YouTube Music through InnerTubeX (user card 12-13 02:12 KST "InnerTubeX 라이브러리 추가"; user 12-13 "국내는 무료
 * 없다니까?", "bitchord 구현법을 참고해 걍 안되는건 전부"): the account the user signed in with ([YtmAuth], their own
 * cookie; nobody else's) asks for the song, as BitChord does, so a Premium account gets its own audio (Opus ~256 kbps,
 * itag 774) instead of the signed-out 128 kbps. InnerTubeX picks the client, solves the player's cipher (QuackJS) and asks
 * [YtmBotGuard] for PO tokens. Its answer becomes a [YtmAudio] played the same way (the core's ranges, memory only, nothing
 * saved). HLS and SABR answers are not taken (the platform player reads plain ranges). Null, or nothing set up: the
 * signed-out clients of [YtmStream] are asked as before. Addresses, cookies and tokens are never logged or reported.
 */
object YtmItx {
    private class Parts(val inner: InnerTube, val extractor: InnerTubeExtractor, val guard: YtmBotGuard, val http: HttpClient)

    @Volatile private var parts: Parts? = null
    @Volatile private var app: Context? = null

    /** The last answer in words, for the self test: the client, the format, signed in or not; or why none. No address. */
    @Volatile var lastLine: String? = null
        private set

    /** Called once by the app. Nothing is built until a song asks. */
    fun init(c: Context) { app = c.applicationContext }

    val ready: Boolean get() = app != null

    /** The PO-token page's state, for the self test. */
    fun guardLine(): String = parts?.guard?.let { g -> "minted ${g.minted}" + (g.lastError?.let { ", last error: $it" } ?: "") } ?: "not started"

    /** How the signed-in account's songs are asked for, for the self test: it names no account. */
    fun accountLine(): String =
        if (YtmAuth.needsToken) "asked with a token (without one YouTube refused them past 1 MB: probably no Premium)" else "asked without a token, as Premium's are"

    /** What InnerTubeX did for the last song and when (ms since it was asked for): where a search stood that came to nothing. */
    private val steps = ArrayDeque<String>()
    @Volatile private var askedAt = 0L

    /** Its own words, without the figures and names that may follow them: no address, video, token or account. */
    internal fun note(message: String) {
        val said = message.split(' ').takeWhile { '=' !in it }.joinToString(" ").filter { it.isLetter() || it in " -;" }.trim().take(48)
        synchronized(steps) { steps += "$said ${(System.nanoTime() - askedAt) / 1_000_000} ms"; while (steps.size > STEPS) steps.removeFirst() }
    }

    internal fun soFar(): String = synchronized(steps) { steps.joinToString().ifEmpty { "nothing" } }

    private fun parts(): Parts? {
        parts?.let { return it }
        val c = app ?: return null
        synchronized(this) {
            parts?.let { return it }
            val http = HttpClient(Android) {
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }) }
                install(HttpTimeout) { requestTimeoutMillis = 30_000; connectTimeoutMillis = 15_000; socketTimeoutMillis = 20_000 }
                expectSuccess = false
            }
            val log = InnerTubeLogger { e ->
                if (e.tag == "InnerTubeExtractor" || e.tag == "YtConfigParser") note(e.message)
                if (e.level != InnerTubeLogLevel.DEBUG) android.util.Log.i("SirenItx", e.tag + ": " + e.message)
            }
            val prefs = c.getSharedPreferences("siren_itx", Context.MODE_PRIVATE)
            // (the table of YouTube's players kept between runs)
            val repo = object : PlayerConfigRepository {
                override val enabled = true
                override val sourceUrl = PLAYER_CONFIG_URL
                override val defaultSourceUrl = PLAYER_CONFIG_URL
                override var cachedJson: String
                    get() = prefs.getString("json", "") ?: ""
                    set(v) { prefs.edit().putString("json", v).apply() }
                override var cachedAtMs: Long
                    get() = prefs.getLong("at", 0L)
                    set(v) { prefs.edit().putLong("at", v).apply() }
                override var cachedSourceUrl: String
                    get() = prefs.getString("src", "") ?: ""
                    set(v) { prefs.edit().putString("src", v).apply() }
                override var cachedEtag: String
                    get() = prefs.getString("etag", "") ?: ""
                    set(v) { prefs.edit().putString("etag", v).apply() }
            }
            val inner = InnerTube(http, logger = log)
            val store = RemotePlayerConfigStore(http, repo, log)
            val cipher = YouTubeCipherService(http, store, log)
            // (the players kept here for InnerTubeX 0.7.0; it reads none since 0.14.0)
            File(c.cacheDir, "itx_players").deleteRecursively()
            val guard = YtmBotGuard(c)
            val ex = InnerTubeExtractor(YtConfigParserImpl(http, inner, store, log, cipher), cipher, inner, tokenProvider = guard, logger = log)
            return Parts(inner, ex, guard, http).also { parts = it }
        }
    }

    /** Builds the parts a first song would wait for (the client, the kept table of players); true when built. No request about a song. */
    fun warm(): Boolean = parts() != null

    /**
     * [videoId]'s audio through InnerTubeX, signed in when the user is ([YtmAuth.playerCookie]); [excluded]: InnerTubeX
     * profiles refused for this song. Blocks (a worker thread); null when nothing playable came.
     *
     * Every account is asked for as a Premium one, whose songs need no PO token. One that was found to need it
     * ([YtmAuth.needsToken]) has the profiles that go without one set aside, so InnerTubeX asks [YtmBotGuard] from the first.
     */
    fun resolve(videoId: String, excluded: Set<String>, visitor: String?): YtmAudio? = ask(videoId, excluded, visitor).audio

    /** What InnerTubeX gave, and when that is nothing, whether it was the anonymous visitor id that YouTube did not take. */
    class Said(val audio: YtmAudio?, val visitorRefused: Boolean = false)

    /** [resolve], with why it came to nothing. */
    fun ask(videoId: String, excluded: Set<String>, visitor: String?): Said {
        val p = parts() ?: return Said(null)
        val cookie = YtmAuth.playerCookie()
        p.inner.cookie = cookie
        if (visitor != null) p.inner.visitorData = visitor
        p.inner.locale = YouTubeLocale(gl = "KR", hl = "ko")
        val signedIn = cookie != null
        val hints = ContentHints().withPremium(signedIn).withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true)
        val aside = if (YtmAuth.needsToken) excluded + WITHOUT_TOKEN else excluded
        var asked = false
        synchronized(steps) { steps.clear(); askedAt = System.nanoTime() }
        val s = try {
            runBlocking {
                withTimeoutOrNull(TIMEOUT_MS) {
                    p.extractor.extract(videoId, hints, aside, if (signedIn) AudioQuality.HIGH else AudioQuality.AUTO, generateClientPlaybackNonce()).also { asked = true }
                }
            }
        } catch (e: StreamResolveException) {
            lastLine = "video $videoId: none (${why(e)})" + if (signedIn) ", signed in" else ", signed out"
            return Said(null, !signedIn && visitorRefused(e))
        } catch (e: Exception) {
            lastLine = "video $videoId: stopped (${e.javaClass.simpleName})"
            return Said(null)
        }
        if (s == null) {
            lastLine = "video $videoId: none (${if (asked) "every client refused" else "no answer in ${TIMEOUT_MS / 1000} s"})" + (if (signedIn) ", signed in" else ", signed out") +
                if (asked) "" else ", so far: " + soFar()
            return Said(null)
        }
        val a = audioOf(s, signedIn, System.currentTimeMillis()) ?: run {
            lastLine = "video $videoId: ${s.profileId} gave a stream this player cannot read (HLS/SABR or another host)"
            return Said(null)
        }
        lastLine = "video $videoId: " + a.describe()
        return Said(a)
    }

    /**
     * Whether YouTube refused the anonymous visitor id and not the song: the visionOS client, which InnerTubeX asks first when
     * nobody is signed in, then gets an HTTP error or an empty answer, with that id for every song (12-27, InnerTubeX's
     * findings of 12-25: about one id in four). Where it is the song, YouTube says so (UNPLAYABLE and the like).
     */
    fun visitorRefused(e: StreamResolveException): Boolean =
        e.diagnostics?.attempts.orEmpty().any { it.clientName == "VISIONOS" && (it.outcome == "no_playable_response" || it.outcome.startsWith("request:InnerTubeHttpException")) }

    /** Whether the account asked for [a] without the PO token that YouTube lets Premium alone go without. */
    fun tokenless(a: YtmAudio): Boolean = a.client.endsWith(SIGNED_IN) && profileOf(a.client) in WITHOUT_TOKEN

    /** InnerTubeX's profiles that ask so. */
    internal val WITHOUT_TOKEN: Set<String> by lazy {
        PlaybackClientCatalog.automaticManifests.filter { it.poTokens.gvs.premiumMayBypass }.mapTo(HashSet()) { it.id + "__nopo" }
    }

    /** Why InnerTubeX gave nothing, with what the last clients it asked came to ("WEB_REMIX__nopo playability:UNPLAYABLE"): words
     *  of its own, no address, token or account in them. */
    fun why(e: StreamResolveException): String {
        val asked = e.diagnostics?.attempts.orEmpty().filterNot { it.outcome.startsWith("selection:") }
            .map { (it.profileId ?: it.clientName) + " " + it.outcome.substringBefore(',') }.distinct().takeLast(3)
        return e.reason.name + if (asked.isEmpty()) "" else ": " + asked.joinToString(", ")
    }

    /** An InnerTubeX stream as the player's [YtmAudio]; null when it is not plain ranges on YouTube's media hosts. */
    fun audioOf(s: ExtractedStream, signedIn: Boolean, now: Long): YtmAudio? {
        if (s.sabrBootstrap != null || !YtmStream.isAllowedMediaUrl(s.audioUrl)) return null
        val bytes = s.contentLengthBytes ?: return null
        if (bytes <= 0) return null
        val mime = (s.mimeType ?: "audio/mp4").let { m -> if (s.codecs.isNullOrBlank() || m.contains("codecs")) m else "$m; codecs=\"${s.codecs}\"" }
        val ua = s.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value.orEmpty()
        val expires = s.expiresAt?.toEpochMilliseconds() ?: (now + 5 * 3_600_000L)
        return YtmAudio(s.videoId, s.audioUrl, s.itag, mime, ((s.bitrate ?: 0) + 500) / 1000, bytes, (s.sampleRate ?: 0) / 1000f,
            0L, ITX_PREFIX + s.profileId + if (signedIn) SIGNED_IN else "", ua, expires, now,
            headers = s.headers.filterKeys { k -> !k.equals("Cookie", true) && !k.equals("Authorization", true) && !k.equals("Range", true) })
    }

    /** The client label of an InnerTubeX answer starts with this; the rest up to " (" is its profile id. */
    const val ITX_PREFIX = "InnerTubeX "
    private const val SIGNED_IN = " (signed in)"

    fun profileOf(client: String): String? = if (client.startsWith(ITX_PREFIX)) client.removePrefix(ITX_PREFIX).substringBefore(" (") else null

    private const val TIMEOUT_MS = 30_000L
    private const val STEPS = 8
    /**
     * The open table of YouTube's players (how each one ciphers its addresses). InnerTubeX reads one only from Faraday, its
     * own project's; the Zemer one named here until 3.14.0 it never asked for, so every new player was worked out by running
     * its whole script (seconds), and a player that could not be was a song without the account's audio (found 12-23: YouTube's
     * player of 12-22, e03ac44d).
     */
    internal const val PLAYER_CONFIG_URL = "https://raw.githubusercontent.com/MetrolistGroup/faraday/master/registry/player_configs.json"
}
