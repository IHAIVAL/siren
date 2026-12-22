package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.7.2, docs/CANVAS_ROUND_PLAN.md 1 and 2 (user 12-21 "가상의 선" / "선을 여러개 두는 발상은", card 12-22 00:02 KST
 * "12% 안에서 가장 먼 선"; 6-2, 12-22 08:28 KST "다시 3:4까진 확장"). The lines are the plan's mock rig's (cd_boxes.txt): the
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
            assertEquals("$name soft foot at the line", CanvasFit.OPEN_SOFT * col.w, p.foot, 0.01f)
        }
        check("bar phone 9:16 (under the buttons)", phone, phoneLines, 720, 1280, 784f, 0.034f)
        check("bar phone 3:4 (under the quality row)", phone, phoneLines, 720, 960, 691f, 0.103f)
        check("bar phone 1:1 (above the lyrics)", phone, phoneLines, 720, 720, 444.8f, 0.038f)
        check("폴드 울트라 cover 9:16 (under the buttons)", cover, coverLines, 720, 1280, 853f, 0.093f)
        check("폴드 울트라 cover 3:4 (the plateau's top)", cover, coverLines, 720, 960, 618f, 0.078f)
        check("폴드 울트라 cover 1:1 (above the lyrics)", cover, coverLines, 720, 720, 513.8f, 0.119f)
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
        val paneLines = listOf(442.8f, 547f, 618.8f, 680.5f, 765f)
        val p = CanvasFit.toLines(pane, 1080, 2340, paneLines)!!
        assertEquals("on the last line", 765f, p.pic.b, 0.01f)
        assertEquals("the pane's width, nothing off the sides", pane.w, p.pic.w, 0.01f)
        assertEquals(pane.w, p.file.w, 0.01f)
        assertEquals("the file from the top", 0f, p.file.t, 0.01f)
        assertEquals("in its own shape", 808.2f, p.file.b, 0.1f)
        assertTrue("its foot is cut", p.cropped)
        assertEquals("a wide soft foot", CanvasFit.OPEN_SOFT * pane.w, p.foot, 0.01f)
        // (the cover screen: the same clip still grows to the line under the buttons, as in 3.7.2)
        assertEquals(853f, CanvasFit.toLines(cover, 1080, 2340, coverLines)!!.pic.b, 0.01f)
        // (a foot at or past the column's own shows no edge: the rule before)
        assertNull(CanvasFit.toLines(Box(0f, 0f, 466f, 704f), 720, 1280, listOf(300f, 380f, 450f, 520f, 610f)))
        assertNull(CanvasFit.toLines(Box(0f, 0f, 373f, 808f), 1080, 2340, paneLines))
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
        // (3.7.3: a 9:19.5 clip from the 폴드 울트라 split pane, cut at its last line, to the full window: one way only)
        val pane = ClipPlace.Rest(Box(0f, 0f, 373f, 872f), Box(8f, 547f, 365f, 750f), 1f, split = true, lines = listOf(442.8f, 547f, 618.8f, 680.5f, 765f))
        val full = ClipPlace.Rest(Box(0f, 0f, 750f, 872f), Box(103f, 569f, 647f, 762f), 1f, lines = listOf(501.8f, 569f, 642.4f, 689.7f, 768f))
        var foot = Float.NaN; var wide = Float.NaN
        for (i in 0..10) {
            val k = i / 10f
            val p = ClipPlace.place(listOf(ClipPlace.Rest(pane.col, pane.plateau, 1f - k, split = true, lines = pane.lines),
                ClipPlace.Rest(full.col, full.plateau, k, lines = full.lines)), 1080, 2340, 0, 0, crops = true, plateWide = true)
            if (i == 0) assertEquals("cut at the pane's last line", 765f, p.pic.b, 0.01f)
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
        assertEquals(before, ClipPlace.place(listOf(rest), 720, 1280, 0, 0, crops = true, plateWide = true))
        assertEquals(now, ClipPlace.place(listOf(ClipPlace.Rest(stage, plate, 1f)), 720, 1280, 0, 0, crops = true, plateWide = true))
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
        assertEquals("from the top", 0f, full.pic.t, 0.01f)
        assertEquals("in its own shape", 750f * 1317f / 1080f, full.pic.h, 0.1f)
        assertEquals("a twentieth of its foot off the screen", 0.047f, (full.pic.b - 872f) / full.pic.h, 0.002f)
        val s = 750f / 1080f
        assertEquals("the top band outside", -511f * s, full.file.t, 0.01f)
        assertEquals("the foot's too", full.pic.b + 512f * s, full.file.b, 0.01f)
        // (the split pane: as wide as the pane at least, its foot on the plateau's top, 2.5.0)
        val (sl, split) = at(0f, 0f, 1080, 2340, 511, 512)
        val col = (sl.clipStage ?: sl.stage)?.w ?: sl.content.w
        assertTrue("no gap at the split pane's sides: ${split.pic.w} of $col", split.pic.w >= col - 0.5f)
        // (3.9.1, user 12-22 22:29 KST "접었을땬 상단 블러 둘어가는데 스플릿에선 없네": the size it had, as tall as the space over
        // the line, its fade's middle on the line, the room over it half that fade)
        val line = sl.plateau.t - sl.content.t; val half = col * 0.06f
        assertEquals("its height as before", line, split.pic.h, 0.01f)
        assertEquals("its shape", line * 1080f / 1317f, split.file.w, 0.1f)
        assertEquals("seen to end on the line", line, split.pic.b - half, 0.01f)
        assertEquals("the room at the top", half, split.pic.t, 0.01f)
        assertEquals("the top's fade as the foot's", split.foot, split.top, 0.01f)
        // (the lyrics open: as wide as its column)
        val (ll, two) = at(1f, 1f, 1080, 2340, 511, 512)
        assertEquals("the column's width", ll.clipStage!!.w, two.pic.w, 0.5f)
        // (3.8.2: down to the line above the title, 10.2 % off each side)
        // (3.9.1: seen to end on it, as in the split pane)
        assertEquals("under its own blur", two.foot / 2f, two.pic.t, 0.01f)
        assertEquals("the line above the title", ll.plateau.t - ll.content.t, two.pic.b - two.foot / 2f, 0.01f)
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
                val before = CanvasFit.placed(r.col, 1080, 2340, 511, 512, true, r.plateau, 0f, if (r.split) CanvasFit.splitZoom(kind) else 0f, r.inColumn, plateWide = CanvasFit.plateFloor(kind) && !r.split)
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
                assertEquals("its fade's middle on the line above the title", line, p.pic.b - fade / 2f, 0.01f)
                assertEquals("the foot's fade", fade, p.foot, 0.01f)
                assertEquals("the top's as wide", fade, p.top, 0.01f)
                assertTrue("the status bar over the glow and the fade: ${p.pic.t}", p.pic.t in 20f..36f && p.pic.t + p.top >= 44f)
                assertTrue("the fade out at the title's ink", p.pic.b <= line + 25f)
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
            assertTrue("$w × $h: ${p.pic.b} of ${l.plateau.t}", (p.pic.t == 0f || kotlin.math.abs(p.pic.t - w * 0.06f) < 8.01f) && p.pic.b >= l.plateau.t - l.content.t - 0.01f && p.pic.w == w)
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
            assertTrue("the cover's column: $col", col.l == 0f && col.t == 0f && col.b == 475f && kotlin.math.abs(col.w - 375.5f) < 0.1f)
            // (HERO, and a square picture: the whole column)
            for ((c, cut) in listOf(intArrayOf(1080, 2340, 511, 512) to 0.018f, intArrayOf(1080, 1920, 420, 420) to 0.105f)) {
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
                val c = CanvasFit.toLines(r.col, 720, 1280, r.lines)!!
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
