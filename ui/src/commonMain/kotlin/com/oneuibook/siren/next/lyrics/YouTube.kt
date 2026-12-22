package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.CaptionList
import com.oneuibook.siren.next.core.ffi.youtubeByTime
import com.oneuibook.siren.next.core.ffi.youtubeJson3
import com.oneuibook.siren.next.core.ffi.youtubeListed
import com.oneuibook.siren.next.core.ffi.youtubeListedOnPage
import com.oneuibook.siren.next.core.ffi.youtubeOriginalTrack
import com.oneuibook.siren.next.core.ffi.youtubePairCues
import com.oneuibook.siren.next.core.ffi.youtubePick
import com.oneuibook.siren.next.core.ffi.youtubeSearch
import com.oneuibook.siren.next.core.ffi.youtubeVideoId
import com.oneuibook.siren.next.core.ffi.youtubeWithFormat
import com.oneuibook.siren.next.core.ffi.youtubeXml
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject
import java.net.URLEncoder
import com.oneuibook.siren.next.core.ffi.CaptionCue as CoreCue
import com.oneuibook.siren.next.core.ffi.CaptionTrack as CoreTrack
import com.oneuibook.siren.next.core.ffi.YouTubeVideo as CoreVideo

/**
 * The official video's own captions on YouTube (ported from the old app, user 12-01 "유튜브에 공식이 있고 거기에 자막이
 * 있잖아"): its uploader's Korean captions as the translation, or its original-language captions as timed lyrics when
 * nobody had any. Only the artist's channel or a verified one, this title, about this length. The app's UA without
 * "(Android)" (0.9.53: YouTube sends a phone page to it).
 *
 * 3.0.1 (user 12-17 "유튜브 자막을 못가져오던데"): the caption addresses a watch page lists are served empty (HTTP 200,
 * no bytes) without a token made in YouTube's own player, so no video gave captions any more. [player] (the app:
 * [com.oneuibook.siren.next.ytm.YtmStream.details], the player API asked as a song's audio is) lists addresses that are
 * served as they are; the watch page is asked only when it gave no answer.
 */
class YouTube(private val http: LyricsHttp, internal val player: ((String) -> JSONObject?)? = null) {
    data class Video(val id: String, val title: String, val channel: String, val lengthMs: Long, val verified: Boolean)
    data class CaptionTrack(val lang: String, val auto: Boolean, val url: String)
    data class Cue(val startMs: Long, val durMs: Long, val text: String)
    /** A video's caption tracks and length, and where they were listed ([VIA_PLAYER], [VIA_PAGE]). */
    class Listed(val tracks: List<CaptionTrack>, val lengthMs: Long, val via: String)

    private fun get(url: String): String? = runCatching { http.get(url, HEADERS, 7000) }.getOrNull()

    fun videos(q: LyricsQuery): List<Video> {
        val body = searchPage(http, "${q.primary} ${q.alt ?: q.clean}") ?: run { FillWhy.failed("search: no answer"); return emptyList() }
        val all = parseSearch(body)
        return pick(all, q.primary, q.clean, q.alt, q.durationMs).also {
            if (it.isEmpty()) FillWhy.none("search: ${all.size} videos, none the artist's own of this title and length")
        }
    }

    /** [videoId]'s caption tracks: the player API's when it answers, else the watch page's; null when neither answered. */
    fun listed(videoId: String): Listed? {
        player?.let { ask -> runCatching { ask(videoId) }.getOrNull() }?.let { p -> return listedIn(p) }
        return listedOnPage(videoId)
    }

    /** The tracks the video's watch page lists (their addresses want the player's token: [listed] asks the player API first). */
    fun listedOnPage(videoId: String): Listed? {
        val l = youtubeListedOnPage(get("$BASE/watch?v=$videoId&hl=ko").wire()) ?: return null
        return Listed(l.tracks.map { it.app() }, l.lengthMs, VIA_PAGE)
    }

    /**
     * A track's cues, asked for as "json3" whatever format its address names (a native client's address names "srv3",
     * and a second `fmt` after it is not heard), else in the address's own format.
     */
    fun cues(url: String): List<Cue> {
        parseJson3(get(withFormat(url, "json3"))).takeIf { it.isNotEmpty() }?.let { return it }
        return parseXml(get(url))
    }

    /** The uploader's own track in the lyrics' language (never Korean); null when there is none. */
    fun originalTrack(tracks: List<CaptionTrack>, r: Lyrics?): CaptionTrack? = youtubeOriginalTrack(tracks.map { it.wire() }, r?.wire())?.app()

