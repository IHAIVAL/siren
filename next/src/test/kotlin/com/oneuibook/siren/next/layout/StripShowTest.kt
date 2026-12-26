package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Now-playing bar §1 (user 12-20 "끄면 플레이리스트 버튼은 플러스 옆에, 재생기기는 …", card 02:27 KST "자동 / 항상 켬 / 항상 끔",
 * 02:26 "와이드 폴드 커버랑 스플릿뷰만 걱정이라...", 02:31 "둘다지 뭐 짧잖아"): the 재생 중 strip setting, and where the plateau
 * stands without the strip.
 */
class StripShowTest {
    private val bars = Insets(top = 24f, bottom = 24f)
    private val open = Progress(open = 1f)

    private val phone = WindowSpec(411f, 891f, bars)
    private val ultraCover = WindowSpec(369f, 905f, bars)
    private val wideCover = WindowSpec(475f, 751f, bars)
    private val phoneSide = WindowSpec(891f, 411f, bars)
    private val ultraInner = WindowSpec(707f, 823f, bars)
    private val ultraInnerSide = WindowSpec(823f, 707f, bars)
    private val tablet = WindowSpec(876f, 1400f, bars)

    private fun lay(win: WindowSpec, show: StripShow, p: Progress = open) = Layout.compute(win, p, stripShow = show)

    @Test fun theSettingIsReadBackAndAutoAtFirst() {
        assertEquals(StripShow.AUTO, StripShow.of(null))
        assertEquals(StripShow.AUTO, StripShow.of("nonsense"))
        for (v in StripShow.entries) assertEquals(v, StripShow.of(v.key))
    }

    @Test fun autoHidesItOnlyWhereThePaneIsShort() {
        val a = StripShow.AUTO
        assertTrue("bar phone upright", a.shows(WindowKind.of(phone), inSplit = false, multiWindow = false))
        assertTrue("bar phone on its side (user: 폰가로도 엥간하면 표시)", a.shows(WindowKind.of(phoneSide), false, false))
        assertTrue("폴드 울트라 cover screen", a.shows(WindowKind.of(ultraCover), false, false))
        assertTrue("an unfolded screen's whole window", a.shows(WindowKind.of(ultraInner), false, false))
        assertTrue("the tablet upright", a.shows(WindowKind.of(tablet), false, false))
        assertFalse("와이드 폴드 cover screen", a.shows(WindowKind.of(wideCover), false, false))
        assertFalse("the player beside the pages, its pane not known", a.shows(WindowKind.of(ultraInner), inSplit = true, multiWindow = false))
        assertFalse("a window shared with another app", a.shows(WindowKind.of(phone), inSplit = false, multiWindow = true))
        for (k in WindowKind.entries) for (s in listOf(false, true)) for (mw in listOf(false, true)) {
            assertTrue("on is on everywhere", StripShow.ON.shows(k, s, mw))
            assertFalse("off is off everywhere", StripShow.OFF.shows(k, s, mw))
        }
    }

