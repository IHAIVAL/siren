package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 12-28, user "검은 분할선 나타나는 방식도 조금 재고려를...지금은 그냥 쭝 나타나서 같이 늘어나거든": the pages and the player touch while
 * the player moves, and the black gap opens between them as it comes to rest. Folds and tablets, no window's numbers in it.
 */
class BandGapTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    private val windows = listOf(WindowSpec(707f, 823f, bars), WindowSpec(823f, 707f, bars), WindowSpec(843f, 982f, bars),
        WindowSpec(1244.4f, 778.7f, bars), WindowSpec(1400f, 876f, bars), WindowSpec(1100f, 779f, bars, displayLong = 1244.4f, displayShort = 778.7f, sideForms = true, pcView = PcView.OFF))

    /** [far]: how far the player's edge is from its rest. The gap is shut beyond the way, only opens towards the rest, by no more than half a dp a dp. */
    private fun opens(name: String, all: List<Pair<Float, PlayerLayout>>) {
        var last: Pair<Float, PlayerLayout>? = null
        for ((far, l) in all) {
            val gap = l.band!!.w
            assertEquals("$name, $far away: at the player's edge", l.pane.l, l.band!!.r, 0.01f)
            assertTrue("$name, $far away: $gap wide", gap in -0.001f..SplitShare.BAND + 0.001f)
            if (far >= Layout.BAND_WAY) {
                assertEquals("$name, $far away: they touch", 0f, gap, 0.001f)
                assertEquals("$name, $far away: the pages' corners", 0f, l.bandRL, 0.001f)
            }
            last?.let { (f, p) ->
                assertTrue("$name, $far away: ${p.band!!.w} to $gap", gap >= p.band!!.w - 0.001f && gap - p.band!!.w <= 0.1f * (f - far) + 0.001f)
                assertTrue("$name, $far away: the corners ${p.bandRL} to ${l.bandRL}", l.bandRL >= p.bandRL - 0.001f && l.bandRL - p.bandRL <= 0.6f * (f - far) + 0.001f)
            }
            last = far to l
        }
        val rest = last!!.second
        assertEquals("$name: whole at rest", SplitShare.BAND, rest.band!!.w, 0.001f)
        assertTrue("$name: round at rest", rest.bandRL > 1f && rest.bandRL == rest.bandR && rest.bandCorner == 1f && rest.bandAlpha == 1f)
    }

    @Test fun opensAsThePlayerComesToRest() {
        for (w in windows) opens("up in ${w.w}", (1..1000).map { val l = Layout.compute(w, Progress(open = it / 1000f)); maxOf(l.pane.t - Cards.top(w), w.h - Cards.side(w) - l.pane.b) to l })
    }

    @Test fun opensOnTheWayBackFromTheWholeWindow() {
        for (w in windows) {
            val rest = Layout.compute(w, Progress(open = 1f)).pane.l
            opens("from the whole window of ${w.w}", (999 downTo 0).map { val l = Layout.compute(w, Progress(open = 1f, expand = it / 1000f)); rest - l.pane.l to l })
        }
    }

    /** The pages are laid out for the split and for the player alone, for nothing between: the gap's width is drawn, not laid out. */
    @Test fun thePagesKeepTheirWidth() {
        for (w in windows) {
            val beside = Layout.compute(w, Progress(open = 1f)).pages!!
            for (i in 1..99) {
                assertEquals("on the way up", w.w, Layout.compute(w, Progress(open = i / 100f)).pages!!.w, 0.001f)
                assertEquals("under the player", beside, Layout.compute(w, Progress(open = 1f, expand = i / 100f)).pages)
            }
        }
    }
}