    /**
     * One video's captions: on [base] its Korean lines when they pair with it, with no [base] the captions as synced
     * lyrics (with their Korean lines when [wantKo]); null when the video has none that fit.
     */
    fun fromVideo(v: Video, base: Lyrics?, wantKo: Boolean): Lyrics? {
        val l = listed(v.id) ?: run { FillWhy.failed("video ${v.id}: no answer about its captions"); return null }
        val tracks = l.tracks
        val ko = if (wantKo) tracks.firstOrNull { !it.auto && it.lang.startsWith("ko") } else null
        val orig = originalTrack(tracks, base)
        // (captions listed that come empty are not "this video has none": asked again at the next lookup)
        fun empty(t: CaptionTrack) = FillWhy.failed("video ${v.id}: its ${t.lang} captions are listed (${l.via}) but came empty")
        if (base != null) {
            if (ko == null) { FillWhy.none("video ${v.id}: no Korean captions (" + langs(tracks) + ")"); return null }
            val kc = cues(ko.url)
            if (kc.isEmpty()) { empty(ko); return null }
            // by their text: the uploader's captions in the song's own language pair the Korean ones with the lyrics' lines
            val pairs = if (orig != null) pairCues(cues(orig.url), kc) else emptyList()
            if (pairs.size >= 3) enough(base, pairs)?.let { return it.copy(source = join("YouTube", base.source)) }
            // by their times: no captions in the song's language, or theirs are cut another way than the lyrics' lines
            byTime(base, kc)?.let { return it.copy(source = join("YouTube", base.source)) }
            FillWhy.none("video ${v.id}: its Korean captions fit the lyrics neither by text nor by time")
            return null
        }
        if (orig == null) { FillWhy.none("video ${v.id}: no captions of its uploader's (" + langs(tracks) + ")"); return null }
        val oc = cues(orig.url)
        if (oc.isEmpty()) { empty(orig); return null }
        if (oc.size < 4) { FillWhy.none("video ${v.id}: ${oc.size} caption lines only"); return null }
        val pairs = if (ko != null) pairCues(oc, cues(ko.url)) else emptyList()
        val len = if (v.lengthMs > 0) v.lengthMs else l.lengthMs
        return Lyrics(oc.map { c -> Line(c.startMs, c.startMs + c.durMs, c.text, null, pairs.firstOrNull { it.orig == c.text }?.ko) }, true, "YouTube", len)
    }

