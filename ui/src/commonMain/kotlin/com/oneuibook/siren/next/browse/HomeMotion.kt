package com.oneuibook.siren.next.browse

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * 2.5.1 A-1: Home's background glows ([albumWash]) breathe: one slow breath of [PERIOD_MS], the glows' strength going
 * from full down by [DEPTH] and back on a cosine (no corner, so no blink at either end). Only the three glows breathe,
 * not the base colour cast under them, so the page's colours stay as they were. Pure, for the tests.
 */
object WashBreath {
    const val PERIOD_MS = 7000L
    const val DEPTH = 0.18f
    /**
     * The least change worth a new frame (about one 8-bit alpha step): the breath is slow, so the page is redrawn a few
     * times a second at its fastest, not every frame.
     */
    const val STEP = 1f / 256f
    /** Longest gap counted between two looks (ms): after a pause the breath goes on where it was, it does not jump. */
    const val MAX_GAP_MS = 100L
    const val TICK_MS = 40L
    /** 2.5.2 R4: the breath's middle, the still wash the glass cards blur under the breathing one. */
    const val STILL = 1f - DEPTH / 2f
    val STILL_FN: () -> Float = { STILL }

    /** The glows' strength [ms] into the breathing: 1 at 0, 1 − [DEPTH] halfway through a breath, 1 again at its end. */
    fun at(ms: Long): Float {
        val phase = (ms.mod(PERIOD_MS)).toFloat() / PERIOD_MS
        return 1f - DEPTH * (0.5f - 0.5f * cos(2.0 * PI * phase).toFloat())
    }

    /** Whether [next] differs enough from what is drawn ([drawn]) to draw it. */
    fun worthDrawing(drawn: Float, next: Float): Boolean = abs(next - drawn) >= STEP
}

/**
 * How the cards of a folding rail ([Rail] with scaled on) narrow at the rail's right edge, as Cider's shelves do (user
 * 12-13 "시더랑 다르잖냐": measured frame by frame from the user's Cider recording of 12-03, a 1080 px wide window with
 * 227 px cards and 18 px gaps). Every card is its full width except near the right edge: from the moment its left edge
 * comes within [START] card widths of the rail's right edge, its width falls in a straight line with that distance, to
 * [AT_EDGE] of the full width with its left edge on the rail's edge (measured: 760 → 225, 790 → 207, 847 → 173,
 * 960 → 103 px wide for left edges at those x). Its height stays, the cover is cropped, not squeezed; the left edge of
 * the rail only clips. Pure, for the tests.
 */
object RailWidth {
    /** How far from the rail's right edge, in full card widths, a card's left edge starts the fold. */
    const val START = 1.42f
    /** A card's share of its full width with its left edge on the rail's right edge. */
    const val AT_EDGE = 0.13f

    /** The types of item a folding rail holds: every source's albums and playlists (the app's own among them). */
    private val COVERS = setOf("album", "playlist", com.oneuibook.siren.next.local.LocalLibrary.TYPE_ALBUM,
        com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM, com.oneuibook.siren.next.ytm.Ytm.TYPE_PLAYLIST)

    /** Smoothstep of [t] clamped to 0..1: 0 → 0, 1 → 1, flat at both ends. */
    fun ease(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /**
     * A card's share of its full width with its left edge [fromEdge] px from the rail's right edge, cards [full] px wide:
     * 1 at [START] cards or further, [AT_EDGE] at the edge, in a straight line between (and on past the edge, to 0).
     */
    fun share(fromEdge: Float, full: Float): Float {
        val t = fromEdge / (START * full.coerceAtLeast(1f))
        return (AT_EDGE + (1f - AT_EDGE) * t).coerceIn(0f, 1f)
    }

    /** A rail of [items] may fold: every item an album or a playlist (no songs, artists or tiles among them). */
    fun holdsCovers(items: List<BrowseItem>): Boolean = items.isNotEmpty() && items.all(::isCover)
    fun isCover(it: BrowseItem): Boolean = it.type in COVERS
}

/** One card of a folding rail as laid out: its [index], its left edge in the rail and its width, in px. */
data class RailCard(val index: Int, val left: Int, val width: Int)

/**
 * One folding rail at one scroll position, in px: [count] cards [full] wide with [gap] between them, the page margin
 * [start] before the first and [end] after the last, in a rail [viewport] wide. The rail scrolls as if every card were
 * full width ([maxScroll], so scrolling and flinging are those of a plain row). Cards whose left edge lies left of the
 * fold ([RailWidth.START] cards from the right edge) sit where they would in a plain row; from the first card past it,
 * each card is [RailWidth.share] of its full width and the next one follows it at [gap] (the cards close up behind a
 * folded one, as in Cider). Near the end of the list the fold eases out over one card of scrolling, so at the very end
 * the last card is full width at the end padding. Every number follows the scroll position continuously.
 */
class RailGeometry(val count: Int, val full: Int, val gap: Int, val start: Int, val end: Int, val viewport: Int) {
    val pitch = full + gap
    /** The furthest the list scrolls (its plain row less its viewport), 0 when it fits. */
    val maxScroll: Int = if (count <= 0) 0 else (start + count * full + (count - 1) * gap + end - viewport).coerceAtLeast(0)
    /** Where the fold starts: a card whose left edge is left of this is full width. */
    private val foldAt = viewport - RailWidth.START * full

