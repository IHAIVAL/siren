package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.timelineIsTagLine
import com.oneuibook.siren.next.core.ffi.timelineShown
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.core.ffi.Span as CoreSpan

/**
 * What the lyrics renderer draws (§3.3), worked out from the lyrics without drawing: one list for the page and for the
 * preview over the plateau, the line being sung at a time, and how much of it is sung.
 */
object LyricsTimeline {
    /** Breaks longer than this show the breathing dots (the old page's and Accompanist's rule). */
    const val BREAK_MS = 5000L
    /** A line stays the sung one this long after its end. */
    const val HOLD_MS = 400L

    /**
     * A line as drawn. [caption]: the translation first, then the pronunciation with Sing on (never in the preview);
     * [credit]: a credit or leading tag line, dimmed and never the sung one (no time span). [spans]: where each timed
     * piece of [text] ends (character index) and when it is sung. [pronFrom]: where the pronunciation begins in [caption]
     * (after the translation and its line break), or -1. [right]: on the right-hand side, the other singer's (a duet;
     * core/siren-lyrics, timeline.rs, says which). [behind]: the background vocals under it.
     */
    data class Shown(
        val startMs: Long,
        val endMs: Long,
        val text: String,
        val caption: String?,
        val credit: Boolean,
        val spans: List<Span>,
        val pronFrom: Int = -1,
        val right: Boolean = false,
        val behind: Behind? = null,
    )

    /** A line's background vocals as drawn, their fields as [Shown]'s. */
    data class Behind(val startMs: Long, val endMs: Long, val text: String, val caption: String?, val spans: List<Span>, val pronFrom: Int = -1)

    /** Characters up to [toChar] fill from [startMs] to [endMs]. */
    data class Span(val toChar: Int, val startMs: Long, val endMs: Long)

    /** Which slot the renderer shows: a line, the breathing dots before line [next], or nothing. */
    sealed interface Slot {
        data class Sung(val index: Int) : Slot
        data class Break(val next: Int, val fromMs: Long, val toMs: Long) : Slot
        data object Quiet : Slot
    }

    /** A tag before the first lyric ("Anime ver. MV", "(TV size)"), not a lyric. */
    fun isTagLine(t: String): Boolean = timelineIsTagLine(t.wire())

    /**
     * The lines to draw (core/siren-lyrics, timeline.rs). The page keeps credit lines (dimmed, [Shown.credit]); the
     * [preview] leaves them out and never shows the pronunciation. Blank lines go (their time is a break).
     * [koreanCredits]: the app speaks Korean, so the credit lines' labels do too.
     */
    fun shown(l: Lyrics, sing: Boolean, preview: Boolean, koreanCredits: Boolean = false): List<Shown> =
        timelineShown(l.wire(), sing, preview, koreanCredits).map { s ->
            Shown(s.startMs, s.endMs, s.text, s.caption, s.credit, s.spans.app(), s.pronFrom, s.right,
                s.behind?.let { Behind(it.startMs, it.endMs, it.text, it.caption, it.spans.app(), it.pronFrom) })
        }

    private fun List<CoreSpan>.app() = map { Span(it.toChar, it.startMs, it.endMs) }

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
}
