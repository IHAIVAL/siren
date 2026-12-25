package com.oneuibook.siren.next.ui

import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import com.oneuibook.siren.next.layout.LyricsLook
import com.oneuibook.siren.next.layout.lerp

/**
 * The preview line on the player's way between its pane beside the pages and the full window (user 12-25, "전환시 가사
 * 깜빡임, 크기 전환 어색함"): the split has the cover screen's letters, the full window the main screen's, and the line's room
 * is as wide as the pane. Each end's own line is laid out once, for its standing place ([End]), and on the way they are
 * drawn at the size of the moment ([sp]): nothing is laid out on the way, and nothing changes after it. [e]: how far it is
 * from [pane] to [full], 0..1; [sheet]: how far the queue / song info sheet is up; both read where the lines are placed.
 */
class PreviewEnds(val pane: End, val full: End, private val e: () -> Float, private val sheet: () -> Float = { 0f }) {
    /** An end: its preview's width there (dp), its letters, the room a line has with the sheet up ([LineRise]) and how much of that rise there is. */
    data class End(val w: Float, val style: LyricsStyle, val room: Float = 0f, val raise: Float = 0f)

    /** The line that shows all of the way: as it is broken it has room at every size on it, the other end's not (the pane's, where it is the same). */
    val carrier: End = if (full.w / full.style.lineSp < pane.w / pane.style.lineSp) full else pane
    val other: End = if (carrier === pane) full else pane

    /** The end the player is nearer to, and whether it is on its way (each composes its reader only as it changes). */
    val near: End by computedStateOf { if (e() >= 0.5f) full else pane }
    val moves: Boolean by computedStateOf { e().let { it > 0f && it < 1f } }

    /** The letters' size at the moment. */
    fun sp(): Float = e().let { if (it >= 1f) full.style.lineSp else lerp(pane.style.lineSp, full.style.lineSp, it.coerceAtLeast(0f)) }
    /** How much larger than laid out [end]'s line is drawn now, and at most on the way. */
    fun scale(end: End): Float = sp() / end.style.lineSp
    fun most(end: End): Float = maxOf(pane.style.lineSp, full.style.lineSp) / end.style.lineSp
    /** [scale] of [end] as it is read on the way: always the same one, so a line is not composed again for it. */
    fun size(end: End): () -> Float = if (end === pane) paneSize else fullSize
    private val paneSize = { scale(pane) }
    private val fullSize = { scale(full) }

    /** The sheet's rise under [end]'s line, in that line's own measure: at rest the end's own, one from the other on the way. */
    fun rise(end: End): LineRise = if (end === pane) paneRise else fullRise
    private val paneRise = riseOf(pane)
    private val fullRise = riseOf(full)
    private fun riseOf(end: End) = LineRise({ lerp(pane.room, full.room, e().coerceIn(0f, 1f)) / scale(end) }) {
        sheet().let { if (it <= 0f) 0f else it * lerp(pane.raise, full.raise, e().coerceIn(0f, 1f)) }
    }

    /**
     * The part of the way at the other line's end in which it takes over: a quarter at most, and no more than what keeps a
     * full row of it within the inset ([LyricsLook.LINE_IN]) beside the line's room, narrower there than its own.
     */
    val change: Float = run {
        val over = other.w * carrier.style.lineSp / other.style.lineSp - carrier.w
        if (over <= 0f) CHANGE else minOf(CHANGE, LyricsLook.LINE_IN / over)
    }

    /**
     * How strong [end]'s line is now. The one that comes is whole over the one there before that one goes, so the line is never
     * two of half its strength; and it has taken over well before its end ([QUICK]), where the way is slow: broken in other
     * places, the two are not one picture. [carrierThere], [otherThere]: its picture is made; the one without is not waited for.
     */
    fun strength(end: End, carrierThere: Boolean = true, otherThere: Boolean = true): Float {
        val carries = end === carrier
        if (!otherThere) return if (carries) 1f else 0f
        if (!carrierThere) return if (carries) 0f else 1f
        val left = e().coerceIn(0f, 1f).let { if (carrier === pane) 1f - it else it }
        val k = (change - left) / (change * QUICK)
        return (if (carries) 2f - 2f * k else 2f * k).coerceIn(0f, 1f)
    }

    private companion object { const val CHANGE = 0.25f; const val QUICK = 0.6f }
}
