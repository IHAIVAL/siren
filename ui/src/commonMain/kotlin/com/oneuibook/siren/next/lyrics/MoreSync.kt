package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.lyricsParseAny
import com.oneuibook.siren.next.core.ffi.lyricsParseKaraoke
import com.oneuibook.siren.next.core.ffi.lyricsParseLyricsPlus
import com.oneuibook.siren.next.core.ffi.lyricsParseUnison
import com.oneuibook.siren.next.core.wire
import java.net.URLEncoder
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/*
 * More synced-lyrics sources, ported from upstream Prism (MIT, Bundelldebug/prism-music-android 2787891,
 * LyricsSources.java "B1A1"; user 12-12 "프리즘도 재탐구 · 신기능도", items 1–4 picked):
 *
 *  - LyricsPlus     the YouLy+ backend on volunteer mirrors, all raced at once, the last one that answered asked first
 *  - BetterLyrics   Apple Music TTML through the BetterLyrics backend (lyrics-api.boidu.dev/getLyrics)
 *  - BL Portato     QQ Music karaoke timing through the same backend (/qq/getLyrics)
 *  - Unison         community-submitted lyrics (TTML, LRC or plain; unison.boidu.dev)
 *  - YouTube Music  a YouTube Music song's own Lyrics tab ([YtmLyricsSource], "ytm:" songs only)
 *
 * All are unofficial community hosts, like Apple's TTML (an exception to CLAUDE.md written in PROGRESS): optional, on by
 * default, every failure ignored. Only https and only their own hosts ([MoreSync.HOSTS]); what is sent is the title,
 * artist, album and length (no account, no token). They are word-sync backups after Apple's TTML (Settings > Lyrics).
 * The servers match by the length they are given: an answer without a length of its own is taken as the asked one.
 */
object MoreSync {
    const val LYRICSPLUS = "lyricsplus"
    const val BETTER = "betterlyrics"
    const val PORTATO = "portato"
    const val UNISON = "unison"
    const val YTM = "ytm_lyrics"

    /** The new ids in their built-in order (right after Apple's TTML). */
    val IDS = listOf(LYRICSPLUS, BETTER, PORTATO, UNISON, YTM)

    /** The LyricsPlus mirrors (upstream LP_MIRRORS). */
    val LP_MIRRORS = listOf(
        "lyricsplus.prjktla.my.id", "lyricsplus.atomix.one", "lyricsplus.binimum.org",
        "lyricsplus.prjktla.workers.dev", "lyricsplus-seven.vercel.app", "lyrics-plus-backend.vercel.app")
    const val BOIDU = "lyrics-api.boidu.dev"
    const val UNISON_HOST = "unison.boidu.dev"

    /** The only hosts these sources ask (exactly, https, port 443). */
    val HOSTS: Set<String> = LP_MIRRORS.toSet() + BOIDU + UNISON_HOST

    const val TIMEOUT_MS = 6000

    /** https, one of [HOSTS] exactly, no user part, the default port. */
    fun allowed(url: String?): Boolean {
        val u = runCatching { java.net.URI(url ?: return false) }.getOrNull() ?: return false
        return u.scheme.equals("https", true) && u.rawUserInfo == null && (u.port == -1 || u.port == 443) && u.host?.lowercase() in HOSTS
    }

    internal fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** A GET to an allowed host: the body, or null (not allowed, no answer, too large). */
    internal fun get(http: LyricsHttp, url: String, timeoutMs: Int = TIMEOUT_MS): String? {
        if (!allowed(url)) return null
        return runCatching { http.get(url, ACCEPT, timeoutMs) }.getOrNull()?.takeIf { it.length <= Ttml.MAX_CHARS }
    }

    private val ACCEPT = mapOf("Accept" to "application/json, application/ttml+xml, */*")

    /** [l] with the length the server matched by when it gave none of its own. */
    internal fun withLength(l: Lyrics?, source: String, askedMs: Long): Lyrics? =
        l?.takeIf { it.lines.isNotEmpty() }?.copy(source = source, srcDurationMs = l.srcDurationMs.takeIf { it > 0 } ?: maxOf(0L, askedMs))

    // ------------------------------------------------------------------ wire formats (upstream parseAny; core/siren-lyrics, formats.rs)
    /** TTML, QRC / YRC karaoke, LRC or plain text, possibly in one to three JSON envelopes. */
    fun parseAny(raw: String?, wantKorean: Boolean = true): Lyrics? = lyricsParseAny(raw.wire(), wantKorean)?.app()

    /** QRC (`text(start,dur)`) and YRC (`(start,dur,0)text`) karaoke lines, or null when it is neither. */
    fun karaoke(v: String): Lyrics? = lyricsParseKaraoke(v.wire())?.app()
}

/**
 * LyricsPlus (`/v2/lyrics/get`): every mirror asked at once, the first good answer wins and its mirror is asked first
 * next time (upstream lyricsPlus). Syllables marked as background vocals are left out, as the TTML reader does.
 */
