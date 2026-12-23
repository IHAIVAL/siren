package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.LyricsProvider
import com.oneuibook.siren.next.core.ffi.appleAllowed
import com.oneuibook.siren.next.core.ffi.appleDiag
import com.oneuibook.siren.next.core.ffi.appleFileFits
import com.oneuibook.siren.next.core.ffi.appleFound
import com.oneuibook.siren.next.core.ffi.appleHits
import com.oneuibook.siren.next.core.ffi.appleIsrc
import com.oneuibook.siren.next.core.ffi.appleProbe
import com.oneuibook.siren.next.core.ffi.appleTransLangs
import com.oneuibook.siren.next.core.ffi.ttmlParse
import com.oneuibook.siren.next.core.ffi.ttmlTime
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject
import com.oneuibook.siren.next.core.ffi.Hit as CoreHit
import com.oneuibook.siren.next.core.ffi.Query as CoreQuery

/**
 * Apple Music's lyrics file (TTML), as unofficial community hosts serve it (0.0.17 round, T3; user 12-07 "난 이미
 * 넣은줄"). One `<p>` is a line, its `<span begin end>`s are the words or syllables; the head may carry translations
 * and transliterations keyed to the lines (`<text for="L1">`, the `<p>`'s `key`).
 *
 * - Words are spaced only where the file puts a space between them (Japanese syllables run together). Whitespace with
 *   a line break in it is the file's own indentation: a space only between two non-CJK letters.
 * - Background vocals (`ttm:role="x-bg"`) are kept beside the line's text ([Line.backing]), and who sings it (`ttm:agent`)
 *   as a number ([Line.voice]).
 * - A translation becomes [Line.trans] only when it is Korean (`trans` holds Korean lines, [LyricsModel]); English and
 *   others are not shown (T8). A Japanese transliteration (`ja-Latn`) becomes [Line.pron] through
 *   [Romaji.romajiToHangul], attached by the line's key (T7).
 * - At most [MAX_CHARS]; a file with a DOCTYPE or ENTITY is refused (no entities are read).
 * - It is read in the core (core/siren-lyrics, ttml.rs).
 */
object Ttml {
    /** Nothing longer is read (core/siren-lyrics, ttml.rs). */
    const val MAX_CHARS = 512 * 1024

    /** [lyrics] with what the head carried: the languages of its translations and transliterations, its singers. */
    data class Parsed(val lyrics: Lyrics, val transLangs: List<String>, val translitLangs: List<String>, val agents: Int)

    /** "11.783", "1:01.557", "1:02:03.5", "12.5s", "500ms" → ms; −1 when it is none of them. */
    fun time(s: String?): Long = ttmlTime(s.wire())

    /** [xml] read as lyrics, or null (not TTML, too large, no lines). */
    fun parse(xml: String?, wantKorean: Boolean = true): Parsed? =
        ttmlParse(xml.wire(), wantKorean)?.let { Parsed(it.lyrics.app(), it.transLangs, it.translitLangs, it.agents) }
}

/**
 * Asked in the core (core/siren-lyrics, find/apple.rs).
 *
 * Apple Music's word-synced lyrics by the song's ISRC (T2, T4, T5): `lrc.red/s/{ISRC}.ttml`, else the BiniLyrics
 * search by title and artist, length within 3 s and the title matching. Both are unofficial community hosts
 * (an exception to CLAUDE.md written in PROGRESS): an optional source, every failure ignored, misses kept 7 days.
 * Only those two, only https; a search answer's `lyricsUrl` is followed only to them. What is sent: the ISRC, or the
 * title, artist (no account, no token).
 *
 * [isrcOf]: the song's ISRC by its key (track id) when the app already knows it (a kept Spotify `/tracks/{id}` answer,
 * the Apple Music page's own value): nothing is asked of Spotify for it. Else [isrcs] (2.0.0 b68 L1): the one kept for
 * the song, or Deezer's public search ([IsrcFind], api.deezer.com).
 */
