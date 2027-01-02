package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The player over a whole window on its side, the PC's and the tablet's one rule (user 2027-01-02 21:50–22:30 KST). */
class FullPlayerTest {
    private val pc = FullPlayer.Sizes(row = 124f, block = 236f, middle = 300f, end = 32f)
    private val touch = FullPlayer.Sizes(row = 133f, block = 268f, middle = 360f, end = 48f)
    /** Galaxy Book, ROG Ally, a full HD screen, a small PC window; the Tab S10+ at two display sizes. */
    private val windows = listOf(Triple(1186f, 754f, pc), Triple(1280f, 672f, pc), Triple(1920f, 1032f, pc), Triple(900f, 600f, pc), Triple(1480f, 924f, touch), Triple(1244f, 779f, touch))

    private fun each(check: (String, FullPlayer, FullPlayer.Sizes) -> Unit) {
        for ((w, h, sizes) in windows) for (c in FullControls.entries) for (beside in listOf(true, false)) for (centre in listOf(true, false)) for (top in listOf(0f, 32f))
            check("${w.toInt()}x${h.toInt()} $c beside=$beside centre=$centre top=$top", FullPlayer(w, h, c, beside, centre, sizes, top, bottom = 12f), sizes)
    }

    @Test fun thePictureHasHalfAtMostAndNoLetterIsOnIt() = each { at, f, _ ->
        if (f.middle) return@each
        assertEquals("$at: flush at the left", 0f, f.cover.l, 0f)
        assertTrue("$at: the picture ends at ${f.pictureEnd}", f.pictureEnd <= f.w / 2f + 0.01f)
        assertTrue("$at: words from ${f.words.l}", f.words.l >= f.w / 2f + 47.9f)
        if (f.form != FullControls.FOOT) assertTrue("$at: controls from ${f.controls.l}", f.controls.l >= f.w / 2f + 47.9f)
    }

    @Test fun theCoverIsWholeAndClearOfTheRow() = each { at, f, _ ->
        assertEquals("$at: a square", f.cover.w, f.cover.h, 0.01f)
        assertTrue("$at: in the window", Box(0f, 0f, f.w, f.h).contains(f.cover))
        if (f.form == FullControls.FOOT) assertTrue("$at: over the row", f.cover.b <= f.controls.t + 0.01f)
        // (as large as half the window or the height lets it be)
        if (!f.middle) assertTrue("$at: ${f.cover.w}", f.pictureEnd >= f.w / 2f - 0.01f || f.cover.h >= (if (f.form == FullControls.FOOT) f.controls.t else f.h) - 0.01f)
    }

    @Test fun whatIsWrittenIsClearOfTheControlsAndTheSystem() = each { at, f, sizes ->
        assertTrue("$at: the foot", f.controls.b <= f.h - 12f + 0.01f)
        if (f.middle) return@each
        assertTrue("$at: room for words", f.words.h > 100f)
        assertEquals("$at: to the margin", f.w - sizes.end, f.words.r, 0.01f)
        assertTrue("$at: ${f.words.b} to ${f.controls.t}", f.controls.t - f.words.b >= (if (f.form == FullControls.MIDDLE) 0f else FullPlayer.GAP) - 0.01f)
    }

    /** Whatever is chosen or comes and goes in the right half, the cover and the lyrics stand where they stood in that form. */
    @Test fun theLyricsComeWithoutMovingTheCover() {
        for ((w, h, sizes) in windows) for (c in FullControls.entries) {
            val off = FullPlayer(w, h, c, beside = false, centre = false, sizes); val on = FullPlayer(w, h, c, beside = true, centre = false, sizes)
            assertEquals("$w $c", off.cover, on.cover)
            assertEquals("$w $c", off.words.l, on.words.l, 0f); assertEquals("$w $c", off.words.r, on.words.r, 0f)
        }
    }

    @Test fun theBlockInTheMiddleGoesUnderTheLyrics() {
        val (w, h, s) = windows[4]
        assertEquals(FullControls.MIDDLE, FullPlayer(w, h, FullControls.MIDDLE, beside = false, centre = false, s).form)
        assertEquals(FullControls.UNDER, FullPlayer(w, h, FullControls.MIDDLE, beside = true, centre = false, s).form)
        val f = FullPlayer(w, h, FullControls.MIDDLE, beside = false, centre = false, s)
        assertEquals("the sung line and the block are in the middle as one", h / 2f, (f.words.t + f.controls.b) / 2f, 0.01f)
    }

    @Test fun inTheMiddleTheSongsBeforeAndAfterStandAtItsSides() {
        each { at, f, _ ->
            assertEquals(at, f.middle, f.cover.cx == f.w / 2f)
            if (!f.middle) { assertNull(at, f.before); assertNull(at, f.after); return@each }
            assertEquals("$at: the row whatever was chosen", FullControls.FOOT, f.form)
            for (c in listOfNotNull(f.cover, f.before, f.after)) {
                assertTrue("$at: whole in the window", Box(0f, 0f, f.w, f.h).contains(c))
                assertTrue("$at: the names over the row", f.names(c).b <= f.controls.t + 0.01f)
                assertTrue("$at: under the cover", f.names(c).t > c.b)
            }
            val a = f.before ?: return@each; val b = f.after!!
            assertTrue("$at: clear of each other", a.r < f.cover.l && b.l > f.cover.r)
            assertEquals("$at: smaller", f.cover.w * FullPlayer.SIDE, a.w, 0.01f)
            assertEquals("$at: as far on both sides", a.l, f.w - b.r, 0.01f)
        }
        // (every window of a device the user has has room for the three)
        for ((w, h, s) in windows) assertNotNull("$w", FullPlayer(w, h, FullControls.FOOT, beside = false, centre = true, s).before)
        // (a window hardly wider than it is high has not)
        assertNull(FullPlayer(1000f, 980f, FullControls.FOOT, beside = false, centre = true, pc).before)
    }

    @Test fun theChoiceIsKeptByItsWord() {
        assertEquals(FullControls.FOOT, FullControls.of(null)); assertEquals(FullControls.FOOT, FullControls.of("elsewhere"))
        for (c in FullControls.entries) assertEquals(c, FullControls.of(c.key))
    }

    /** Only a tablet's window on its side has it: no foldable, none upright. */
    @Test fun whichWindowsHaveIt() {
        fun on(w: Float, h: Float, long: Float, short: Float) = FullPlayer.on(WindowSpec(w, h, displayLong = long, displayShort = short, sideForms = true))
        assertTrue("Tab S10+", on(1400f, 876f, 1400f, 876f)); assertTrue(on(1244f, 779f, 1244f, 779f))
        assertTrue("upright", !on(876f, 1400f, 1400f, 876f))
        assertTrue("폴드 울트라", !on(982f, 843f, 982f, 843f)); assertTrue("와이드 폴드", !on(933f, 704f, 933f, 704f)); assertTrue("a phone", !on(891f, 411f, 891f, 411f))
    }
}