class LyricsPlus(
    private val http: LyricsHttp,
    private val isrcOf: (String) -> String? = { null },
    private val pool: ExecutorService = POOL,
    private val waitMs: Long = WAIT_MS,
) : SyncProvider {
    override val id = MoreSync.LYRICSPLUS
    override val name = "LyricsPlus"

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val title = q.clean; val artist = q.primary
        if (title.isEmpty()) return null
        val isrc = AppleTtml.isrc(q.isrc) ?: q.key.takeIf { it.isNotEmpty() }?.let { k -> AppleTtml.isrc(runCatching { isrcOf(k) }.getOrNull()) }
        val qs = "/v2/lyrics/get?title=" + MoreSync.enc(title) + "&artist=" + MoreSync.enc(artist) +
            (if (q.durationMs > 0) "&duration=" + q.durationMs / 1000 else "") + (if (q.album.isNotEmpty()) "&album=" + MoreSync.enc(q.album) else "") +
            (if (isrc != null) "&isrc=" + MoreSync.enc(isrc) else "")
        val ecs = ExecutorCompletionService<Pair<String, Lyrics?>>(pool)
        val fs = ArrayList<Future<Pair<String, Lyrics?>>>()
        for (host in hosts()) fs += runCatching { ecs.submit { host to parse(MoreSync.get(http, "https://$host$qs")) } }.getOrNull() ?: continue
        val deadline = System.currentTimeMillis() + waitMs
        try {
            repeat(fs.size) {
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) return null
                val f = ecs.poll(left, TimeUnit.MILLISECONDS) ?: return null
                val (host, r) = runCatching { f.get() }.getOrNull() ?: return@repeat
                if (r != null) { lastGood = host; return MoreSync.withLength(r, name, q.durationMs) }
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            fs.forEach { it.cancel(true) }
        }
        return null
    }

    companion object {
        /** The mirror that answered last, asked first (process-wide, as upstream). */
        @Volatile var lastGood: String? = null
        const val WAIT_MS = 5500L
        private val POOL: ExecutorService = Executors.newCachedThreadPool { r -> Thread(r, "lyricsplus").apply { isDaemon = true } }

        fun hosts(): List<String> = listOfNotNull(lastGood?.takeIf { it in MoreSync.LP_MIRRORS }) + MoreSync.LP_MIRRORS.filter { it != lastGood }

        /** One answer: `lyrics[]` of `{time, duration, text, syllabus[{time, duration, text, isBackground}]}` (ms). */
        fun parse(body: String?): Lyrics? = lyricsParseLyricsPlus(body.wire())?.app()
    }
}

/** BetterLyrics: Apple Music's TTML ([portato] false) or QQ Music's karaoke timing ([portato] true, "BL Portato"). */
class BetterLyrics(private val http: LyricsHttp, private val portato: Boolean) : SyncProvider {
    override val id = if (portato) MoreSync.PORTATO else MoreSync.BETTER
    override val name = if (portato) "BetterLyrics Portato" else "BetterLyrics"

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val title = q.clean
        if (title.isEmpty()) return null
        val url = "https://" + MoreSync.BOIDU + (if (portato) "/qq/getLyrics" else "/getLyrics") + "?s=" + MoreSync.enc(title) + "&a=" + MoreSync.enc(q.primary) +
            (if (q.durationMs > 0) "&d=" + q.durationMs / 1000 else "") + (if (q.album.isNotEmpty()) "&al=" + MoreSync.enc(q.album) else "")
        return MoreSync.withLength(MoreSync.parseAny(MoreSync.get(http, url), wantKorean), name, q.durationMs)
    }
}

/** Unison: `{success, data: {lyrics, format, syncType}}`, the lyrics as TTML, LRC or plain text. */
class Unison(private val http: LyricsHttp) : SyncProvider {
    override val id = MoreSync.UNISON
    override val name = "Unison"

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val title = q.clean
        if (title.isEmpty()) return null
        val url = "https://" + MoreSync.UNISON_HOST + "/lyrics?song=" + MoreSync.enc(title) + "&artist=" + MoreSync.enc(q.primary) +
            (if (q.album.isNotEmpty()) "&album=" + MoreSync.enc(q.album) else "") + (if (q.durationMs > 0) "&duration=" + q.durationMs / 1000 else "")
        return MoreSync.withLength(parse(MoreSync.get(http, url), wantKorean), name, q.durationMs)
    }

    companion object {
        fun parse(body: String?, wantKorean: Boolean = true): Lyrics? = lyricsParseUnison(body.wire(), wantKorean)?.app()
    }
}

/**
 * A YouTube Music song's own Lyrics tab (upstream LyricsSources.youtubeMusic): only for songs played from YouTube Music
 * (key "ytm:<video id>"), the very recording, so its length is the track's. [read]: the tab as LRC when YouTube Music
 * times it (`timedLyricsData`), else its plain text, or null ([com.oneuibook.siren.next.ytm.YtmLyrics]).
 */
class YtmLyricsSource(private val read: (String) -> String?) : SyncProvider {
    override val id = MoreSync.YTM
    override val name = "YouTube Music"

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val vid = q.key.removePrefix(PREFIX).takeIf { q.key.startsWith(PREFIX) && VIDEO_ID.matches(it) } ?: return null
        val text = runCatching { read(vid) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val r = if (text.trimStart().startsWith("[")) LyricsText.parse(text, "") else LyricsText.parse("", text)
        return r?.takeIf { it.lines.isNotEmpty() }?.copy(source = name, srcDurationMs = maxOf(0L, q.durationMs))
    }

    companion object {
        const val PREFIX = "ytm:"
        val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    }
}
