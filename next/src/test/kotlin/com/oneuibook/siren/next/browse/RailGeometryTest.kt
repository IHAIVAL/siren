package com.oneuibook.siren.next.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 2.8.x (user 12-12 "Cider 스타일 앨범 가변 폭"): a moving rail's laid-out cards, as [RailGeometry] works them out from
 * the scroll position alone: widest in the middle, narrowest at the sides, wider step by step towards the middle, both
 * sides alike, the gap kept to the px, no jump from one px of scrolling to the next, the ends kept to the page's
 * margins, and nothing the list has not composed ever pulled into view. On a phone, a 폴드 울트라 inner screen and a
 * tablet's width.
 */
class RailGeometryTest {
    /** A rail of [n] cards [cardDp] wide at [density] in a window [widthDp] wide, with Rail's own paddings and gap. */
    private fun rail(widthDp: Float, density: Float, cardDp: Float = 150f, n: Int = 40, gapDp: Int = 8): RailGeometry {
        fun px(dp: Float) = Math.round(dp * density)
        val full = px(cardDp)
        return RailGeometry(n, RailWidth.slotPx(full), full, px((gapDp + 4).toFloat()), px(PAGE_MARGIN.toFloat()),
            px(maxOf(4, PAGE_MARGIN - gapDp - 4).toFloat()), px(widthDp))
    }

    private val phone = rail(411f, 2.625f)
    private val foldInner = rail(904f, 2.625f, cardDp = 170f)
    private val tablet = rail(1352f, 2f, cardDp = 180f)
    private val all = listOf("phone" to phone, "폴드 울트라 inner" to foldInner, "tablet" to tablet)

    /** The scroll that puts card [k]'s slot's middle on the rail's middle. */
    private fun RailGeometry.centred(k: Int) = start + k * pitch + slot / 2f - viewport / 2f

    /** The cards on screen at [scroll]: those whose slot shows (the ones the list composes). */
    private fun RailGeometry.shown(scroll: Float) = (0 until count).filter { i ->
        val l = slotLeft(i, scroll); l + slot > 0f && l < viewport
    }

    @Test fun theMiddleCardIsFullWidthAndSitsInTheMiddle() = all.forEach { (name, g) ->
        val s = g.centred(10)
        assertEquals("$name: full width in the middle", g.full.toFloat(), g.width(10, s), 0.01f)
        assertEquals("$name: its middle on the rail's middle", g.viewport / 2f, g.left(10, s) + g.width(10, s) / 2f, 0.01f)
        for (i in g.shown(s)) assertTrue("$name: card $i not wider than the middle one", g.width(i, s) <= g.width(10, s))
    }

    @Test fun cardsHalfARailAwayAreNarrowest() = all.forEach { (name, g) ->
        val s = g.centred(10)
        for (i in g.shown(s)) {
            val mid = g.slotLeft(i, s) + g.slot / 2f
            val w = g.width(i, s)
            assertTrue("$name: $i between the narrowest and the full card", w >= g.slot - 0.01f && w <= g.full + 0.01f)
            if (abs(mid - g.viewport / 2f) >= g.viewport / 2f) assertEquals("$name: $i at the side", g.slot.toFloat(), w, 0.01f)
        }
        assertEquals("$name: the narrowest is MIN of the full card", RailWidth.MIN, g.slot.toFloat() / g.full, 0.005f)
        // a card entering at the right edge comes in at the narrowest
        val entering = g.shown(s).last()
        if (g.slotLeft(entering, s) + g.slot / 2f >= g.viewport) assertEquals(g.slot.toFloat(), g.width(entering, s), 0.01f)
    }

    @Test fun aCardWidensStepByStepAsItComesToTheMiddleAndNarrowsAfter() = all.forEach { (name, g) ->
        val k = 12
        val from = g.centred(k) - g.viewport / 2f - g.slot
        val mid = g.centred(k)
        val to = g.centred(k) + g.viewport / 2f + g.slot
        var last = g.width(k, from)
        var s = from
        while (s < mid) { val w = g.width(k, s); assertTrue("$name: widening at $s ($last → $w)", w >= last - 1e-3f); last = w; s += 3f }
        last = g.width(k, mid)
        assertEquals("$name: full on the middle", g.full.toFloat(), last, 0.01f)
        s = mid
        while (s <= to) { val w = g.width(k, s); assertTrue("$name: narrowing at $s ($last → $w)", w <= last + 1e-3f); last = w; s += 3f }
        // and at one scroll, the cards widen towards the middle from both sides
        val at = g.centred(k) + g.pitch / 3f
        val ws = g.shown(at).map { g.width(it, at) }
        val top = ws.indexOf(ws.max())
        for (i in 1..top) assertTrue("$name: rising towards the middle $ws", ws[i] >= ws[i - 1] - 1e-3f)
        for (i in top + 1 until ws.size) assertTrue("$name: falling after the middle $ws", ws[i] <= ws[i - 1] + 1e-3f)
    }

