package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.7.2, docs/CANVAS_ROUND_PLAN.md 1 and 2 (user 12-21 "가상의 선" / "선을 여러개 두는 발상은", card 12-22 00:02 KST
 * "12% 안에서 가장 먼 선"; card 00:40 KST "가: 플래토 폭에 맞춤"). The lines are the plan's mock rig's (cd_boxes.txt): the
 * bar phone 411 × 891 and the 폴드 울트라 cover screen 391 × 960, plateau face off, the 재생 중 strip on.
 */
class CanvasLinesTest {
    private val phone = Box(0f, 0f, 411f, 891f)
    private val phoneLines = listOf(444.8f, 549f, 626.8f, 691f, 784f)
    private val cover = Box(0f, 0f, 391f, 960f)
    private val coverLines = listOf(513.8f, 618f, 695.8f, 760f, 853f)

    private fun cut(p: CanvasFit.Placed) = (p.file.w - p.pic.w) / 2f / p.file.w

    @Test fun eachClipOnTheFurthestLineWithinTwelvePercent() {
        // (the plan's table, the "12% 안에서 가장 먼 선" column)
        fun check(name: String, col: Box, lines: List<Float>, w: Int, h: Int, line: Float, side: Float) {
            val p = CanvasFit.toLines(col, w, h, lines)!!
            assertEquals("$name foot on the line", line, p.pic.b, 0.01f)
            assertEquals("$name foot of the file too", line, p.file.b, 0.01f)
            assertEquals("$name from the top", col.t, p.file.t, 0.01f)
            assertEquals("$name as wide as the column", col.w, p.pic.w, 0.01f)
            assertEquals("$name centred", col.cx, p.file.cx, 0.01f)
            assertEquals("$name shape kept", w.toFloat() / h, p.file.w / p.file.h, 0.001f)
            assertEquals("$name cut a side", side, cut(p), 0.002f)
            assertTrue("$name never more than 12 % a side", cut(p) <= CanvasFit.LINE_CUT + 0.0005f)
            assertEquals("$name soft foot at the line", CanvasFit.LINE_FOOT, p.foot, 0.01f)
        }
        check("bar phone 9:16 (under the buttons)", phone, phoneLines, 720, 1280, 784f, 0.034f)
        check("bar phone 3:4 (under the quality row)", phone, phoneLines, 720, 960, 691f, 0.103f)
        check("bar phone 1:1 (above the lyrics)", phone, phoneLines, 720, 720, 444.8f, 0.038f)
        check("폴드 울트라 cover 9:16 (under the buttons)", cover, coverLines, 720, 1280, 853f, 0.093f)
        check("폴드 울트라 cover 3:4 (the plateau's top)", cover, coverLines, 720, 960, 618f, 0.078f)
        check("폴드 울트라 cover 1:1 (above the lyrics)", cover, coverLines, 720, 720, 513.8f, 0.119f)
    }

    @Test fun aClipOnlyGrowsAndNoLineMeansTheRuleBefore() {
        // (a clip longer than the last line: none fits, the rule before)
        assertNull(CanvasFit.toLines(phone, 400, 1000, phoneLines))
        // (a column wider than the clip's shape (폴드 울트라 main full, 750 × 872): its own foot is past every line)
        assertNull(CanvasFit.toLines(Box(0f, 0f, 750f, 872f), 720, 1280, listOf(500f, 620f, 700f, 760f, 850f)))
        // (no plateau in the column: no lines)
        assertNull(CanvasFit.toLines(phone, 720, 1280, emptyList()))
        // (a line above the clip's own foot is never taken: 9:16 at 411 wide ends at 731, the lines above it are skipped)
        val p = CanvasFit.toLines(phone, 720, 1280, listOf(549f, 626.8f, 691f))
        assertNull("only lines above its foot: none", p)
    }

    @Test fun placeUsesTheLinesForOrdinaryClipsOnly() {
        val plate = Box(8f, 549f, 403f, 769f)
        val rest = ClipPlace.Rest(phone, plate, 1f, lines = phoneLines)
        // (an ordinary clip: on the line)
        assertEquals(784f, ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = false).pic.b, 0.01f)
        // (a banded file, and the user's still photo: as before (no line))
        val before = ClipPlace.place(listOf(ClipPlace.Rest(phone, plate, 1f)), 720, 1280, 140, 140, crops = false)
        assertEquals(before, ClipPlace.place(listOf(rest), 720, 1280, 140, 140, crops = false))
        val still = ClipPlace.place(listOf(ClipPlace.Rest(phone, plate, 1f)), 720, 1280, 0, 0, crops = false, still = true)
        assertEquals(still, ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = false, still = true))
        // (the position setting has no room to move it on a line)
        assertEquals(784f, ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = false, pos = 1f).pic.b, 0.01f)
    }

    /** Between two rests (the lyrics opening) the place moves straight, never past either end. */
    @Test fun aChangeOfFormMovesStraight() {
        val plate = Box(8f, 549f, 403f, 769f)
        val a = ClipPlace.Rest(phone, plate, 1f, lines = phoneLines)
        val b = ClipPlace.Rest(phone, plate, 1f)
        var last = Float.NaN
        for (i in 0..10) {
            val k = i / 10f
            val p = ClipPlace.place(listOf(ClipPlace.Rest(a.col, a.plateau, 1f - k, lines = a.lines), ClipPlace.Rest(b.col, b.plateau, k)), 720, 1280, 0, 0, crops = false)
            if (!last.isNaN()) assertTrue("monotonic at $k", p.pic.b <= last + 0.01f)
            last = p.pic.b
        }
    }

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