class AppleTtml(
    http: LyricsHttp,
    isrcOf: (String) -> String? = { null },
    misses: Misses? = null,
    clock: (() -> Long)? = null,
    /** The ISRC when none is at hand: kept per song, else Deezer's public search (2.0.0 b68 L1). */
    isrcs: IsrcFind? = null,
) : CoreProvider(LyricsProvider.apple(LyricsHttp.net(http), asking(isrcOf), misses?.core, isrcs?.core, clock?.let(::ticking))) {

    /** One search hit. */
    data class Hit(val url: String, val title: String, val artist: String, val durationMs: Long, val word: Boolean)

    companion object {
        const val ID = "apple_ttml"
        const val NAME = "Apple Music (lrc.red)"
        /** How long the server's "nothing there" for a song's ISRC is kept (L3). */
        const val MISS_TTL_MS = 7L * 24 * 3600 * 1000

        fun ttmlUrl(isrc: String) = "https://lrc.red/s/$isrc.ttml"

        /** A well-formed ISRC (upper case, no dashes), or null. */
        fun isrc(s: String?): String? = appleIsrc(s.wire())

        /** https, one of the two hosts exactly, no user part, the default port. */
        fun allowed(url: String?): Boolean = appleAllowed(url.wire())

        /** The search answer's hits whose lyrics are on an allowed host. Lengths in seconds or ms (both seen in such APIs). */
        fun hits(o: JSONObject): List<Hit> = appleFound(o.toString().wire()).map { Hit(it.url, it.title, it.artist, it.durationMs, it.word) }

        /** A search hit worth reading: [romanized] when its title is the track's written in Latin letters (L2). */
        data class Cand(val hit: Hit, val romanized: Boolean)

        /**
         * The hits that may be this track, best first (L2, 2.0.0 b68 item 8): the title matches, or it is in Latin letters
         * while the track's is not (the server keeps some Japanese songs under romanized titles: "hanauranai") with the
         * artist matching; the search answer's length within 10 s (the file's own length decides,
         * [fileFits]); never a live / cover / karaoke version; another artist only with the exact title and a length
         * within 3 s (a cover, as before).
         */
        fun ranked(hits: List<Hit>, q: LyricsQuery): List<Cand> = appleHits(hits.wire(), q.wire()).let { r -> r.ranked.zip(r.romanized) { i, latin -> Cand(hits[i.toInt()], latin) } }

        /** Why each hit not taken was left out, as the self-test shows it ("Micah Blue: artist"), at most 4. */
        fun dropped(hits: List<Hit>, q: LyricsQuery): List<String> = appleHits(hits.wire(), q.wire()).dropped

        private fun List<Hit>.wire() = map { CoreHit(it.title.wire(), it.artist.wire(), it.durationMs, it.word) }
        private fun LyricsQuery.wire() = CoreQuery(artist.wire(), title.wire(), alt?.wire(), durationMs)

        /**
         * The fetched file is this recording (L2): its own length (`body dur`) within 3 s of the track's; a file
         * without one is judged by the search answer's length, and a romanized title needs the file's length.
         */
        fun fileFits(fileMs: Long, c: Cand, q: LyricsQuery): Boolean = appleFileFits(fileMs, c.hit.durationMs, c.romanized, q.durationMs)

        /** The hit that is this track (the best of [ranked]; its file not read). */
        fun pick(hits: List<Hit>, q: LyricsQuery): Hit? = ranked(hits, q).firstOrNull()?.hit

        /**
         * The translation languages of the Apple file the song [key] got in this run (2.0.0 b68 M3, "앱뮤 번역은 왜 안
         * 가져오지?": only a Korean one is shown), or null when no Apple file was read for it.
         */
        fun transLangs(key: String): List<String>? = appleTransLangs(key.wire())

        /** [tags] as the sheet names them ("영어"), in the app's language. */
        fun langNames(tags: List<String>, locale: java.util.Locale = java.util.Locale.getDefault()): String =
            tags.map { java.util.Locale.forLanguageTag(it).getDisplayLanguage(locale).ifEmpty { it } }.distinct().joinToString(", ")

        /** What the last lookup of the song [key] did (T6, T9), or null. */
        fun diag(key: String): String? = appleDiag(key.wire())

        /** The self-test's check of both hosts: answered or not, size, time. */
        fun probe(http: LyricsHttp): String = appleProbe(LyricsHttp.net(http))
    }
}
