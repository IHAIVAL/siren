package com.oneuibook.siren.next.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.0.0 b68 item 1 B1, strict (user "분명 아닌데 짤리는게 생길거야"): only rows black in every frame, at the top and the
 * foot alike, with a fixed bright edge, are bands; anything else is cut nowhere.
 */
class ClipBandsTest {
    private val w = 40
    private val h = 100

    /** A frame: [top] / [foot] rows black, the picture between them [pic] bright (or [dark] for a dark scene). */
    private fun frame(top: Int, foot: Int, pic: Int = 120, picFrom: Int = top, picTo: Int = h - foot, dim: Int = 8): IntArray =
        IntArray(w * h) { i -> val y = i / w; if (y < top || y >= h - foot) 4 else if (y in picFrom until picTo) pic else dim }

    private fun clip(n: Int = 32, f: (Int) -> IntArray) = (0 until n).map(f)

    @Test fun hero() {
        // (HERO: a 9:19.5 file round a 9:11 picture, bands of 22 % above and under)
        val v = ClipBands.judge(clip { frame(22, 22, pic = 60 + it * 3) }, w, h)
        assertTrue(v.line(), v.banded)
        assertEquals(22, v.top); assertEquals(22, v.bottom)
        assertEquals(ClipBands.Cut(22 * 2340 / 100, 22 * 2340 / 100), v.cut(2340))
    }

    @Test fun noBands() {
        val v = ClipBands.judge(clip { frame(0, 0) }, w, h)
        assertFalse(v.banded); assertEquals("none", v.failed); assertNull(v.cut(1920))
    }

    @Test fun aDarkClipIsNotBanded() {
        // (a dark film: every row under the dark line in every frame)
        assertFalse(ClipBands.judge(clip { IntArray(w * h) { 6 } }, w, h).banded)
        // (a dark film with a few lit rows in the middle now and then: its dark edges move)
        assertFalse(ClipBands.judge(clip { i -> frame(30 + i % 9, 30 + i % 9) }, w, h).banded)
        // (dark at the top and foot of the scene, its edges moving with the scene)
        val v = ClipBands.judge(clip { i -> frame(10 + i % 7, 10 + i % 5) }, w, h)
        assertFalse(v.line(), v.banded); assertEquals("edge moves", v.failed)
    }

    @Test fun oneSideDarkIsNotBanded() {
        val v = ClipBands.judge(clip { frame(20, 0) }, w, h)
        assertFalse(v.banded); assertEquals("one side only", v.failed)
    }

    @Test fun lopsidedBandsAreNotBanded() {
        // (2.0.3 C1: the difference may reach 15 % of the height; 30 % against 10 % is past it)
        val v = ClipBands.judge(clip { frame(30, 10) }, w, h)
        assertFalse(v.banded); assertEquals("not symmetric", v.failed)
    }

    /** 2.0.3 C1 (user "블랙바 있는 영상인데 왜 확대 안하지", ドライフラワー): bands of 25.7 % above and 17.9 % under are bands. */
    @Test fun unequalBandsWithinFifteenPercentAreBanded() {
        val v = ClipBands.judge(clip { frame(26, 18, pic = 60 + it * 3) }, w, h)
        assertTrue(v.line(), v.banded)
        assertEquals(26, v.top); assertEquals(18, v.bottom)
        // (the limit itself: 15 rows apart of 100 still banded, 16 not)
        assertTrue(ClipBands.judge(clip { frame(25, 10) }, w, h).banded)
        assertEquals("not symmetric", ClipBands.judge(clip { frame(26, 10) }, w, h).failed)
        // (one side only stays refused, whatever the limit)
        assertEquals("one side only", ClipBands.judge(clip { frame(26, 0) }, w, h).failed)
    }

    @Test fun aSlowFadeToBlackIsNotBanded() {
        // (the picture darkens over the clip: its edge rows go dark one after another)
        val v = ClipBands.judge(clip(40) { i -> frame(15 + i / 4, 15 + i / 4) }, w, h)
        assertFalse(v.line(), v.banded)
    }

