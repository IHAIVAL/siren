package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.LyricsAsk
import com.oneuibook.siren.next.core.ffi.LyricsClock
import com.oneuibook.siren.next.core.ffi.LyricsNet
import com.oneuibook.siren.next.core.ffi.LyricsProvider
import com.oneuibook.siren.next.core.ffi.LyricsSource
import com.oneuibook.siren.next.core.ffi.LyricsWeb
import com.oneuibook.siren.next.core.ffi.NetHeader
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.core.ffi.Lyrics as CoreLyrics
import com.oneuibook.siren.next.core.ffi.LyricsCand as CoreCand
import com.oneuibook.siren.next.core.ffi.WebAnswer
import com.oneuibook.siren.next.core.ffi.SongQuery as CoreSong

/**
 * A lyrics GET: the body for HTTP 200, else null (tests give a fake). Only https. A request that got no answer (time out,
 * no connection) throws.
 */
fun interface LyricsHttp {
    fun get(url: String, headers: Map<String, String>, timeoutMs: Int): String?

    /**
     * The answer with its status (2.0.0 b68 L3: only a real "not there" is remembered). The default (a fake) says 200 with
     * a body, else 404; [URL] gives the server's own status.
     */
    fun answer(url: String, headers: Map<String, String>, timeoutMs: Int): HttpAnswer =
        get(url, headers, timeoutMs).let { HttpAnswer(if (it != null) 200 else 404, it) }

    companion object {
        private val AGENT = "SirenNext/" + BuildConfig.VERSION_NAME + " (Android)"
        private val CORE by lazy { LyricsNet.core(AGENT) }

        /** What the core's lookups ask: its own client for [URL], [http] itself for a fake. */
        internal fun net(http: LyricsHttp): LyricsNet = if (http === URL) CORE else LyricsNet.madeUp(object : LyricsWeb {
            override fun answer(url: String, headers: List<NetHeader>, timeoutMs: Int): WebAnswer? =
                runCatching { http.answer(url, headers.associate { it.name to it.value }, timeoutMs) }.getOrNull()?.let { WebAnswer(it.code, it.body?.wire()) }
        })

        /** The app's own name as User-Agent (honest, as the old app), redirects followed within https (the core's client). */
        val URL: LyricsHttp = object : LyricsHttp {
            override fun get(url: String, headers: Map<String, String>, timeoutMs: Int): String? = answer(url, headers, timeoutMs).body

            override fun answer(url: String, headers: Map<String, String>, timeoutMs: Int): HttpAnswer {
                val a = CoreNet.send("GET", url, mapOf("User-Agent" to AGENT) + headers, follow = true, connectMs = 4500, readMs = timeoutMs)
                return HttpAnswer(a.code, if (a.code != 200) null else a.body.toString(Charsets.UTF_8))
            }
        }
    }
}

/** An HTTP answer: [code] the status, [body] for 200 only. */
data class HttpAnswer(val code: Int, val body: String?) {
    /** The server said the thing is not there (404, 410), as opposed to failing to answer. */
    val notThere: Boolean get() = code == 404 || code == 410
}

/**
 * What a lyrics lookup knows of the track. [title] as the service names it; [clean] without "(feat. …)", "- Live …".
 * [key]: the song (its id), [alt]: its title in its own script when it is known ([LyricsTitle]); [isrc]: the recording's
 * ISRC when the caller has it at hand ([AppleTtml] also asks the app by [key]).
 */
data class LyricsQuery(val artist: String, val title: String, val album: String, val durationMs: Long, val key: String = "", val alt: String? = null,
                       val isrc: String? = null) {
    val primary: String get() = LyricsText.primaryArtist(artist)
    val clean: String get() = LyricsText.cleanTitle(title.trim())
}

/** A provider of synced lyrics. [wantKorean]: also its own Korean translation track when it has one. */
interface SyncProvider {
    val id: String
    val name: String
    fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics?
    /** What a search for [keyword] finds, as the provider orders it: the list lyrics are linked from by hand. */
    fun candidates(keyword: String, q: LyricsQuery? = null): List<LyricsCand> = emptyList()
    /** One candidate's lyrics. */
    fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? = null
    /** [l], its answer for [q], is surely this recording's: as the first source's it is taken at once ([SyncPick]). */
    fun sure(q: LyricsQuery, l: Lyrics): Boolean = false
    /** Its last lookup of [q] got no answer from somewhere it asked (no connection, an error), as opposed to "not there". */
    fun noAnswer(q: LyricsQuery): Boolean = false
}