    /**
     * 3.6.0 item 2 (user 12-20 "폴드 울트라 스플릿뷰에서 자동 켰을때 지금 재생중 안나오는거 수정"): auto judges a split or
     * shared window's pane by its shape (one column, less than 1.75 times as tall as wide: none), not by its being there.
     * The plan's table (420dpi panes).
     */
    @Test fun autoJudgesASplitPaneByItsShape() {
        val a = StripShow.AUTO
        val inner = WindowKind.of(ultraInner)
        fun pane(w: Float, h: Float) = Box(0f, 0f, w, h)
        assertTrue("폴드 울트라 upright split 353×823", a.shows(inner, inSplit = true, multiWindow = false, pane = pane(353f, 823f)))
        assertFalse("폴드 울트라 split on its side 411×707", a.shows(WindowKind.of(ultraInnerSide), true, false, pane(411f, 707f)))
        assertFalse("와이드 폴드 split on its side 466×704", a.shows(WindowKind.of(WindowSpec(933f, 704f, bars)), true, false, pane(466f, 704f)))
        assertFalse("와이드 폴드 cover screen (as before)", a.shows(WindowKind.of(wideCover), false, false, pane(475f, 751f)))
        assertTrue("the tablet's one-column split pane 467×876", a.shows(WindowKind.TABLET_SPLIT, true, false, pane(467f, 876f)))
        assertTrue("the tablet's wide split pane (12-25: as the 폴드 울트라 upright)", a.shows(WindowKind.TABLET_SPLIT, true, false, pane(933f, 876f), wide = true))
        assertFalse("shared with another app, top and bottom (폴드 울트라)", a.shows(WindowKind.of(WindowSpec(707f, 411f, bars)), false, true, pane(707f, 411f)))
        // (through the layout: the 폴드 울트라's upright split has it now, its split on its side still none)
        assertEquals(1f, lay(ultraInner, StripShow.AUTO, Progress(open = 1f, expand = 0f)).stripAlpha, 0.001f)
        assertEquals(0f, lay(ultraInnerSide, StripShow.AUTO, Progress(open = 1f, expand = 0f)).stripAlpha, 0.001f)
    }

    @Test fun offThePlateauStandsOnTheStripsFootLine() {
        for (win in listOf(phone, ultraCover, phoneSide, tablet, WindowSpec(933f, 704f, bars))) {
            val on = lay(win, StripShow.ON)
            val off = lay(win, StripShow.OFF)
            assertEquals("$win: the strip shows with it on", 1f, on.stripAlpha, 0.001f)
            assertEquals("$win: none with it off", 0f, off.stripAlpha, 0.001f)
            assertEquals("$win: the card's foot where the strip's was", on.strip.b, off.plateau.b, 0.01f)
            assertEquals("$win: the card keeps its height", on.plateau.h, off.plateau.h, 0.01f)
            assertEquals("$win: the cover stays", on.cover.t, off.cover.t, 0.01f)
            if (on.preview.h > 1f) assertEquals("$win: the preview comes down with the card", on.plateau.t - on.preview.b, off.plateau.t - off.preview.b, 0.01f)
            assertTrue("$win: the card's rows know the strip is off", off.form.bare)
            assertFalse(on.form.bare)
        }
    }

    @Test fun offTheQueueSheetStillHasTheStripAsItsHead() {
        val off = lay(phone, StripShow.OFF, Progress(open = 1f, sheet = 1f))
        val on = lay(phone, StripShow.ON, Progress(open = 1f, sheet = 1f))
        assertEquals("the sheet's head shows", 1f, off.stripAlpha, 0.001f)
        assertEquals("where it is with the strip on", on.strip, off.strip)
        // (half way it comes up from under the plateau, never from where the strip would stand)
        val half = lay(phone, StripShow.OFF, Progress(open = 1f, sheet = 0.5f))
        assertTrue(half.strip.t > lay(phone, StripShow.ON, Progress(open = 1f, sheet = 0.5f)).strip.t)
    }

    @Test fun autoInTheSplitComesWithTheWholeWindow() {
        // (the 폴드 울트라 inner: beside the pages no strip, the whole window has it; on the way it fades in as the card moves)
        val split = lay(ultraInnerSide, StripShow.AUTO, Progress(open = 1f, expand = 0f))
        val full = lay(ultraInnerSide, StripShow.AUTO, Progress(open = 1f, expand = 1f))
        val half = lay(ultraInnerSide, StripShow.AUTO, Progress(open = 1f, expand = 0.5f))
        assertEquals(0f, split.stripAlpha, 0.001f)
        assertEquals(1f, full.stripAlpha, 0.001f)
        assertEquals(0.5f, half.stripAlpha, 0.01f)
        assertTrue("the split's card on the strip's foot line", split.form.bare)
        assertFalse(full.form.bare)
    }

