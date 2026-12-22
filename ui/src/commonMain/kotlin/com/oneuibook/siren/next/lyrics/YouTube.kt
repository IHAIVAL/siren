package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.FillTurn
import com.oneuibook.siren.next.core.ffi.YouTubeReader
import com.oneuibook.siren.next.core.ffi.youtubeByTime
import com.oneuibook.siren.next.core.ffi.youtubeJson3
import com.oneuibook.siren.next.core.ffi.youtubeListedOnPage
import com.oneuibook.siren.next.core.ffi.youtubeOriginalTrack
import com.oneuibook.siren.next.core.ffi.youtubePairCues
import com.oneuibook.siren.next.core.ffi.youtubePick
import com.oneuibook.siren.next.core.ffi.youtubeSearch
import com.oneuibook.siren.next.core.ffi.youtubeSearchPage
import com.oneuibook.siren.next.core.ffi.youtubeVideoId
import com.oneuibook.siren.next.core.ffi.youtubeWithFormat
import com.oneuibook.siren.next.core.ffi.youtubeXml
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject
import com.oneuibook.siren.next.core.ffi.CaptionCue as CoreCue
import com.oneuibook.siren.next.core.ffi.CaptionTrack as CoreTrack
import com.oneuibook.siren.next.core.ffi.YouTubeVideo as CoreVideo

/**
 * The official video's own captions on YouTube (ported from the old app, user 12-01 "유튜브에 공식이 있고 거기에 자막이
 * 있잖아"): its uploader's Korean captions as the translation, or its original-language captions as timed lyrics when
 * nobody had any. Only the artist's channel or a verified one, this title, about this length. The app's UA without
 * "(Android)" (0.9.53: YouTube sends a phone page to it). (core/siren-lyrics, find/youtube.rs)
 *
 * 3.0.1 (user 12-17 "유튜브 자막을 못가져오던데"): the caption addresses a watch page lists are served empty (HTTP 200,
 * no bytes) without a token made in YouTube's own player, so no video gave captions any more. [player] (the app:
 * [com.oneuibook.siren.next.ytm.YtmStream.details], the player API asked as a song's audio is) lists addresses that are
 * served as they are; the watch page is asked only when it gave no answer.
 */
class YouTube(http: LyricsHttp, player: ((String) -> JSONObject?)? = null) {
    internal val core = YouTubeReader(LyricsHttp.net(http), player?.let { ask -> asking { ask(it)?.toString() } })

    data class Video(val id: String, val title: String, val channel: String, val lengthMs: Long, val verified: Boolean)
    data class CaptionTrack(val lang: String, val auto: Boolean, val url: String)
    data class Cue(val startMs: Long, val durMs: Long, val text: String)
    /** A video's caption tracks and length, and where they were listed ([VIA_PLAYER], [VIA_PAGE]). */
    class Listed(val tracks: List<CaptionTrack>, val lengthMs: Long, val via: String)

    /** [videoId]'s caption tracks: the player API's when it answers, else the watch page's; null when neither answered. */
    fun listed(videoId: String): Listed? = core.listed(videoId.wire())?.let { l -> Listed(l.tracks.map { it.app() }, l.lengthMs, l.via) }

    /**
     * A track's cues, asked for as "json3" whatever format its address names (a native client's address names "srv3",
     * and a second `fmt` after it is not heard), else in the address's own format.
     */
    fun cues(url: String): List<Cue> = core.cues(url.wire()).map { it.app() }

    /** The uploader's own track in the lyrics' language (never Korean); null when there is none. */
    fun originalTrack(tracks: List<CaptionTrack>, r: Lyrics?): CaptionTrack? = youtubeOriginalTrack(tracks.map { it.wire() }, r?.wire())?.app()

    /**
     * One video's captions: on [base] its Korean lines when they pair with it, with no [base] the captions as synced
     * lyrics (with their Korean lines when [wantKo]); null when the video has none that fit.
     */
    fun fromVideo(v: Video, base: Lyrics?, wantKo: Boolean): Lyrics? = core.captions(v.wire(), base?.wire(), wantKo).app()

    companion object {
        /** "https://youtu.be/ID", "…youtube.com/watch?v=ID", "/shorts/ID", "/live/ID", "/embed/ID" → ID; null otherwise. */
        fun videoIdOf(url: String?): String? = youtubeVideoId(url.wire())

        /**
         * YouTube's search page for [query], the desktop one [parseSearch] reads; null when it did not answer. One search
         * for the captions and the lyric video reading (3.0.0, back shot: the reading's own search went out with the app's
         * default UA, was sent to m.youtube.com and found 0 videos for every song).
         */
        fun searchPage(http: LyricsHttp, query: String, timeoutMs: Int = 7000): String? =
            youtubeSearchPage(LyricsHttp.net(http), query.wire(), timeoutMs.toUInt())

        const val VIA_PLAYER = "player API"
        const val VIA_PAGE = "watch page"

        /** [url] asking for captions in [fmt]: its own `fmt` replaced, or one added. */
        fun withFormat(url: String, fmt: String): String = youtubeWithFormat(url.wire(), fmt.wire())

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
        fun probe(yt: YouTube, clients: () -> String? = { null }): VideoOcr.Probe = yt.core.probe().let { p ->
            VideoOcr.Probe(p.status, p.summary, p.byPlayer + (clients()?.let { " [$it]" } ?: "") + "\n" + p.byPage)
        }
    }
}

/** YouTube as a fill source (after the web and Namuwiki, before Genius). */
class YouTubeFill(yt: YouTube) : CoreFill(FillTurn.youTube(yt.core)) {
    override val id = "youtube"
}
