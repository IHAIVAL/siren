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
 * 2.8.x (user 12-12 "Cider 스타일 앨범 가변 폭"): how wide each card of a moving rail ([Rail] with scaled on) is, from where
 * its middle sits along the rail: as wide as the rail's own card size ([full]) in the rail's middle, narrowing smoothly
 * ([ease], a smoothstep: calm in the middle, no corner at either end) down to [MIN] of it half a rail away and past that.
 * This replaces 2.5.1 A-4's RailScale, which only drew the cards smaller (a graphicsLayer scale): the cards are now laid
 * out this wide, cover and titles together. Pure, for the tests.
 */
object RailWidth {
    /** The narrowest card, a share of the full one (the old scale's 0.88 with a smoothstep in place of a straight line). */
    const val MIN = 0.86f

    /** The types of item a moving rail holds: Spotify albums and playlists, the device's albums. */
    private val COVERS = setOf("album", "playlist", com.oneuibook.siren.next.local.LocalLibrary.TYPE_ALBUM)

    /** Smoothstep of [t] clamped to 0..1: 0 → 0, 1 → 1, flat at both ends. */
    fun ease(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /** How much of the way from the narrowest card to the full one a card is: 1 with its middle on [viewportCentre], 0 [half] away or further. */
    fun grow(centre: Float, viewportCentre: Float, half: Float): Float =
        1f - ease(kotlin.math.abs(centre - viewportCentre) / half.coerceAtLeast(1f))

    /** The narrowest card for a full one [fullPx] wide (the rail's slot: see [RailGeometry]). */
    fun slotPx(fullPx: Int): Int = kotlin.math.round(fullPx * MIN).toInt().coerceIn(1, fullPx.coerceAtLeast(1))

    /** A rail of [items] may move: every item an album or a playlist (no songs, artists or tiles among them). */
    fun holdsCovers(items: List<BrowseItem>): Boolean = items.isNotEmpty() && items.all { it.type in COVERS }
}

/**
 * One moving rail laid out at one scroll position, in px. The list itself scrolls over even slots [slot] wide (the
 * narrowest card) with [gap] between them, so the scroll range, the fling and where the list stops never change with
 * the cards' widths. Each card is then laid out [width] wide and moved by [shift] from its slot, so that:
 *  - the cards always keep exactly [gap] between them (a card growing pushes its neighbours away, none overlaps);
 *  - the card laid out on the rail's middle is the widest, and the cards narrow from it the same way on both sides;
 *  - near the list's start the first card keeps to the page margin, and near its end the last card keeps to the end
 *    padding, eased in and out over half a rail of scrolling (no corner, no jump), the widest card still in the middle;
 *  - every number follows the scroll position smoothly: no step from one px of scrolling to the next.
 * How it is worked out: the widths peak at a point [peak] of the slots' row; every px of a slot between that point and
 * a card's edge counts its card's growth, pushing the edge outward ([pushAt]); the ends' hold ([hold]) moves all cards
 * alike; and the peak is chosen so that, after the hold, it lies on the rail's middle. Cards [half] a rail or more
 * from the peak are at the slot's width and push nothing, so the cards the list has not composed yet (off screen)
 * never have to be known and never come into view.
 */
class RailGeometry(val count: Int, val slot: Int, val full: Int, val gap: Int, val start: Int, val end: Int, val viewport: Int) {
    val pitch = slot + gap
    private val centre = viewport / 2f
    private val half = (viewport / 2f).coerceAtLeast(1f)
    /** The furthest the list scrolls (its content less its viewport), 0 when it fits. */
    val maxScroll: Int = if (count <= 0) 0 else (start + count * slot + (count - 1) * gap + end - viewport).coerceAtLeast(0)

    /** Card [i]'s slot's left edge in the viewport, scrolled by [scroll]. */
    fun slotLeft(i: Int, scroll: Float): Float = start + i * pitch - scroll

    /** How much wider than its slot card [i] is with the widths peaking at [p]. */
    private fun extra(i: Int, scroll: Float, p: Float): Float =
        (full - slot) * RailWidth.grow(slotLeft(i, scroll) + slot / 2f, p, half)

    /** Card [i]'s width. */
    fun width(i: Int, scroll: Float): Float = widthAt(i, scroll, peak(scroll))

    /** Card [i]'s width with the widths peaking at [p] (from [peak], worked out once for all of a frame's work). */
    fun widthAt(i: Int, scroll: Float, p: Float): Float = slot + extra(i, scroll, p)

    /**
     * How far the cards push the edge [x] (a slot's left edge) when they grow around [p]: every px of a slot between
     * [p] and [x] counts its card's growth, outward. 0 at [p].
     */
    private fun pushAt(x: Float, scroll: Float, p: Float): Float {
        if (count <= 0) return 0f
        val lo = Math.floorDiv((p - half - start + scroll - slot).toInt(), pitch).coerceAtLeast(0)
        val hi = Math.floorDiv((p + half - start + scroll).toInt(), pitch).plus(1).coerceAtMost(count - 1)
        val a = minOf(x, p)
        val b = maxOf(x, p)
        var sum = 0f
        for (j in lo..hi) {
            val l = slotLeft(j, scroll)
            val over = minOf(b, l + slot) - maxOf(a, l)
            if (over > 0f) sum += extra(j, scroll, p) * over / slot
        }
        return if (x >= p) sum else -sum
    }

    /** Card [i]'s move from its slot: the push at its left edge plus the ends' hold. */
    fun shift(i: Int, scroll: Float): Float = shiftAt(i, scroll, peak(scroll))

    /** [shift] with the widths peaking at [p]. */
    fun shiftAt(i: Int, scroll: Float, p: Float): Float = pushAt(slotLeft(i, scroll), scroll, p) + hold(scroll, p)

    /** Card [i]'s left edge as laid out. */
    fun left(i: Int, scroll: Float): Float = slotLeft(i, scroll) + shift(i, scroll)

    /**
     * Where along the slots the widths peak: the point that the ends' hold carries onto the rail's middle (the rail's
     * middle itself away from the ends). Found by a few steps of p = middle − hold(p): the hold changes far less than
     * p does (by the cards' growth per px, under a fifth), so three steps leave well under a px.
     */
    fun peak(scroll: Float): Float {
        var p = centre
        repeat(3) { p = centre - hold(scroll, p) }
        return p
    }

    /**
     * The move of every card that keeps the first card to its margin while the list is near its start, and the last to
     * its end while the list is near its end, each eased over half a rail. When the list is too short to hold both,
     * the start comes first.
     */
    private fun hold(scroll: Float, p: Float): Float {
        if (count <= 0) return 0f
        val s = scroll.coerceIn(0f, maxScroll.toFloat())
        val atStart = 1f - RailWidth.ease(s / half)
        val atEnd = if (maxScroll == 0) 0f else 1f - RailWidth.ease((maxScroll - s) / half)
        val startPull = (-pushAt(slotLeft(0, scroll), scroll, p)).coerceAtLeast(0f)
        val last = count - 1
        val endPush = (pushAt(slotLeft(last, scroll), scroll, p) + extra(last, scroll, p)).coerceAtLeast(0f)
        return atStart * startPull - (1f - atStart) * atEnd * endPush
    }
}
