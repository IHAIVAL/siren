package com.oneuibook.siren.next.lyrics

/**
 * What the lyrics renderer draws (§3.3), worked out from the lyrics without drawing: one list for the page and for the
 * preview over the plateau, the line being sung at a time, and how much of it is sung.
 */
object LyricsTimeline {
    /** Breaks longer than this show the breathing dots (the old page's and Accompanist's rule). */
    const val BREAK_MS = 5000L
    /** A line stays the sung one this long after its end. */
    const val HOLD_MS = 400L
    /** Letters fill at most this slowly when the lyrics have no word timing. */
    const val LETTER_MS = 450L

    /**
     * A line as drawn. [caption]: the translation first, then the pronunciation with Sing on (never in the preview);
     * [credit]: a credit or leading tag line, dimmed and never the sung one (no time span). [spans]: where each timed
     * piece of [text] ends (character index) and when it is sung.
     */
    data class Shown(
        val startMs: Long,
        val endMs: Long,
        val text: String,
        val caption: String?,
        val credit: Boolean,
        val spans: List<Span>,
    )

    /** Characters up to [toChar] fill from [startMs] to [endMs]. */
    data class Span(val toChar: Int, val startMs: Long, val endMs: Long)

    /** Which slot the renderer shows: a line, the breathing dots before line [next], or nothing. */
    sealed interface Slot {
        data class Sung(val index: Int) : Slot
        data class Break(val next: Int, val fromMs: Long, val toMs: Long) : Slot
        data object Quiet : Slot
    }

    private val TAG_LINE = Regex("(?i)(\\bver\\.|\\bversion\\b|\\bM/?V\\b|music video|\\bTV size\\b|\\bfull size\\b|^\\s*[(\\[【].*[)\\]】]\\s*$)")

    /** A tag before the first lyric ("Anime ver. MV", "(TV size)"), not a lyric. */
    fun isTagLine(t: String): Boolean = TAG_LINE.containsMatchIn(t)

    /**
     * The lines to draw. The page keeps credit lines (dimmed, [Shown.credit]); the [preview] leaves them out and never
     * shows the pronunciation. Blank lines go (their time is a break).
     */
    fun shown(l: Lyrics, sing: Boolean, preview: Boolean): List<Shown> {
        val src = l.lines.filter { it.text.isNotBlank() && it.text.trim() != "♪" }
        val firstLyric = src.indexOfFirst { !it.credit && !isTagLine(it.text) }
        val out = ArrayList<Shown>(src.size)
        for ((i, line) in src.withIndex()) {
            val credit = line.credit || (firstLyric >= 0 && i < firstLyric) || firstLyric < 0
            if (credit && preview) continue
            val caption = listOfNotNull(
                line.trans?.takeIf { it.isNotBlank() },
                line.pron?.takeIf { sing && !preview && it.isNotBlank() },
            ).joinToString("\n").ifEmpty { null }
            val text = line.text.trim()
            if (!l.synced || line.startMs < 0) { out += Shown(-1, -1, text, caption, credit, emptyList()); continue }
            if (credit) { out += Shown(line.startMs, line.startMs, text, caption, true, emptyList()); continue }
            val next = src.drop(i + 1).firstOrNull { it.startMs >= 0 }?.startMs ?: -1
            val end = when {
                line.endMs > line.startMs -> line.endMs
                next > line.startMs -> next
                else -> line.startMs + 4000
            }
            out += Shown(line.startMs, end, text, caption, false, spans(line, text, end))
        }
        return out
    }

    /** Word timing as character spans; without it the letters fill evenly, at most [LETTER_MS] each. */
    private fun spans(line: Line, text: String, end: Long): List<Span> {
        val w = line.words
        if (!w.isNullOrEmpty()) {
            val out = ArrayList<Span>(w.size)
            var at = 0
            for (word in w) {
                // the word's letters in the line's text, from where the last one ended
                val t = word.text.trim()
                val found = if (t.isEmpty()) -1 else text.indexOf(t, at)
                at = if (found >= 0) found + t.length else (at + word.text.length).coerceAtMost(text.length)
                out += Span(at, word.startMs, word.endMs)
            }
            if (at < text.length) out[out.size - 1] = out.last().copy(toChar = text.length)
            return out
        }
        val letters = text.count { !it.isWhitespace() }
        if (letters == 0) return emptyList()
        val span = minOf(end - line.startMs, maxOf(800L, letters * LETTER_MS))
        return listOf(Span(text.length, line.startMs, line.startMs + span.coerceAtLeast(1)))
    }

    /** The slot at [posMs]: the sung line, the dots in a break over [BREAK_MS] (or before a late first line), or quiet. */
    fun slot(lines: List<Shown>, posMs: Long): Slot {
        var i = -1
        var first = -1
        for (k in lines.indices) {
            val l = lines[k]
            if (l.credit || l.startMs < 0) continue
            if (first < 0) first = k
            if (l.startMs <= posMs) i = k
        }
        if (first < 0) return Slot.Quiet
        if (i < 0) return if (lines[first].startMs > BREAK_MS && posMs >= 0) Slot.Break(first, 0, lines[first].startMs) else Slot.Quiet
        val cur = lines[i]
        if (posMs <= cur.endMs + HOLD_MS) return Slot.Sung(i)
        val next = (i + 1 until lines.size).firstOrNull { !lines[it].credit && lines[it].startMs >= 0 }
        if (next != null && lines[next].startMs - cur.endMs > BREAK_MS) return Slot.Break(next, cur.endMs, lines[next].startMs)
        return Slot.Quiet
    }

    /** How many characters of [l] are sung at [posMs] (fractional inside a span). */
    fun filled(l: Shown, posMs: Long): Float {
        if (l.spans.isEmpty()) return if (l.startMs in 0..posMs) l.text.length.toFloat() else 0f
        var from = 0
        for (s in l.spans) {
            if (posMs < s.startMs) return from.toFloat()
            if (posMs < s.endMs) return from + (s.toChar - from) * (posMs - s.startMs).toFloat() / (s.endMs - s.startMs)
            from = s.toChar
        }
        return l.text.length.toFloat()
    }
}
