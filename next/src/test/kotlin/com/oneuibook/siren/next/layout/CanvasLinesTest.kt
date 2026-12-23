package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.7.2, docs/CANVAS_ROUND_PLAN.md 1 and 2 (user 12-21 "가상의 선" / "선을 여러개 두는 발상은", card 12-22 00:02 KST
 * "12% 안에서 가장 먼 선"; 6-2, 12-22 08:28 KST "다시 3:4까진 확장"). The lines are the plan's mock rig's (cd_boxes.txt): the
 * bar phone 411 × 891 and the 폴드 울트라 cover screen 391 × 960, plateau face off, the 재생 중 strip on. After 3.13.0 (user
 * 12-23 09:28 KST "모든 선을 그 요소간에 중간위치로 적용하고 9:16 놨을때 넘으면 바로 다음 선까지 확장"): each line half way between its
 * two elements, and a clip on the first one under its own foot, no longer the furthest.
 */
class CanvasLinesTest {
    private val phone = Box(0f, 0f, 411f, 891f)
    private val phoneLines = listOf(444.8f, 581.2f, 662.9f, 726.4f, 804.4f)
    private val cover = Box(0f, 0f, 391f, 960f)
    private val coverLines = listOf(513.8f, 649f, 730.7f, 794.2f, 872.2f)

    private fun cut(p: CanvasFit.Placed) = (p.file.w - p.pic.w) / 2f / p.file.w

    @Test fun eachClipOnTheNextLineUnderItsOwnFoot() {
        fun check(name: String, col: Box, lines: List<Float>, w: Int, h: Int, line: Float, side: Float) {
            val p = CanvasFit.toLines(col, w, h, lines)!!
            assertEquals("$name foot on the line", line, p.pic.b, 0.01f)
            // (a clip a hair longer than its line is cut there by that hair, no more than 2 % of it)
            assertTrue("$name foot of the file too", p.file.b in line - 0.01f..line + CanvasFit.LINE_SLACK * p.file.h + 0.01f)
            assertEquals("$name from the top", col.t, p.file.t, 0.01f)
            assertEquals("$name as wide as the column", col.w, p.pic.w, 0.01f)
            assertEquals("$name centred", col.cx, p.file.cx, 0.01f)
            assertEquals("$name shape kept", w.toFloat() / h, p.file.w / p.file.h, 0.001f)
            assertEquals("$name cut a side", side, cut(p), 0.002f)
            assertTrue("$name never more than 12 % a side", cut(p) <= CanvasFit.LINE_CUT + 0.0005f)
            assertEquals("$name soft foot at the line", CanvasFit.OPEN_SOFT * col.w, p.foot, 0.01f)
        }
        check("폴드 울트라 cover 9:16 (artist | bar)", cover, coverLines, 720, 1280, 730.7f, 0.024f)
        check("폴드 울트라 cover 9:18 (quality | buttons)", cover, coverLines, 1080, 2160, 794.2f, 0.008f)
        check("폴드 울트라 cover 9:19.5 (buttons | strip)", cover, coverLines, 1080, 2340, 872.2f, 0.014f)
        check("폴드 울트라 cover 2:3 (lyrics | title)", cover, coverLines, 720, 1080, 649f, 0.048f)
        check("폴드 울트라 cover 3:4 (above the lyrics, 7.5dp longer)", cover, coverLines, 720, 960, 513.8f, 0f)
        check("폴드 울트라 cover 4:5 (above the lyrics)", cover, coverLines, 720, 900, 513.8f, 0.024f)
        // (user 12-23 09:08 KST "이건 저 아래까지 안내려도 되잖아": it is 4.3dp longer than the line over the buttons, not 5 % a side)
        check("bar phone 9:16 (quality | buttons)", phone, phoneLines, 720, 1280, 726.4f, 0f)
        check("bar phone 3:4 (lyrics | title)", phone, phoneLines, 720, 960, 581.2f, 0.029f)
        check("bar phone 1:1 (above the lyrics)", phone, phoneLines, 720, 720, 444.8f, 0.038f)
        // (past the hair: the line after)
        check("just past it", phone, listOf(662.9f, 715f, 804.4f), 720, 1280, 804.4f, 0.046f)
    }

    @Test fun aClipOnlyGrowsAndNoLineMeansTheRuleBefore() {
        // (a clip longer than its column, 1027 of 891: none fits and no edge shows, the rule before)
        assertNull(CanvasFit.toLines(phone, 400, 1000, phoneLines))
        // (a column wider than the clip's shape (폴드 울트라 main full, 750 × 872): its own foot is past every line)
        assertNull(CanvasFit.toLines(Box(0f, 0f, 750f, 872f), 720, 1280, listOf(500f, 620f, 700f, 760f, 850f)))
        // (no plateau in the column: no lines)
        assertNull(CanvasFit.toLines(phone, 720, 1280, emptyList()))
        // (a line above the clip's own foot is never taken: 9:16 at 411 wide ends at 731, the lines above it are skipped)
        // (3.7.3, 6-3: were they all there is, it is cut at the last of them, at its own width; 3.7.2 let it end at 731)
        val p = CanvasFit.toLines(phone, 720, 1280, listOf(549f, 626.8f, 691f))!!
        assertEquals(691f, p.pic.b, 0.01f)
        assertEquals("never shrunk", phone.w, p.file.w, 0.01f)
    }

