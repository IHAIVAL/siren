package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * N1 (docs/APP_REWRITE.md §2.2, §3, §6): the layout function on every device the user tests on, upright and on its
 * side, at progress 0 / 0.25 / 0.5 / 0.75 / 1.
 */
class LayoutTest {
    private val bars = Insets(top = 24f, bottom = 24f)

    /** The user's devices at their display size (dp). */
    private val devices = linkedMapOf(
        "phone" to WindowSpec(411f, 891f, bars),
        "phone side" to WindowSpec(891f, 411f, bars),
        "폴드 울트라 cover" to WindowSpec(369f, 905f, bars),
        "폴드 울트라 cover side" to WindowSpec(905f, 369f, bars),
        "폴드 울트라 inner" to WindowSpec(707f, 823f, bars),
        "폴드 울트라 inner side" to WindowSpec(823f, 707f, bars),
        "와이드 폴드 cover" to WindowSpec(475f, 751f, bars),
        "와이드 폴드 cover side" to WindowSpec(751f, 475f, bars),
        "와이드 폴드 inner" to WindowSpec(704f, 933f, bars),
        "와이드 폴드 inner side" to WindowSpec(933f, 704f, bars),
        "Tab S10+" to WindowSpec(876f, 1400f, bars),
        "Tab S10+ side" to WindowSpec(1400f, 876f, bars),
        // the 폴드 울트라 inner at a smaller display size (the user's screenshot 12-05: about 2.2 px/dp): a split
        "폴드 울트라 inner 2.2" to WindowSpec(843f, 982f, bars, density = 2.2f),
        "폴드 울트라 inner 2.2 side" to WindowSpec(982f, 843f, bars, density = 2.2f),
    )

    private val steps = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
    private fun near(a: Float, b: Float, eps: Float = 0.05f) = abs(a - b) <= eps
    /** A window [w] dp wide, as tall as the Tab S10+ on its side. */
    private fun of(w: Float) = WindowSpec(w, 876f, Insets(top = 24f), density = 2f)

    @Test fun eachDeviceGetsItsKind() {
        val want = mapOf(
            "phone" to WindowKind.PHONE, "phone side" to WindowKind.PHONE_SIDE,
            "폴드 울트라 cover" to WindowKind.PHONE, "폴드 울트라 cover side" to WindowKind.PHONE_SIDE,
            // (old ScreenClass.splitPlayer, b25 user "폴드 울트라 스플릿뷰로 열리지도 않고": the 폴드 울트라 inner splits both ways)
            "폴드 울트라 inner" to WindowKind.FOLD_SPLIT, "폴드 울트라 inner side" to WindowKind.FOLD_SPLIT,
            "폴드 울트라 inner 2.2" to WindowKind.FOLD_SPLIT, "폴드 울트라 inner 2.2 side" to WindowKind.FOLD_SPLIT,
            "와이드 폴드 cover" to WindowKind.SHORT_COVER, "와이드 폴드 cover side" to WindowKind.SHORT_SIDE,
            "와이드 폴드 inner" to WindowKind.UPRIGHT_SINGLE, "와이드 폴드 inner side" to WindowKind.FOLD_SPLIT,
            "Tab S10+" to WindowKind.UPRIGHT_SINGLE, "Tab S10+ side" to WindowKind.TABLET_SPLIT,
        )
        for ((name, win) in devices) assertEquals(name, want[name], WindowKind.of(win))
    }

    @Test fun splitShares() {
        val fold = WindowKind.FOLD_SPLIT
        assertEquals("폴드 울트라 5:5, fixed", 0.5f, SplitShare.resolve(fold, of(823f), 0.4f))
        assertEquals("tablet: as wide as its cover can be by default (user 12-27 \"529dp\"; a third, 12-05)", 529f / 1396f, SplitShare.resolve(WindowKind.TABLET_SPLIT, of(1400f), null), 1e-3f)
        assertEquals("tablet: the dragged ratio is kept", 0.55f, SplitShare.resolve(WindowKind.TABLET_SPLIT, of(1400f), 0.55f), 1e-4f)
        val tiny = SplitShare.resolve(WindowKind.TABLET_SPLIT, of(1400f), 0.05f)
        assertTrue("both sides stay a phone's width", (1400f - SplitShare.BAND) * tiny >= SplitShare.SIDE_MIN - 0.01f)
        assertEquals("a narrow tablet split: pages 4 : player 6", 0.6f, SplitShare.resolve(WindowKind.TABLET_SPLIT, of(933f), null), 1e-4f)
    }

    /**
     * b32 (user "핸들은 딱 반까지만"; replaces b19 item 6, where a drag past the smallest player closed it): a drag of the
     * handle to the right only ever shrinks the player to its smallest share, and never moves the split on the 폴드 울트라.
     */
    @Test fun handleDragToTheRightStopsAtTheSplit() {
        val (fold, fe) = SplitShare.drag(WindowKind.FOLD_SPLIT, 823f, 0.5f, 0f, 300f, 411f)
        assertEquals("폴드 울트라 stays 5:5", 0.5f, fold, 1e-4f)
        assertTrue("and nothing to expand (the screen keeps expand at 0): $fe", fe <= 0f)
        val min = SplitShare.resolve(WindowKind.TABLET_SPLIT, of(1400f), 0f)
        val (tab, te) = SplitShare.drag(WindowKind.TABLET_SPLIT, 1400f, 1f / 3f, 0f, 900f, 930f)
        assertEquals("the tablet stops at its smallest share", min, tab, 1e-4f)
        assertEquals("and no expand", 0f, te, 0f)
    }

    /**
     * 0.0.8 b49 feedback 2 (폴드 울트라 inner, split ↔ full with the lyrics open, user "가사 아래에서 나오라고"): the lyrics
     * page keeps one box and one sung line all the way (only its clip moves), and the cover's half comes out from under
     * the lyrics' column, moving left as it shows.
     */
    @Test fun expandingWithLyricsKeepsThemStill() {
        for (name in listOf("폴드 울트라 inner", "폴드 울트라 inner side")) {
            val win = devices.getValue(name)
            val ls = (0..10).map { Layout.compute(win, Progress(open = 1f, expand = it / 10f, lyrics = 1f)) }
            if (!WindowKind.of(win).split) continue
            val v0 = ls[0].lyricsView
            assertTrue("$name: the page has a steady view", v0 != null)
            for ((i, o) in ls.withIndex()) {
                assertEquals("$name e=${i / 10f} view", v0, o.lyricsView)
                assertEquals("$name e=${i / 10f} sung line", v0!!.t + ls[0].lyricsAnchor, o.lyricsView!!.t + o.lyricsAnchor, 0.5f)
                assertTrue("$name e=${i / 10f} shown part inside the view", o.lyrics.t >= v0.t - 0.01f && o.lyrics.b <= v0.b + 0.01f)
            }
            val mid = ls.subList(1, 10)
            assertTrue("$name: the cover moves left as it comes ${mid.map { it.cover.l }}", mid.zipWithNext().all { (a, b) -> b.cover.l <= a.cover.l + 0.01f })
            assertTrue("$name: it starts at the lyrics' column", ls[1].cover.l > ls[10].cover.l + 100f)
        }
    }

    /** Every layout at every step: cover whole and square, mirror one unit with it, plateau clear of the top bar. */
    @Test fun invariantsEverywhere() {
        for ((name, win) in devices) for (l in steps) for (e in steps) {
            val p = Progress(open = 1f, expand = e, lyrics = l)
            val o = Layout.compute(win, p)
            val at = "$name lyrics=$l expand=$e"
            assertTrue("$at cover square ${o.cover}", near(o.cover.w, o.cover.h))
            assertTrue("$at cover inside the window ${o.cover}", win.box.contains(o.cover))
            val sh = Layout.sheetOf(o.cover)
            assertTrue("$at mirror sheet moves with the cover", near(sh.l, o.sheet.l) && near(sh.t, o.sheet.t) && near(sh.r, o.sheet.r) && near(sh.b, o.sheet.b))
            assertTrue("$at plateau inside the window ${o.plateau}", win.box.contains(o.plateau))
            assertTrue("$at plateau clear of the top bar ${o.plateau} (bug 3)", o.plateau.t >= win.insets.top)
            assertTrue("$at plateau above the gesture bar", o.plateau.b <= win.h - win.insets.bottom + 0.01f)
        }
    }