    @Test fun bothSidesMirrorEachOther() = all.forEach { (name, g) ->
        val k = 15
        for (off in listOf(0f, g.pitch / 4f, g.pitch / 2f)) {
            // card k a little left of the middle and card k+1 as far right: a mirror image (off = pitch/2 puts the gap
            // between them on the middle); off 0 mirrors around card k itself
            val s = g.centred(k) + off
            val c = g.viewport / 2f
            for (j in 1..3) {
                val (a, b) = if (off == 0f) (k - j) to (k + j) else if (off == g.pitch / 2f) (k + 1 - j) to (k + j) else continue
                assertEquals("$name off $off: widths of $a and $b", g.width(a, s), g.width(b, s), 0.01f)
                val leftGap = c - (g.left(a, s) + g.width(a, s))
                val rightGap = g.left(b, s) - c
                assertEquals("$name off $off: $a and $b as far from the middle", leftGap, rightGap, 0.01f)
            }
        }
    }

    @Test fun theGapIsKeptAtEveryScroll() = all.forEach { (name, g) ->
        var s = 0f
        while (s <= g.maxScroll) {
            val on = g.shown(s)
            for (i in on.dropLast(1)) {
                val gap = g.left(i + 1, s) - (g.left(i, s) + g.width(i, s))
                assertEquals("$name at $s: gap after $i", g.gap.toFloat(), gap, 0.01f)
            }
            s += 7f
        }
    }

    @Test fun nothingJumpsFromOnePxOfScrollingToTheNext() = all.forEach { (name, g) ->
        var s = 0f
        while (s + 1f <= g.maxScroll) {
            for (i in g.shown(s)) {
                val dw = g.width(i, s + 1f) - g.width(i, s)
                val dl = g.left(i, s + 1f) - g.left(i, s)
                assertTrue("$name at $s: card $i width step $dw", abs(dw) < 0.5f)
                // the card moves with the finger (−1 px) give or take what the widening pushes: never a leap
                assertTrue("$name at $s: card $i moved $dl", dl < 0f && dl > -2f)
            }
            s += 1f
        }
    }

    @Test fun theEndsKeepToTheirMargins() = all.forEach { (name, g) ->
        assertEquals("$name: first card on the page margin at the start", g.start.toFloat(), g.left(0, 0f), 0.01f)
        val last = g.count - 1
        val m = g.maxScroll.toFloat()
        assertEquals("$name: last card on the end padding at the end", (g.viewport - g.end).toFloat(), g.left(last, m) + g.width(last, m), 0.01f)
        // the scroll range is the plain row's: the cards' widths never change how far the list goes
        assertEquals(g.start + g.count * g.slot + (g.count - 1) * g.gap + g.end - g.viewport, g.maxScroll)
    }

    @Test fun nearTheEndsTheWidestCardStillSitsInTheMiddle() = all.forEach { (name, g) ->
        // (the first and last cards are held to the margins there: the widths peak where that hold puts the middle)
        for (s in listOf(0f, g.pitch / 3f, g.viewport / 4f, g.maxScroll - g.viewport / 4f, g.maxScroll.toFloat())) {
            val on = g.shown(s)
            val widest = on.maxBy { g.width(it, s) }
            val nearest = on.minBy { abs(g.left(it, s) + g.width(it, s) / 2f - g.viewport / 2f) }
            assertEquals("$name at $s: the card on the middle is the widest", g.width(widest, s), g.width(nearest, s), 1f)
            val c = g.left(widest, s) + g.width(widest, s) / 2f
            assertTrue("$name at $s: the widest card within half a full card of the middle ($c)", abs(c - g.viewport / 2f) <= (g.full + g.gap) / 2f + 1f)
        }
    }

    @Test fun cardsNotComposedNeverComeIntoView() = all.forEach { (name, g) ->
        var s = 0f
        while (s <= g.maxScroll) {
            for (i in 0 until g.count) {
                val l = g.slotLeft(i, s)
                if (l + g.slot > 0f && l < g.viewport) continue
                val left = g.left(i, s)
                val right = left + g.width(i, s)
                assertTrue("$name at $s: card $i off screen ($left..$right)", right <= 0.01f || left >= g.viewport - 0.01f)
            }
            s += 11f
        }
    }

    @Test fun shortAndEmptyRailsStaySafe() {
        val short = RailGeometry(2, 339, 394, 32, 53, 21, 1079)
        assertEquals(0, short.maxScroll)
        assertEquals("a short row starts at the margin", 53f, short.left(0, 0f), 0.01f)
        assertEquals(32f, short.left(1, 0f) - (short.left(0, 0f) + short.width(0, 0f)), 0.01f)
        val none = RailGeometry(0, 339, 394, 32, 53, 21, 1079)
        assertEquals(0, none.maxScroll)
        val zero = RailGeometry(5, 339, 394, 32, 53, 21, 0)
        assertTrue(zero.width(2, 0f).isFinite() && zero.left(2, 0f).isFinite())
    }
}
