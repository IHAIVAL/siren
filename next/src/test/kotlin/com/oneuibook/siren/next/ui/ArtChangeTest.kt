package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.ui.ArtChange.Style
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.8.0 cover transition styles (plan §7): every style starts all leaving, ends all new, never goes back on the way. */
class ArtChangeTest {
    private val steps = (0..50).map { it / 50f }
    private val shown = listOf(Style.BLOTCH, Style.FADE, Style.PUSH, Style.ZOOM, Style.IRIS, Style.WIPE)

    /** The share of the leaving face still showing at [x] (0..1 across) / [y] for [style] at [t]. */
    private fun left(style: Style, t: Float, x: Float, dir: Int = 1): Float {
        val far = 100f
        val mask = when (style) {
            Style.BLOTCH -> Dissolve.alpha(x, Dissolve.curve(t))
            Style.IRIS -> ArtChange.irisAlpha(x * far, t, far)
            Style.WIPE -> ArtChange.wipeAlpha(x, t, dir)
            // (the pushed face: the part of the stage it still covers)
            Style.PUSH -> if (x - ArtChange.leavingDx(style, t, dir) in 0f..1f) 1f else 0f
            else -> 1f
        }
        return mask * ArtChange.leavingAlpha(style, t)
    }

    @Test fun everyStyleCoversAllAtTheStartAndNothingAtTheEnd() {
        for (style in shown) for (i in 0..20) {
            val x = i / 20f
            assertEquals("$style all leaving at 0, x=$x", 1f, left(style, 0f, x), 1e-4f)
            if (style != Style.PUSH && style != Style.ZOOM) assertEquals("$style all new at 1, x=$x", 0f, left(style, 1f, x), 1e-4f)
            assertEquals("$style scale 1 at 0", 1f, ArtChange.leavingScale(style, 0f), 0f)
            assertEquals("$style dx 0 at 0", 0f, ArtChange.leavingDx(style, 0f, 1), 0f)
        }
        // (the push's face has gone a whole width; the zoom's has faded out whole)
        assertEquals(-1f, ArtChange.leavingDx(Style.PUSH, 1f, 1), 1e-5f)
        assertEquals(1f, ArtChange.leavingDx(Style.PUSH, 1f, -1), 1e-5f)
        assertEquals(0f, ArtChange.leavingAlpha(Style.ZOOM, 1f), 1e-5f)
    }

    @Test fun neverGoesBack() {
        for (style in shown) for (i in 0..20) for (dir in listOf(1, -1)) {
            val x = i / 20f
            var last = 2f
            for (t in steps) {
                val a = left(style, t, x, dir)
                if (style != Style.PUSH) assertTrue("$style x=$x t=$t dir=$dir", a <= last + 1e-5f)
                last = a
            }
            var lastDx = 0f
            for (t in steps) { val dx = kotlin.math.abs(ArtChange.leavingDx(style, t, dir)); assertTrue(dx >= lastDx - 1e-6f); lastDx = dx }
            var lastS = 0f
            for (t in steps) { val sc = ArtChange.leavingScale(style, t); assertTrue(sc >= lastS - 1e-6f); lastS = sc }
        }
    }

    @Test fun theNewStageEndsInItsPlace() {
        for (style in Style.entries) for (dir in listOf(1, -1)) {
            assertEquals("$style scale", 1f, ArtChange.stageScale(style, 1f), 1e-5f)
            assertEquals("$style dx", 0f, ArtChange.stageDx(style, 1f, dir), 1e-5f)
        }
    }

    @Test fun zoomNeverShrinksEitherFace() {
        for (t in steps) {
            assertTrue(ArtChange.leavingScale(Style.ZOOM, t) >= 1f)
            assertTrue(ArtChange.stageScale(Style.ZOOM, t) >= 1f)
        }
    }

    @Test fun pushKeepsTheFacesExactlyAWidthApart() {
        for (dir in listOf(1, -1)) for (t in steps) {
            val gap = ArtChange.stageDx(Style.PUSH, t, dir) - ArtChange.leavingDx(Style.PUSH, t, dir)
            assertEquals("dir=$dir t=$t", if (dir > 0) 1f else -1f, gap, 1e-5f)
        }
        // (the next song: the leaving face goes left, the new one comes in from the right; the previous, the other way)
        assertTrue(ArtChange.leavingDx(Style.PUSH, 0.5f, 1) < 0f)
        assertTrue(ArtChange.stageDx(Style.PUSH, 0.5f, 1) > 0f)
        assertTrue(ArtChange.leavingDx(Style.PUSH, 0.5f, -1) > 0f)
        assertTrue(ArtChange.stageDx(Style.PUSH, 0.5f, -1) < 0f)
    }