    /**
     * Pending bugs 1 and 3: the preview is shown in every layout, at least two lines, just above the plateau (old
     * nowLineRect: 8–23dp above the card), its text edge the plateau's text edge.
     */
    @Test fun previewEverywhere() {
        for ((name, win) in devices) for (e in floatArrayOf(0f, 1f)) {
            val o = Layout.compute(win, Progress(open = 1f, expand = e))
            val at = "$name expand=$e"
            // (b83 item 1: a phone on its side shows the raised block's one-line pill over the full card instead)
            val side = o.form.kind == Classic.Form.PHONE_SIDE
            assertEquals("$at the pill only on a phone on its side", side, o.previewPill)
            val least = if (side) Layout.PILL_MIN else 22f * 1.3f * 2f
            assertTrue("$at preview at least two lines: ${o.preview}", o.preview.h >= least - 0.01f)
            val gap = o.plateau.t - o.preview.b
            assertTrue("$at preview just above the plateau ($gap)", gap in 3.9f..23.1f)
            val text = PlateauRows.of(o.plateau.w, 0f, o.form)[PlateauRows.Part.TITLE].box.l + o.plateau.l
            assertTrue("$at preview's edge = the plateau's text edge (bug 1) ${o.preview} $text", near(o.preview.l, text, 0.5f))
            assertTrue("$at preview inside the window", win.box.contains(o.preview))
        }
    }

    /**
     * User 12-28 "가사 미리보기 시작점을 제목이랑 같은 열로" (폴드 울트라, folded and open, the plateau's face off as it is at first):
     * the rows reach further out then ([PlateauRows.widen]) and the preview stayed 8 to 16dp in from the title. It starts where the
     * title does and ends where the bar does, face on or off, on the way between the split and the full window, and up with the sheet.
     */
    @Test fun thePreviewStartsWhereTheTitleDoesWithTheFaceOffToo() {
        var seen = 0
        for ((name, win) in devices) for (strip in listOf(StripShow.ON, StripShow.OFF)) for (e in floatArrayOf(0f, 0.5f, 1f)) for (sheet in floatArrayOf(0f, 0.5f, 1f)) {
            val o = Layout.compute(win, Progress(open = 1f, expand = e, sheet = sheet), stripShow = strip, face = false)
            // (beside a queue in a column of its own the preview goes away in its place)
            if (o.preview.h <= 1f || sheet > 0f && o.sheetTravel <= 1f) continue
            if (e == 0.5f && (!o.kind.split || sheet > 0f)) continue
            seen++
            val rows = com.oneuibook.siren.next.ui.PlateauAt(o.plateau, sheet, o.form, o.formTo, o.formK, o.plateauFold, o.plateauCompact, o.plateauNarrow).rows(bare = true)
            val title = rows[PlateauRows.Part.TITLE].box.l + o.plateau.l
            val at = "$name expand=$e sheet=$sheet $strip: ${o.preview} in ${o.plateau}"
            assertEquals("$at the title's edge", title, o.preview.l, 0.5f)
            if (sheet == 0f) assertEquals("$at the bar's end", rows[PlateauRows.Part.BAR].box.r + o.plateau.l, o.preview.r, 0.5f)
            assertTrue("$at in its pane", o.preview.l >= o.pane.l + PlateauRows.BARE_SIDE && o.preview.r <= o.pane.r - PlateauRows.BARE_SIDE)
        }
        assertTrue("seen: $seen", seen >= 40)
    }

    /** One column (old fullBleed / v4): the plateau centred under the cover's column, 8dp in on a phone-wide pane. */
    @Test fun plateauMarginsAreSymmetric() {
        for ((name, win) in devices) for (e in floatArrayOf(0f, 1f)) {
            if (e > 0f && !WindowKind.of(win).split) continue
            val o = Layout.compute(win, Progress(open = 1f, expand = e))
            if (o.form.kind == Classic.Form.TWO_COL || o.form.kind == Classic.Form.PHONE_SIDE) continue
            assertTrue("$name ${o.plateau} in ${o.pane}", near(o.plateau.l - o.pane.l, o.pane.r - o.plateau.r, 0.5f))
            if (o.pane.w < 560f) assertTrue("$name plateau floats ${Layout.FLOAT}dp in", near(o.plateau.l - o.pane.l, Layout.FLOAT))
        }
    }

    @Test fun wideFoldCoverShrinksClearOfThePlateau() {
        val win = devices.getValue("와이드 폴드 cover")
        val o = Layout.compute(win, Progress(open = 1f))
        assertTrue("plateau does not cover the cover ${o.cover} ${o.plateau}", o.cover.b <= o.plateau.t + 0.01f)
        assertTrue("shrunk, not full width", o.cover.w < win.w)
        assertTrue("centred", near(o.cover.cx, win.w / 2f))
        assertTrue("the side mirrors fill the gaps", o.sheet.l <= 0f && o.sheet.r >= win.w)
    }

    @Test fun phoneOnItsSideCoverIsFullHeightAtTheMiddle() {
        for (name in listOf("phone side", "폴드 울트라 cover side")) {
            val win = devices.getValue(name)
            val o = Layout.compute(win, Progress(open = 1f))
            // (old phoneSide: as tall as the window, at its left edge)
            assertTrue("$name full height ${o.cover}", near(o.cover.h, win.h))
            assertTrue("$name at the left edge", near(o.cover.l, 0f))
        }
        val side = devices.getValue("와이드 폴드 cover side")
        val o = Layout.compute(side, Progress(open = 1f))
        assertTrue("와이드 폴드 side 4:6: cover fits the 40% column ${o.cover}", o.cover.r <= side.w * 0.4f + 0.01f && near(o.cover.cx, side.w * 0.2f))
        assertTrue("plateau in the 60% column", o.plateau.l >= side.w * 0.4f)
    }

    /** Pending bug 10 and §2.2: every edge moves one way only while one progress value goes from 0 to 1. */
    @Test fun movementIsMonotonic() {
        for ((name, win) in devices) {
            for (which in listOf("lyrics", "expand", "sheet", "open")) {
                if (which == "expand" && !WindowKind.of(win).split) continue
                // (opening: from the first step on; shut, the player is out of the window, which is not a place on the way)
                val frames = ((if (which == "open") 1 else 0)..40).map { i ->
                    val k = i / 40f
                    val p = when (which) {
                        "lyrics" -> Progress(open = 1f, lyrics = k)
                        "expand" -> Progress(open = 1f, expand = k, lyrics = 1f)
                        "sheet" -> Progress(open = 1f, sheet = k)
                        else -> Progress(open = k)
                    }
                    Layout.compute(win, p)
                }
                // (where each part shows: opening, the content is drawn smaller inside the growing pane, b32 item 2)
                val parts = listOf<Pair<String, (PlayerLayout) -> Box>>("cover" to { it.shown(it.cover) }, "plateau" to { it.shown(it.plateau) }, "lyrics" to { it.shown(it.lyrics) }, "pane" to { it.pane })
                for ((what, part) in parts) {
                    // (the cover flying out of the music bar is the old app's formula, the bar's picture growing into its
                    // place a little ahead of the pane: it only grows, and its edges go where a growing picture's go)
                    if (which == "open" && what == "cover") {
                        val w = frames.map { part(it).w }
                        assertTrue("$name open: the cover only grows $w", w.zipWithNext { a, b -> b - a }.all { it > -1e-3f })
                        continue
                    }
                    // (0.0.8 b49 feedback 2: expanding with the lyrics open, the big cover takes over from the header
                    // thumb at the first step and then slides out from under the lyrics; from there on it moves one way)
                    val run = if (which == "expand" && what == "cover") frames.drop(1) else frames
                    for (edge in listOf<(Box) -> Float>({ it.l }, { it.t }, { it.r }, { it.b })) {
                        val v = run.map { edge(part(it)) }
                        val d = v.zipWithNext { a, b -> b - a }.filter { abs(it) > 1e-3f }
                        assertTrue("$name $which $what: an edge turns back $v", d.all { it > 0 } || d.all { it < 0 })
                    }
                }
            }
        }
    }

    @Test fun pagesStayStillWhileThePlayerExpands() {
        for ((name, win) in devices) {
            if (!WindowKind.of(win).split) continue
            val pages = steps.map { Layout.compute(win, Progress(open = 1f, expand = it)).pages }
            assertTrue("$name $pages", pages.all { it == pages[0] })
            val full = Layout.compute(win, Progress(open = 1f, expand = 1f))
            assertEquals("$name player covers the window", win.box, full.pane)
            // (old MainActivity.PARKED_X_DP: the grip's centre 14dp in, clear of the back swipe; 24dp to touch)
            assertTrue("$name handle parked at the edge ${full.handle}", near(full.handle!!.cx, Layout.PARKED_X) && near(full.handle!!.w, Layout.HANDLE_W))
            val split = Layout.compute(win, Progress(open = 1f))
            assertTrue("$name handle on the band", near(split.handle!!.cx, split.band!!.cx) && near(split.handle!!.h, win.h))
        }
    }

    /** Pending bug 9 (back from recents) and 5 (rotation): the layout depends on the window and progress only. */
    @Test fun sameWindowSameLayout() {
        val win = devices.getValue("폴드 울트라 inner side")
        val p = Progress(open = 1f, expand = 1f)
        val before = Layout.compute(win, p)
        Layout.compute(WindowSpec(300f, 500f, Insets()), p) // the recents thumbnail
        assertEquals(before, Layout.compute(win, p))
        // lyrics open on its side, turned upright and the lyrics closed: the preview is there
        val upright = Layout.compute(devices.getValue("phone"), Progress(open = 1f, lyrics = 0f))
        assertTrue(upright.preview.h >= Layout.PREVIEW_MIN)
    }

