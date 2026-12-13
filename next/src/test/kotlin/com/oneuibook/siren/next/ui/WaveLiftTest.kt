package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * b68 item 4 (user 12-07 23:18 KST "그걸로 하고"): the bar's wave stays low only where the artist's name is drawn, back to
 * its own height over 20dp past the name's end, one rule for every card (W1–W3).
 */
class WaveLiftTest {
    private val d = 2.625f
    /** The 16.5sp artist line: about 22dp high, baseline about 17.5dp from its top. */
    private val lineH = 22f
    private val baseline = 17.5f
    private val maxAmp = 23f * d

    private fun liftOn(kind: Classic.Form, w: Float, nameW: Float): WaveLift? {
        val r = PlateauRows.of(w, 0f, PlateauRows.Form(kind))
        return WaveLift.of(r[Part.ARTIST].box, nameW, lineH, baseline, r[Part.BAR].box, d)
    }

    @Test fun phoneCardKeepsTheWaveUnderTheNameTwoDpBelowTheLetters() {
        val w = 395f
        val r = PlateauRows.of(w, 0f, PlateauRows.Form(Classic.Form.BLEED))
        val artist = r[Part.ARTIST].box
        val bar = r[Part.BAR].box
        val lift = liftOn(Classic.Form.BLEED, w, 120f)
        assertNotNull(lift)
        lift!!
        val foot = artist.cy - lineH / 2f + baseline + (lineH - baseline) / 2f
        val line = bar.cy
        // (2.5.2 PG1, user 12-12 "재생바와 아티스트 사이 간격 복구": the bar is 72dp under the title again, so on the phone
        // card the wave's whole height stays clear of the name; was b67's closer bar, cap < maxAmp)
        assertTrue("the wave is never held down under the name on the phone card: cap ${lift.cap / d}dp", lift.cap >= maxAmp)
        val base = line * d
        for (layer in 0 until 3) for (ph in 0 until 12) {
            val amp = maxAmp * (1 - layer * .14f)
            val len = (bar.w) * d
            val pts = wavePoints(len, base, amp, ph * 0.53, layer, lift)
            for (i in 0 until pts.size / 4) {
                val x = pts[i * 4]
                if (x < lift.x0 || x > lift.x1) continue
                val top = minOf(pts[i * 4 + 1], pts[i * 4 + 2], pts[i * 4 + 3])
                // (in the card's dp: the top never above the letters' foot + 2dp)
                assertTrue("layer $layer x=${x / d} top=${top / d} foot=$foot", top / d >= foot + WaveLift.GAP_DP - 0.05f)
            }
        }
    }

    @Test fun past20dpBeyondTheNameTheWaveIsAsBefore() {
        val lift = liftOn(Classic.Form.BLEED, 395f, 120f)!!
        val len = 363f * d
        for (layer in 0 until 3) {
            val amp = maxAmp * (1 - layer * .14f)
            val plain = wavePoints(len, 100f, amp, 1.1, layer)
            val low = wavePoints(len, 100f, amp, 1.1, layer, lift)
            for (i in 0 until plain.size / 4) {
                val x = plain[i * 4]
                // (both the point and the curve into it beyond the way back)
                if (x - len / (plain.size / 4 - 1) < lift.x1 + WaveLift.FADE_DP * d + 1f) continue
                for (j in 1..3) assertEquals("layer $layer x=${x / d}", plain[i * 4 + j], low[i * 4 + j], 0.01f)
            }
        }
    }

    @Test fun noStepAtTheNameEnd() {
        val lift = liftOn(Classic.Form.BLEED, 395f, 120f)!!
        var prev = lift.k(lift.x1, maxAmp)
        var x = lift.x1
        while (x < lift.x1 + WaveLift.FADE_DP * d + 4f) {
            x += 0.5f
            val k = lift.k(x, maxAmp)
            assertTrue("x=$x $prev → $k", k >= prev - 1e-5f && k - prev < 0.03f)
            prev = k
        }
        assertEquals(1f, prev, 1e-5f)
    }

    @Test fun wideCardsWhereTheBarIsFarFromTheNameAreUnchanged() {
        for (kind in listOf(Classic.Form.V4, Classic.Form.TWO_COL, Classic.Form.STAGE)) {
            val lift = liftOn(kind, 460f, 140f) ?: continue
            val len = 400f * d
            for (layer in 0 until 3) {
                val amp = maxAmp * (1 - layer * .14f)
                if (lift.cap < amp) continue
                val plain = wavePoints(len, 100f, amp, 0.7, layer)
                val low = wavePoints(len, 100f, amp, 0.7, layer, lift)
                for (i in plain.indices) assertEquals("$kind layer $layer", plain[i], low[i], 0.01f)
            }
        }
    }

    @Test fun noNameNoLift() {
        val r = PlateauRows.of(395f, 0f, PlateauRows.Form(Classic.Form.BLEED))
        assertNull(WaveLift.of(r[Part.ARTIST].box, 0f, lineH, baseline, r[Part.BAR].box, d))
    }
}
