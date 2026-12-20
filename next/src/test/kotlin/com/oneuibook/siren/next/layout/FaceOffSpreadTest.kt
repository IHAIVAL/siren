package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.6.2 (user 12-20 "플래토 껐을땐 플레이어 UI가 조금 더 위아래로 퍼져도 될거같은데... 아래 블러랑 걸려서 별로네", 폴드 울트라
 * cover screen, a tall Canvas clip whose soft foot ran through the buttons): with the plateau's face off the phone-shaped
 * card's transport stands [Classic.BARE_LIFT] higher over the strip, the rows spread by [Classic.BARE_CTRL_GAP] and
 * [Classic.BARE_TITLE_GAP]; nothing else moves, and the other cards stay as they were.
 */
class FaceOffSpreadTest {
    private val gestures = Insets(top = 24f, bottom = 0f, gesture = 24f)
    private val bars = Insets(top = 24f, bottom = 24f)
    private val all = listOf(WindowSpec(411f, 891f, gestures), WindowSpec(369f, 905f, gestures), WindowSpec(475f, 751f, gestures),
        WindowSpec(704f, 933f, gestures), WindowSpec(876f, 1400f, gestures), WindowSpec(707f, 823f, bars), WindowSpec(823f, 707f, bars),
        WindowSpec(891f, 411f, gestures), WindowSpec(1400f, 876f, bars))

    private fun at(lay: PlayerLayout, p: PlateauRows.Part): Box =
        PlateauRows.of(lay.plateau.w, 0f, lay.form)[p].box.offset(lay.plateau.l, lay.plateau.t)

    @Test fun theFaceOffSpreadsThePhoneShapedCard() {
        var spread = 0
        for (win in all) for (e in floatArrayOf(0f, 1f)) for (strip in listOf(StripShow.ON, StripShow.OFF)) {
            val kind = WindowKind.of(win)
            if (e > 0f && !kind.split) continue
            val p = Progress(open = 1f, expand = e)
            val on = Layout.compute(win, p, stripShow = strip)
            val off = Layout.compute(win, p, stripShow = strip, face = false)
            val tag = "$win e=$e $strip"
            assertEquals("the strip stays on $tag", on.strip, off.strip)
            // (and where the cover ends at the card's top, the 와이드 폴드's inner screen upright: the cover would shrink)
            if (on.form.kind != Classic.Form.BLEED && on.form.kind != Classic.Form.BLEED_SIDE || !off.form.spread) {
                assertEquals("other cards as they were on $tag", on.plateau, off.plateau)
                assertEquals(on.cover, off.cover)
                continue
            }
            spread++
            assertTrue("no spread with the face on $tag", !on.form.spread)
            val lift = Classic.BARE_LIFT
            assertEquals("the card's foot higher on $tag", on.plateau.b - lift, off.plateau.b, 0.6f)
            assertEquals("⏯ higher on $tag", at(on, PlateauRows.Part.PLAY).cy - lift, at(off, PlateauRows.Part.PLAY).cy, 0.6f)
            assertEquals("the bar higher on $tag", at(on, PlateauRows.Part.BAR).cy - lift - Classic.BARE_CTRL_GAP,
                at(off, PlateauRows.Part.BAR).cy, 0.6f)
            val up = lift + Classic.BARE_CTRL_GAP + Classic.BARE_TITLE_GAP
            assertEquals("the title higher on $tag", at(on, PlateauRows.Part.TITLE).t - up, at(off, PlateauRows.Part.TITLE).t, 0.6f)
            assertEquals("the preview with it on $tag", on.preview.b - up, off.preview.b, 0.6f)
            assertEquals("the card as much taller on $tag", on.plateau.h + Classic.BARE_CTRL_GAP + Classic.BARE_TITLE_GAP, off.plateau.h, 0.6f)
            // (every part inside the card: its touches land)
            val rows = PlateauRows.of(off.plateau.w, 0f, off.form)
            assertEquals(off.plateau.h, rows.height, 0.6f)
            for (pt in listOf(PlateauRows.Part.TITLE, PlateauRows.Part.BAR, PlateauRows.Part.SHUFFLE, PlateauRows.Part.REPEAT))
                assertTrue("$pt inside the card on $tag", rows[pt].box.t >= -0.5f && rows[pt].box.b <= rows.height + 0.5f)
            // (⏯'s glyph inside the card, as with the face)
            val play = rows[PlateauRows.Part.PLAY]
            assertTrue("⏯ inside on $tag", play.box.cy + play.sp / 2f <= rows.height + 0.5f)
            // (the cover never under the rows)
            val titleT = at(off, PlateauRows.Part.TITLE).t
            if (on.cover.b <= at(on, PlateauRows.Part.TITLE).t + 0.5f)
                assertTrue("the cover over the title on $tag: ${off.cover} $titleT", off.cover.b <= titleT + 0.5f)
        }
        assertTrue("phone-shaped cards checked: $spread", spread >= 6)
        // (the 폴드 울트라's cover screen and a phone always spread)
        for (win in listOf(WindowSpec(369f, 905f, gestures), WindowSpec(411f, 891f, gestures)))
            assertTrue("$win", Layout.compute(win, Progress(open = 1f), face = false).form.spread)
    }
}