    /**
     * 3.7.3, docs/CANVAS_ROUND_PLAN.md 6-3 (user 12-22 08:28 KST "스플릿뷰에서 잘리는데 이상하네", a 1080 × 2340 clip): past
     * the last line but short of the column's foot, the clip is cut at the last line, never half way down the strip.
     */
    @Test fun aClipLongerThanTheLastLineIsCutThere() {
        val pane = Box(0f, 0f, 373f, 872f)
        val paneLines = listOf(443.5f, 574.7f, 653.3f, 714.3f, 786f)
        val p = CanvasFit.toLines(pane, 1080, 2340, paneLines)!!
        assertEquals("on the last line", 786f, p.pic.b, 0.01f)
        assertEquals("the pane's width, nothing off the sides", pane.w, p.pic.w, 0.01f)
        assertEquals(pane.w, p.file.w, 0.01f)
        assertEquals("the file from the top", 0f, p.file.t, 0.01f)
        assertEquals("in its own shape", 808.2f, p.file.b, 0.1f)
        assertTrue("its foot is cut", p.cropped)
        assertEquals("a wide soft foot", CanvasFit.OPEN_SOFT * pane.w, p.foot, 0.01f)
        // (the cover screen: the same clip still grows to the line under the buttons, as in 3.7.2)
        assertEquals(872.2f, CanvasFit.toLines(cover, 1080, 2340, coverLines)!!.pic.b, 0.01f)
        // (a foot at or past the column's own shows no edge: the rule before)
        assertNull(CanvasFit.toLines(Box(0f, 0f, 466f, 704f), 720, 1280, listOf(300f, 380f, 450f, 520f, 610f)))
        assertNull(CanvasFit.toLines(Box(0f, 0f, 373f, 808f), 1080, 2340, paneLines))
    }

