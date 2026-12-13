package com.oneuibook.siren.next.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 2.8.x, Cider fold (user 12-13 "시더랑 전나 개 처 다르잖냐", measured from the user's Cider recording): a folding rail's
 * cards as [RailGeometry.layout] lays them out from the scroll position alone. Full width everywhere but near the right
 * edge; there each card narrower the closer it is to the edge, the next one closing up behind it; the gap kept to the
 * px; no overlap at any scroll; no jump from one px of scrolling to the next; the first card at the page margin at the
 * start, the last at the end padding and full width at the end. On a phone, a 폴드 울트라 inner screen, a tablet, and
 * the window of the Cider recording itself.
 */
class RailGeometryTest {
    /** A rail of [n] cards [cardDp] wide at [density] in a window [widthDp] wide, with Rail's own paddings and gap. */
    private fun rail(widthDp: Float, density: Float, cardDp: Float = 150f, n: Int = 40, gapDp: Int = 8): RailGeometry {
        fun px(dp: Float) = Math.round(dp * density)
        return RailGeometry(n, px(cardDp), px((gapDp + 4).toFloat()), px(PAGE_MARGIN.toFloat()),
            px(maxOf(4, PAGE_MARGIN - gapDp - 4).toFloat()), px(widthDp))
    }

    private val phone = rail(411f, 2.625f)
    private val foldInner = rail(904f, 2.625f, cardDp = 170f)
    private val tablet = rail(1352f, 2f, cardDp = 180f)
    /** The Cider recording's window: 1080 px wide, 227 px cards, 18 px gaps. */
    private val cider = RailGeometry(40, 227, 18, 15, 15, 1080)
    private val all = listOf("phone" to phone, "폴드 울트라 inner" to foldInner, "tablet" to tablet, "Cider's window" to cider)

    /** Every frame's rules: on screen, in order, the gap exact, widths only falling to the right, full left of the fold. */
    private fun check(name: String, g: RailGeometry, s: Float) {
        val row = g.layout(s)
        assertTrue("$name @$s: cards on screen", row.isNotEmpty())
        for (k in 0 until row.size - 1) {
            assertEquals("$name @$s: the next card", row[k].index + 1, row[k + 1].index)
            assertEquals("$name @$s: gap after card ${row[k].index} (no overlap)", g.gap, row[k + 1].left - (row[k].left + row[k].width))
            assertTrue("$name @$s: narrower or the same to the right", row[k + 1].width <= row[k].width + 1)
        }
        val foldAt = g.viewport - RailWidth.START * g.full
        for (c in row) {
            assertTrue("$name @$s: card ${c.index} on screen", c.left + c.width > 0 && c.left < g.viewport)
            assertTrue("$name @$s: width ${c.width} in 1..${g.full}", c.width in 1..g.full)
            if (c.left + 1 < foldAt) assertEquals("$name @$s: card ${c.index} left of the fold is full", g.full, c.width)
        }
    }

    @Test fun everyScrollKeepsTheRules() = all.forEach { (name, g) ->
        var s = 0f
        while (s <= g.maxScroll) { check(name, g, s); s += 7.3f }
        check(name, g, g.maxScroll.toFloat())
    }

    @Test fun atRestTheRightEdgeCardIsFoldedAndTheFirstKeepsTheMargin() = all.forEach { (name, g) ->
        val row = g.layout(0f)
        assertEquals("$name: the first card at the page margin", g.start, row.first().left)
        assertEquals("$name: and full", g.full, row.first().width)
        val last = row.last()
        assertTrue("$name: the card at the right edge is folded narrower (${last.width} < ${g.full})", last.width < g.full * 0.8f)
    }

    @Test fun theWidthsMatchTheCiderRecording() {
        // left edges and widths read off the recording's frames (±4 px: the frames were read by eye)
        val measured = listOf(760 to 225, 790 to 207, 847 to 173, 960 to 103)
        for ((left, w) in measured) assertEquals("left $left", w.toFloat(), cider.widthAt(left.toFloat(), 1f), 4f)
        // and a frame of it as laid out: a card left at 603 (full) then 847 (173) then the next closed up at 847+173+18
        val s = cider.start + 10 * cider.pitch - 603f
        val row = cider.layout(s).associateBy { it.index }
        assertEquals(603, row.getValue(10).left)
        assertEquals(cider.full, row.getValue(10).width)
        assertEquals(848, row.getValue(11).left)
        assertEquals(173f, row.getValue(11).width.toFloat(), 4f)
        assertEquals(row.getValue(11).left + row.getValue(11).width + cider.gap, row.getValue(12).left)
    }

    @Test fun noJumpFromOnePxToTheNext() = all.forEach { (name, g) ->
        var s = 0f
        var last = g.layout(0f).associateBy { it.index }
        while (s < g.maxScroll) {
            s += 1f
            val now = g.layout(s).associateBy { it.index }
            for ((i, c) in now) {
                val a = last[i] ?: continue
                assertTrue("$name @$s: card $i width step ${c.width - a.width}", abs(c.width - a.width) <= 2)
                // scrolling on, a card only moves left, never more than the px scrolled (+ rounding)
                assertTrue("$name @$s: card $i move ${c.left - a.left}", c.left - a.left <= 1 && c.left - a.left >= -2)
            }
            last = now
        }
    }

    @Test fun atTheEndTheLastCardIsFullAtTheEndPadding() = all.forEach { (name, g) ->
        val row = g.layout(g.maxScroll.toFloat())
        val last = row.last()
        assertEquals("$name: the last card", g.count - 1, last.index)
        assertEquals("$name: full width", g.full, last.width)
        assertEquals("$name: at the end padding", g.viewport - g.end, last.left + last.width)
        for (c in row) assertEquals("$name: nothing folded at the end", g.full, c.width)
    }

    @Test fun aRowThatFitsStaysFlatAndEmptyIsSafe() {
        val short = RailGeometry(2, 300, 30, 50, 20, 1200)
        assertEquals(0, short.maxScroll)
        val row = short.layout(0f)
        assertEquals(2, row.size)
        for (c in row) assertEquals(300, c.width)
        assertEquals(emptyList<RailCard>(), RailGeometry(0, 300, 30, 50, 20, 1200).layout(0f))
        assertEquals(emptyList<RailCard>(), RailGeometry(5, 300, 30, 50, 20, 0).layout(0f))
        // scrolled past either end (an overscroll), still laid out as at the end
        assertEquals(phone.layout(0f), phone.layout(-80f))
        assertEquals(phone.layout(phone.maxScroll.toFloat()), phone.layout(phone.maxScroll + 80f))
    }
}
