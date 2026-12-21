package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.7.2, docs/CANVAS_ROUND_PLAN.md 1 and 2 (user 12-21 "가상의 선" / "선을 여러개 두는 발상은", card 12-22 00:02 KST
 * "12% 안에서 가장 먼 선"; card 00:40 KST "가: 플래토 폭에 맞춤"). The lines are the plan's mock rig's (cd_boxes.txt): the
 * bar phone 411 × 891 and the 폴드 울트라 cover screen 391 × 960, plateau face off, the 재생 중 strip on.
 */
class CanvasLinesTest {
    /** Decision 2: on the 폴드 울트라 main full window an ordinary clip is as wide as the plateau (544), from the top. */
    @Test fun ultraMainFullIsAsWideAsThePlateau() {
        val stage = Box(0f, 0f, 750f, 872f)
        val plate = Box(103f, 560f, 647f, 790f)
        val before = CanvasFit.placed(stage, 720, 1280, 0, 0, crops = true, plateau = plate)
        assertEquals("before: the sharp part the plateau's, 618 wide", 618f, before.pic.w, 1f)
        val now = CanvasFit.placed(stage, 720, 1280, 0, 0, crops = true, plateau = plate, plateWide = true)
        assertEquals(544f, now.pic.w, 0.01f)
        assertEquals(stage.cx, now.pic.cx, 0.01f)
        assertEquals(stage.t, now.pic.t, 0.01f)
        val off = (now.pic.b - stage.b) / now.pic.h
        assertTrue("about a tenth of its foot off the screen: $off", off in 0.09f..0.11f)
        // (only on that window's full end: its split end, and the other kinds, as before)
        assertTrue(CanvasFit.plateFloor(WindowKind.FOLD_SPLIT) && CanvasFit.plateFloor(WindowKind.WIDE_SINGLE))
        for (k in listOf(WindowKind.PHONE, WindowKind.SHORT_COVER, WindowKind.UPRIGHT_SINGLE, WindowKind.TABLET_SPLIT, WindowKind.WIDE_SIDE))
            assertTrue(k.name, !CanvasFit.plateFloor(k))
        val rest = ClipPlace.Rest(stage, plate, 1f, split = true)
        assertEquals(before, ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = true, plateWide = true))
        assertEquals(now, ClipPlace.place(listOf(ClipPlace.Rest(stage, plate, 1f)), 720, 1280, 0, 0, crops = true, plateWide = true))
    }
}