    @Test fun wipeComesFromTheSideTheSongComesFrom() {
        // (the next song comes in from the right: half way, the right is new and the left still leaving)
        assertEquals(1f, ArtChange.wipeAlpha(0.05f, 0.5f, 1), 1e-5f)
        assertEquals(0f, ArtChange.wipeAlpha(0.95f, 0.5f, 1), 1e-5f)
        assertEquals(0f, ArtChange.wipeAlpha(0.05f, 0.5f, -1), 1e-5f)
        assertEquals(1f, ArtChange.wipeAlpha(0.95f, 0.5f, -1), 1e-5f)
    }

    @Test fun irisOpensFromTheMiddle() {
        val far = 500f
        assertEquals(0f, ArtChange.irisAlpha(0f, 0.5f, far), 1e-5f)
        assertEquals(1f, ArtChange.irisAlpha(far, 0.5f, far), 1e-5f)
    }

    @Test fun lowSpecIsAShortCrossFade() {
        assertEquals(ArtChange.Run(Style.FADE, 400), ArtChange.effective(Style.BLOTCH, 34, powerSave = true))
        assertEquals(ArtChange.Run(Style.FADE, 400), ArtChange.effective(Style.ZOOM, 34, powerSave = true))
        assertEquals(ArtChange.Run(Style.FADE, 400), ArtChange.effective(Style.BLOTCH, 32, powerSave = false))
        assertEquals(ArtChange.Run(Style.BLOTCH, Dissolve.MS), ArtChange.effective(Style.BLOTCH, 33, powerSave = false))
        for (s in listOf(Style.FADE, Style.PUSH, Style.ZOOM, Style.IRIS, Style.WIPE))
            assertEquals(ArtChange.Run(s, s.ms), ArtChange.effective(s, 26, powerSave = false))
        assertEquals(ArtChange.Run(Style.NONE, 0), ArtChange.effective(Style.NONE, 34, powerSave = false))
    }

    @Test fun whichSettingTakesWhichChange() {
        // (plan §3, its four rows)
        assertEquals(Style.SLIDE, ArtChange.pick(Style.ZOOM, Style.SLIDE, byButton = true, canSlide = true))
        assertEquals(Style.ZOOM, ArtChange.pick(Style.ZOOM, Style.SLIDE, byButton = true, canSlide = false))
        assertEquals(Style.IRIS, ArtChange.pick(Style.ZOOM, Style.IRIS, byButton = true, canSlide = true))
        assertEquals(Style.IRIS, ArtChange.pick(Style.ZOOM, Style.IRIS, byButton = true, canSlide = false))
        assertEquals(Style.ZOOM, ArtChange.pick(Style.ZOOM, Style.IRIS, byButton = false, canSlide = true))
    }

    @Test fun theDefaultsChangeNothing() {
        val auto = ArtChange.AUTO_DEFAULT; val button = ArtChange.BUTTON_DEFAULT
        assertEquals(Style.BLOTCH, auto)
        assertEquals(Style.SLIDE, button)
        assertEquals(Style.SLIDE, ArtChange.pick(auto, button, byButton = true, canSlide = true))
        assertEquals(Style.BLOTCH, ArtChange.pick(auto, button, byButton = true, canSlide = false))
        assertEquals(Style.BLOTCH, ArtChange.pick(auto, button, byButton = false, canSlide = true))
        assertEquals(Style.BLOTCH, ArtChange.pick(auto, button, byButton = false, canSlide = false))
    }

    @Test fun unknownKeysAreTheDefault() {
        assertEquals(Style.BLOTCH, Style.of("모르는 값", ArtChange.AUTO_DEFAULT, ArtChange.AUTO))
        assertEquals(Style.BLOTCH, Style.of(null, ArtChange.AUTO_DEFAULT, ArtChange.AUTO))
        // (the slide is the buttons' alone; push is not among the buttons')
        assertEquals(Style.BLOTCH, Style.of("slide", ArtChange.AUTO_DEFAULT, ArtChange.AUTO))
        assertEquals(Style.SLIDE, Style.of("push", ArtChange.BUTTON_DEFAULT, ArtChange.BUTTON))
        for (s in ArtChange.AUTO) assertEquals(s, Style.of(s.key, ArtChange.AUTO_DEFAULT, ArtChange.AUTO))
        for (s in ArtChange.BUTTON) assertEquals(s, Style.of(s.key, ArtChange.BUTTON_DEFAULT, ArtChange.BUTTON))
    }

    @Test fun aPressCountsForTheNextChangeOnlyAndNotForLong() {
        val p = ArtChange.Press()
        assertEquals(null, p.take(1000L))
        p.pressed(-1, 1000L)
        assertEquals(-1, p.take(1500L))
        assertEquals("taken once", null, p.take(1600L))
        p.pressed(1, 1000L)
        assertEquals("too late", null, p.take(1000L + ArtChange.PRESS_KEEP_MS + 1))
    }
}
