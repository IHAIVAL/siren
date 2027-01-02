package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** N4 (§3.1): the plateau's rows in its three forms and every frame between them. */
class PlateauRowsTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    private val devices = listOf(
        WindowSpec(411f, 891f, bars), WindowSpec(891f, 411f, bars), WindowSpec(369f, 905f, bars), WindowSpec(905f, 369f, bars),
        WindowSpec(707f, 823f, bars), WindowSpec(823f, 707f, bars), WindowSpec(475f, 751f, bars), WindowSpec(751f, 475f, bars),
        WindowSpec(704f, 933f, bars), WindowSpec(933f, 704f, bars), WindowSpec(876f, 1400f, bars), WindowSpec(1400f, 876f, bars),
    )
    private val steps = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
    private val transport = listOf(Part.SHUFFLE, Part.PREV, Part.PLAY, Part.NEXT, Part.REPEAT)

    /** The rows' height is the plateau box's height the layout gives, at every frame of lyrics and sheet, on every device. */
    @Test fun rowsFillThePlateauBoxEverywhere() {
        for (win in devices) for (e in floatArrayOf(0f, 1f)) for (l in steps) for (s in steps) {
            val lay = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = l, sheet = s))
            // (the plateau turns into the raised block only where the queue is a sheet: lay.raise; on two columns the
            // queue opens in the right column and the card moves as for the lyrics; the tablet's panes take the small
            // plateau, b68 item 22)
            val rows = PlateauRows.of(lay.plateau.w, s * lay.raise, lay.form, lay.formTo, lay.formK, fold = lay.plateauFold, compact = lay.plateauCompact)
            assertEquals("$win e=$e l=$l s=$s", lay.plateau.h, rows.height, 0.05f)
        }
    }

    /** Whatever shows (alpha over a half) lies inside the plateau, and the five buttons never overlap, on every width. */
    @Test fun shownPartsStayInsideAndButtonsApart() {
        for (w in floatArrayOf(300f, 344f, 395f, 460f, 560f, 700f)) for (s in steps) {
            val r = PlateauRows.of(w, s)
            val inside = Box(0f, 0f, w, r.height)
            for ((p, it) in r.items) if (it.alpha > 0.5f && p != Part.BAR) assertTrue("$p w=$w s=$s ${it.box}", inside.contains(it.box))
            val boxes = transport.filter { r[it].alpha > 0.5f }.map { r[it].box }
            for (i in 1 until boxes.size) assertTrue("w=$w s=$s", boxes[i - 1].r <= boxes[i].l + 0.01f)
        }
    }

    /**
     * The small plateau (the tablet's lyrics page and panes). 2.9.5, user 12-14 "이 레이아웃을 사이즈에 맞춰서" with the phone's
     * raised block: that block (title, artist with the quality after it, ⏮ ⏯ ⏭ at the right, the bar at its foot) scaled
     * whole by COMPACT_SCALE (544dp over 395), no lyric line over it; no output, no shuffle / repeat, no times. Was 2.9.2: the block at
     * full width with only its title and buttons larger; b68: quality + output on one row over the five buttons.
     */
    @Test fun compactIsTheRaisedBlockScaledUp() {
        val k = PlateauRows.COMPACT_SCALE
        assertEquals("one pane's card over the phone's block", 544f / 395f, k, 0.01f)
        for (w in floatArrayOf(450f, 539f, 544f)) {
            val raised = PlateauRows.of(w / k, 1f)
            val r = PlateauRows.of(w, 0f, compact = 1f)
            assertEquals(PlateauRows.COMPACT_H, r.height, 0.01f)
            assertEquals("the raised block from its face down", (raised.height - raised.face) * k, r.height, 0.01f)
            assertEquals("no lyric line over it: its face at the top", 0f, r.face, 0f)
            for (p in listOf(Part.TITLE, Part.ARTIST, Part.QUALITY_NAME, Part.PREV, Part.PLAY, Part.NEXT, Part.BAR)) assertEquals(p.name, 1f, r[p].alpha, 0f)
            for (p in listOf(Part.DEVICE, Part.SHUFFLE, Part.REPEAT, Part.ELAPSED, Part.REMAIN, Part.QUALITY)) assertEquals(p.name, 0f, r[p].alpha, 0f)
            assertEquals("the quality on the artist's row", r[Part.ARTIST].box, r[Part.QUALITY_NAME].box)
            // (every part where the raised block has it, scaled from the face. 3.6.1: the phone's raised block holds ＋ and ⏯
            // alone, so across the row the small plateau keeps its own places, checked under this loop: ⏮ ⏯ ⏭ 44dp apart
            // at the right, the title's room up to their 3 × 44dp)
            for (p in listOf(Part.TITLE, Part.ARTIST, Part.PREV, Part.PLAY, Part.NEXT, Part.BAR)) {
                val a = raised[p].box; val b = r[p].box
                if (p == Part.TITLE || p == Part.ARTIST || p == Part.BAR) assertEquals("$p left", a.l * k, b.l, 0.01f)
                if (p == Part.BAR) assertEquals("$p right", a.r * k, b.r, 0.01f)
                assertEquals("$p top", (a.t - raised.face) * k, b.t, 0.01f); assertEquals("$p foot", (a.b - raised.face) * k, b.b, 0.01f)
                if (p != Part.TITLE && p != Part.ARTIST) assertEquals("$p width", a.w * k, b.w, 0.01f)
                assertEquals("$p size", raised[p].sp * k, r[p].sp, 0.01f)
            }
            val u = w / k
            assertEquals((u - 38f) * k, r[Part.NEXT].box.cx, 0.01f)
            assertEquals((u - 82f) * k, r[Part.PLAY].box.cx, 0.01f)
            assertEquals((u - 126f) * k, r[Part.PREV].box.cx, 0.01f)
            assertEquals(minOf(u - 16f - 3 * 44f, 16f + (u - 76f)) * k, r[Part.TITLE].box.r, 0.01f)
            assertEquals(r[Part.TITLE].box.r, r[Part.ARTIST].box.r, 0.01f)
            assertEquals("no ＋ on the small plateau", 0f, r[Part.ACTIONS].alpha, 0f)
            assertTrue("the title left of ⏮", r[Part.TITLE].box.r <= r[Part.PREV].box.l + 0.01f)
            assertTrue("the bar under the row", r[Part.BAR].box.cy > r[Part.ARTIST].box.b && r[Part.BAR].box.cy < r.height)
            assertEquals(0f, r.wave, 0f)
        }
        // (the tablet's two-column card: its own small form, the buttons inside, apart)
        val two = PlateauRows.Form(Classic.Form.TWO_COL)
        for (w in floatArrayOf(450f, 544f)) for (c in steps) {
            val t = PlateauRows.of(w, 0f, two, compact = c)
            val inside = Box(0f, 0f, w, t.height)
            for ((p, it) in t.items) if (it.alpha > 0.5f && p != Part.BAR) assertTrue("$p w=$w c=$c ${it.box}", inside.contains(it.box))
            val boxes = transport.filter { t[it].alpha > 0.5f }.map { t[it].box }
            for (i in 1 until boxes.size) assertTrue("w=$w c=$c", boxes[i - 1].r <= boxes[i].l + 0.01f)
        }
    }

    /**
     * The small plateau in the tablet's 1:1:1 (user 12-23 on the Tab S10+ "이거 이전곡 다음곡 빼고 플러스 라님? 제목 너무
     * 큼"): the phone's raised block from its face down, part for part: ＋ and ⏯, the title at the phone's size with the
     * room ⏮ ⏭ took. On the way from one pane nothing leaves the card or covers a button.
     */
    @Test fun narrowIsThePhonesRaisedBlock() {
        val two = PlateauRows.Form(Classic.Form.TWO_COL)
        // (the card in the third column of the tablet at 1244, 1280 and 1400dp)
        for (w in floatArrayOf(398f, 410f, 451f)) for (f in listOf(PlateauRows.Form(), two)) {
            val raised = PlateauRows.of(w, 1f, f)
            val r = PlateauRows.of(w, 0f, f, compact = 1f, narrow = 1f)
            assertEquals(PlateauRows.NARROW_H, r.height, 0.01f)
            assertEquals(raised.height - raised.face, r.height, 0.01f)
            for (p in listOf(Part.TITLE, Part.ARTIST, Part.QUALITY_NAME, Part.PLAY, Part.ACTIONS, Part.BAR)) {
                assertEquals("$p shown", 1f, r[p].alpha, 0f)
                val want = raised[p].box.offset(0f, -raised.face); val got = r[p].box
                for ((x, y) in listOf(want.l to got.l, want.t to got.t, want.r to got.r, want.b to got.b)) assertEquals("$p $want $got", x, y, 0.01f)
                assertEquals("$p size", raised[p].sp, r[p].sp, 0.001f)
            }
            for (p in listOf(Part.PREV, Part.NEXT, Part.SHUFFLE, Part.REPEAT, Part.DEVICE, Part.ELAPSED, Part.REMAIN)) assertEquals("no $p", 0f, r[p].alpha, 0f)
            val one = PlateauRows.of(w, 0f, f, compact = 1f)
            assertEquals("the title at the full card's size", PlateauRows.TITLE_SP * 34f, r[Part.TITLE].sp, 0.01f)
            assertTrue("smaller letters in more room: ${one[Part.TITLE]} → ${r[Part.TITLE]}",
                r[Part.TITLE].sp < one[Part.TITLE].sp * 0.75f && r[Part.TITLE].box.w > one[Part.TITLE].box.w * 1.2f)
            for (n in steps) {
                val m = PlateauRows.of(w, 0f, f, compact = 1f, narrow = n)
                assertEquals(PlateauRows.compactH(n), m.height, 0.01f)
                val inside = Box(-PlateauRows.PLUS_INK_HALF - 8f, 0f, w + 8f, m.height)
                for ((p, it) in m.items) if (it.alpha > 0.5f && p != Part.BAR) assertTrue("$p w=$w n=$n ${it.box}", inside.contains(it.box))
                assertTrue("n=$n", m[Part.TITLE].box.r <= m[Part.PLAY].box.l + 0.01f)
            }
        }
    }

    /**
     * 2.0.0 b68 item 29 (user "플래토 재생 다음 이전 버튼만 조금 더 키우기"): on every form and width ⏯ ⏮ ⏭'s glyphs are
     * 15 % over the old sizes and still inside their touch boxes; shuffle / repeat keep 23dp.
     */
    @Test fun transportGlyphsBiggerAndInsideTheirBoxes() {
        val forms = listOf(PlateauRows.Form(), PlateauRows.Form(cover = true), PlateauRows.Form(Classic.Form.BLEED_SIDE),
            PlateauRows.Form(Classic.Form.TWO_COL), PlateauRows.Form(Classic.Form.V4), PlateauRows.Form(Classic.Form.STAGE, Classic.STAGE_CARD_H))
        for (f in forms) for (w in floatArrayOf(300f, 344f, 395f, 460f, 544f)) for (c in floatArrayOf(0f, 1f)) for (s in floatArrayOf(0f, 1f)) {
            val r = PlateauRows.of(w, s, f, compact = c)
            for (p in listOf(Part.PREV, Part.PLAY, Part.NEXT)) assertTrue("$p $f w=$w c=$c s=$s ${r[p]}", r[p].sp <= r[p].box.w + 0.01f)
            if (s == 0f) assertEquals("$f c=$c", PlateauRows.SIDE_DP, r[Part.SHUFFLE].sp, 0.01f)
        }
        val r = PlateauRows.of(395f, 0f)
        assertTrue(r[Part.PLAY].sp > 48f * 1.1f && r[Part.PREV].sp > 36f * 1.1f)
        assertEquals(21.5f * 1.15f, PlateauRows.FOLD_PLAY_DP, 0.01f)
    }

    /**
     * 3.6.0 (user 12-20 "플러스 버튼 정렬 안맞는거 아니여?"): on every card ＋'s ink ends where the bar ends (±0.5dp); with the
     * strip off the queue button stands left of ＋ without touching it and the title ends before it.
     */
    @Test fun plusInkEndsOnTheBarsRightEnd() {
        for (kind in listOf(Classic.Form.BLEED, Classic.Form.BLEED_SIDE, Classic.Form.STAGE, Classic.Form.TWO_COL, Classic.Form.PHONE_SIDE, Classic.Form.V4))
            for (bare in listOf(false, true)) for (w in floatArrayOf(353f, 395f, 544f)) {
                val r = PlateauRows.of(w, 0f, PlateauRows.Form(kind, bare = bare))
                val plus = r[Part.ACTIONS]
                assertEquals("$kind bare=$bare w=$w", r[Part.BAR].box.r, plus.box.cx + PlateauRows.PLUS_INK_HALF, 0.5f)
                if (bare) {
                    val q = r[Part.QUEUE]
                    assertEquals(1f, q.alpha, 0f)
                    assertTrue("$kind w=$w queue left of ＋", q.box.r <= plus.box.l + 0.01f)
                    assertTrue("$kind w=$w title before the queue", r[Part.TITLE].box.r <= q.box.l + 0.01f)
                } else assertTrue("$kind w=$w title before ＋", r[Part.TITLE].box.r <= plus.box.l + 0.01f)
            }
    }

    /**
     * 3.6.0 (user 12-20 "플래토 끄면 좌우폭 더 넓게"): the face off moves the content line out to 8dp in the card on every
     * card; the bar and the text rows reach it, ＋'s ink still ends on the bar's end and the title before ＋ / the queue
     * button, every button keeps its size, play stays in the middle, shuffle and repeat as far from the edges.
     */
    @Test fun theFaceOffWidensTheContentLine() {
        for (kind in listOf(Classic.Form.BLEED, Classic.Form.BLEED_SIDE, Classic.Form.STAGE, Classic.Form.TWO_COL, Classic.Form.PHONE_SIDE, Classic.Form.V4))
            for (bare in listOf(false, true)) for (w in floatArrayOf(353f, 395f, 544f)) {
                val r0 = PlateauRows.of(w, 0f, PlateauRows.Form(kind, bare = bare))
                val r = PlateauRows.widen(r0, w, 1f)
                val at = "$kind bare=$bare w=$w"
                assertEquals(at, PlateauRows.BARE_SIDE, r[Part.BAR].box.l, 0.01f)
                assertEquals(at, w - PlateauRows.BARE_SIDE, r[Part.BAR].box.r, 0.01f)
                assertEquals(at, PlateauRows.BARE_SIDE, r[Part.TITLE].box.l, 0.01f)
                assertEquals(at, r[Part.BAR].box.r, r[Part.ACTIONS].box.cx + PlateauRows.PLUS_INK_HALF, 0.5f)
                val before = if (bare) r[Part.QUEUE].box.l else r[Part.ACTIONS].box.l
                assertTrue("$at title before ＋", r[Part.TITLE].box.r <= before + 0.01f)
                for (p in listOf(Part.SHUFFLE, Part.PREV, Part.PLAY, Part.NEXT, Part.REPEAT, Part.ACTIONS)) {
                    assertEquals("$at $p keeps its size", r0[p].box.w, r[p].box.w, 0.01f)
                    assertEquals("$at $p keeps its row", r0[p].box.t, r[p].box.t, 0.01f)
                }
                assertEquals(at, w / 2f, r[Part.PLAY].box.cx, 0.01f)
                assertEquals(at, r[Part.SHUFFLE].box.cx, w - r[Part.REPEAT].box.cx, 0.01f)
                assertEquals("$at half way", (r0[Part.BAR].box.l + r[Part.BAR].box.l) / 2f, PlateauRows.widen(r0, w, 0.5f)[Part.BAR].box.l, 0.01f)
            }
    }

    /** The full plateau (old card, ClassicTest checks its values): title rows with ＋ beside them, wave on, times row, device hidden. */
    @Test fun fullPlateau() {
        val r = PlateauRows.of(395f, 0f)
        assertEquals(PlateauRows.FULL_H, r.height, 0f)
        assertEquals(1f, r.wave, 0f)
        assertTrue(r[Part.TITLE].box.r <= r[Part.ACTIONS].box.l)
        assertEquals(r[Part.ACTIONS].box.w, r[Part.ACTIONS].box.h, 0.01f)   // ＋ alone
        assertEquals(r[Part.TITLE].box.cy + 0f, r[Part.ACTIONS].box.cy, 0.5f)
        assertEquals(0f, r[Part.DEVICE].alpha, 0f)
        // shuffle and repeat the same distance from the edges, play in the middle
        assertEquals(r[Part.SHUFFLE].box.l, 395f - r[Part.REPEAT].box.r, 0.01f)
        assertEquals(395f / 2, r[Part.PLAY].box.cx, 0.01f)
        // (old IconView.sizeDp: ⏯ 48, ⏮ ⏭ 36, shuffle / repeat 23, ＋ 24, whatever their boxes)
        assertEquals(48f * 1.15f, r[Part.PLAY].sp, 0.01f); assertEquals(36f * 1.15f, r[Part.PREV].sp, 0.01f); assertEquals(23f, r[Part.SHUFFLE].sp, 0f); assertEquals(24f, r[Part.ACTIONS].sp, 0f)
    }

    /**
     * Beside the pages (old measureBleed / layoutBleed, the same clamps as the phone): on a wide pane ⏮ ⏭ keep 72dp, on
     * 폴드 울트라's unfolded upright pane (351.6dp) they come in to 48dp; ⏯'s box clears the times row (72dp), its glyph
     * keeps 48dp (Ally QA 12-06: Next had 72dp ⏮ ⏭ there, the old app 48).
     */
    @Test fun besideThePagesTheTransportComesIn() {
        val side = PlateauRows.Form(Classic.Form.BLEED_SIDE)
        val wide = PlateauRows.of(409.5f - 16f, 0f, side)
        assertEquals(72f, wide[Part.PREV].box.w, 0.01f); assertEquals(72f, wide[Part.PLAY].box.w, 0.01f)
        val narrow = PlateauRows.of(351.6f - 16f, 0f, side)
        assertEquals(48f, narrow[Part.PREV].box.w, 0.01f); assertEquals(48f, narrow[Part.NEXT].box.w, 0.01f)
        assertEquals(72f, narrow[Part.PLAY].box.w, 0.01f)
        assertEquals(48f * 1.15f, narrow[Part.PLAY].sp, 0.01f); assertEquals(36f * 1.15f, narrow[Part.PREV].sp, 0.01f)
        // (8dp at least beside ⏯ and beside shuffle / repeat)
        assertTrue(narrow[Part.PREV].box.r <= narrow[Part.PLAY].box.l - 8f)
        assertTrue(narrow[Part.PREV].box.l >= narrow[Part.SHUFFLE].box.r + 8f - 0.01f)
    }

    /** The raised block = the old phone's (user 12-05 screenshot) on the plateau's background. */
    @Test fun raisedBlock() {
        val r = PlateauRows.of(395f, 1f)
        assertEquals(PlateauRows.MINI_H, r.height, 0f)
        // (old layoutMini, under the status bar: the pill ends at 50dp, the row's middle at 82, the bar's line 38 under
        // it, the times 14 under the line, the sheet's head at 156; Ally QA 12-06 found the block 8.5dp too low)
        val top = PlateauRows.MINI_TOP
        // (b42, user "가사랑 플래토 너무 붙어있음. 가사 배경 삭제": the line, with no capsule of its own, ends 12dp over the
        // card's background, which starts at 53dp; 0.20.0 has its capsule end 3dp over it, at 50)
        assertEquals(53f - PlateauRows.MINI_LINE_GAP, top + PlateauRows.MINI_LYRIC, 0.01f)
        assertEquals(12f, PlateauRows.MINI_LINE_GAP, 0f)
        assertEquals(82f, top + r[Part.PLAY].box.cy, 0.01f)
        // (b83 item 1, user 12-12 "시간 없애고": no times row; the bar's line 130dp down the block, 14 over its foot)
        assertEquals(PlateauRows.MINI_LINE, r[Part.BAR].box.cy, 0.01f)
        assertEquals(14f, r.height - r[Part.BAR].box.cy, 0.01f)
        assertTrue(top + r.height <= PlateauRows.SHEET_TOP)
        // (3.6.1, user 12-20 "올린 플레이어에서 플러스, 재생 버튼만 나오게": ＋ and ⏯ alone; ＋'s ink ends on the bar's right
        // end, ⏯ one transport step (44dp) left of ＋, the title's room ending 8dp before ⏯. Was: the title's room up to
        // ⏮ ⏯ ⏭'s 3 × 44dp, `395 + 16 − 156` and `704 − 16 − 16 − 3 × 44`)
        val plus = r[Part.ACTIONS].box
        assertEquals(r[Part.BAR].box.r, plus.cx + PlateauRows.PLUS_INK_HALF, 0.01f)
        assertEquals(r[Part.PLAY].box.cy, plus.cy, 0.01f)
        assertEquals(plus.cx - 44f, r[Part.PLAY].box.cx, 0.01f)
        assertEquals(r[Part.PLAY].box.l - 8f, r[Part.TITLE].box.r, 0.01f)
        assertEquals(395f - 16f - 7.5f - 44f - 68f * 0.62f / 2 - 8f, r[Part.TITLE].box.r, 0.01f)
        // (the title at its full size, its room up to ⏯ on a wide window too)
        assertEquals(688f - 16f - 7.5f - 44f - 68f * 0.62f / 2 - 8f, PlateauRows.of(688f, 1f)[Part.TITLE].box.r, 0.01f)
        assertEquals(34f, r[Part.TITLE].box.h, 0.01f)
        assertEquals(1f, PlateauRows.MINI_TITLE_SCALE, 0f)
        // (⏯ comes to 68dp × 0.62, ⏮ ⏭ shrink by the same share of their own 72dp: old transportScale)
        assertEquals(68f * 0.62f, r[Part.PLAY].box.w, 0.01f)
        assertEquals(72f * 68f * 0.62f / 88f, r[Part.PREV].box.w, 0.01f)
        // (the glyphs shrink with their buttons: 48 and 36dp by 68 × 0.62 / 88)
        assertEquals(48f * 1.15f * 68f * 0.62f / 88f, r[Part.PLAY].sp, 0.01f)
        assertEquals(36f * 1.15f * 68f * 0.62f / 88f, r[Part.PREV].sp, 0.01f)
        // (3.6.1: ＋ shown, ⏮ ⏭ hidden; were ⏮ ⏯ ⏭ shown and ＋ hidden)
        for (p in listOf(Part.TITLE, Part.ARTIST, Part.BAR, Part.QUALITY_NAME, Part.ACTIONS, Part.PLAY))
            assertEquals(p.name, 1f, r[p].alpha, 0f)
        for (p in listOf(Part.SHUFFLE, Part.REPEAT, Part.PREV, Part.NEXT, Part.DEVICE, Part.ELAPSED, Part.REMAIN, Part.QUALITY)) assertEquals(p.name, 0f, r[p].alpha, 0f)
        // (the quality on the artist's row, after the name: Plateau places it from the name's end; the full card has it on
        // its own row and none after the name)
        assertEquals(r[Part.ARTIST].box, r[Part.QUALITY_NAME].box)
        val full = PlateauRows.of(395f, 0f)
        assertEquals(1f, full[Part.QUALITY].alpha, 0f)
        assertEquals(0f, full[Part.QUALITY_NAME].alpha, 0f)
        // top to bottom: lyric line, title row with the small transport at its right, artist + quality, bar
        assertTrue(PlateauRows.MINI_LYRIC <= r[Part.TITLE].box.t)
        assertEquals(r[Part.TITLE].box.t, r[Part.PLAY].box.cy - (34f + 21f) / 2, 0.01f)
        assertTrue(r[Part.TITLE].box.r <= r[Part.PLAY].box.l)
        assertTrue(r[Part.ARTIST].box.b <= r[Part.BAR].box.cy)
        assertTrue(r[Part.BAR].box.cy < r[Part.ELAPSED].box.t)
        assertEquals(r[Part.ARTIST].box.cy, r[Part.QUALITY_NAME].box.cy, 0.01f)
        assertTrue(r[Part.PLAY].box.r <= plus.l + 12f && plus.r <= 395f + 16f)
        // (⏮ ⏭ fade where they stood beside ⏯, their glyphs kept at their size)
        assertEquals(r[Part.PLAY].box.cx - 44f, r[Part.PREV].box.cx, 0.01f)
        assertEquals(r[Part.PLAY].box.cx + 44f, r[Part.NEXT].box.cx, 0.01f)
    }

    /**
     * 3.6.0 (user 12-20 "올릴때 음질표시 좀 튀는거"): raising the block, the quality on its own row fades out where it is and
     * the one after the artist's name fades in on that row; the shown one never crosses the artist's row, never both at
     * once, and no step of 0.05 makes a visible one jump.
     */
    @Test fun qualityNeverCrossesTheArtistWhileRaising() {
        val forms = listOf(PlateauRows.Form(), PlateauRows.Form(Classic.Form.TWO_COL), PlateauRows.Form(Classic.Form.BLEED, cover = true),
            PlateauRows.Form(Classic.Form.STAGE, h = 214f))
        for (f in forms) for (w in floatArrayOf(353f, 395f, 544f)) {
            var last: PlateauRows.Rows? = null
            for (i in 0..20) {
                val k = i / 20f
                val r = PlateauRows.of(w, k, f)
                val q = r[Part.QUALITY]; val qn = r[Part.QUALITY_NAME]; val a = r[Part.ARTIST]
                assertFalse("$f w=$w k=$k: both shown", q.alpha > 0.01f && qn.alpha > 0.01f)
                if (q.alpha > 0.01f) assertTrue("$f w=$w k=$k: the row's quality over the artist", q.box.t >= a.box.b - 0.01f || q.box.b <= a.box.t + 0.01f)
                if (qn.alpha > 0.01f) assertEquals("$f w=$w k=$k: after the name, on its row", a.box.cy, qn.box.cy, 0.01f)
                last?.let { p ->
                    for (part in listOf(Part.QUALITY, Part.QUALITY_NAME)) {
                        val x = p[part]; val y = r[part]
                        if (x.alpha > 0.01f && y.alpha > 0.01f) {
                            assertTrue("$f w=$w k=$k $part moved ${y.box.cy - x.box.cy}", kotlin.math.abs(y.box.cy - x.box.cy) < 6f)
                            assertTrue("$f w=$w k=$k $part alpha", kotlin.math.abs(y.alpha - x.alpha) <= 0.13f)
                        }
                    }
                }
                last = r
            }
        }
    }

    /** Frame by frame: every part moves the same way all through (no back-and-forth), and alpha only rises or falls. */
    @Test fun movementHasNoJumps() {
        for (which in listOf("sheet")) {
            val frames = (0..20).map { i -> PlateauRows.of(395f, i / 20f) }
            for (p in Part.entries) {
                val ys = frames.map { it[p].box.cy }
                val as_ = frames.map { it[p].alpha }
                assertTrue("$which $p y", monotonic(ys))
                assertTrue("$which $p alpha", monotonic(as_))
            }
        }
    }

    /** A short window on its side: the old card loses 30dp between the bar and the buttons, which still fit. */
    @Test fun shortWindowClosesUp() {
        val f = PlateauRows.Form(Classic.Form.PHONE_SIDE, 176f + PlateauRows.PHONE_SIDE_ROOM, 30f)
        val r = PlateauRows.of(395f, 0f, f)
        assertEquals(176f + PlateauRows.PHONE_SIDE_ROOM, r.height, 0f)
        assertTrue(r[Part.PLAY].box.b <= r.height)
        // (old ctrlY − seekY = 46; the bar's drawn line is 3dp under seekY on the wide card, see PlateauRows.WIDE_LINE)
        // (0.0.7 feedback 15: PHONE_SIDE_ROOM more between them than old, so ⏯'s glyph keeps clear of the times row)
        assertEquals(46f + PlateauRows.PHONE_SIDE_ROOM - PlateauRows.WIDE_LINE, r[Part.PLAY].box.cy - r[Part.BAR].box.cy, 0.01f)
        val glyphTop = r[Part.PLAY].box.cy - PlateauRows.PLAY_WIDE_DP / 2f
        // (the glyph's top 6dp into the times row's box until 0.0.7, 2dp under it now)
        assertTrue("⏯ ${glyphTop} under the times ${r[Part.ELAPSED].box.b}", glyphTop - r[Part.ELAPSED].box.b >= 1f)
    }

    private fun monotonic(v: List<Float>): Boolean {
        val d = v.zipWithNext { a, b -> b - a }.filter { abs(it) > 1e-4f }
        return d.all { it > 0 } || d.all { it < 0 }
    }
    /**
     * One card on two columns (b42, user "플래토 좌우 사이즈가 다른데...? 이동하면서 내부 요소 정렬도 바뀜"): under the cover
     * with the lyrics beside it, it is the right column's card, the same width and the same rows, 8dp inside its half.
     * (0.20.0, ref_layout.tsv fold_ultra_inner_side_lyrics: 28.6 … 403.4 under the cover, 20dp narrower than Next's right
     * one, the title and the times 11.8dp in for the right's 24.)
     */
    @Test fun theCardUnderItsCoverIsTheRightColumnsCard() {
        for (win in listOf(WindowSpec(822.9f, 706.7f), WindowSpec(933f, 704f))) {
            val rest = Layout.compute(win, Progress(open = 1f, expand = 1f))
            val open = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = 1f))
            assertEquals("width $win", rest.plateau.w, open.plateau.w, 0.01f)
            // (2.5.0 round Q1: Classic.TWO_COL_M from the edge and from the middle, as at rest; was 8)
            assertEquals("TWO_COL_M inside the left half $win", Classic.TWO_COL_M, open.plateau.l, 0.01f)
            assertEquals("and TWO_COL_M short of the middle $win", win.w / 2f - Classic.TWO_COL_M, open.plateau.r, 0.01f)
            val a = PlateauRows.of(rest.plateau.w, 0f, rest.form)
            val b = PlateauRows.of(open.plateau.w, 0f, open.form)
            fun same(what: String, x: Box, y: Box) = assertTrue("$what $win: $x vs $y", abs(x.l - y.l) < 0.01f && abs(x.t - y.t) < 0.01f && abs(x.r - y.r) < 0.01f && abs(x.b - y.b) < 0.01f)
            for (p in Part.values()) same("$p", a[p].box, b[p].box)
            // (half way there too: nothing inside it moves against the card)
            val mid = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = 0.5f))
            assertEquals("width on the way $win", rest.plateau.w, mid.plateau.w, 0.01f)
            val c = PlateauRows.of(mid.plateau.w, 0f, mid.form, mid.formTo, mid.formK)
            for (p in listOf(Part.TITLE, Part.ELAPSED, Part.REMAIN, Part.PREV, Part.PLAY, Part.NEXT, Part.ACTIONS)) same("$p on the way", a[p].box, c[p].box)
        }
    }
    /**
     * The folded card on a phone on its side is the old music bar (FoldBar.onDraw): title 14sp from 20dp in, ⏯ 21dp with
     * its middle 34dp from the right, the remaining time ending 26dp before that, the artist's line stopping for it.
     */
    @Test fun theFoldedCardIsTheOldMusicBar() {
        val w = 308.2f
        val r = PlateauRows.of(w, 0f, PlateauRows.Form(Classic.Form.PHONE_SIDE, 200f), fold = 1f)
        assertEquals(PlateauRows.FOLD_H, r.height, 0.01f)
        assertEquals(20f, r[Part.TITLE].box.l, 0.01f)
        assertEquals(14f, r[Part.TITLE].sp, 0.01f)
        assertEquals(w - 58f, r[Part.TITLE].box.r, 0.01f)
        assertEquals(12f, r[Part.ARTIST].sp, 0.01f)
        assertEquals(w - 58f - 58f, r[Part.ARTIST].box.r, 0.01f)
        assertEquals(w - 60f, r[Part.REMAIN].box.r, 0.01f)
        assertEquals(w - 34f, r[Part.PLAY].box.cx, 0.01f)
        assertEquals(PlateauRows.FOLD_H / 2f, r[Part.PLAY].box.cy, 0.01f)
        assertEquals(21.5f * 1.15f, r[Part.PLAY].sp, 0.01f)
        assertEquals("no bar's line", 0f, r[Part.BAR].alpha, 0f)
    }

    /** docs/CIDER_MOTION_PLAN.md 6, stage 1: a movement lays its texts at the two ends' sizes only, whatever size it draws. */
    @Test fun aMovementLaysItsTextsAtItsEndsSizesOnly() {
        val texts = listOf(Part.TITLE, Part.ARTIST, Part.ELAPSED, Part.REMAIN, Part.QUALITY, Part.QUALITY_NAME, Part.DEVICE)
        fun ends(at: (Float) -> PlateauRows.Rows) {
            val a = at(0f)
            val b = at(1f)
            for (p in texts) {
                for ((r, name) in listOf(a to "start", b to "end")) {
                    assertEquals("$p at rest at the $name: its own size", 0f, r[p].laid, 0f)
                    assertEquals(1f, r[p].scale, 0f)
                }
                for (i in 1..99) {
                    val x = at(i / 100f)[p]
                    assertEquals("$p at $i %", if (i < 50) a[p].sp else b[p].sp, x.textSp, 0f)
                    assertEquals("$p at $i %: drawn at its size", x.sp, x.textSp * x.scale, 0.001f)
                }
            }
        }
        for (f in listOf(PlateauRows.Form(), PlateauRows.Form(cover = true), PlateauRows.Form(bare = true))) {
            ends { PlateauRows.of(395f, it, f) }
            ends { PlateauRows.of(395f, 0f, f, compact = it) }
            ends { PlateauRows.of(395f, 0f, f, PlateauRows.Form(Classic.Form.TWO_COL, bare = f.bare), k = it) }
        }
        ends { PlateauRows.of(395f, 0f, PlateauRows.Form(Classic.Form.PHONE_SIDE, 200f), fold = it) }
    }

    /**
     * The row at the foot of a tablet, and of an unfolded phone on its side (873 and 933dp windows): nothing on anything else, the cover at the left end as high as the row, the names, the five buttons on the middle of their two lines, the bar under it all from the names' first letter to ⋮, the times over its end, the
     * volume under the buttons at the right; where room is short the output's name is.
     */
    @Test fun theOneRowHasRoomForAll() {
        for (window in listOf(873f, 933f, 1200f, 1244f, 1280f, 1400f)) for (name in listOf(0f, 40f, 110f, 400f)) {
            val w = window - 12f
            val r = PlateauRows.of(w, 0f, PlateauRows.Form(Classic.Form.LINE, PlateauRows.LINE_H, name = name))
            val what = "$window, name $name"
            fun b(p: Part) = r[p].box
            val keys = listOf(Part.SHUFFLE, Part.PREV, Part.PLAY, Part.NEXT, Part.REPEAT); val own = listOf(Part.ACTIONS, Part.MORE, Part.WORDS, Part.QUEUE, Part.DEVICE)
            for (row in listOf(listOf(Part.COVER, Part.TITLE) + keys + own, listOf(Part.COVER, Part.BAR, Part.VOLUME), listOf(Part.COVER, Part.ARTIST) + keys + listOf(Part.REMAIN, Part.QUALITY)))
                for ((x, y) in row.zipWithNext()) assertTrue("$what: $x ${b(x)} then $y ${b(y)}", b(x).r <= b(y).l + 0.01f)
            for (p in Part.entries.filter { r[it].alpha > 0f }) b(p).let { assertTrue("$what: $p $it", it.l >= 0f && it.r <= w && it.t >= 0f && it.b <= PlateauRows.LINE_H) }
            for (p in keys + own) assertTrue("$what: a finger on $p ${b(p)}", b(p).w >= 47.99f && b(p).h >= 47.99f)
            for (p in own + keys) assertTrue("$what: $p ${b(p)} over the bars ${b(Part.BAR)}", b(p).b <= b(Part.BAR).t + 0.01f)
            assertTrue("$what: the song's own buttons stand apart", b(Part.WORDS).l - b(Part.MORE).r >= 8f - 0.01f)
            // (user 2027-01-02 "정렬 맞추고 ㅇㅇ": the five on the middle of the title and the artist; the cover at the row's very left, which is as far in from the window's edge as it is from the row's top)
            for (p in keys) assertEquals("$what: $p", (b(Part.TITLE).cy + b(Part.ARTIST).cy) / 2f, b(p).cy, 0.01f)
            assertEquals("$what: the cover's place", 0f, b(Part.COVER).l, 0f); assertEquals("$what: as far from every side", com.oneuibook.siren.next.ui.PlayBar.SIDE, b(Part.COVER).t, 0.01f)
            // (user 12-29 "얄범 이미지를 위아래 최대로 채우고 싶은데")
            assertTrue("$what: the cover ${b(Part.COVER)}", b(Part.COVER).t in 2f..6f && PlateauRows.LINE_H - b(Part.COVER).b == b(Part.COVER).t && b(Part.COVER).w == b(Part.COVER).h)
            // (user 12-29 13:09 "음질표기와 재생소스 표기를 음량 위로 옮기고 제목 크기 키우면?": three levels, the same at the right)
            assertTrue("$what: the names one under the other", listOf(Part.TITLE, Part.ARTIST, Part.BAR).map { b(it).cy }.zipWithNext { x, y -> y - x }.min() >= 22f)
            for ((x, y) in listOf(Part.TITLE to Part.DEVICE, Part.ARTIST to Part.QUALITY, Part.REMAIN to Part.QUALITY, Part.BAR to Part.VOLUME)) assertEquals("$what: $x and $y", b(y).cy, b(x).cy, 1.5f)
            assertTrue("$what: a bigger title", r[Part.TITLE].sp >= 17f && r.wave == 1f)
            assertEquals("$what: they and the bar in the cover's middle", b(Part.COVER).cy, (b(Part.TITLE).cy + b(Part.BAR).cy) / 2f, 5f)
            // (26.1229.5: the artist's line, the times on it, 6dp nearer the title; 12dp until then)
            assertTrue("$what: ＋ and ⋮ by the title, clear of the times", b(Part.REMAIN).t - b(Part.MORE).cy - 11f >= 6f)
            // (user 12-29 "아티스트를 제목 쪽으로": the artist nearer the title than the bar)
            assertTrue("$what: the artist by the title", b(Part.ARTIST).cy - b(Part.TITLE).cy < b(Part.BAR).cy - b(Part.ARTIST).cy)
            assertTrue("$what: the title ${r[Part.TITLE].sp}", r[Part.TITLE].sp >= 22f)
            // (its letters whole in their box, and clear of the artist's)
            assertTrue("$what: the title's box ${b(Part.TITLE)}", b(Part.TITLE).h >= 1.172f * r[Part.TITLE].sp && b(Part.TITLE).b <= b(Part.ARTIST).t + 0.01f)
            assertTrue("$what: the artist", b(Part.ARTIST).l == b(Part.TITLE).l && b(Part.ARTIST).w >= 200f)
            assertTrue("$what: the quality ${b(Part.QUALITY)}", b(Part.QUALITY).r in b(Part.VOLUME).r - 14f..b(Part.VOLUME).r && b(Part.QUALITY).t >= b(Part.DEVICE).cy + PlateauRows.LINE_GLYPH / 2f && b(Part.QUALITY).w >= 140f)
            // (until 12-28 they had 174dp of a 1244dp window)
            assertTrue("$what: the names ${b(Part.TITLE).w}", b(Part.TITLE).w >= if (window >= 1200f) 365f else 220f)
            // (the bar: from the title's first letter to ⋮'s dots, in the middle of its box, the times over its end; about as long as it was between them)
            assertEquals("$what: the bar begins", b(Part.TITLE).l, b(Part.BAR).l, 0.01f)
            assertEquals("$what: the bar ends with the times", b(Part.REMAIN).r, b(Part.BAR).r, 0.01f)
            assertTrue("$what: the bar ${b(Part.BAR).w}", b(Part.BAR).w >= b(Part.TITLE).w + 300f)
            // (an hour's times: the artist gives way, they do not)
            PlateauRows.of(w, 0f, PlateauRows.Form(Classic.Form.LINE, PlateauRows.LINE_H, name = name, times = 120f)).let { h ->
                assertEquals(120f, h[Part.REMAIN].box.w, 0.01f); assertTrue("$what: an hour", h[Part.ARTIST].box.let { it.w > 150f && it.r <= h[Part.REMAIN].box.l }) }
            assertEquals("$what: the bar ends", b(Part.MORE).cx, b(Part.REMAIN).r, 4f)
            // (the volume: under the three at the right, on the bar's line)
            assertEquals("$what: the volume ends", b(Part.DEVICE).r, b(Part.VOLUME).r, 0.01f)
            assertTrue("$what: the volume ${b(Part.VOLUME)}", r[Part.VOLUME].alpha == 1f && b(Part.VOLUME).l >= b(Part.WORDS).l && b(Part.VOLUME).w >= 130f && b(Part.VOLUME).cy == b(Part.BAR).cy)
            val said = b(Part.DEVICE).w - PlateauRows.LINE_TOUCH
            assertTrue("$what: the output's name $said", said <= name + 0.01f && said >= (if (window < 1200f) 0f else minOf(name, PlateauRows.LINE_DEVICE_MAX)) - 0.01f)
            if (window < 900f) assertEquals("$what: the icon alone", 0f, said, 0.01f)
        }
    }
}