    @Test fun aPictureComingIntoTheBandIsNotBanded() {
        // (half way through, the picture reaches into the top band: those rows are not black in every frame)
        val v = ClipBands.judge(clip { i -> if (i < 16) frame(20, 20) else frame(5, 20) }, w, h)
        assertFalse(v.line(), v.banded)
    }

    @Test fun thinBandsAndSmallPicturesAreLeft() {
        assertEquals("band under 3 %", ClipBands.judge(clip { frame(2, 2) }, w, h).failed)
        assertEquals("picture under 40 %", ClipBands.judge(clip { frame(32, 32) }, w, h).failed)
    }

    @Test fun aDarkEdgeInsideTheBandsIsNotBanded() {
        // (bands, but the picture's rows next to them are dark grey in most frames: no clear edge, nothing cut)
        val v = ClipBands.judge(clip { frame(20, 20, pic = 120, picFrom = 24, picTo = 76, dim = 20) }, w, h)
        assertFalse(v.line(), v.banded); assertEquals("edge not bright", v.failed)
    }

    @Test fun wholeDarkFramesSayNothing() {
        // (a black frame at the loop's seam has no edge: the others decide)
        val frames = clip { i -> if (i == 0) IntArray(w * h) { 3 } else frame(20, 20) }
        assertTrue(ClipBands.judge(frames, w, h).banded)
        assertEquals("all frames dark", ClipBands.judge(clip { IntArray(w * h) { 3 } }, w, h).failed)
        // (a fixed edge with a dim but lit frame now and then: banded)
        val v = ClipBands.judge(clip { i -> frame(20, 20, pic = if (i % 4 == 0) 30 else 120) }, w, h)
        assertTrue(v.line(), v.banded)
    }

    @Test fun cutRoundsInwards() {
        // (17 of 100 frame rows at a 1317-row file: 223.89 → 223, never a picture row)
        val v = ClipBands.judge(clip { frame(17, 17) }, w, h)
        assertEquals(ClipBands.Cut(223, 223), v.cut(1317))
    }

    /**
     * 2.5.0 D1 (user "블랙바 반대로 자르고 있는데?", HERO: no clip was ever judged banded, every report "0 frames"): Android
     * gives 202 × 359 for 202 × 360 asked; that size is the frames' size from then on, any other is left out.
     */
    @Test fun framesARowShortOfTheSizeAskedAreRead() {
        val s = ClipBands.Sizer()
        assertTrue("the first frame's own size", s.take(202, 359))
        assertEquals(202, s.w); assertEquals(359, s.h)
        assertTrue(s.take(202, 359))
        assertFalse("another size left out", s.take(202, 360))
        assertFalse(ClipBands.Sizer().take(0, 0))
        // (and those frames judged at their own size: HERO's 22 % bands)
        val hh = 359
        val frames = clip { IntArray(w * hh) { i -> val y = i / w; if (y < 79 || y >= hh - 79) 4 else 60 + it * 3 } }
        assertTrue(ClipBands.judge(frames, w, hh).banded)
    }

    /** 2.5.0 D2: no frame read is no verdict (judged again later), never "no bands". */
    @Test fun noFrameReadIsNoVerdict() {
        val v = ClipBands.judge(emptyList(), w, h)
        assertTrue(v.unread); assertFalse(v.banded)
        assertFalse(ClipBands.judge(clip { frame(20, 20) }, w, h).unread)
    }

    /**
     * 2.5.0 D4: a black-and-white clip whose dark scenes reach the bands now and then (HERO) is banded when most lit frames
     * keep the edge; only the rows dark in every frame are cut.
     */
    @Test fun anEdgeHeldInMostFramesIsBanded() {
        val v = ClipBands.judge(clip { i -> if (i % 4 == 0) frame(24, 23, pic = 90) else frame(22, 22, pic = 90) }, w, h)
        assertTrue(v.line(), v.banded)
        assertEquals(22, v.top); assertEquals(22, v.bottom)
        // (an edge held in under 60 % of them stays refused)
        assertEquals("edge moves", ClipBands.judge(clip { i -> if (i % 2 == 0) frame(24, 24) else frame(22, 22) }, w, h).failed)
    }
}
