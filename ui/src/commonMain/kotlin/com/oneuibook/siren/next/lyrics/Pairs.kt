package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.Laid
import com.oneuibook.siren.next.core.ffi.lyricsRepeats
import com.oneuibook.siren.next.core.ffi.lyricsSimilarity
import com.oneuibook.siren.next.core.ffi.pageApply
import com.oneuibook.siren.next.core.ffi.pageFromSequential
import com.oneuibook.siren.next.core.ffi.pageIsFootnoteLine
import com.oneuibook.siren.next.core.ffi.pageIsJunkLine
import com.oneuibook.siren.next.core.ffi.pageIsMetaLine
import com.oneuibook.siren.next.core.ffi.pageIsRomajiLine
import com.oneuibook.siren.next.core.ffi.pageKanaSound
import com.oneuibook.siren.next.core.ffi.pageLay
import com.oneuibook.siren.next.core.ffi.pageNoFootnotes
import com.oneuibook.siren.next.core.ffi.pageOrdered
import com.oneuibook.siren.next.core.ffi.pageOverlay
import com.oneuibook.siren.next.core.ffi.pageRetime
import com.oneuibook.siren.next.core.ffi.pageSoundsLike
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.core.ffi.Keep as CoreKeep

/**
 * A page's lyrics as (original, Korean) lines, ported from the old app: [ko] the translation, [pron] how it sounds in
 * Hangul when the page gives both (the first of two Korean lines, user 12-01).
 */
data class PageLine(val orig: String, val ko: String?, val pron: String? = null)

/**
 * Putting a page's lines on synced lyrics: by their text, whatever the line breaks (core/siren-lyrics: page.rs, pairs.rs,
 * with each round's reasons).
 */
object Pairs {
    /**
     * The last [retime]s in this run, one short text each, for the self test's lyrics row (b105, user 12-13 NEO JAPAN
     * "여기 누락": the list ended at ディストピア, NetEase's lines with a Naver blog's translations; the cloud reaches
     * neither, so one device report tells whether the synced source's own lines stop there or the page's lines were left
     * out): the synced lines' count and their last ones, the page's, which page lines were left out, and the result's end.
     */
    object Log {
        private const val KEEP = 4
        private val q = ArrayDeque<String>()
        @Synchronized fun add(s: String) { q.addLast(s); while (q.size > KEEP) q.removeFirst() }
        @Synchronized fun text(): String = q.joinToString("\n")
        @Synchronized fun clear() = q.clear()

        internal fun line(l: Line) = "${l.startMs}ms ${l.text.take(40)}"
    }

    private fun Laid.kept(): Lyrics? { log?.let(Log::add); return lyrics?.app() }

    fun hasLetters(s: String) = s.count { it.isLetter() } >= 2

    /** Kana or kanji in [s] (a Japanese or Chinese line). */
    fun hasCjk(s: String) = s.any { it in 'ぁ'..'ヿ' || Romaji.isHan(it) }

    /** A footnote's own line at a page's foot ("[6] 夢の中: …", "* 판단: …", "※ 의역"). */
    fun isFootnoteLine(s: String): Boolean = pageIsFootnoteLine(s.wire())

    /** [s] without its footnote marks ("속[6]", "판단*이라네"). */
    fun noFootnotes(s: String): String = pageNoFootnotes(s.wire())

    /** A heading in a lyrics article (작사, 번역, 출처 …), not a lyric; also a part's mark on a line of its own ("[Intro]", "[후렴]"). */
    fun isMetaLine(s: String): Boolean = pageIsMetaLine(s.wire())

    /** A Japanese line's sound in Latin letters ("kakusanaide oshiete"), not the next original. */
    fun isRomajiLine(s: String): Boolean = pageIsRomajiLine(s.wire())

    /** A page's other text (links, menus, view counts …). */
    fun isJunkLine(s: String): Boolean = pageIsJunkLine(s.wire())