    companion object {
        /** "https://youtu.be/ID", "…youtube.com/watch?v=ID", "/shorts/ID", "/live/ID", "/embed/ID" → ID; null otherwise. */
        fun videoIdOf(url: String?): String? = youtubeVideoId(url.wire())

        private const val BASE = "https://www.youtube.com"
        /** The app's name without "(Android)": YouTube sends a phone page (m.youtube.com, no `videoRenderer`) to it (0.9.53). */
        private val HEADERS = mapOf("Accept-Language" to "ko-KR,ko;q=0.9", "User-Agent" to "SirenNext")

        /**
         * YouTube's search page for [query], the desktop one [parseSearch] reads; null when it did not answer. One search
         * for the captions and the lyric video reading (3.0.0, back shot: the reading's own search went out with the app's
         * default UA, was sent to m.youtube.com and found 0 videos for every song).
         */
        fun searchPage(http: LyricsHttp, query: String, timeoutMs: Int = 7000): String? =
            runCatching { http.get("$BASE/results?search_query=" + URLEncoder.encode(query, "UTF-8") + "&hl=ko", HEADERS, timeoutMs) }.getOrNull()

        const val VIA_PLAYER = "player API"
        const val VIA_PAGE = "watch page"

        /** The caption tracks and the length in the player API's answer. */
        private fun listedIn(player: JSONObject): Listed =
            (youtubeListed(player.toString().wire()) ?: CaptionList(emptyList(), 0)).let { l -> Listed(l.tracks.map { it.app() }, l.lengthMs, VIA_PLAYER) }

        /** [url] asking for captions in [fmt]: its own `fmt` replaced, or one added. */
        fun withFormat(url: String, fmt: String): String = youtubeWithFormat(url.wire(), fmt.wire())

        /** "ko, en, ja (auto)": the tracks' languages for a trail line. */
        fun langs(tracks: List<CaptionTrack>): String =
            if (tracks.isEmpty()) "no captions" else tracks.joinToString(", ") { it.lang + if (it.auto) " (auto)" else "" }

        /** Of a search's videos, the artist's own (or a verified channel's) of this title and about this length, best first. */
        fun pick(all: List<Video>, artist: String, clean: String, alt: String?, durMs: Long): List<Video> =
            youtubePick(all.map { it.wire() }, artist.wire(), clean.wire(), alt?.wire(), durMs).map { it.app() }

        // (the pages and captions are read in the core: core/siren-lyrics, youtube.rs)

        /** The videos on a search page, in its order. */
        fun parseSearch(html: String?): List<Video> = youtubeSearch(html.wire()).map { it.app() }

        /** The caption tracks a watch page lists. */
        fun parseTracks(html: String?): List<CaptionTrack> = youtubeListedOnPage(html.wire())?.tracks.orEmpty().map { it.app() }

        /** "json3" captions: events with tStartMs, dDurationMs and segs[].utf8. */
        fun parseJson3(body: String?): List<Cue> = youtubeJson3(body.wire()).map { it.app() }

        /** The XML captions: `<text start="1.2" dur="3.4">` (seconds) and "srv3", `<p t="1200" d="3400">` (ms). */
        fun parseXml(body: String?): List<Cue> = youtubeXml(body.wire()).map { it.app() }

        /** (original, Korean) by time: each original cue with the Korean cue that overlaps it most (at least half). */
        fun pairCues(orig: List<Cue>, ko: List<Cue>): List<PageLine> = youtubePairCues(orig.map { it.wire() }, ko.map { it.wire() }).app()

        /**
         * Korean caption cues on synced lyrics by their times (3.0.1), under the one shift most cues start with a line at;
         * null when too few do (another cut of the song), or the lyrics' own times are borrowed ([Lyrics.loose]).
         */
        fun byTime(base: Lyrics, ko: List<Cue>): Lyrics? = youtubeByTime(base.wire(), ko.map { it.wire() })?.app()

        private fun Video.wire() = CoreVideo(id.wire(), title.wire(), channel.wire(), lengthMs, verified)
        private fun CoreVideo.app() = Video(id, title, channel, lengthMs, verified)
        private fun CaptionTrack.wire() = CoreTrack(lang.wire(), auto, url.wire())
        private fun CoreTrack.app() = CaptionTrack(lang, auto, url)
        private fun Cue.wire() = CoreCue(startMs, durMs, text.wire())
        private fun CoreCue.app() = Cue(startMs, durMs, text)

        /** The Korean captions of a video known to have them, for [probe]: 米津玄師 Lemon's official video. */
        const val PROBE_VIDEO = "SX_ViT4Ra7k"

        /**
         * The self test's look at the captions (3.0.1): a known video's tracks and Korean cues by the player API (the way
         * they are read) and by its watch page (the way they were read, served empty since YouTube wants its player's
         * token). FAIL when the player API's way gives no cues.
         */
        fun probe(yt: YouTube, clients: () -> String? = { null }): VideoOcr.Probe {
            fun look(l: Listed?): Pair<Int, String> {
                if (l == null) return -1 to "no answer"
                val ko = l.tracks.firstOrNull { !it.auto && it.lang.startsWith("ko") } ?: return 0 to "${l.tracks.size} tracks (${langs(l.tracks)}), none Korean"
                val n = yt.cues(ko.url).size
                return n to "${l.tracks.size} tracks (${langs(l.tracks)}), Korean cues $n" + if (n == 0) " (served empty)" else ""
            }
            val asked = yt.player?.let { ask -> runCatching { ask(PROBE_VIDEO) }.getOrNull()?.let { listedIn(it) } }
            val (byPlayer, playerLine) = look(asked)
            val (byPage, pageLine) = look(yt.listedOnPage(PROBE_VIDEO))
            val detail = "$VIA_PLAYER: $playerLine" + (clients()?.let { " [$it]" } ?: "") + "\n$VIA_PAGE: $pageLine"
            return when {
                byPlayer > 0 -> VideoOcr.Probe("PASS", "$byPlayer Korean cues by the $VIA_PLAYER" + (if (byPage > 0) "" else ", the $VIA_PAGE's: " + if (byPage < 0) "no answer" else "none"), detail)
                byPage > 0 -> VideoOcr.Probe("WARN", "the $VIA_PLAYER gave none, $byPage Korean cues by the $VIA_PAGE", detail)
                else -> VideoOcr.Probe("FAIL", "no Korean cues either way", detail)
            }
        }
    }
}

/** YouTube as a fill source (after the web and Namuwiki, before Genius). */
class YouTubeFill(private val yt: YouTube) : FillSource {
    override val id = "youtube"

    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? {
        // (3.0.1: a video whose captions could not be read this time is not "nothing there": one such among them and
        // the song is asked again at the next lookup, [FillWhy.failed])
        var unread: FillWhy.Why? = null
        var last: FillWhy.Why? = null
        // (old LyricsYouTube: a video of another length gives its timing loosely, LyricsBorrow)
        for (v in yt.videos(q).take(2)) {
            yt.fromVideo(v, base, wantKo)?.let { return if (base == null) it.copy(loose = LyricsBorrow.otherLength(q.durationMs, it.srcDurationMs)) else it }
            FillWhy.take()?.let { last = it; if (it.flaky && unread == null) unread = it }
        }
        (unread ?: last)?.let { if (it.flaky) FillWhy.failed(it.text) else FillWhy.none(it.text) }
        return null
    }
}