/**
 * One candidate of a provider's search (old LyricsCandidate). [synced]: null when the search does not say; [extra]:
 * Kugou's access key; LRCLIB's lyrics come with its search answer ([syncedText], [plainText]).
 */
data class LyricsCand(
    val provider: String, val id: String, val title: String, val artist: String, val durationMs: Long, val synced: Boolean? = null,
    val extra: String = "", val syncedText: String? = null, val plainText: String? = null,
)

internal fun LyricsQuery.wire() = CoreSong(artist.wire(), title.wire(), album.wire(), durationMs, key.wire(), alt?.wire(), isrc?.wire())
internal fun CoreSong.app() = LyricsQuery(artist, title, album, durationMs, key, alt, isrc)
internal fun LyricsCand.wire() = CoreCand(provider.wire(), id.wire(), title.wire(), artist.wire(), durationMs, synced, extra.wire(), syncedText?.wire(), plainText?.wire())
internal fun CoreCand.app() = LyricsCand(provider, id, title, artist, durationMs, synced, extra, syncedText, plainText)

/** [f] as the core asks it; what it throws is no answer. */
internal fun asking(f: (String) -> String?): LyricsAsk = object : LyricsAsk {
    override fun ask(name: String): String? = runCatching { f(name) }.getOrNull()?.wire()
}

internal fun ticking(now: () -> Long): LyricsClock = object : LyricsClock { override fun now(): Long = now.invoke() }

/** A provider of the core's (core/siren-lyrics, find). */
abstract class CoreProvider internal constructor(internal val core: LyricsProvider) : SyncProvider {
    override val id: String = core.id()
    override val name: String = core.name()
    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? = core.lookup(q.wire(), wantKorean)?.app()
    override fun candidates(keyword: String, q: LyricsQuery?): List<LyricsCand> = core.candidates(keyword.wire(), q?.wire()).map { it.app() }
    override fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? = core.load(c.wire(), wantKorean)?.app()
    override fun sure(q: LyricsQuery, l: Lyrics): Boolean = core.sure(q.wire(), l.wire())
    override fun noAnswer(q: LyricsQuery): Boolean = core.noAnswer(q.wire())
}

/** This provider as the core asks it: its own, or one made here (a test's). */
internal fun SyncProvider.core(): LyricsProvider = (this as? CoreProvider)?.core ?: LyricsProvider.own(let { p ->
    object : LyricsSource {
        override fun id() = p.id
        override fun name() = p.name
        override fun lookup(query: CoreSong, wantKorean: Boolean): CoreLyrics? = runCatching { p.lookup(query.app(), wantKorean) }.getOrNull()?.wire()
        override fun candidates(keyword: String, query: CoreSong?): List<CoreCand>? = runCatching { p.candidates(keyword, query?.app()).map { it.wire() } }.getOrNull()
        override fun load(cand: CoreCand, wantKorean: Boolean): CoreLyrics? = runCatching { p.load(cand.app(), wantKorean) }.getOrNull()?.wire()
        override fun sure(query: CoreSong, lyrics: CoreLyrics): Boolean = runCatching { p.sure(query.app(), lyrics.app()) }.getOrDefault(false)
        override fun noAnswer(query: CoreSong): Boolean = runCatching { p.noAnswer(query.app()) }.getOrDefault(true)
    }
})

/** lrclib.net: synced LRC (and dual-language LRC), lengths in seconds; within 4 s. */
class Lrclib(http: LyricsHttp) : CoreProvider(LyricsProvider.lrclib(LyricsHttp.net(http)))

/** NetEase Cloud Music: word-synced YRC, else LRC; its Korean `tlyric` track; its romaji (`romalrc`) for Sing. */
class NetEase(http: LyricsHttp) : CoreProvider(LyricsProvider.netEase(LyricsHttp.net(http)))

/** QQ Music: LRC and its Korean `trans` track (base64). */
class QqMusic(http: LyricsHttp) : CoreProvider(LyricsProvider.qqMusic(LyricsHttp.net(http)))

/** Kugou: LRC by search candidate (id + access key), strict length check. */
class Kugou(http: LyricsHttp) : CoreProvider(LyricsProvider.kugou(LyricsHttp.net(http)))