    /**
     * Lines in a row as pairs: a non-Korean line and the one or two Korean lines after it (two: how it sounds, then what
     * it means).
     */
    fun fromSequential(lines: List<String>): List<PageLine> = pageFromSequential(lines.wire()).app()

    /**
     * The page's own lines, translations and pronunciations on the synced lyrics' times, whatever the line breaks. Null
     * when too little of the page is found (another version or page).
     */
    fun retime(r: Lyrics, pairs: List<PageLine>, wantKo: Boolean, keepMissing: Keep = Keep.ALL): Lyrics? =
        pageRetime(r.wire(), pairs.wire(), wantKo, keepMissing.wire()).kept()

    /**
     * A page's lines on synced lyrics, the one way every source does it (2.0.0 b68 M1): word-synced lyrics keep their own
     * lines, words and times, and only the page's translations and pronunciations are laid on them ([overlay]);
     * line-synced lyrics take the page's lines ([retime]). Null as they return null.
     */
    fun lay(r: Lyrics, pairs: List<PageLine>, wantKo: Boolean, keepMissing: Keep = Keep.ALL): Lyrics? =
        pageLay(r.wire(), pairs.wire(), wantKo, keepMissing.wire()).kept()

    /** A sung line the page gave nothing for takes what the same line has elsewhere in the song (b84). */
    fun repeats(r: Lyrics): Lyrics = lyricsRepeats(r.wire()).app()

    /** A page's two Korean lines the right way round, how it sounds and what it means (2.5.0 round TR2), without footnote marks. */
    fun ordered(pairs: List<PageLine>): List<PageLine> = pageOrdered(pairs.wire()).app()

    /** How [orig]'s kana sound in Hangul, or null when fewer than 2 syllables tell (a line in kanji, a line in Latin letters). */
    internal fun kanaSound(orig: String): String? = pageKanaSound(orig.wire())

    /** The share of [sound]'s Hangul syllables found in [line] (each used once). */
    internal fun soundsLike(sound: String, line: String): Float = pageSoundsLike(sound.wire(), line.wire())

    /** The page's translations and pronunciations on the synced lines, the lines left as they are (M1). Null as [retime]. */
    fun overlay(r: Lyrics, pairs: List<PageLine>, wantKo: Boolean): Lyrics? = pageOverlay(r.wire(), pairs.wire(), wantKo)?.app()

    /** What [retime] does with a page's lines not found in the synced text. */
    enum class Keep {
        /** None of them (a page whose lines are each a synced line's). */
        NONE,
        /** All of them, between their neighbours (a page of the song's lyrics alone). */
        ALL,
        /** Only those between found lines (a pairs page such as yure.me: its head and foot are other text). */
        BETWEEN,
        /** As [BETWEEN], and only lines in kana or kanji (a blog: other text can sit between the lyrics too). */
        BETWEEN_LYRIC,
    }

    internal fun Keep.wire(): CoreKeep = when (this) {
        Keep.NONE -> CoreKeep.NONE
        Keep.ALL -> CoreKeep.ALL
        Keep.BETWEEN -> CoreKeep.BETWEEN
        Keep.BETWEEN_LYRIC -> CoreKeep.BETWEEN_LYRIC
    }

    /** The page's translations put on the synced lines they match (a line may be two or three page lines in a row), and how many were. */
    fun apply(r: Lyrics, pairs: List<PageLine>): Pair<Lyrics, Int> = pageApply(r.wire(), pairs.wire()).let { it.lyrics.app() to it.lines }

    fun similarity(a: String, b: String): Float = lyricsSimilarity(a.wire(), b.wire())

    /** Lyrics from a page alone (no synced lyrics anywhere): its lines unsynced, with their Korean lines. */
    fun plain(pairs: List<PageLine>, source: String): Lyrics =
        Lyrics(pairs.map { Line(-1, 0, it.orig, null, it.ko, it.pron) }, synced = false, source = source)
}