    @Test fun autoOnTheWideFoldsCoverScreenGivesTheCoverTheRoom() {
        val auto = lay(wideCover, StripShow.AUTO)
        val on = lay(wideCover, StripShow.ON)
        assertEquals(0f, auto.stripAlpha, 0.001f)
        assertTrue("the cover may grow down to the lower card (${auto.cover} vs ${on.cover})", auto.cover.h > on.cover.h)
        assertTrue("never under the card", auto.cover.b <= auto.plateau.t + 0.01f)
        assertEquals("the bar phone keeps it", 1f, lay(phone, StripShow.AUTO).stripAlpha, 0.001f)
        // (3.6.0: a shared window is judged by its shape: the phone's half, top and bottom, has none; a tall one keeps it)
        assertEquals("…and a phone shared with another app has none", 0f, lay(WindowSpec(411f, 440f, bars, multiWindow = true), StripShow.AUTO).stripAlpha, 0.001f)
        assertEquals("…but a tall shared window keeps it", 1f, lay(phone.copy(multiWindow = true), StripShow.AUTO).stripAlpha, 0.001f)
    }

    @Test fun twoColumnsOffTheCardsFootIsOnTheCoversFoot() {
        val r = Classic.rest(823f, 707f, 24f, 24f, 24f, false, 2.625f, strip = false)
        assertEquals(Classic.Form.TWO_COL, r.form)
        assertEquals(r.cover.b, r.card.b, 0.01f)
        assertEquals(r.card.t - 12f, r.preview.b, 0.01f)
    }

    @Test fun theCardsRowsWithoutTheStrip() {
        for (form in listOf(PlateauRows.Form(), PlateauRows.Form(Classic.Form.TWO_COL, 230f), PlateauRows.Form(Classic.Form.V4, 230f))) {
            val w = 395f
            val bare = PlateauRows.of(w, 0f, form.copy(bare = true))
            val plain = PlateauRows.of(w, 0f, form)
            val q = bare[PlateauRows.Part.QUEUE]
            val plus = bare[PlateauRows.Part.ACTIONS]
            val dev = bare[PlateauRows.Part.DEVICE]
            val artist = bare[PlateauRows.Part.ARTIST]
            assertEquals("${form.kind}: the queue button shows", 1f, q.alpha, 0f)
            assertEquals("${form.kind}: left of ＋, as big", plus.box.l, q.box.r, 0.01f)
            assertEquals(plus.box.h, q.box.h, 0.01f)
            assertEquals("${form.kind}: the output on the artist's line", artist.box.cy, dev.box.cy, 0.01f)
            assertEquals(1f, dev.alpha, 0f)
            assertEquals("${form.kind}: its right edge the remaining time's", bare[PlateauRows.Part.REMAIN].box.r, dev.box.r, 0.01f)
            assertTrue("${form.kind}: the title's row ends before the queue button", bare[PlateauRows.Part.TITLE].box.r <= q.box.l + 0.01f)
            assertEquals("${form.kind}: with the strip both hidden", 0f, plain[PlateauRows.Part.QUEUE].alpha, 0f)
            assertEquals(0f, plain[PlateauRows.Part.DEVICE].alpha, 0f)
            assertEquals("${form.kind}: nothing else moves", plain[PlateauRows.Part.PLAY].box, bare[PlateauRows.Part.PLAY].box)
            assertEquals(plain[PlateauRows.Part.BAR].box, bare[PlateauRows.Part.BAR].box)
            assertEquals(plain.height, bare.height, 0f)
        }
        // (the raised block and the folded card have neither)
        val mini = PlateauRows.of(395f, 1f, PlateauRows.Form(bare = true))
        assertEquals(0f, mini[PlateauRows.Part.QUEUE].alpha, 0f)
        assertEquals(0f, mini[PlateauRows.Part.DEVICE].alpha, 0f)
    }
}