    @Test fun placeUsesTheLinesForOrdinaryClipsOnly() {
        val plate = Box(8f, 549f, 403f, 769f)
        val rest = ClipPlace.Rest(phone, plate, 1f, lines = phoneLines)
        // (an ordinary clip: on the line)
        assertEquals(726.4f, ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = false).pic.b, 0.01f)
        // (a banded file, and the user's still photo: as before (no line))
        val before = ClipPlace.place(listOf(ClipPlace.Rest(phone, plate, 1f)), 720, 1280, 140, 140, crops = false)
        assertEquals(before, ClipPlace.place(listOf(rest), 720, 1280, 140, 140, crops = false))
        val still = ClipPlace.place(listOf(ClipPlace.Rest(phone, plate, 1f)), 720, 1280, 0, 0, crops = false, still = true)
        assertEquals(still, ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = false, still = true))
        // (the position setting has no room to move it on a line)
        assertEquals(726.4f, ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = false, pos = 1f).pic.b, 0.01f)
    }

    /** Between two rests (the lyrics opening) the place moves straight, never past either end. */
    @Test fun aChangeOfFormMovesStraight() {
        val plate = Box(8f, 549f, 403f, 769f)
        val a = ClipPlace.Rest(phone, plate, 1f, lines = phoneLines)
        val b = ClipPlace.Rest(phone, plate, 1f)
        var last = Float.NaN
        for (i in 0..10) {
            val k = i / 10f
            val p = ClipPlace.place(listOf(ClipPlace.Rest(a.col, a.plateau, 1f - k, lines = a.lines), ClipPlace.Rest(b.col, b.plateau, k)), 720, 1080, 0, 0, crops = false)
            if (!last.isNaN()) assertTrue("monotonic at $k", p.pic.b <= last + 0.01f)
            last = p.pic.b
        }
        // (3.7.3: a 9:19.5 clip from the 폴드 울트라 split pane, cut at its last line, to the full window: one way only)
        val pane = ClipPlace.Rest(Box(0f, 0f, 373f, 872f), Box(8f, 547f, 365f, 750f), 1f, split = true, lines = listOf(443.5f, 574.7f, 653.3f, 714.3f, 786f))
        val full = ClipPlace.Rest(Box(0f, 0f, 750f, 872f), Box(103f, 569f, 647f, 762f), 1f, lines = listOf(501.8f, 569f, 642.4f, 689.7f, 768f))
        var foot = Float.NaN; var wide = Float.NaN
        for (i in 0..10) {
            val k = i / 10f
            val p = ClipPlace.place(listOf(ClipPlace.Rest(pane.col, pane.plateau, 1f - k, split = true, lines = pane.lines),
                ClipPlace.Rest(full.col, full.plateau, k, lines = full.lines)), 1080, 2340, 0, 0, crops = true, plateWide = true)
            if (i == 0) assertEquals("cut at the pane's last line", 786f, p.pic.b, 0.01f)
            if (!foot.isNaN()) assertTrue("foot down at $k", p.pic.b >= foot - 0.01f)
            if (!wide.isNaN()) assertTrue("wider at $k", p.pic.w >= wide - 0.01f)
            foot = p.pic.b; wide = p.pic.w
        }
    }

    /**
     * 3.7.3, docs/CANVAS_ROUND_PLAN.md 6-2 (user 12-22 08:28 KST "전체화면 너무 좁다. 다시 3:4까진 확장", in place of decision 2's
     * plateau width, 544): on the 폴드 울트라 main full window an ordinary clip is at least 3:4 of the window, from the top.
     */
    @Test fun ultraMainFullIsAtLeastThreeToFour() {
        val stage = Box(0f, 0f, 750f, 872f)
        val plate = Box(103f, 560f, 647f, 790f)
        val before = CanvasFit.placed(stage, 720, 1280, 0, 0, crops = true, plateau = plate)
        assertEquals("before: the sharp part the plateau's, 618 wide", 618f, before.pic.w, 1f)
        val now = CanvasFit.placed(stage, 720, 1280, 0, 0, crops = true, plateau = plate, plateWide = true)
        assertEquals(654f, now.pic.w, 0.01f)
        assertEquals(stage.cx, now.pic.cx, 0.01f)
        assertEquals(stage.t, now.pic.t, 0.01f)
        val off = (now.pic.b - stage.b) / now.pic.h
        assertEquals("a quarter of its foot off the screen", 0.25f, off, 0.01f)
        val long = CanvasFit.placed(stage, 1080, 2340, 0, 0, crops = true, plateau = plate, plateWide = true)
        assertEquals(654f, long.pic.w, 0.01f)
        assertEquals(stage.t, long.pic.t, 0.01f)
        assertEquals("9:19.5", 0.38f, (long.pic.b - stage.b) / long.pic.h, 0.01f)
        val three = CanvasFit.placed(stage, 720, 960, 0, 0, crops = true, plateau = plate, plateWide = true)
        assertEquals("3:4: the thin-sides rule's 690 (F3), as before", 690f, three.pic.w, 0.5f)
        assertEquals("a twentieth of its foot off", 0.05f, (three.pic.b - stage.b) / three.pic.h, 0.01f)
        // (never narrower than the plateau, never wider than the stage)
        assertEquals(544f, CanvasFit.fullWidth(Box(0f, 0f, 750f, 600f), plate), 0.01f)
        assertEquals(600f, CanvasFit.fullWidth(Box(0f, 0f, 600f, 872f), plate), 0.01f)
        // (only on that window's full end: its split end, and the other kinds, as before)
        assertTrue(CanvasFit.plateFloor(WindowKind.FOLD_SPLIT) && CanvasFit.plateFloor(WindowKind.WIDE_SINGLE))
        for (k in listOf(WindowKind.PHONE, WindowKind.SHORT_COVER, WindowKind.UPRIGHT_SINGLE, WindowKind.TABLET_SPLIT, WindowKind.WIDE_SIDE))
            assertTrue(k.name, !CanvasFit.plateFloor(k))
        val rest = ClipPlace.Rest(stage, plate, 1f, split = true)
        // (after 3.13.0: the split pane is the cover screen's player: the width filled, cut alike)
        assertEquals(CanvasFit.tall(stage, 720, 1280), ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = true, plateWide = true))
        // (user's card 12-23 10:54 KST "똑같이 자르기", in place of 12-07's "맨 위부터": that width, its middle in the window's)
        fun full(w: Int, h: Int) = ClipPlace.place(listOf(ClipPlace.Rest(stage, plate, 1f)), w, h, 0, 0, crops = true, plateWide = true)
        for ((c, cut) in listOf((720 to 1280) to 0.125f, (1080 to 2160) to 0.167f, (1080 to 2340) to 0.193f, (720 to 960) to 0.026f)) {
            val p = full(c.first, c.second)
            assertEquals("its width as it was", if (c.second == 960) 690f else 654f, p.pic.w, 0.5f)
            assertEquals("in the middle", stage.cx, p.pic.cx, 0.01f)
            assertEquals("${c.first} × ${c.second} top", cut, -p.pic.t / p.pic.h, 0.001f)
            assertEquals("${c.first} × ${c.second} foot", cut, (p.pic.b - stage.b) / p.pic.h, 0.001f)
        }
        // (the 와이드 폴드 main upright: 678 of its 704dp left strips 13dp wide; it fills it)
        val up = restOf(WindowSpec(704f, 933f, Insets(top = 36f, bottom = 16f), density = 2.625f), com.oneuibook.siren.next.state.Progress(open = 1f, expand = 1f))
        val wide = ClipPlace.place(listOf(up), 720, 1280, 0, 0, crops = true)
        assertEquals(704f, wide.pic.w, 0.01f)
        assertEquals(0.127f, -wide.pic.t / wide.pic.h, 0.001f)
        assertEquals(0.127f, (wide.pic.b - 933f) / wide.pic.h, 0.001f)
    }

    /**
     * 3.8.1 (user 12-22 10:14 KST "hero는 자르고 나면 거의 풀스크린인데 이렇게 나옴", 폴드 울트라 main's full window): HERO, a
     * 1080 × 2340 file round a 1080 × 1317 picture, on the real layouts: its picture fills the full window's width; the
     * split pane, the lyrics' column and a square picture stand as before; ordinary clips are not touched.
     */
    @Test fun aBandedPictureThatNearlyFillsTheWindowDoes() {
        val win = WindowSpec(750f, 872f, Insets(top = 30f, bottom = 16f), density = 2.475f)
        fun lay(p: com.oneuibook.siren.next.state.Progress) = Layout.compute(win, p, face = false)
        fun at(expand: Float, lyrics: Float, w: Int, h: Int, t: Int, b: Int): Pair<PlayerLayout, CanvasFit.Placed> {
            val p = com.oneuibook.siren.next.state.Progress(open = 1f, expand = expand, lyrics = lyrics)
            val l = lay(p); val kind = WindowKind.of(win)
            return l to ClipPlace.place(ClipPlace.restsOf(p, l, kind.split, layout = ::lay), w, h, t, b, CanvasFit.cropsBands(kind),
                zoom = CanvasFit.splitZoom(kind), plateWide = CanvasFit.plateFloor(kind))
        }
        val (_, full) = at(1f, 0f, 1080, 2340, 511, 512)
        assertEquals("the window's width", 750f, full.pic.w, 0.01f)
        assertEquals("in its own shape", 750f * 1317f / 1080f, full.pic.h, 0.1f)
        // (after 3.13.0: a twentieth of it off the screen, half at the top and half at the foot; it was all at the foot)
        assertEquals("the top", 0.0235f, -full.pic.t / full.pic.h, 0.001f)
        assertEquals("the foot", 0.0235f, (full.pic.b - 872f) / full.pic.h, 0.001f)
        val s = 750f / 1080f
        assertEquals("the top band outside", full.pic.t - 511f * s, full.file.t, 0.01f)
        assertEquals("the foot's too", full.pic.b + 512f * s, full.file.b, 0.01f)
        // (the split pane: as wide as the pane at least, its foot on the plateau's top, 2.5.0)
        val (sl, split) = at(0f, 0f, 1080, 2340, 511, 512)
        val col = (sl.clipStage ?: sl.stage)?.w ?: sl.content.w
        assertTrue("no gap at the split pane's sides: ${split.pic.w} of $col", split.pic.w >= col - 0.5f)
        // (3.9.1, user 12-22 22:29 KST "접었을땬 상단 블러 둘어가는데 스플릿에선 없네": the size it had, as tall as the space over
        // the line, its fade's middle on the line, the room over it half that fade. After 3.13.0: that line is half way
        // between the lyrics and the title, 5dp lower; the size as it was)
        val line = sl.plateau.t - sl.content.t; val half = col * 0.06f
        val mid = titleMid(win, com.oneuibook.siren.next.state.Progress(open = 1f))
        assertEquals("its height as before", line, split.pic.h, 0.01f)
        assertEquals("its shape", line * 1080f / 1317f, split.file.w, 0.1f)
        assertEquals("seen to end on the line", mid, split.pic.b - half, 0.01f)
        assertEquals("the room at the top", mid - line + half, split.pic.t, 0.01f)
        assertEquals("the top's fade as the foot's", split.foot, split.top, 0.01f)
        // (the lyrics open: as wide as its column)
        val (ll, two) = at(1f, 1f, 1080, 2340, 511, 512)
        assertEquals("the column's width", ll.clipStage!!.w, two.pic.w, 0.5f)
        // (3.8.2: down to the line above the title, 10.2 % off each side)
        // (3.9.1: seen to end on it, as in the split pane)
        val mid2 = titleMid(win, com.oneuibook.siren.next.state.Progress(open = 1f, expand = 1f, lyrics = 1f))
        assertEquals("under its own blur", mid2 - (ll.plateau.t - ll.content.t) + two.foot / 2f, two.pic.t, 0.01f)
        assertEquals("the line above the title", mid2, two.pic.b - two.foot / 2f, 0.01f)
        assertEquals("its sides", 0.102f, (two.pic.l - two.file.l) / two.file.w, 0.001f)
        // (a square picture: whole above the plateau, the user's card of 12-08)
        val (fl, square) = at(1f, 0f, 1080, 1920, 420, 420)
        assertTrue("above the plateau: ${square.pic}", square.pic.b <= fl.plateau.t - fl.content.t + 0.5f)
        // (from the split to the full window it only grows)
        var last = 0f
        for (i in 0..20) { val w = at(i / 20f, 0f, 1080, 2340, 511, 512).second.pic.w; assertTrue("wider at $i", w >= last - 0.01f); last = w }
        // (an ordinary clip: 3:4 of the window, 3.7.3)
        assertEquals(654f, at(1f, 0f, 720, 1280, 0, 0).second.pic.w, 0.01f)
    }

    /** The other main screens with the same clip: never narrower than before, no wider than the window. */
    @Test fun theOtherMainScreensWithHero() {
        for (win in listOf(WindowSpec(707f, 823f, Insets(top = 30f, bottom = 16f), density = 2.625f), WindowSpec(872f, 750f, Insets(top = 30f, bottom = 16f), density = 2.475f), WindowSpec(704f, 933f, Insets(top = 30f, bottom = 16f), density = 2.625f), WindowSpec(876f, 1400f, Insets(top = 24f, bottom = 24f), density = 2f),
            WindowSpec(933f, 704f, Insets(top = 30f, bottom = 16f), density = 2.625f), WindowSpec(1400f, 876f, Insets(top = 24f, bottom = 24f), density = 2f)))
            for (ex in listOf(0f, 1f)) {
                val p = com.oneuibook.siren.next.state.Progress(open = 1f, expand = ex)
                val lay = { q: com.oneuibook.siren.next.state.Progress -> Layout.compute(win, q, face = false) }
                val kind = WindowKind.of(win); val rests = ClipPlace.restsOf(p, lay(p), kind.split, layout = lay); val r = rests.single()
                val now = ClipPlace.place(rests, 1080, 2340, 511, 512, CanvasFit.cropsBands(kind), zoom = CanvasFit.splitZoom(kind), plateWide = CanvasFit.plateFloor(kind))
                val before = CanvasFit.placed(r.col, 1080, 2340, 511, 512, true, r.plateau, 0f, r.inColumn, plateWide = CanvasFit.plateFloor(kind) && !r.split)
                // (3.9.1: the split pane's picture box ends at the pane's sides, its file past them as wide as it was)
                assertTrue("$kind $ex: ${before.file.w} → ${now.file.w}", now.file.w >= before.file.w - 0.01f)
                assertTrue("$kind $ex fills what it filled", now.pic.w >= minOf(before.pic.w, r.col.w) - 0.01f)
                if (!r.split) assertTrue("$kind $ex inside the column", now.pic.w <= r.col.w + 0.01f)
            }
    }

    /**
     * 3.8.2 (user 12-22 16:41 KST "바형에서도 3:4로 하기보다던 구분선에 제목 위까진 븥여야할듯"): on a bar screen a banded
     * clip's picture fills the space from the screen's top down to the line above the title, its sides cut. 3.8.4 (user
     * 12-22 19:56 KST "영상크기는 딱 좋고 상단바에 블러 넣어서 제목 바로 위까지 맞추자는거였으"): that size, half its foot's fade lower,
     * so it is seen to end on the line; the glow over it, at the status bar, and a fade out of it as wide as the foot's.
     */
    @Test fun aBandedPictureOnABarScreenReachesTheTitle() {
        fun at(win: WindowSpec, face: Boolean, w: Int, h: Int, t: Int, b: Int, lyrics: Float = 0f): Pair<PlayerLayout, CanvasFit.Placed> {
            val lay = { q: com.oneuibook.siren.next.state.Progress -> Layout.compute(win, q, face = face) }
            val p = com.oneuibook.siren.next.state.Progress(open = 1f, lyrics = lyrics); val kind = WindowKind.of(win)
            return lay(p) to ClipPlace.place(ClipPlace.restsOf(p, lay(p), kind.split, face, lay), w, h, t, b, CanvasFit.cropsBands(kind), CanvasFit.POS_COVER,
                CanvasFit.splitZoom(kind), plateWide = CanvasFit.plateFloor(kind), toTitle = CanvasFit.toTitleLine(kind))
        }
        fun side(p: CanvasFit.Placed) = (p.pic.l - p.file.l) / p.file.w
        val cover = WindowSpec(391f, 960f, Insets(top = 36f, bottom = 16f), density = 2.475f)
        for (face in listOf(true, false)) {
            // (HERO, and a square picture)
            for ((c, cut) in listOf(intArrayOf(1080, 2340, 511, 512) to (if (face) 0.137f else 0.114f), intArrayOf(1080, 1920, 420, 420) to (if (face) 0.202f else 0.184f))) {
                val (l, p) = at(cover, face, c[0], c[1], c[2], c[3])
                val fade = 391f * 0.12f; val line = l.plateau.t - l.content.t
                assertEquals("as tall as from the top to the line", line, p.pic.h, 0.01f)
                val mid = titleMid(cover, com.oneuibook.siren.next.state.Progress(open = 1f), face)
                assertEquals("its fade's middle on the line above the title", mid, p.pic.b - fade / 2f, 0.01f)
                assertEquals("the foot's fade", fade, p.foot, 0.01f)
                assertEquals("the top's as wide", fade, p.top, 0.01f)
                assertTrue("the status bar over the glow and the fade: ${p.pic.t}", p.pic.t in 14f..36f && p.pic.t + p.top >= 44f)
                assertTrue("the fade out at the title's ink", p.pic.b <= line + 33f)
                assertEquals("the screen's width", 391f, p.pic.w, 0.01f)
                assertEquals("the sides cut", cut, side(p), 0.001f)
                assertEquals("alike", p.pic.l - p.file.l, p.file.r - p.pic.r, 0.01f)
                val s = p.file.w / c[0]
                assertEquals("its own shape", c[1] * s, p.file.h, 0.1f)
                assertEquals("the top band over it, cut away", p.pic.t - c[2] * s, p.file.t, 0.01f)
                assertEquals("the foot's under it", p.pic.b + c[3] * s, p.file.b, 0.1f)
            }
            // (a 16:9 one: no more than 12 % a side, in the middle of the space)
            val (l, wide) = at(cover, face, 1080, 1920, 656, 656)
            assertEquals(0.12f, side(wide), 0.001f)
            assertEquals((l.plateau.t - l.content.t) / 2f, wide.pic.cy, 0.1f)
            assertEquals("its top's fade as its sides'", wide.soft, wide.top, 0.01f)
            // (an ordinary clip as before)
            val rest = lay9(cover, face)
            assertEquals(CanvasFit.toLines(rest.col, 720, 1280, rest.lines), at(cover, face, 720, 1280, 0, 0).second)
        }
        // (the lyrics opening: it only grows)
        var last = 0f
        for (i in 0..20) { val b = at(cover, false, 1080, 2340, 511, 512, i / 20f).second.pic.b; assertTrue("down at $i", b >= last - 0.01f); last = b }
        // (phones: to the title line at least, the width full, never more cut than on the cover screen)
        for ((w, h) in listOf(360f to 640f, 360f to 780f, 384f to 832f, 411f to 891f, 412f to 915f)) for (face in listOf(true, false)) {
            val (l, p) = at(WindowSpec(w, h, Insets(top = 32f, bottom = 16f), density = 2.8f), face, 1080, 2340, 511, 512)
            assertTrue("$w × $h: ${p.pic.b} of ${l.plateau.t}", (p.pic.t == 0f || kotlin.math.abs(p.pic.t - w * 0.06f) < 16.01f) && p.pic.b >= l.plateau.t - l.content.t - 0.01f && p.pic.w == w)
            // (the room over it is its own blur whole, no lit glow in it: topBlurK)
            if (p.pic.t > 0f) assertTrue("$w × $h room ${p.pic.t} of ${p.top}", p.pic.t <= 0.75f * p.top)
            assertTrue("$w × $h cut ${side(p)}", side(p) in 0f..0.137f)
        }
        // (the 와이드 폴드 cover screen is no bar: the whole file as before)
        val short = WindowSpec(475f, 751f, Insets(top = 36f, bottom = 16f), density = 2.625f)
        val f = at(short, true, 1080, 2340, 511, 512).second
        assertEquals(f.pic, f.file)
    }

    /**
     * The 와이드 폴드 cover screen on its side (user 12-22 "폴드8 커버 가로 어떻게 뜨지 지금?"): a banded clip's picture fills the
     * cover's column, no band in it, and does not move as the lyrics open; other clips and windows as before.
     */
    @Test fun aBandedPictureFillsTheColumnOfTheWideFoldsCoverOnItsSide() {
        val win = WindowSpec(751f, 475f, Insets(top = 24f), density = 2.625f)
        assertEquals(listOf(WindowKind.SHORT_SIDE), WindowKind.entries.filter { CanvasFit.fillsColumn(it) })
        assertEquals(WindowKind.SHORT_SIDE, WindowKind.of(win))
        for (face in listOf(true, false)) {
            val lay = { q: com.oneuibook.siren.next.state.Progress -> Layout.compute(win, q, face = face) }
            fun rests(lyrics: Float) = com.oneuibook.siren.next.state.Progress(open = 1f, lyrics = lyrics).let { ClipPlace.restsOf(it, lay(it), false, face, lay) }
            fun at(lyrics: Float, w: Int, h: Int, t: Int, b: Int, fill: Boolean = true) =
                ClipPlace.place(rests(lyrics), w, h, t, b, CanvasFit.cropsBands(WindowKind.SHORT_SIDE), CanvasFit.POS_COVER, fillColumn = fill)
            fun side(p: CanvasFit.Placed) = (p.pic.l - p.file.l) / p.file.w
            val col = rests(0f).single().col
            assertTrue("the cover's column: $col", col.l == 0f && col.t == 0f && col.b == 475f && col.w in 290f..310f)
            // (HERO, and a square picture: the whole column)
            for ((c, cut) in listOf(intArrayOf(1080, 2340, 511, 512) to 0.114f, intArrayOf(1080, 1920, 420, 420) to 0.184f)) {
                val p = at(0f, c[0], c[1], c[2], c[3])
                for ((want, got) in listOf(col.l to p.pic.l, col.t to p.pic.t, col.r to p.pic.r, col.b to p.pic.b)) assertEquals("the column $col: ${p.pic}", want, got, 0.01f)
                assertEquals("the sides cut", cut, side(p), 0.002f)
                assertEquals("alike", p.pic.l - p.file.l, p.file.r - p.pic.r, 0.01f)
                val s = p.file.w / c[0]
                assertEquals("its own shape", c[1] * s, p.file.h, 0.1f)
                assertEquals("the top band over it", col.t - c[2] * s, p.file.t, 0.01f)
                assertEquals("the foot's under it", col.b + c[3] * s, p.file.b, 0.1f)
                for (i in 1..20) at(i / 20f, c[0], c[1], c[2], c[3]).let { q ->
                    assertEquals("still at $i", p.file.t, q.file.t, 0.01f); assertEquals("still at $i", p.file.b, q.file.b, 0.01f)
                    assertEquals("still at $i", p.pic.r, q.pic.r, 0.01f)
                }
            }
            // (a 16:9 one: no more than 12 % a side, in the column's middle, its top and foot soft)
            val wide = at(0f, 1080, 1920, 656, 656)
            assertEquals(0.12f, side(wide), 0.001f)
            assertEquals(col.cy, wide.pic.cy, 0.1f)
            assertEquals(CanvasFit.OPEN_SOFT * col.w, wide.top, 0.01f)
            assertEquals(wide.top, wide.foot, 0.01f)
            // (one taller than the column: the width, uncut, its middle in the column's)
            val tall = at(0f, 1080, 2340, 60, 60)
            assertEquals(0f, side(tall), 0.0001f)
            assertEquals(col.cy, tall.pic.cy, 0.1f)
            assertTrue("no gap: ${tall.pic}", tall.pic.t < col.t && tall.pic.b > col.b)
            // (a clip with no bands as before, the lyrics open or not)
            for (ly in listOf(0f, 1f)) for ((w, h) in listOf(720 to 1280, 720 to 960, 720 to 720, 1080 to 2340))
                assertEquals("$w × $h", at(ly, w, h, 0, 0, fill = false), at(ly, w, h, 0, 0))
        }
    }

    /** The middle between what stands over the plateau (the lyrics' preview, else its top) and its title's ink. */
    private fun titleMid(win: WindowSpec, p: com.oneuibook.siren.next.state.Progress, face: Boolean = false): Float {
        val l = Layout.compute(win, p, face = face); val t = l.plateau.t - l.content.t
        val title = PlateauRows.of(l.plateau.w, 0f, l.form)[PlateauRows.Part.TITLE]
        val over = if (l.preview.h > 1f && l.preview.b - l.content.t > t - 12f) l.preview.b - l.content.t else if (l.preview.h > 1f) t - 12f else t
        return (minOf(over, t) + t + if (face) 0f else title.box.cy - title.sp * 0.325f) / 2f
    }

    /** After 3.13.0, user 12-23 09:28 KST "모든 선을 그 요소간에 중간위치로": the lines between the title's rows. */
    @Test fun everyLineIsHalfWayBetweenItsTwoElements() {
        for (win in listOf(WindowSpec(391f, 960f, Insets(top = 36f, bottom = 16f), density = 2.475f), WindowSpec(750f, 872f, Insets(top = 36f, bottom = 16f), density = 2.475f),
            WindowSpec(411f, 891f, Insets(top = 32f, bottom = 16f), density = 2.8f), WindowSpec(475f, 751f, Insets(top = 36f, bottom = 16f), density = 2.625f))) {
            val r = restOf(win, com.oneuibook.siren.next.state.Progress(open = 1f))
            val rows = PlateauRows.of(r.plateau.w, 0f, Layout.compute(win, com.oneuibook.siren.next.state.Progress(open = 1f), face = false).form)
            val half = CanvasFit.OPEN_SOFT * r.col.w / 2f
            fun seen(i: Int) = r.lines[i] - half
            fun row(part: PlateauRows.Part, em: Float) = r.plateau.t + rows[part].box.cy + rows[part].sp * em
            assertEquals("five on $win", 5, r.lines.size)
            assertEquals("lyrics | title", titleMid(win, com.oneuibook.siren.next.state.Progress(open = 1f)), seen(1), 0.05f)
            assertEquals("artist | bar", (row(PlateauRows.Part.ARTIST, 9.5f / 16.5f) + r.plateau.t + rows[PlateauRows.Part.BAR].box.cy - 2f) / 2f, seen(2), 0.05f)
            assertEquals("quality | buttons", (row(PlateauRows.Part.QUALITY, 6.9f / 12f) + row(PlateauRows.Part.PLAY, -1f / 3f)) / 2f, seen(3), 0.05f)
            assertTrue("inside their gaps", seen(1) < row(PlateauRows.Part.TITLE, -0.325f) && seen(2) > row(PlateauRows.Part.ARTIST, 9.5f / 16.5f) &&
                seen(2) < r.plateau.t + rows[PlateauRows.Part.BAR].box.cy && seen(3) > row(PlateauRows.Part.QUALITY, 6.9f / 12f) && seen(3) < row(PlateauRows.Part.PLAY, -1f / 3f))
        }
    }

    /**
     * After 3.13.0 (user 12-23 09:51 KST "와이드는 9:16보다 긴건 다 짤리는데 어디부터 자르지?"): on the 와이드 폴드 cover screen a clip
     * taller than the window loses as much of its top as of its foot, as in the Spotify app.
     */
    @Test fun aClipTallerThanAShortScreenIsCutAlikeAtTopAndFoot() {
        val win = WindowSpec(475f, 751f, Insets(top = 36f, bottom = 16f), density = 2.625f)
        val r = restOf(win, com.oneuibook.siren.next.state.Progress(open = 1f)); val kind = WindowKind.of(win)
        assertEquals(WindowKind.SHORT_COVER, kind)
        fun at(w: Int, h: Int) = ClipPlace.place(listOf(r), w, h, 0, 0, crops = false, pos = CanvasFit.POS_COVER, centreTall = CanvasFit.centresTall(kind))
        for ((c, cut) in listOf((720 to 1280) to 0.055f, (1080 to 2160) to 0.105f, (1080 to 2340) to 0.135f)) {
            val p = at(c.first, c.second)
            assertEquals("the window's width", 475f, p.pic.w, 0.01f)
            assertEquals("its shape", c.first.toFloat() / c.second, p.pic.w / p.pic.h, 0.001f)
            assertEquals("top", cut, -p.pic.t / p.pic.h, 0.001f)
            assertEquals("foot", cut, (p.pic.b - 751f) / p.pic.h, 0.001f)
        }
        // (one that is not: from the top, on its line)
        assertEquals(CanvasFit.toLines(r.col, 720, 1080, r.lines), at(720, 1080))
        assertEquals(0f, at(720, 1080).pic.t, 0.01f)
        // (the main screens' full windows as before)
        assertEquals(listOf(WindowKind.PHONE, WindowKind.SHORT_COVER), WindowKind.entries.filter { CanvasFit.centresTall(it) })
    }

    /**
     * After 3.13.0 (user 12-23 09:57 KST "스플릿뷰를 왜 자꾸 어려워하는지 모르겠네. 세로는 커버랑 같잖아?"): the 폴드 울트라 split pane is
     * a phone's player: every clip stands in it as on a cover screen of its size, taller than it or not, bands or not; by
     * the card of 10:54 so it does with the inner screen on its side, and on a tablet.
     */
    @Test fun aSplitPaneIsTheCoverScreen() {
        for (win in listOf(WindowSpec(750f, 872f, Insets(top = 36f, bottom = 16f), density = 2.475f), WindowSpec(872f, 750f, Insets(top = 36f, bottom = 16f), density = 2.475f),
            WindowSpec(933f, 704f, Insets(top = 36f, bottom = 16f), density = 2.625f), WindowSpec(1400f, 876f, Insets(top = 24f, bottom = 24f), density = 2f))) for (lyrics in listOf(0f, 1f)) {
            val r = restOf(win, com.oneuibook.siren.next.state.Progress(open = 1f, lyrics = lyrics))
            val kind = WindowKind.of(win)
            assertTrue(r.split)
            val phone = ClipPlace.Rest(r.col, r.plateau, 1f, lines = r.lines, title = r.title)
            for ((w, h, t, b) in listOf(listOf(720, 1280, 0, 0), listOf(1080, 2160, 0, 0), listOf(1080, 2340, 0, 0), listOf(1080, 2700, 0, 0), listOf(720, 960, 0, 0),
                listOf(720, 720, 0, 0), listOf(1080, 2340, 511, 512), listOf(1080, 1920, 420, 420), listOf(1080, 1920, 656, 656))) {
                val pane = ClipPlace.place(listOf(r), w, h, t, b, CanvasFit.cropsBands(kind), 0f, CanvasFit.splitZoom(kind), plateWide = CanvasFit.plateFloor(kind),
                    toTitle = CanvasFit.toTitleLine(kind), centreTall = CanvasFit.centresTall(kind))
                val cover = ClipPlace.place(listOf(phone), w, h, t, b, CanvasFit.cropsBands(WindowKind.PHONE), 0f, CanvasFit.splitZoom(WindowKind.PHONE),
                    toTitle = CanvasFit.toTitleLine(WindowKind.PHONE), centreTall = CanvasFit.centresTall(WindowKind.PHONE))
                assertEquals("$win: $w × $h ($t) lyrics $lyrics", cover, pane)
            }
        }
        // (on its side a 9:16 clip lost 14.7 % of its foot; now 7.4 % at top and foot each)
        val side = restOf(WindowSpec(933f, 704f, Insets(top = 36f, bottom = 16f), density = 2.625f), com.oneuibook.siren.next.state.Progress(open = 1f))
        val p = ClipPlace.place(listOf(side), 720, 1280, 0, 0, crops = true)
        assertEquals(side.col.w, p.pic.w, 0.01f)
        assertEquals(0.074f, -p.pic.t / p.pic.h, 0.001f)
        assertEquals(0.074f, (p.pic.b - side.col.b) / p.pic.h, 0.001f)
    }

    private fun restOf(win: WindowSpec, p: com.oneuibook.siren.next.state.Progress): ClipPlace.Rest {
        val lay = { q: com.oneuibook.siren.next.state.Progress -> Layout.compute(win, q, face = false) }
        return ClipPlace.restsOf(p, lay(p), WindowKind.of(win).split, layout = lay).single()
    }

    private fun lay9(win: WindowSpec, face: Boolean): ClipPlace.Rest {
        val lay = { q: com.oneuibook.siren.next.state.Progress -> Layout.compute(win, q, face = face) }
        val p = com.oneuibook.siren.next.state.Progress(open = 1f)
        return ClipPlace.restsOf(p, lay(p), false, face, lay).single()
    }

    /** 3.8.2: the windows whose column the picture already fills down to the title keep it uncut beside the lyrics. */
    @Test fun besideTheLyricsOnlyAShortPictureIsWidened() {
        for (win in listOf(WindowSpec(872f, 750f, Insets(top = 36f, bottom = 16f), density = 2.475f), WindowSpec(933f, 704f, Insets(top = 36f, bottom = 16f), density = 2.625f),
            WindowSpec(1400f, 876f, Insets(top = 24f, bottom = 24f), density = 2f))) {
            val lay = { q: com.oneuibook.siren.next.state.Progress -> Layout.compute(win, q, face = false) }
            val p = com.oneuibook.siren.next.state.Progress(open = 1f, expand = 1f, lyrics = 1f); val kind = WindowKind.of(win)
            val r = ClipPlace.restsOf(p, lay(p), kind.split, layout = lay)
            val hero = ClipPlace.place(r, 1080, 2340, 511, 512, true, zoom = CanvasFit.splitZoom(kind), plateWide = CanvasFit.plateFloor(kind))
            assertEquals("uncut on $win", hero.file.w, hero.pic.w, 0.01f)
            // (a 16:9 one: at most 12 % a side)
            val wide = ClipPlace.place(r, 1080, 1920, 656, 656, true, zoom = CanvasFit.splitZoom(kind), plateWide = CanvasFit.plateFloor(kind))
            assertTrue("$win", (wide.pic.l - wide.file.l) / wide.file.w <= 0.1201f && wide.pic.w == r.single().col.w)
        }
    }

    /**
     * 3.8.3 (user 12-22 17:56 KST "분할선 말인데 버튼 아래보단 그 아래요소와의 중앙점이 더 맞지 않나"): a clip on the last line is seen
     * to end (its fade's middle) half way between the buttons' ink and the 재생 중 strip's grabber or cover, never past it.
     */
    @Test fun theLastLineIsHalfWayToWhatIsUnderTheButtons() {
        fun check(name: String, win: WindowSpec, p: com.oneuibook.siren.next.state.Progress, strip: StripShow, volume: Boolean, cut: Float?) {
            val lay = { q: com.oneuibook.siren.next.state.Progress -> Layout.compute(win, q, face = false, volume = volume, stripShow = strip) }
            val l = lay(p); val kind = WindowKind.of(win); val o = l.content
            val r = ClipPlace.restsOf(p, l, kind.split, layout = lay).single()
            val rows = PlateauRows.of(r.plateau.w, 0f, l.form); val play = rows[PlateauRows.Part.PLAY]
            val foot = r.plateau.t + if (volume) rows[PlateauRows.Part.VOLUME].box.cy + 9f else play.box.cy + play.sp / 3f
            val next = l.strip.t - o.t + if (l.stripWide >= 0.5f) (l.strip.h - 40f) / 2f else 7f
            val line = r.lines.max()
            assertTrue("$name: under the buttons ($foot), not past what is next ($next): $line", line > foot && line <= next + 0.01f)
            val seen = line - CanvasFit.OPEN_SOFT * r.col.w / 2f
            assertEquals("$name: seen to end half way", (foot + next) / 2f, seen, if (volume || strip == StripShow.OFF) 5.5f else 0.05f)
            if (cut != null) {
                // (after 3.13.0 a 9:16 clip stops at a line before it: that line alone)
                val c = CanvasFit.toLines(r.col, 720, 1280, listOf(line))!!
                assertEquals("$name: on it", line, c.pic.b, 0.01f)
                assertEquals("$name: a 9:16 clip's sides", cut, (c.pic.l - c.file.l) / c.file.w, 0.001f)
            }
        }
        val cover = WindowSpec(391f, 960f, Insets(top = 36f, bottom = 16f), density = 2.475f)
        val main = WindowSpec(750f, 872f, Insets(top = 36f, bottom = 16f), density = 2.475f)
        val home = com.oneuibook.siren.next.state.Progress(open = 1f)
        // (853 → 872 and 765 → 786: 9.3 → 10.2 % and 6.7 → 7.8 % off each side)
        check("폴드 울트라 cover", cover, home, StripShow.ON, false, 0.102f)
        check("폴드 울트라 split", main, home, StripShow.ON, false, 0.078f)
        check("beside the lyrics", main, home.copy(expand = 1f, lyrics = 1f), StripShow.ON, false, 0.080f)
        check("phone 360", WindowSpec(360f, 780f, Insets(top = 32f, bottom = 16f), density = 3f), home, StripShow.ON, false, 0.036f)
        for (strip in listOf(StripShow.ON, StripShow.OFF)) for (volume in listOf(false, true)) {
            check("cover $strip $volume", cover, home, strip, volume, null)
            check("split $strip $volume", main, home, strip, volume, null)
        }
    }
}
