package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The plateau in one row, along a tablet's foot, and the player that grows out of it over the whole window. */
class LineRowTest {
    private fun row(w: Float, name: Float = 0f) = PlateauRows.of(w, 0f, PlateauRows.Form(Classic.Form.LINE, PlateauRows.LINE_H, name = name))
    private val buttons = listOf(Part.ACTIONS, Part.MORE, Part.SHUFFLE, Part.PREV, Part.PLAY, Part.NEXT, Part.REPEAT, Part.WORDS, Part.QUEUE, Part.DEVICE)

    /** From the narrowest window with a row to a wide one: nothing over anything else, nothing out of the row. */
    @Test fun `everything on the row has its own place`() {
        for (name in listOf(0f, 60f, 200f)) for (w in 824..1904 step 8) {
            val r = row(w.toFloat(), name)
            assertEquals(PlateauRows.LINE_H, r.height, 0f)
            // (26.1229.5: the artist's line, the times and the quality on it, 6dp up: the buttons over it reach into it with the foot of their room for a finger, not with what is drawn)
            // (the bar's touch reaches up to the buttons over it, and a name's box over its letters: by what is drawn)
            val shown = r.items.filter { it.value.alpha > 0f }.mapValues { (p, i) ->
                val half = when (p) { Part.BAR, Part.VOLUME -> 9f; Part.TITLE, Part.ARTIST, Part.REMAIN, Part.QUALITY -> i.sp * 0.6f; Part.ACTIONS, Part.MORE, Part.WORDS, Part.QUEUE, Part.DEVICE -> PlateauRows.LINE_GLYPH / 2f; else -> i.box.h / 2f }
                Box(i.box.l, i.box.cy - half, i.box.r, i.box.cy + half)
            }
            for (p in buttons + listOf(Part.COVER, Part.TITLE, Part.ARTIST, Part.BAR, Part.REMAIN, Part.VOLUME)) assertTrue("$w: no $p", p in shown)
            for ((p, b) in shown) assertTrue("$w: $p $b", b.l >= 0f && b.r <= w && b.t >= 0f && b.b <= r.height && b.w > 0f)
            val all = shown.toList()
            for (i in all.indices) for (j in i + 1 until all.size) {
                val (a, b) = all[i].second to all[j].second
                val over = minOf(a.r, b.r) - maxOf(a.l, b.l) > 0.01f && minOf(a.b, b.b) - maxOf(a.t, b.t) > 0.01f
                assertTrue("$w: ${all[i].first} over ${all[j].first}", !over)
            }
        }
    }

    @Test fun `every button takes a finger, and the names keep their room`() {
        for (name in listOf(0f, 60f, 200f)) for (w in 824..1904 step 8) {
            val r = row(w.toFloat(), name)
            for (p in buttons) assertTrue("$w: $p", r[p].box.w >= 47.99f && r[p].box.h >= 47.99f)
            // (in the narrowest of these windows less than their [PlateauRows.LINE_NAMES], with everything else as short as it gets)
            // (12-29: the cover is as high as the row, 33dp wider than it was)
            assertTrue("$w: ${r[Part.TITLE].box.w}", r[Part.TITLE].box.w >= if (w >= 896) PlateauRows.LINE_NAMES - 0.01f else 190f)
        }
    }

    /** Every width has the volume (user 12-28 "볼륨바를 오른쪽"; from 12-27 to then a tablet's row had none) and "FLAC 24bit/44.1kHz". */
    @Test fun `the volume and the quality both show`() {
        for (name in listOf(0f, 60f, 200f)) for (w in 824..1904 step 8) {
            val r = row(w.toFloat(), name)
            assertTrue("$w: ${r[Part.VOLUME].box}", r[Part.VOLUME].alpha == 1f && r[Part.VOLUME].box.w >= 116f && r[Part.VOLUME].box.r == r[Part.DEVICE].box.r)
            assertTrue("$w: ${r[Part.QUALITY].box.w}", r[Part.QUALITY].alpha == 1f && r[Part.QUALITY].box.w >= 128f && r[Part.QUALITY].box.l >= r[Part.REMAIN].box.r)
        }
    }

    /** The other forms know nothing of the row's own parts. */
    @Test fun `no other form shows the row's own parts`() {
        for (s in listOf(0f, 0.5f, 1f)) for (p in listOf(Part.COVER, Part.MORE, Part.WORDS)) assertEquals(0f, PlateauRows.of(395f, s)[p].alpha, 0f)
    }

    @Test fun `alone, the player grows from the row to the whole window over the pages`() {
        val win = WindowSpec(1280f, 720f, Insets())
        val spot = BarSpot(Box(8f, 632f, 1272f, 712f), Box(20f, 644f, 76f, 700f))
        fun at(open: Float) = Layout.compute(win, Progress(open = open, expand = 1f), spot = spot, alone = true)
        for (o in listOf(0f, 0.3f, 1f)) assertEquals(win.box, at(o).pages)
        assertEquals(win.box, at(1f).content)
        assertNull(at(1f).handle)
        // (beside the pages as ever when it is not)
        assertTrue(Layout.compute(win, Progress(open = 1f)).pages!!.r < win.w)
    }
}
