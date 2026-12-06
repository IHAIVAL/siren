package com.oneuibook.siren.next.lyrics

/** One word of word-synced lyrics (ms). */
data class Word(val startMs: Long, val durMs: Long, val text: String) {
    val endMs: Long get() = startMs + durMs
}

/**
 * One lyric line. [startMs] −1: unsynced. [trans]: the source's own Korean line (never machine translation unless the
 * user turns that on, N10); [pron]: how it sounds in Hangul (Sing, §3.3).
 */
data class Line(
    val startMs: Long,
    val endMs: Long = 0,
    val text: String,
    val words: List<Word>? = null,
    val trans: String? = null,
    val pron: String? = null,
    /** The end came with the lyrics (word timing, YRC, a blank marker), not estimated. */
    val explicitEnd: Boolean = endMs > startMs,
) {
    val credit: Boolean get() = LyricsText.isCreditLine(text)
}

/** A song's lyrics. [srcDurationMs]: the length of the recording these lyrics belong to (0 unknown). */
data class Lyrics(
    val lines: List<Line>,
    val synced: Boolean,
    val source: String = "",
    val srcDurationMs: Long = 0,
    /** The web page the lines (or the Korean ones) were read from, if any (0.0.7 feedback 12: the sheet names its site). */
    val page: String? = null,
) {
    val wordSynced: Boolean get() = lines.any { !it.words.isNullOrEmpty() }
    val hasPron: Boolean get() = lines.any { !it.pron.isNullOrBlank() }
    val hasTrans: Boolean get() = lines.any { !it.trans.isNullOrBlank() }

    /** The first sung line's start (credit lines skipped), or −1. */
    val firstStartMs: Long get() = lines.firstOrNull { !it.credit && it.startMs >= 0 }?.startMs ?: -1

    /** Index of the line sung at [posMs] (credit lines never), or −1 before the first one. */
    fun lineAt(posMs: Long): Int {
        var idx = -1
        for (i in lines.indices) { val l = lines[i]; if (l.startMs <= posMs + 80 && !l.credit) idx = i }
        return idx
    }
}
