package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): with the setting on, the full card is [Classic.VOL_ROW] taller at
 * its foot and the volume bar stands under the buttons, as wide as the seek bar; its foot and the strip stay, everything over
 * the buttons goes up by the row. A phone on its side and the raised / lyrics forms have none.
 */
class VolumeBarLayoutTest {
    private val gestures = Insets(top = 24f, bottom = 0f, gesture = 24f)
    private val bars = Insets(top = 24f, bottom = 24f)
    private val all = listOf(WindowSpec(411f, 891f, gestures), WindowSpec(369f, 905f, gestures), WindowSpec(475f, 751f, gestures),
        WindowSpec(704f, 933f, gestures), WindowSpec(876f, 1400f, gestures), WindowSpec(707f, 823f, bars), WindowSpec(823f, 707f, bars),
        WindowSpec(891f, 411f, gestures), WindowSpec(1400f, 876f, bars))
    private val withBar = setOf(Classic.Form.BLEED, Classic.Form.BLEED_SIDE, Classic.Form.V4, Classic.Form.TWO_COL)

    private fun rows(l: PlayerLayout) = PlateauRows.of(l.plateau.w, 0f, l.form)

    @Test fun theBarStandsUnderTheButtons() {
        val seen = mutableSetOf<Classic.Form>()
        for (win in all) for (e in floatArrayOf(0f, 1f)) for (face in listOf(true, false)) {
            val kind = WindowKind.of(win)
            if (e > 0f && !kind.split) continue
            val p = Progress(open = 1f, expand = e)
            val off = Layout.compute(win, p, face = face)
            val on = Layout.compute(win, p, face = face, volume = true)
            val tag = "$win e=$e face=$face ${off.form.kind}"
            // (its line stays; where the cover ends at the card's top, the 와이드 폴드's inner screen, the cover is a row
            // smaller and the card and the strip, the cover's width, with it)
            assertEquals("the strip's line stays on $tag", off.strip.t, on.strip.t, 0.01f)
            assertEquals(off.strip.b, on.strip.b, 0.01f)
            assertTrue("the cover never under the card on $tag", on.cover.b <= on.plateau.t + 0.5f || off.cover.b > off.plateau.t + 0.5f)
            val r0 = rows(off)
            assertEquals("no bar without the setting on $tag", 0f, r0[Part.VOLUME].alpha, 0f)
            if (off.form.kind !in withBar) {
                assertEquals("none on $tag", off.plateau, on.plateau)
                assertEquals(0f, rows(on)[Part.VOLUME].alpha, 0f)
                continue
            }
            seen += off.form.kind
            val r1 = rows(on)
            assertEquals("the card's foot stays on $tag", off.plateau.b, on.plateau.b, 0.6f)
            assertEquals("the card a row taller on $tag", off.plateau.h + Classic.VOL_ROW, on.plateau.h, 0.6f)
            assertEquals(on.plateau.h, r1.height, 0.6f)
            assertEquals("⏯ a row higher on $tag", off.plateau.t + r0[Part.PLAY].box.cy - Classic.VOL_ROW, on.plateau.t + r1[Part.PLAY].box.cy, 0.6f)
            val v = r1[Part.VOLUME]
            assertEquals(1f, v.alpha, 0f)
            assertTrue("inside the card on $tag: ${v.box} h=${r1.height}", v.box.b <= r1.height + 0.5f)
            val play = r1[Part.PLAY]
            assertTrue("under ⏯'s glyph on $tag", v.box.cy - 10f >= play.box.cy + play.sp / 2f + 4f)
            assertEquals("the seek bar's ends on $tag", r1[Part.BAR].box.l, v.box.l, 0.01f)
            assertEquals(r1[Part.BAR].box.r, v.box.r, 0.01f)
            // (with the face off the rows widen together)
            val wide = PlateauRows.widen(r1, on.plateau.w, 1f)
            assertEquals(wide[Part.BAR].box.l, wide[Part.VOLUME].box.l, 0.01f)
            assertEquals(wide[Part.BAR].box.r, wide[Part.VOLUME].box.r, 0.01f)
            // (raised: none)
            assertEquals(0f, PlateauRows.of(on.plateau.w, 1f, on.form)[Part.VOLUME].alpha, 0f)
        }
        assertTrue("forms checked: $seen", seen.containsAll(withBar))
    }
}
