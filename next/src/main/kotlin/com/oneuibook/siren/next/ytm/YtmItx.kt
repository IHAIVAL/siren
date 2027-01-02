package com.oneuibook.siren.next.ytm

import android.content.Context
import com.oneuibook.siren.next.core.ffi.YtmAccountFilm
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
import java.net.URI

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
    fun resolve(videoId: String, excluded: Set<String>, visitor: String?): YtmAudio? {
        val p = parts() ?: return null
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
            return null
        } catch (e: Exception) {
            lastLine = "video $videoId: stopped (${e.javaClass.simpleName})"
            return null
        }
        if (s == null) {
            lastLine = "video $videoId: none (${if (asked) "every client refused" else "no answer in ${TIMEOUT_MS / 1000} s"})" + (if (signedIn) ", signed in" else ", signed out") +
                if (asked) "" else ", so far: " + soFar()
            return null
        }
        val a = audioOf(s, signedIn, System.currentTimeMillis()) ?: run {
            lastLine = "video $videoId: ${s.profileId} gave a stream this player cannot read (HLS/SABR or another host)"
            return null
        }
        lastLine = "video $videoId: " + a.describe()
        return a
    }

    /**
     * The picture of the video [videoId] as the signed-in account's own request gives it (user 2027-01-02 17:45 KST "있음-1분만 됨":
     * what signed-out clients give ends after a minute): asked as its sound is, in a request of its own, so that the sound's stays as it
     * is. At most [height] px high, in VP9 only with [vp9]; [excluded]: InnerTubeX profiles refused for this picture. Null: nobody is
     * signed in. Blocks (a worker thread). What comes of it is not [lastLine]'s, which tells of the songs.
     */
    fun film(videoId: String, height: Int, vp9: Boolean, excluded: Set<String>): YtmAccountFilm? {
        val cookie = YtmAuth.playerCookie() ?: return null
        val p = parts() ?: return null
        p.inner.cookie = cookie
        p.inner.locale = YouTubeLocale(gl = "KR", hl = "ko")
        val aside = if (YtmAuth.needsToken) excluded + WITHOUT_TOKEN else excluded
        val s = try {
            runBlocking {
                withTimeoutOrNull(TIMEOUT_MS) { p.extractor.extract(videoId, filmHints(height, vp9), aside, AudioQuality.HIGH, generateClientPlaybackNonce()) }
            }
        } catch (e: StreamResolveException) {
            return none("none (${why(e)})")
        } catch (e: Exception) {
            return none("stopped (${e.javaClass.simpleName})")
        }
        return if (s == null) none("no answer in ${TIMEOUT_MS / 1000} s") else filmOf(s, System.currentTimeMillis()) ?: none("${s.profileId} gave no picture that can be shown")
    }

    private fun none(why: String) = YtmAccountFilm(null, 0, 0, why, false)

    /** As the sound is asked for, with the picture beside. */
    internal fun filmHints(height: Int, vp9: Boolean): ContentHints = ContentHints(wantVideo = true, maxVideoHeight = height).withPremium(true)
        .withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true, allowWebmVideo = vp9)

    /**
     * The picture of an InnerTubeX stream; null when it is not plain ranges on YouTube's media hosts, has the sound in it, or is in a
     * codec that is not shown (AV1, and VP9 of more than 8 bits, which is HDR's).
     */
    internal fun filmOf(s: ExtractedStream, now: Long): YtmAccountFilm? {
        val url = s.videoUrl ?: return null
        if (s.sabrBootstrap != null || s.sabrVideoBootstrap != null || !YtmStream.isAllowedMediaUrl(url)) return null
        // (a playlist of HLS is on such a host too)
        if (runCatching { URI(url).path }.getOrNull() != "/videoplayback") return null
        val codecs = s.videoCodecs.orEmpty()
        if (',' in codecs || !(codecs.startsWith("avc1.") || codecs == "vp9" || codecs.startsWith("vp09.00."))) return null
        val bytes = s.videoContentLengthBytes?.takeIf { it > 0 } ?: return null
        val w = s.videoWidth?.takeIf { it > 0 } ?: return null
        val h = s.videoHeight?.takeIf { it > 0 } ?: return null
        val mime = s.videoMimeType?.takeIf { it.startsWith("video/") } ?: return null
        val at = YtmAudio(s.videoId, url, s.videoItag ?: return null, "$mime; codecs=\"$codecs\"", ((s.videoBitrate ?: 0) + 500) / 1000, bytes, 0f,
            (s.mediaMetadata?.durationSeconds ?: 0L) * 1000L, ITX_PREFIX + s.profileId + SIGNED_IN, agentOf(s), expiresOf(s, now), now, headers = headersOf(s))
        return YtmAccountFilm(at, w, h, null, tokenless(at))
    }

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
        return YtmAudio(s.videoId, s.audioUrl, s.itag, mime, ((s.bitrate ?: 0) + 500) / 1000, bytes, (s.sampleRate ?: 0) / 1000f,
            0L, ITX_PREFIX + s.profileId + if (signedIn) SIGNED_IN else "", agentOf(s), expiresOf(s, now), now,
            headers = headersOf(s), loudnessDb = s.loudnessDb?.toFloat())
    }

    private fun agentOf(s: ExtractedStream) = s.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value.orEmpty()
    private fun expiresOf(s: ExtractedStream, now: Long) = s.expiresAt?.toEpochMilliseconds() ?: (now + 5 * 3_600_000L)

    /** What goes with the fetch of its bytes: never the account's cookie or its hash. */
    private fun headersOf(s: ExtractedStream) = s.headers.filterKeys { k -> !k.equals("Cookie", true) && !k.equals("Authorization", true) && !k.equals("Range", true) }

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