    /** Card [i]'s left edge in a plain row scrolled by [scroll]. */
    fun plainLeft(i: Int, scroll: Float): Float = start + i * pitch - scroll

    /** How much of the fold shows: 1, easing to 0 over the last card of scrolling (0 when the row fits). */
    fun foldAmount(scroll: Float): Float = if (maxScroll == 0) 0f else RailWidth.ease((maxScroll - scroll) / pitch)

    /** The width of a card with its left edge at [left], the fold showing [amount] of itself. */
    fun widthAt(left: Float, amount: Float): Float = full * (1f - amount * (1f - RailWidth.share(viewport - left, full.toFloat())))

    /**
     * The cards on screen at [scroll], left to right, with exact px edges: each card's edges are rounded from the exact
     * ones, so the gap between neighbours is exactly [gap] whenever the exact one is.
     */
    fun layout(scroll: Float): List<RailCard> {
        if (count <= 0 || viewport <= 0) return emptyList()
        val s = scroll.coerceIn(0f, maxScroll.toFloat())
        val amount = foldAmount(s)
        val out = ArrayList<RailCard>()
        // the first card any part of which is on screen
        var i = (Math.floorDiv((s - start).toInt(), pitch)).coerceIn(0, count - 1)
        while (i < count - 1 && plainLeft(i, s) + full <= 0f) i++
        // (edges in Double: in Float, a card's two edges could round a px apart from its width)
        fun plain(k: Int) = start + k.toDouble() * pitch - s
        var left = plain(i)
        while (i < count && left < viewport) {
            // left of the fold a card is where the plain row has it (which is also its folded neighbour's right + gap)
            if (left < foldAt) left = plain(i)
            // (a full card exactly full)
            val share = RailWidth.share((viewport - left).toFloat(), full.toFloat()).toDouble()
            val w = if (share >= 1.0 || amount <= 0f) full.toDouble() else full * (1.0 - amount * (1.0 - share))
            val l = Math.round(left).toInt()
            val r = Math.round(left + w).toInt().coerceAtLeast(l + 1)
            if (r > 0 && l < viewport) out += RailCard(i, l, r - l)
            left += w + gap
            i++
        }
        return out
    }
}

/**
 * Where a rail of cards comes to rest (docs/CIDER_MOTION_PLAN.md 8-1, user 12-23 "가로 스크롤 시 자동 정지(역보정)", measured on
 * the user's recording of Cider): a card's left edge on the page margin, or the rail's very end. A fling is aimed there
 * from the start, a card short of where it would have run out ([approach]), and the last card's way is one spring
 * ([STIFFNESS], critically damped): the rail never goes past its stop and back. Let go without a fling, it goes to the
 * nearer stop. Pure, for the tests; scrolls in px, 0 with the first card on the margin.
 */
object RailSnap {
    /** The last stretch's spring (measured 415 … 424 with damping 0.99; Compose's own snapping is 400). */
    const val STIFFNESS = 400f
    /** Let go slower than this (dp a second) it is no fling: the nearer stop (Compose's own bound). */
    const val FLING_DP = 400f

    /** How far a fling that would run [decay] px goes on freely before the spring takes it. */
    fun approach(decay: Float, pitch: Int): Float = (abs(decay) - pitch).coerceAtLeast(0f) * kotlin.math.sign(decay)

    /** The stop of a rail at [scroll] going at [velocity] px a second (over [fling]: the next one that way, else the nearer). */
    fun target(scroll: Float, velocity: Float, pitch: Int, max: Float, fling: Float): Float {
        if (pitch <= 0 || max <= 0f) return 0f
        val at = scroll.coerceIn(0f, max)
        // the stops on either side of it: the cards' and, past the last card that can stand on the margin, the end (one
        // closer than half a pixel is where it stands)
        val back = if (at >= max - 0.5f) max else minOf(kotlin.math.floor((at + 0.5f) / pitch) * pitch, max)
        val on = minOf(kotlin.math.ceil((at - 0.5f) / pitch) * pitch, max)
        return when {
            velocity >= fling -> on
            velocity <= -fling -> back
            else -> if (on - at < at - back) on else back
        }
    }
}
