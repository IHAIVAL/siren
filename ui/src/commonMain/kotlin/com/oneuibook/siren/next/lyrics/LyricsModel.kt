package com.oneuibook.siren.next.lyrics

/** One word of word-synced lyrics (ms). */
data class Word(val startMs: Long, val durMs: Long, val text: String) {
    val endMs: Long get() = startMs + durMs
}

/**
 * What sounds behind a line (background vocals), sung along with it or after it: its text without the brackets it is
 * written in, [words] empty when only the line is timed. [pronMade]: as [Line.pronMade].
 */
data class Backing(val startMs: Long, val endMs: Long, val text: String, val words: List<Word> = emptyList(), val trans: String? = null, val pron: String? = null,
                   val pronMade: String? = null)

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
    /** A note of the app's own over the lyrics ("다른 버전 가사 · 시간은 대략", [LyricsBorrow]): shown as a credit line. */
    val note: Boolean = false,
    /** Who sings it: the song's singers numbered from 1 as the lyrics name them, −1 all together, 0 when they do not say. */
    val voice: Int = 0,
    val backing: Backing? = null,
    /** How it sounds as a machine reads it ([MadePron]): shown only where there is no [pron], and never taken for one. */
    val pronMade: String? = null,
) {
    /** (asked of the core once a line: the page asks it of every line at every frame) */
    @Transient private var creditLine: Boolean? = null
    val credit: Boolean get() = note || (creditLine ?: LyricsText.isCreditLine(text).also { creditLine = it })
}

/** A song's lyrics. [srcDurationMs]: the length of the recording these lyrics belong to (0 unknown). */
data class Lyrics(
    val lines: List<Line>,
    val synced: Boolean,
    val source: String = "",
    val srcDurationMs: Long = 0,
    /** The web page the lines (or the Korean ones) were read from, if any (0.0.7 feedback 12: the sheet names its site). */
    val page: String? = null,
    /**
     * Synced lyrics of another recording of the song (another length: the loose lookup or picked by hand), shown with
     * borrowed timing ([LyricsBorrow], old Result.loose).
     */
    val loose: Boolean = false,
    /** The lyric version's tempo when it is known (0 unknown), to space its lines on this recording's (old srcBpm). */
    val srcBpm: Float = 0f,
    /** The engine that translated the lines without a translation of their own ([MachineTranslate], old transEngine), or null. */
    val transBy: String? = null,
) {
    val wordSynced: Boolean get() = lines.any { !it.words.isNullOrEmpty() }
    /** Sing has something to show, from a source or a machine. */
    val hasPron: Boolean get() = lines.any { !it.pron.isNullOrBlank() || !it.pronMade.isNullOrBlank() }
    /** The lines whose shown pronunciation is a machine's. */
    val pronMadeLines: Int get() = lines.count { it.pron.isNullOrBlank() && !it.pronMade.isNullOrBlank() }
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
