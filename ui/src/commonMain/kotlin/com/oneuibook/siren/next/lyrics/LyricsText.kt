package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.lyricsCleanTitle
import com.oneuibook.siren.next.core.ffi.lyricsCreditInKorean
import com.oneuibook.siren.next.core.ffi.lyricsFitEnds
import com.oneuibook.siren.next.core.ffi.lyricsIsCreditLine
import com.oneuibook.siren.next.core.ffi.lyricsMergeDualKorean
import com.oneuibook.siren.next.core.ffi.lyricsMergeTranslation
import com.oneuibook.siren.next.core.ffi.lyricsMixedKorean
import com.oneuibook.siren.next.core.ffi.lyricsNeedsKorean
import com.oneuibook.siren.next.core.ffi.lyricsNorm
import com.oneuibook.siren.next.core.ffi.lyricsParse
import com.oneuibook.siren.next.core.ffi.lyricsParseYrc
import com.oneuibook.siren.next.core.ffi.lyricsPrimaryArtist
import com.oneuibook.siren.next.core.ffi.lyricsSameArtist
import com.oneuibook.siren.next.core.ffi.lyricsSameTitle
import com.oneuibook.siren.next.core.ffi.lyricsScripts
import com.oneuibook.siren.next.core.ffi.lyricsUnrelated
import com.oneuibook.siren.next.core.ffi.lyricsVersionMismatch
import com.oneuibook.siren.next.core.ffi.lyricsVocalMs
import com.oneuibook.siren.next.core.wire

/**
 * Lyrics text: LRC / enhanced LRC / NetEase YRC parsing, line ends, credit lines, and telling whether a search hit is
 * this song. The rules are the core's (core/siren-lyrics: lrc.rs, ends.rs, credit.rs, korean.rs, song.rs), each with the
 * user's reason beside it.
 */
object LyricsText {
    /** Credit lines some providers time like lyrics ("作词 : なとり", "Composer: …"): never the sung line (user 12-02). */
    fun isCreditLine(text: String): Boolean = lyricsIsCreditLine(text.wire())

    /** A credit line with its label in Korean, the names as they are: "作词 : Vaundy" → "작사: Vaundy". */
    fun creditInKorean(text: String): String = lyricsCreditInKorean(text.wire())

    /** Standard LRC ([offset:±ms] honoured), enhanced LRC word timing, else the plain text unsynced. */
    fun parse(synced: String?, plain: String?): Lyrics? = lyricsParse(synced.wire(), plain.wire())?.app()

    /** NetEase's word-synced YRC: `[start,dur](ws,wd,0)word…`. */
    fun parseYrc(yrc: String?): Lyrics? = lyricsParseYrc(yrc.wire())?.app()

    /** How long a line takes to sing, from its text (old estimate): 2–6.8 s. */
    fun vocalMs(text: String): Long = lyricsVocalMs(text.wire())

    /** Line ends as shown: long last words and lines cut to what they take to sing, the rest of a gap an interlude. */
    fun fitEnds(r: Lyrics, trackMs: Long): Lyrics = if (r.synced) lyricsFitEnds(r.wire(), trackMs).app() else r

    // ---- Korean lines that come with the lyrics (never machine translation) ----

    fun hasHangul(s: String?): Boolean = s != null && s.any { it in '가'..'힣' }

    /** A song not in Korean (few Hangul letters): its translation is worth looking for. */
    fun needsKorean(r: Lyrics): Boolean = lyricsNeedsKorean(r.wire())

    /** Dual-language LRC: a line and its Korean line at the same time (≤ 150 ms) become one line with [Line.trans]. */
    fun mergeDualKorean(r: Lyrics): Lyrics = if (r.synced) lyricsMergeDualKorean(r.wire()).app() else r

    /** A provider's separate translation track put under the nearest line (≤ 600 ms). */
    fun mergeTranslation(target: Lyrics, trans: Lyrics): Lyrics = lyricsMergeTranslation(target.wire(), trans.wire()).app()

    /** A foreign song's synced lyrics with Korean lines in the originals' places (user 12-02, "Cry Baby"). */
    fun mixedKorean(r: Lyrics): Boolean = lyricsMixedKorean(r.wire())

    // ---- is this hit the song? ----

    fun primaryArtist(a: String): String = lyricsPrimaryArtist(a.wire())

    fun norm(s: String?): String = lyricsNorm(s.wire())

    fun cleanTitle(s: String): String = lyricsCleanTitle(s.wire())

    /** A live / remix / acoustic / cover … hit for a track that is not one. */
    fun versionMismatch(target: String, cand: String): Boolean = lyricsVersionMismatch(target.wire(), cand.wire())

    fun sameTitle(clean: String, cand: String): Boolean = lyricsSameTitle(clean.wire(), cand.wire())

    fun sameArtist(artist: String, cand: String): Boolean = lyricsSameArtist(artist.wire(), cand.wire())

    /** Writing systems in [s]: 1 Latin, 2 Han or kana, 4 Hangul, 8 other letters. */
    fun scripts(s: String): Int = lyricsScripts(s.wire())

    /** Not this song (user 12-01: a live track got a Chinese song's lyrics; a file got another song by the same artist). */
    fun unrelated(artist: String, clean: String, candTitle: String, candArtists: String, lengthsClose: Boolean): Boolean =
        lyricsUnrelated(artist.wire(), clean.wire(), candTitle.wire(), candArtists.wire(), lengthsClose)
}