    /**
     * The tablet's full window on its side (old tabletFull, user 12-03 16:35): one pane open, cover 4 : pane 6; two, a
     * third each. The numbers are 0.20.0's own for 1400 × 876 (ref_tablet_side_full_lyrics; tabletPanes for the thirds).
     */
    @Test fun tabletSidePanels() {
        // (0.20.0's own numbers on this window, no status bar inset, 2 px a dp: ref_layout.tsv tablet_side_full_lyrics / panes_*)
        val win = WindowSpec(1400f, 876f, density = 2f)
        fun at(lyrics: Float, sheet: Float = 0f, pane2: Float = 0f) = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = lyrics, sheet = sheet, pane2 = pane2))
        val none = at(0f)
        // (the cover's column TABLET_ONE_PANE at rest too, 4 : 6 since b84 (user 12-12); the block keeps a half's width,
        // centred in the rest)
        val col = 1400f * Layout.TABLET_ONE_PANE
        assertTrue("no pane: a third and two thirds ${none.cover} ${none.plateau}", near(none.cover.l, 0f) && near(none.cover.w, col) &&
            near(none.plateau.cx, (col + 1400f) / 2f) && near(none.plateau.w, 700f - 2f * Classic.TWO_COL_M))
        val one = at(1f)
        // (2.0.0 b68 Z1–Z3, user "탭 3분할, 플래토 삐져나옴": the card 8dp in from the column's sides, the strip under it
        // with its sides, the cover over them never covered. User "축소 플래토 꺼내쓰자": the card the small plateau (the raised
        // block's look since 2.9.2, scaled by COMPACT_SCALE since 2.9.5) to make the room. b84 (user 12-12 "전체화면 2분할시엔 4:6으로"): the column 4 : 6 at rest and with
        // one pane, 560dp (a third in b83–b84); the cover as big as the room over the card lets it, centred in its column)
        assertEquals("one pane: the column 4 : 6", 560f, col, 1e-3f)
        assertTrue("cover in the column, centred, over the card: ${one.cover}", near(one.cover.cx, col / 2f) && one.cover.l >= -0.01f &&
            one.cover.r <= col + 0.01f && one.cover.w >= col * 0.9f)
        // (user 12-28 "여기 플레이어 디자인 축소판 이제 필요없지 않아?": the whole card there, the one under the cover beside the pages)
        assertTrue("the whole card 8dp in from the column's sides: ${one.plateau}",
            near(one.plateau.l, 8f) && near(one.plateau.r, col - 8f) && near(one.plateau.b, 800f - Classic.STRIP_DOCK_GAP) &&
            near(one.plateau.h, Classic.v4CardH(false)) && one.plateauCompact == 0f && one.form.kind == Classic.Form.V4)
        assertEquals("no small card without panes", 0f, none.plateauCompact, 0f)
        assertTrue("the cover clear of the card", one.cover.b <= one.plateau.t - Classic.STAGE_CARD_GAP + 0.05f)
        // (old drawLandBleed + edgeFade: the mirror runs on a twentieth of the column's width past its right edge and melts
        // out there; Ally QA 12-06: Next cut it off at the edge, and on a phone's side ran it over the whole right column)
        assertTrue("the cover's melt ${one.stage} ${one.stageMelt}", near(one.stage!!.r, col * 1.05f) && near(one.stageMelt, col * 0.05f))
        assertTrue("the cover's melt at rest ${none.stage} ${none.stageMelt}", near(none.stage!!.r, col * 1.05f) && near(none.stageMelt, col * 0.05f))
        val side = Layout.compute(WindowSpec(891f, 411f), Progress(open = 1f, lyrics = 1f))
        assertTrue("a phone on its side ${side.stage} ${side.stageMelt}", near(side.stage!!.r, 411f * 1.05f) && near(side.stageMelt, 411f * 0.05f))
        assertTrue("the strip under the card, its sides the card's: ${one.strip}", near(one.strip.l, one.plateau.l) && near(one.strip.r, one.plateau.r) && near(one.strip.t, 800f) && near(one.strip.b, 856f))
        // (the pane from past the column's melt + 8dp to 16dp short of the edge; the lines BIG_PAD inside it)
        val paneL = col + col * 0.05f + 8f
        assertTrue("pane beside: ${one.lyrics}", near(one.lyrics.l, paneL + LyricsLook.BIG_PAD) && near(one.lyrics.r, 1384f - LyricsLook.BIG_PAD) && near(one.lyrics.b, 856f))
        assertEquals("no second pane", 0f, one.pane2Alpha, 0f)
        val queue = at(0f, sheet = 1f)
        // (b32, the user's word: the queue's capsules on ⋮'s row, ⋮ 8 … 46, so the 36dp row starts at 9; was 30, old panelRect)
        assertTrue("the queue in the same pane, its buttons on ⋮'s row: ${queue.sheetPanel}", near(queue.sheetPanel.l, paneL) && near(queue.sheetPanel.t, 9f)
            && near(queue.sheetPanel.r, 1384f) && near(queue.sheetPanel.b, 856f) && near(queue.cover.r, one.cover.r))
        // (old infoPaneTop: ⋮ 1350,8 – 1388,46 over the pane, the song info from 4dp under it)
        assertEquals("the song info under ⋮", 50f, Layout.infoTop(0f, queue.sheetPanel, queue.more), 0.1f)
        assertEquals("⋮ further down: 8dp under the status bar", 8f, Layout.infoTop(0f, queue.sheetPanel, queue.more.offset(0f, 100f)), 0.1f)
        val two = at(1f, pane2 = 1f)
        // (a third: the cover the column's width, half the room over it above; the card 8dp in, the same one as with one pane.
        // User 12-28: the whole card; it was the phone's block at its own size, 12-23 "제목 너무 큼", the small card before that)
        assertTrue("1:1:1 the same card ${two.plateau}", near(two.plateau.t, one.plateau.t) && near(two.plateau.b, one.plateau.b) && two.form == one.form && two.plateauCompact == 0f)
        val room = two.plateau.t - Classic.STAGE_CARD_GAP - 1400f / 3f
        assertTrue("1:1:1 cover ${two.cover}", near(two.cover.l, 0f) && near(two.cover.r, 1400f / 3f, 0.1f) && near(two.cover.t, room / 2f, 0.6f) && near(two.plateau.l, 8f) &&
            near(two.plateau.r, 1400f / 3f - 8f, 0.1f) && two.cover.b <= two.plateau.t - Classic.STAGE_CARD_GAP + 0.05f)
        assertTrue("1:1:1 strip under the card ${two.strip}", near(two.strip.l, two.plateau.l) && near(two.strip.r, two.plateau.r))
        // (b68 Z4: the first pane's buttons end at that pane's edge, clear of the second pane, where the queue's are)
        assertTrue("1:1:1 the first pane's buttons in their pane ${two.chips} ${two.pane2}", two.chips.r <= two.pane2.l)
        // (12-27, one movement from the tablet's 2/3 to here: the first pane as wide as it is there, so its lines are laid out
        // once; it was 16dp and BIG_PAD in on both sides, 419dp of it)
        val beside = Layout.compute(win, Progress(open = 1f, lyrics = 1f), SplitShare.lines(WindowKind.TABLET_SPLIT, win)[1])
        assertTrue("1:1:1 first ${two.lyrics} ${beside.lyrics}", near(two.lyrics.l, 1400f / 3f + 8f, 0.1f) && near(two.lyrics.w, beside.lyrics.w, 0.1f) && two.lyrics.r <= 1400f * 2f / 3f - 8f)
        assertTrue("1:1:1 second, from the lyrics' top ${two.pane2}", near(two.pane2.l, 1400f * 2f / 3f + 16f, 0.1f) && near(two.pane2.t, 4f) && near(two.pane2.r, 1384f, 0.1f) && near(two.pane2.b, 856f))
        assertTrue("beside the queue the second starts where it does", near(at(0f, sheet = 1f, pane2 = 1f).pane2.t, 30f))
        assertEquals("the second shown", 1f, two.pane2Alpha, 0f)
        // (user 12-23 "가사쪽 버튼이 한줄 아래고": the lyrics as the second pane have their buttons where the lyrics alone have
        // them, on ⋮'s row by its dots; they stood at the pane's top, a row under ⋮)
        val lyricsSecond = at(0f, sheet = 1f, pane2 = 1f)
        assertTrue("the second lyrics' buttons ${lyricsSecond.pane2Chips} ${one.chips}", near(lyricsSecond.pane2Chips.r, one.chips.r) &&
            near(lyricsSecond.pane2Chips.t, one.chips.t) && near(lyricsSecond.pane2Chips.b, one.chips.b) && near(lyricsSecond.pane2Chips.l, lyricsSecond.pane2.l))
        // half way in: the cover's column on its way from 4 : 6 to a third (b84), the first pane ending 32dp before the second
        // begins, and its lines BIG_PAD in at first, as far as at rest in the end (12-27)
        val mid = at(1f, pane2 = 0.5f)
        assertTrue("half way ${mid.cover} ${mid.pane2}", mid.cover.r < one.cover.r - 1f && mid.cover.r > two.cover.r + 1f && mid.pane2.l > 1400f * 2f / 3f && mid.pane2.l < 1400f)
        assertEquals("the gap half way", (32f + LyricsLook.BIG_PAD + two.pane2.l - two.lyrics.r) / 2f, mid.pane2.l - mid.lyrics.r, 0.1f)
        // beside the pages there is no second pane; it comes from the window's edge with the whole window (12-27: one movement,
        // it was there only once the window was the whole one)
        assertEquals(0f, Layout.compute(win, Progress(open = 1f, expand = 0f, lyrics = 1f, pane2 = 1f)).pane2Alpha, 0f)
        val half = Layout.compute(win, Progress(open = 1f, expand = 0.5f, lyrics = 1f, pane2 = 1f))
        assertTrue("half way to it ${half.pane2} ${two.pane2}", half.pane2.l > two.pane2.l + 100f && half.pane2.l < 1400f && near(half.pane2.w, two.pane2.w, 0.1f) && half.lyrics.r <= half.pane2.l)
    }

    /**
     * The tablet's pane going from its one column to its wide form with the queue or the song info pulled up as a sheet
     * (user 12-23, one step an opening): between the two ends everything moves, and nothing jumps from a frame to the next.
     * (12-25: the form is where the handle is, so the way is the share's own; TabletSplitWayTest has every page of it)
     */
    @Test fun thePulledUpSheetGoesOverToTheWideFormWithoutAJump() {
        val win = WindowSpec(1244.4f, 777.8f, density = 2.25f)
        val (from, to) = SplitShare.lines(WindowKind.TABLET_SPLIT, win)
        fun at(k: Float, sheet: Float = 1f, wide: Float? = null) = Layout.compute(win, Progress(open = 1f, sheet = sheet), from + (to - from) * k, wide = wide)
        for (sheet in listOf(0.55f, 1f)) {
            fun boxes(l: PlayerLayout) = listOf(l.cover, l.plateau, l.strip, l.sheetPanel)
            fun apart(a: PlayerLayout, b: PlayerLayout) = boxes(a).zip(boxes(b)).maxOf { (x, y) -> listOf(x.l - y.l, x.t - y.t, x.r - y.r, x.b - y.b).maxOf { kotlin.math.abs(it) } }
            assertEquals("starts where the one column stands", 0f, apart(at(0.0001f, sheet), at(0f, sheet, 0f)), 0.5f)
            assertEquals("ends where the wide form stands", 0f, apart(at(0.9999f, sheet), at(1f, sheet, 1f)), 0.5f)
            val whole = apart(at(0f, sheet), at(1f, sheet))
            for (i in 1..40) assertTrue("step $i of 40", apart(at((i - 1) / 40f, sheet), at(i / 40f, sheet)) < whole / 10f + 1f)
        }
    }

    /**
     * 2.0.0 b68 item 27 (user "딱 붙는게 애니메이션 유리할듯" / "삼분할선 두개"): the tablet's handle settles on a line. 12-27 (user
     * "529dp, 가사 폈을때 1대1", was 1/3 or 1/2): with the player alone its own place, with a panel open that or 2/3.
     */
    @Test fun tabletHandleSnapsToItsLines() {
        val k = WindowKind.TABLET_SPLIT; val win = of(1400f)
        val own = SplitShare.snaps(k, win, panel = false).single(); val s = SplitShare.snaps(k, win, panel = true)
        assertEquals(SplitShare.lines(k, win), s); assertEquals("the same place", own, s[0], 0f); assertEquals("a third each of what the column leaves (12-28; 2/3 of the window before)", (1400f - 4f - 76f) * 2f / 3f / 1396f, s[1], 1e-4f)
        assertEquals("the cover's room", Classic.wideCover(876f, 24f, 0f) / 1396f, own, 1e-4f)
        fun snap(at: Float, vx: Float, open: Boolean = true) = SplitShare.snap(k, win, at, vx, open)!!
        val mid = (s[0] + s[1]) / 2f
        assertEquals("the nearer line", s[0], snap(mid - 0.02f, 0f), 0f)
        assertEquals("the nearer line", s[1], snap(mid + 0.02f, 0f), 0f)
        assertEquals("a flick left widens the player", s[1], snap(s[0] + 0.02f, -SplitShare.SNAP_FLING), 0f)
        assertEquals("a flick right narrows it", s[0], snap(s[1] - 0.02f, SplitShare.SNAP_FLING), 0f)
        assertEquals("a flick past the last line stays on it", s[1], snap(s[1], -2000f), 0f)
        for (at in listOf(0.25f, 1f / 3f, 0.5f, 0.6f, 2f / 3f)) for (vx in listOf(0f, 2000f, -2000f)) assertEquals("alone, let go at $at", own, snap(at, vx, open = false), 0f)
        for (open in listOf(false, true)) {
            assertNull("the 폴드 울트라 keeps its own way", SplitShare.snap(WindowKind.FOLD_SPLIT, of(872f), 0.5f, 0f, open))
            assertTrue("a narrow tablet window stays free", SplitShare.snaps(k, of(1100f), open).isEmpty())
        }
        // (user 12-23 "1대2아닌데", the Tab S10+ at 1244dp: the pages stood at 26 %, the largest share, neither line)
        // (12-27: a window of exactly the least width with lines too)
        for (w in floatArrayOf(SplitShare.THIRDS_MIN_W, 1244.4f, 1280f, 1400f)) for (open in listOf(false, true)) {
            val t = SplitShare.snaps(k, of(w), open)
            assertEquals("the largest share rests on the widest one", t.last(), SplitShare.rest(k, of(w), SplitShare.max(w), open), 0f)
            // (3.20.0 kept 1/3, 1/2 and 2/3)
            assertEquals("2/3 kept", t.last(), SplitShare.rest(k, of(w), 2f / 3f, open), 0f)
            assertEquals("1/3 kept", t[0], SplitShare.rest(k, of(w), 1f / 3f, open), 0f)
            if (!open) assertEquals("1/2 kept", t[0], SplitShare.rest(k, of(w), 0.5f, false), 0f)
            for (x in t) assertEquals("on a line already", x, SplitShare.rest(k, of(w), x, open), 0f)
        }
        for (open in listOf(false, true)) {
            assertEquals("no lines: as it was", 0.5f, SplitShare.rest(k, of(1100f), 0.5f, open), 0f)
            assertEquals("the 폴드 울트라 as it was", 0.5f, SplitShare.rest(WindowKind.FOLD_SPLIT, of(872f), 0.5f, open), 0f)
        }
        // (never so narrow that the pages would be wider than two thirds, nor wider than they are; the volume bar is no matter)
        for ((w, h) in listOf(1200f to 600f, 1200f to 900f, 1600f to 700f, 1920f to 1200f)) SplitShare.lines(k, WindowSpec(w, h, Insets(top = 24f)))[0].let { assertTrue("$w x $h: $it", it in 0.3333f..0.5001f) }
    }

    /** 12-27: a flick to the left by a finger that took the handle in the player's own place is for the whole window; no other is. */
    @Test fun aFlickOnFromItsPlaceIsForTheWholeWindow() {
        val k = WindowKind.TABLET_SPLIT; val fast = -SplitShare.SNAP_FLING
        val (own, two) = SplitShare.lines(k, of(1400f))
        fun whole(from: Float, at: Float, vx: Float = fast, panel: Boolean = false, w: Float = 1400f, kind: WindowKind = k) = SplitShare.flicksWhole(kind, of(w), from, at, vx, panel)
        assertTrue(whole(own, own + 0.05f) && whole(own, two))
        assertFalse("let go slowly it settles", whole(own, own + 0.05f, vx = fast + 1f))
        assertFalse("pulled to the right and flicked back it goes to its place", whole(own, own - 0.05f))
        assertFalse("with a panel open it stays on 2/3", whole(two, two + 0.05f, panel = true) || whole(own, own + 0.05f, panel = true))
        assertFalse("no lines, no such place", whole(0.5f, 0.55f, w = 1100f) || whole(0.5f, 0.55f, w = 872f, kind = WindowKind.FOLD_SPLIT))
    }

    /**
     * 2.0.0 b68 item 21 (user "태블릿 이상태, 가사 좌우분할이 아님"): a wide tablet pane beside the pages opens the lyrics in
     * its right half, the cover and the plateau in its left; a narrow one keeps its one-column lyrics page. (12-25: that wide
     * form is the 폴드 울트라's upright one, and between the player's own place and 2/3 the pane is as far in it as the handle is)
     */
    @Test fun tabletWidePaneShowsCoverBesideLyrics() {
        fun wide(w: Float, pane: Float, kind: WindowKind = WindowKind.TABLET_SPLIT) = SplitShare.wide(kind, of(w), pane / (w - SplitShare.BAND))
        // no lines: by the pane's width
        assertEquals(0f, wide(1190f, 467f), 0f)
        assertEquals(0f, wide(1190f, SplitShare.PANE_WIDE_MIN - 1f), 0f)
        assertEquals(1f, wide(1190f, SplitShare.PANE_WIDE_MIN + 0.01f), 0f)
        assertEquals("the 폴드 울트라 has no such form", 0f, wide(1190f, 860f, WindowKind.FOLD_SPLIT), 0f)
        // between the lines: as far as the handle is
        val own = SplitShare.lines(WindowKind.TABLET_SPLIT, of(1400f))[0] * 1396f
        assertEquals(0f, wide(1400f, 400f), 0f)
        assertEquals(0f, wide(1400f, own), 1e-4f)
        val both = SplitShare.lines(WindowKind.TABLET_SPLIT, of(1400f))[1] * 1396f
        assertEquals(0.5f, wide(1400f, (own + both) / 2f), 1e-4f)
        assertEquals(1f, wide(1400f, both), 0f)
        assertEquals(1f, wide(1400f, 1036f), 0f)
        val win = WindowSpec(1400f, 876f, density = 2f)
        val (ownPlace, twoThirds) = SplitShare.snaps(WindowKind.TABLET_SPLIT, win, panel = true)
        val wide = Layout.compute(win, Progress(open = 1f, lyrics = 1f), share = twoThirds)
        val pane = wide.pane
        // (T1: the pane beside the pages in halves, each a third of the window)
        val col = pane.l + pane.w / 2f
        assertTrue("the lines in the right half ${wide.lyrics} $pane", wide.lyrics.l >= col - 0.5f)
        assertTrue("the cover in the left half ${wide.cover}", wide.cover.l >= pane.l - 0.5f && wide.cover.r <= col + 0.5f)
        assertTrue("the plateau in the left half ${wide.plateau}", wide.plateau.l >= pane.l - 0.5f && wide.plateau.r <= col + 0.5f)
        assertTrue("the cover big, not the header's thumb ${wide.cover}", wide.cover.w > 200f)
        val narrow = Layout.compute(win, Progress(open = 1f, lyrics = 1f), share = ownPlace)
        assertEquals("over the player: the one-column page, the cover in its header", Layout.THUMB, narrow.cover.w, 0.01f)
        // (held while a finger has the handle in a window with no lines: the form the screen passes wins over the width)
        assertEquals(Layout.THUMB, Layout.compute(win, Progress(open = 1f, lyrics = 1f), share = twoThirds, wide = 0f).cover.w, 0.01f)
    }

    @Test fun lyricsPagePutsTheCoverInTheHeaderAndKeepsThePlateau() {
        val win = devices.getValue("phone")
        val o = Layout.compute(win, Progress(open = 1f, lyrics = 1f))
        assertEquals(Layout.THUMB, o.cover.w, 0.01f)
        // (b67, user "축소 플래토 안하기로 했잖아": the whole plateau, the one of every page; 12-27: down to the
        // strip's foot line)
        val player = Layout.compute(win, Progress(open = 1f))
        assertEquals(player.plateau.offset(0f, player.strip.b - player.plateau.b), o.plateau)
        // (old drawSing0: the buttons' foot 10dp over the small plateau, their box's 2dp under its foot; diff item 26)
        assertTrue("chips 8dp above the compact plateau", near(o.chips.b, o.plateau.t - 8f))
        // (b42, user "가사 aa버튼 있는 열까지?": the lines show down to the buttons' own foot, the buttons floating over
        // them; they had ended above the buttons' row)
        // (docs/LYRICS_CONTROLS_PLAN.md C4: the page is laid out down to the foot now and drawn down to lyricsFoot, so
        // with the controls shown the lines still end at the buttons' foot)
        assertTrue("lyrics reach the chips' foot ${o.lyricsFoot} ${o.chips}", o.lyricsFoot != null && near(o.lyricsFoot!!, o.chips.b))
    }

    /**
     * docs/LYRICS_CONTROLS_PLAN.md §4 (user 12-07 "영상처럼 띄웠다가 가사만"): on one column, the controls gone, the small
     * plateau and the buttons are invisible and the lines are drawn to the foot, but laid out in the same box under the
     * same sung line; shut lyrics, the queue raised from them and two columns ignore the value.
     */
    /**
     * User 12-27 "플레이어 걍 좀 더 아래로 붙이자 핸들 치우고" (replaces 2.0.0 b68 P1-P6, where the strip's top 20dp and its handle
     * stayed): on every one-column lyrics page the strip is out of the pane and the plateau stands where it does with the strip
     * off, whatever its face; a swipe up from where the handle stood still raises the queue, and the strip is its head; on the
     * way nothing jumps.
     */
    @Test fun lyricsPageHasNoStripAndThePlateauAtItsFoot() {
        var seen = 0
        for ((name, win) in devices) for (face in listOf(true, false)) {
            val kind = WindowKind.of(win)
            for (e in if (kind.split) floatArrayOf(0f, 1f) else floatArrayOf(0f)) {
                fun lay(l: Float, s: Float = 0f, c: Float = 1f, show: StripShow = StripShow.ON) =
                    Layout.compute(win, Progress(open = 1f, expand = e, lyrics = l, sheet = s, controls = c), stripShow = show, face = face)
                val player = lay(0f)
                val ly = lay(1f)
                if (ly.form.kind != Classic.Form.BLEED && ly.form.kind != Classic.Form.BLEED_SIDE) continue
                if (ly.cover.w > Layout.THUMB + 0.5f) continue
                seen++
                val tag = "$name e=$e face=$face"
                assertEquals("$tag no strip", 0f, ly.stripAlpha, 1e-4f)
                assertTrue("$tag the strip out of the pane ${ly.strip} ${ly.pane}", ly.strip.t >= ly.pane.b - 0.01f)
                assertEquals("$tag the plateau as with the strip off", lay(1f, show = StripShow.OFF).plateau.b, ly.plateau.b, 0.01f)
                assertTrue("$tag over the system's bar", ly.plateau.b <= win.h - win.insets.bottom + 0.01f)
                assertEquals("$tag lines further down", ly.plateau.t - player.plateau.t, ly.lyricsFoot!! - (player.plateau.t - 8f), 0.01f)
                val from = ly.queueFrom!!
                assertEquals("$tag the queue's swipe from where the handle was", player.strip.b - Layout.QUEUE_FOOT, from.t,
                    // (the tablet's player alone is in its wide form, whose strip stands STRIP_NAV_GAP over the window's foot)
                    if (kind == WindowKind.TABLET_SPLIT) Classic.STRIP_NAV_GAP - Classic.STRIP_GAP + 0.01f else 0.01f)
                assertEquals("$tag down to the foot", ly.pane.b, from.b, 0.01f)
                assertEquals("$tag on the player, the strip's", player.strip, player.queueFrom)
                assertNull("$tag none with the controls gone", lay(1f, c = 0f).queueFrom)
                assertEquals("$tag the queue's head", 1f, lay(1f, s = 1f).let { it.stripAlpha * it.stripContent }, 1e-4f)
                assertEquals("$tag the queue rises from the foot", ly.strip.t, lay(1f, s = 0.001f).strip.t, 2f)
                for (i in 1..100) {
                    val a = lay((i - 1) / 100f); val b = lay(i / 100f)
                    assertTrue("$tag plateau at $i", b.plateau.t - a.plateau.t in 0f..2f)
                    assertTrue("$tag strip at $i", kotlin.math.abs(b.stripAlpha - a.stripAlpha) < 0.02f && b.strip.t - a.strip.t in 0f..3f)
                }
            }
        }
        assertTrue("one-column lyrics pages seen: $seen", seen >= 6)
    }

    @Test fun lyricsControlsLeaveOnOneColumnOnly() {
        for ((name, win) in devices) {
            val kind = WindowKind.of(win)
            for (e in if (kind.split) floatArrayOf(0f, 1f) else floatArrayOf(0f)) {
                val shown = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f))
                val gone = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f, controls = 0f))
                val oneColumn = shown.let { (it.form.kind == com.oneuibook.siren.next.layout.Classic.Form.BLEED || it.form.kind == com.oneuibook.siren.next.layout.Classic.Form.BLEED_SIDE) }
                val tag = "$name e=$e"
                assertEquals("$tag lyrics box", shown.lyrics, gone.lyrics)
                assertEquals("$tag sung line", shown.lyricsAnchor, gone.lyricsAnchor, 1e-4f)
                assertEquals("$tag lyrics view", shown.lyricsView, gone.lyricsView)
                assertEquals("$tag plateau shown", 1f, shown.plateauAlpha, 0f)
                if (oneColumn) {
                    val bottom = shown.pane.b - win.insets.bottom - Layout.FLOAT
                    assertEquals("$tag plateau gone", 0f, gone.plateauAlpha, 0f)
                    // (2.5.0 round LB1: queue · Aa · Sing stay, down at the foot; the lines end over them)
                    assertEquals("$tag chips stay", 1f, gone.chipsAlpha, 1e-4f)
                    assertEquals("$tag chips at the foot", bottom, gone.chips.b, 0.01f)
                    assertEquals("$tag chips' size kept", shown.chips.h, gone.chips.h, 0.01f)
                    assertEquals("$tag lines over the chips", gone.chips.t - 4f, gone.lyricsFoot!!, 0.01f)
                    assertEquals("$tag laid out to the foot", bottom, gone.lyrics.b, 0.01f)
                    assertTrue("$tag shown: lines end over the small plateau ${shown.lyricsFoot} ${shown.plateau}", shown.lyricsFoot!! <= shown.plateau.t - 7.99f)
                    assertEquals("$tag the plateau drops 12dp as it goes", shown.plateau.t + Layout.CONTROLS_DROP, gone.plateau.t, 0.01f)
                } else {
                    // (the split's full window is lerped from the pane beside the pages: the plateau's box to rounding)
                    assertTrue("$tag two columns: plateau in place ${shown.plateau} ${gone.plateau}",
                        near(shown.plateau.t, gone.plateau.t, 1e-3f) && near(shown.plateau.b, gone.plateau.b, 1e-3f))
                    assertEquals("$tag two columns: nothing hides", shown, gone.copy(plateau = shown.plateau))
                }
                // the queue raised from the lyrics always has its block
                val q1 = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f, sheet = 1f))
                val q0 = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f, sheet = 1f, controls = 0f))
                assertEquals("$tag queue: block there", q1, q0)
                // shut lyrics: the value changes nothing
                for (s in floatArrayOf(0f, 1f)) assertEquals("$tag shut lyrics sheet=$s",
                    Layout.compute(win, Progress(open = 1f, expand = e, sheet = s)), Layout.compute(win, Progress(open = 1f, expand = e, sheet = s, controls = 0f)))
            }
        }
    }

    /**
     * b105 (user 12-13 "가사화면에서 스크롤 업 했을때 겹침", phone): the queue / song info raised from the lyrics page put
     * the small plateau over the header row (small cover, title, ＋), which stayed drawn. Every step of the way, where the
     * plateau's box reaches the header or the small cover, they are nearly gone; up, they are gone.
     */
    @Test fun sheetFromTheLyricsLeavesNothingUnderTheRaisedBlock() {
        var seen = 0
        for ((name, win) in devices) {
            val kind = WindowKind.of(win)
            for (e in if (kind.split) floatArrayOf(0f, 1f) else floatArrayOf(0f)) {
                val ly = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f))
                val oneColumn = ly.form.kind == Classic.Form.BLEED || ly.form.kind == Classic.Form.BLEED_SIDE
                if (!oneColumn || ly.sheetTravel <= 1f) continue
                seen++
                val tag = "$name e=$e"
                assertEquals("$tag lyrics page: header shown", 1f, ly.headerAlpha, 1e-4f)
                assertEquals("$tag lyrics page: small cover shown", 1f, ly.thumbK, 1e-4f)
                for (i in 0..20) {
                    val k = i / 20f
                    val o = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f, sheet = k))
                    fun meets(b: Box) = o.plateau.l < b.r && b.l < o.plateau.r && o.plateau.t < b.b && b.t < o.plateau.b
                    if (meets(o.header)) assertTrue("$tag sheet=$k header under the block ${o.headerAlpha}", o.headerAlpha <= 0.25f)
                    if (meets(o.cover)) assertTrue("$tag sheet=$k small cover under the block ${o.thumbK}", o.thumbK <= 0.25f)
                }
                val up = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f, sheet = 1f))
                assertEquals("$tag up: header gone", 0f, up.headerAlpha, 1e-4f)
                assertEquals("$tag up: small cover gone", 0f, up.thumbK, 1e-4f)
                assertEquals("$tag up: ⋮ gone", 0f, up.moreAlpha, 1e-4f)
                // the player's own sheet (no lyrics) keeps its cover
                assertEquals("$tag player sheet keeps the cover", 1f, Layout.compute(win, Progress(open = 1f, expand = e, sheet = 1f)).thumbK, 1e-4f)
            }
        }
        assertTrue("one-column sheets seen: $seen", seen >= 2)
    }

    /**
     * docs/CIDER_MOTION_PLAN.md 4 (user's card 12-23 "Cider처럼, Siren 줄 그대로"): the sheet covers the lower two thirds of
     * every one-column player, the split pane as the cover screen, and the player's block stands right over its head. (Was,
     * old sheetTop: the block at the top, the head 156dp under the status bar; now the least it may be.)
     */
    @Test fun theSheetCoversTheLowerTwoThirdsWithTheBlockOverIt() {
        var seen = 0
        for ((name, win) in devices) for (lyrics in listOf(0f, 1f)) for (e in listOf(0f, 1f)) {
            val rest = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = lyrics))
            if (rest.sheetTravel <= 1f) continue
            seen++
            val o = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = lyrics, sheet = 1f))
            val tag = "$name lyrics=$lyrics expand=$e"
            assertTrue("$tag plateau background on the raised block (user 12-05)", near(o.mini.l, o.plateau.l) && near(o.mini.t, o.plateau.t) && near(o.mini.r, o.plateau.r) && near(o.mini.b, o.plateau.b))
            assertTrue("$tag the strip heads the sheet, under the block (old phone sheet)", near(o.strip.t, o.mini.b + Layout.FLOAT))
            assertTrue("$tag the list under the strip", near(o.sheetPanel.t, o.strip.b))
            assertTrue("$tag the list to the pane's foot", near(o.sheetPanel.b, o.pane.b))
            assertTrue("$tag the sheet's head a third down, 156dp under the status bar at least: ${o.strip.t} of ${o.pane}",
                near(o.strip.t, maxOf(o.pane.t + 0.32f * o.pane.h, o.pane.t + win.insets.top + PlateauRows.SHEET_TOP)))
            assertTrue("$tag the sheet's travel is the strip's way up (old travel)", near(rest.sheetTravel, rest.strip.t - o.strip.t))
            // (user 12-23 "이라믄 가사 작아질필요 없지 않나": the lyric line goes up with the block as it is, its foot 12dp over
            // the title's background, its text on the title's edge, and is never sized by the block)
            assertTrue("$tag the lyric line as large as over the cover: ${rest.preview} ${o.preview}", near(rest.preview.w, o.preview.w) && near(rest.preview.h, o.preview.h))
            assertTrue("$tag the lyric line right over the block", near(o.preview.b, o.mini.t + PlateauRows.MINI_FACE - PlateauRows.MINI_LINE_GAP) && near(o.preview.l, o.mini.l + PlateauRows.PAD))
            assertTrue("$tag its room ends under the status bar", near(o.preview.b - o.previewRoom, o.pane.t + win.insets.top + Layout.LYRIC_TOP))
            // (user 12-23 20:47 KST "이거 올렸을때 미러도 같이 밀려서 앨범만 보여야지": the cover and its mirror go up as one piece,
            // as large as they are, in step with the sheet; 2027-01-02 "근데 위부터 보이니까 어색해서": the cover's middle into the room
            // over the sheet, not its top to the pane's)
            if (lyrics == 0f) for (k in listOf(0f, 0.1f, 0.5f, 0.9f, 1f)) {
                val m = Layout.compute(win, Progress(open = 1f, expand = e, sheet = k))
                assertTrue("$tag at $k the cover on its way to the pane's top: ${rest.cover} ${m.cover}", near(m.cover.t, rest.cover.t - k * (rest.cover.t - o.cover.t)) && near(m.cover.l, rest.cover.l))
                assertTrue("$tag at $k its size", near(m.cover.w, rest.cover.w) && near(m.cover.h, rest.cover.h))
                assertTrue("$tag at $k its mirror with it", near(m.cover.t - m.sheet.t, rest.cover.t - rest.sheet.t) && near(m.coverLift, rest.cover.t - m.cover.t))
                assertEquals("$tag mirror", rest.mirror, m.mirror, 0f)
                if (k == 1f) assertTrue("$tag the cover reaches behind the sheet's corners: ${m.cover} ${m.strip}", m.cover.t <= m.pane.t + 0.01f && m.cover.b >= m.strip.t + 30f - 0.01f)
            } else assertTrue("$tag the lyrics page's small cover stays", near(rest.cover.t, o.cover.t) && o.coverLift == 0f)
        }
        assertTrue("one-column sheets seen: $seen", seen >= 6)
    }

    /**
     * User 2027-01-02 on the cover under the raised song info, "앨범아트가 전체가 보이는건 아니잖아? 근데 위부터 보이니까 어색해서": as much is
     * cut off over the picture as under it, in the room over the title; less over it only where its mirror would come up over the sheet.
     */
    @Test fun theCoverShowsItsMiddleOverTheSheet() {
        var middles = 0
        for ((name, win) in devices) for (e in listOf(0f, 1f)) {
            if (Layout.compute(win, Progress(open = 1f, expand = e)).sheetTravel <= 1f) continue
            val m = Layout.compute(win, Progress(open = 1f, expand = e, sheet = 1f))
            val over = m.pane.t - m.cover.t; val under = m.cover.b - (m.mini.t + PlateauRows.MINI_FACE)
            val spare = m.cover.b - (m.strip.t + 30f)
            if (spare > 0.5f) { middles++; assertTrue("$name expand=$e cut $over over it, $under under it", near(over, under)) }
            else assertTrue("$name expand=$e as far as it can: $over", over >= -0.01f && over <= under)
        }
        assertTrue("covers in the middle: $middles", middles >= 1)
    }

    /**
     * §3.5 (user 20:50–21:24 KST 12-03): expanding the split with the lyrics open. The header cover and title fade
     * in place, the chips fade out at the bottom and in at the top, and the visible cover copy never jumps.
     */
    @Test fun expandWithLyricsFadesInPlace() {
        for ((name, win) in devices) {
            if (!WindowKind.of(win).split) continue
            val a = Layout.compute(win, Progress(open = 1f, lyrics = 1f))
            val b = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = 1f))
            for (i in 1..39) {
                val e = i / 40f
                val o = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = 1f))
                // (0.0.8 b49 feedback 2, user "가사 아래에서 나오라고 했을텐데": the big cover no longer waits at its place; it
                // comes out from under the lyrics' column, its own size and height, moving left to its place)
                assertTrue("$name big cover its own size and height: ${b.cover} vs ${o.cover}", abs(o.cover.w - b.cover.w) < 1e-2f && abs(o.cover.t - b.cover.t) < 1e-2f)
                assertTrue("$name big cover between the lyrics' column and its place: ${b.cover} vs ${o.cover}", o.cover.l >= b.cover.l - 1e-3f && o.cover.l <= b.lyrics.l)
                val thumb = o.ghosts.firstOrNull { it.part == Ghost.Part.COVER }
                if (thumb != null) assertEquals("$name thumb stays where it was", a.cover.w, thumb.box.w, 0.01f)
                assertTrue("$name alphas in 0..1", (listOf(o.coverAlpha, o.headerAlpha, o.chipsAlpha) + o.ghosts.map { it.alpha }).all { it in 0f..1f })
            }
            val early = Layout.compute(win, Progress(open = 1f, expand = 0.2f, lyrics = 1f))
            val late = Layout.compute(win, Progress(open = 1f, expand = 0.8f, lyrics = 1f))
            assertEquals("$name header gone after 40%", 0f, Layout.compute(win, Progress(open = 1f, expand = 0.4f, lyrics = 1f)).headerAlpha, 0.01f)
            assertTrue("$name header fading out early", early.headerAlpha in 0.01f..0.99f)
            if (early.cover.l > b.cover.l + 1f) {
                // (sliding out from under the lyrics: it shows over the first half and is whole for the rest)
                assertTrue("$name sliding cover showing early", early.coverAlpha in 0.01f..0.99f)
                assertEquals("$name sliding cover whole late", 1f, late.coverAlpha, 0.01f)
            } else {
                assertTrue("$name big cover fading in late", late.coverAlpha in 0.01f..0.99f)
                assertEquals("$name big cover hidden early", 0f, early.coverAlpha, 0.01f)
            }
            assertEquals("$name ends whole", 1f, b.coverAlpha, 0.01f)
            assertTrue("$name ends with no ghosts", b.ghosts.isEmpty())
        }
    }

    /** With the lyrics closed nothing is drawn twice and nothing fades. */
    @Test fun expandWithoutLyricsHasNoGhosts() {
        for ((name, win) in devices) {
            if (!WindowKind.of(win).split) continue
            for (i in 0..10) {
                val o = Layout.compute(win, Progress(open = 1f, expand = i / 10f))
                assertTrue("$name ${o.ghosts}", o.ghosts.isEmpty())
                assertEquals(name, 1f, o.coverAlpha, 0.001f)
            }
        }
    }

    /** §3.2 "the original cover is always whole": at rest the plateau never lies on the cover (moving, it may pass over it). */
    @Test fun plateauNeverCoversTheCover() {
        for ((name, win) in devices) for (l in listOf(0f, 1f)) for (e in listOf(0f, 1f)) {
            if (e > 0f && !WindowKind.of(win).split) continue
            val o = Layout.compute(win, Progress(open = 1f, expand = e, lyrics = l))
            // (와이드 폴드 inner upright: the cover was edge to edge under the plateau, "앨범 최대로 보여줘" 12-02; since the
            // user's word 12-06, b42, it ends at the plateau's top like the others)
            // the old one-column wide layout (v4, user's screenshot 12-05 "이 모양 유지") lays the card over the cover's foot
            if (o.form.kind == Classic.Form.V4 && l == 0f) continue
            // (old two-column lyrics: on a phone on its side the card folds to one row over the cover's foot; wide, the card
            // under the cover runs over its foot when the window is short, ref_wide_fold_inner_side_full_lyrics)
            val f = if (e >= 1f) o.formTo else o.form
            if ((f.kind == Classic.Form.PHONE_SIDE || f.kind == Classic.Form.TWO_COL) && l > 0f) continue
            val c = o.cover; val pl = o.plateau
            val overlap = minOf(c.r, pl.r) - maxOf(c.l, pl.l) > 0.5f && minOf(c.b, pl.b) - maxOf(c.t, pl.t) > 0.5f
            assertTrue("$name lyrics=$l expand=$e cover $c plateau $pl", !overlap)
        }
    }

    /** User 12-05: on two columns the lyrics preview stays inside the plateau's column, off the middle line. */
    @Test fun previewStaysInThePlateauColumn() {
        for ((name, win) in devices) for (e in listOf(0f, 1f)) {
            if (e > 0f && !WindowKind.of(win).split) continue
            val o = Layout.compute(win, Progress(open = 1f, expand = e))
            // two columns only: the plateau beside the cover
            if (o.preview.h <= 0f || o.plateau.l < o.cover.r - 0.5f) continue
            val pl = o.plateau
            assertTrue("$name expand=$e preview ${o.preview} plateau $pl", o.preview.l >= pl.l - 0.5f && o.preview.r <= pl.r + 0.5f)
            assertTrue("$name expand=$e preview over the cover", o.preview.l >= o.cover.r - 0.5f || o.preview.r <= o.cover.l + 0.5f)
        }
    }

    /** §3.5 tablet: the handle moves the split first, covers the pages past the largest share, and undoes in reverse. */
    @Test fun tabletHandleMovesTheSplitThenExpands() {
        val w = 1400f
        val k = WindowKind.TABLET_SPLIT
        var share = SplitShare.resolve(k, of(w), null)
        assertEquals("from the player's own place", SplitShare.lines(k, of(w))[0], share, 0f)
        var expand = 0f
        // drag left 100 dp: the player grows, nothing expands
        SplitShare.drag(k, w, share, expand, -100f, 900f).let { (s2, de) -> assertTrue(s2 > share && de == 0f); share = s2 }
        // keep going to the end: the share stops at its largest, then the drag expands
        repeat(40) { SplitShare.drag(k, w, share, expand, -30f, 900f).let { (s2, de) -> share = s2; expand = (expand + de).coerceIn(0f, 1f) } }
        assertEquals(SplitShare.max(w), share, 1e-4f)
        assertTrue("expanded past the end", expand > 0f)
        // back right: the expand gives way before the share
        val (s3, de3) = SplitShare.drag(k, w, share, expand, 30f, 900f)
        assertEquals(share, s3, 1e-4f); assertTrue(de3 < 0f)
        // 폴드 울트라 keeps 5:5: the handle only expands
        val (s4, de4) = SplitShare.drag(WindowKind.FOLD_SPLIT, 823f, 0.5f, 0f, -50f, 400f)
        assertEquals(0.5f, s4); assertTrue(de4 > 0f)
    }

    /**
     * 0.0.7 feedback 6 ("이어서 재생 · 곡 정보 … 중침"): beside the cover on two columns the queue's rows and the song
     * info's cards keep 16dp from the window's middle (the panel 8dp past it, they 8dp inside it), as 0.20.0; they came
     * 8dp from it, closer than the plateau on the other side.
     */
    @Test fun panelsBesideTheCoverKeepFromTheMiddle() {
        for (win in listOf(WindowSpec(823f, 707f), WindowSpec(933f, 704f))) {
            val l = Layout.compute(win, Progress(open = 1f, expand = 1f, sheet = 1f))
            assertEquals("$win", win.w / 2f + Layout.PANEL_IN - Layout.QUEUE_SIDE, l.sheetPanel.l, 0.6f)
            assertEquals("$win plateau TWO_COL_M short of the middle (Q1)", win.w / 2f - Classic.TWO_COL_M, l.plateau.r, 0.6f)
        }
    }

    /**
     * 0.0.7 feedback 8 ("전체화면 플래토 축소시 새로고침되고 요소 크기 바뀜"): on a wide upright full window the lyrics or the
     * queue opening move one plateau into the left half: the same card, its rows' sizes kept all the way, no crossfade into
     * another card.
     */
    @Test fun theFullWindowsPlateauOnlyMoves() {
        for (win in listOf(WindowSpec(707f, 823f, Insets(30f, 20f), 823f, 707f), WindowSpec(704f, 933f, Insets(30f, 20f), 933f, 704f))) {
            val k0 = Layout.compute(win, Progress(open = 1f, expand = 1f))
            if (k0.form.kind != Classic.Form.V4) continue
            val t0 = PlateauRows.of(k0.plateau.w, 0f, k0.form)
            for (i in 0..10) for (p in listOf(Progress(open = 1f, expand = 1f, lyrics = i / 10f), Progress(open = 1f, expand = 1f, sheet = i / 10f))) {
                val l = Layout.compute(win, p)
                assertEquals("$win $p one form", k0.form, l.formTo)
                assertEquals("$win $p", k0.form, l.form)
                val rows = PlateauRows.of(l.plateau.w, 0f, l.form)
                assertEquals("$win $p title size", t0[PlateauRows.Part.TITLE].sp, rows[PlateauRows.Part.TITLE].sp, 0.01f)
                assertEquals("$win $p ⏯", t0[PlateauRows.Part.PLAY].box.h, rows[PlateauRows.Part.PLAY].box.h, 0.01f)
                assertEquals("$win $p card height", k0.plateau.h, l.plateau.h, 0.6f)
            }
        }
    }

    /**
     * b83 item 1 (user's card 12-12 "미리보기 빼고 전체 플래토", replacing 2.5.0 round P1–P2's small plateau): a phone and
     * the 폴드 울트라 cover screen on their side rest on the ordinary full card, and no lyrics preview is drawn there.
     */
    @Test fun phoneOnItsSideRestsOnTheFullCardWithThePill() {
        for (win in listOf(WindowSpec(891f, 411f, Insets(24f, 0f)), WindowSpec(960f, 391f, Insets(24f, 0f)), WindowSpec(800f, 360f, Insets(24f, 0f)), WindowSpec(800f, 360f))) {
            val l = Layout.compute(win, Progress(open = 1f))
            assertEquals("$win", Classic.Form.PHONE_SIDE, l.form.kind)
            assertEquals("$win full card", 0f, l.plateauCompact, 0f)
            val r = Classic.rest(win.w, win.h, win.insets.top, win.insets.bottom, win.insets.gesture, false, win.density)
            assertEquals("$win the card where it rested before P2", r.card, l.plateau)
            assertEquals("$win the strip where it rested before P2", r.strip, l.strip)
            // (the user's card 12-12: no preview, the raised block's one-line pill MINI_LINE_GAP over the card instead,
            // left out where it would reach over the status bar + 4dp)
            assertTrue("$win the pill", l.previewPill)
            assertEquals("$win the pill's foot", l.plateau.t - PlateauRows.MINI_LINE_GAP, l.preview.b, 0.01f)
            val room = l.plateau.t - PlateauRows.MINI_LINE_GAP - (win.insets.top + 4f)
            // (2.10.3, user 12-14 "요건 글자 너무 작네": the whole room up to the status bar + 4dp, for a line of its own size;
            // was one raised-block row tall)
            val h = if (room < Layout.PILL_MIN) 0f else room
            assertEquals("$win the pill up to the status bar", h, l.preview.h, 0.01f)
            assertTrue("$win the pill clear of the status bar", l.preview.h == 0f || l.preview.t >= win.insets.top + 4f - 0.01f)
        }
    }

    /**
     * 2.5.0 round Q2 (user 12-09, a bar phone on its side with the lyrics): the strip in the right half, the same margin
     * from the window's edge and from its middle (2.9.4: from right after the card instead); the first line under the list / Aa / Sing row. User 12-12 "하단바는 앨범
     * 크기만!": the folded card is the cover's width, under it (was: the strip's width, in the left half).
     */
    @Test fun phoneOnItsSideLyricsBarsMatch() {
        for (win in listOf(WindowSpec(891f, 411f, Insets(24f, 0f)), WindowSpec(800f, 360f))) {
            val l = Layout.compute(win, Progress(open = 1f, lyrics = 1f))
            val mid = win.w / 2f
            val m = Classic.TWO_COL_M
            assertTrue("$win card ${l.plateau} under the cover ${l.cover}", near(l.plateau.l, maxOf(l.cover.l, m)) && near(l.plateau.r, l.cover.r))
            // (2.9.4, user 12-14 "지금 재생중 정렬" + "ㅇㅇ" to the mockup: the strip starts right after the card, 2 × TWO_COL_M,
            // no empty middle. Was: the strip from the middle + TWO_COL_M)
            assertTrue("$win strip ${l.strip} after the card ${l.plateau}", near(l.strip.l, minOf(l.plateau.r + 2f * m, mid + m)) && near(l.strip.r, win.w - m) &&
                l.strip.l < mid)
            // (2.10.2, user 12-14 "이제 가로 가사칸 먹는게 이상한데": the lines take the strip's width, starting where its cover does)
            assertTrue("$win the lines from the strip's cover ${l.lyrics} ${l.strip}", near(l.lyrics.l + LyricsLook.LINE_IN, l.strip.l + Layout.STRIP_ART_IN))
            assertTrue("$win the lines clear of the cover ${l.lyrics} ${l.cover}", l.lyrics.l >= l.cover.r + m)
            assertTrue("$win the lines under the buttons ${l.lyrics} ${l.chips}", l.lyrics.t >= l.chips.b - Layout.CHIP_FOOT - 0.5f)
        }
    }

    /**
     * 2.5.0 round Q1 (user 12-09 "ㅇㅇ"): on the unfolded screen on its side the card and the strip stand Classic.TWO_COL_M
     * from the window's edge and from its middle, at rest and with the lyrics open, and the cover's melt ends before them.
     */
    @Test fun twoColumnsOneMarginAndTheMeltShortOfIt() {
        for (win in listOf(WindowSpec(823f, 707f), WindowSpec(933f, 704f))) for (ly in listOf(0f, 1f)) {
            val l = Layout.compute(win, Progress(open = 1f, expand = 1f, lyrics = ly))
            assertEquals("$win", Classic.Form.TWO_COL, l.form.kind)
            val mid = win.w / 2f
            val m = Classic.TWO_COL_M
            if (ly == 0f) assertTrue("$win rest card ${l.plateau}", near(l.plateau.l, mid + m) && near(l.plateau.r, win.w - m))
            else assertTrue("$win lyrics card ${l.plateau}", near(l.plateau.l, m) && near(l.plateau.r, mid - m))
            assertTrue("$win strip ${l.strip}", near(l.strip.l, mid + m) && near(l.strip.r, win.w - m))
            assertTrue("$win melt ${l.stageMelt}", l.stageMelt <= Classic.TWO_COL_MELT + 0.01f && l.stage!!.r <= mid + m - 0.5f)
        }
    }

    /**
     * 12-25 (user's card "B 폴드 울트라 세로 모양", in place of 12-08's two columns, 2.5.0 round T1): the tablet's wide player
     * beside the pages rests as the unfolded 폴드 울트라 upright (the cover centred at the top, the card and the strip under it, the
     * strip as wide as there), in its own place since 12-27, as wide as the cover (at 2/3 before, then at 1/2); with the lyrics it
     * is in the wider one, half the cover's, so page | cover | lyrics are a third each of what the column beside them leaves (T3, 12-28).
     */
    @Test fun tabletPaneBesideThePagesRestsAsTheUprightScreen() {
        val win = WindowSpec(1400f, 876f, density = 2f)
        val (own, twoThirds) = SplitShare.lines(WindowKind.TABLET_SPLIT, win)
        val rest = Layout.compute(win, Progress(open = 1f), share = own, stripShow = StripShow.AUTO)
        val pane = rest.pane
        assertEquals("as wide as its cover", rest.cover.w, pane.w, 0.1f)
        val mid = pane.l + pane.w / 2f
        assertEquals(Classic.Form.V4, rest.form.kind)
        assertEquals("the cover centred", mid, rest.cover.cx, 0.5f)
        assertTrue("the cover large, no wider than there ${rest.cover}", rest.cover.w > 400f && rest.cover.w <= 560.5f)
        assertTrue("the card under it ${rest.plateau} ${rest.cover}", rest.plateau.t >= rest.cover.b - 0.5f && near(rest.plateau.cx, mid, 0.5f))
        assertTrue("the strip under the card ${rest.strip}", rest.strip.t >= rest.plateau.b - 0.5f && near(rest.strip.cx, mid, 0.5f) && rest.strip.b <= pane.b)
        assertEquals("auto shows it there", 1f, rest.stripAlpha, 0f)
        val ly = Layout.compute(win, Progress(open = 1f, lyrics = 1f), share = twoThirds)
        val col = ly.pane.l + ly.pane.w / 2f
        assertTrue("lyrics: the cover's half ${ly.cover} ${ly.lyrics}", ly.cover.r <= col + 0.5f && ly.lyrics.l >= col - 0.5f && ly.plateau.r <= col + 0.5f)
        assertEquals("1:1:1: page | cover | lyrics a third each beside the column", win.w - (win.w - SplitShare.BAND - LibraryColumn.RAIL_W) / 3f, col, 0.5f)
    }
}
