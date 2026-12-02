package com.oneuibook.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.View
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Glass panels (user 2026-12-02, "아래 패널들 테두리 유광이 애플느낌을 계속 줌 / 내부 입자를 굵게하고 앨범 강조색 그라데이션
 * 블러를 넣기"): no light rim in the dark theme, a coarse grain inside, and the playing cover's colours washed through.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FrostedPanelTest {
    private val savedDensity = Ui.density
    private val savedDark = Ui.dark
    private val savedWash = Glass.wash

    @After fun restore() { Ui.density = savedDensity; Ui.dark = savedDark; Glass.wash = savedWash }

    private val bg = 0xFF202024.toInt()

    private fun panel(): Bitmap {
        val s = Glass.Surface()
        s.rawTint = true
        s.tint = bg
        s.shadowAlpha = 0f
        s.strokeColor = 0x5CFFFFFF
        s.shapes(RectF(20f, 20f, 380f, 280f), 48f, null, 0f, null, 0f)
        val b = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(bg)
        s.draw(c, View(RuntimeEnvironment.getApplication()), null)
        return b
    }

    private fun lum(c: Int) = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3f

    private fun rowMean(b: Bitmap, y: Int, x0: Int, x1: Int): Float {
        var t = 0f
        for (x in x0 until x1) t += lum(b.getPixel(x, y))
        return t / (x1 - x0)
    }

    @Test fun darkPanelHasNoLightRim() {
        Ui.density = 3f
        Ui.dark = true
        Glass.wash = null
        val b = panel()
        val edge = rowMean(b, 20, 120, 280)
        val inside = rowMean(b, 80, 120, 280)
        assertTrue("top edge $edge vs inside $inside: no light rim", edge - inside < 6f)
    }

    /**
     * (User 2026-12-02: the first grain, 1.6dp square cells scaled up, read as a cheap marble; "FROSTED GLASS 구현법
     * 검색좀 해봐": the usual recipe draws its noise at its own resolution at a few percent.) The grain shows, its tile
     * repeats every 128 screen pixels (one texel per pixel, never scaled up), and it stays faint.
     */
    @Test fun grainIsFaintAndNeverScaledUp() {
        Ui.density = 3f
        Ui.dark = true
        Glass.wash = null
        val b = panel()
        val values = HashSet<Int>()
        var lo = 255f
        var hi = 0f
        var sum = 0f
        var n = 0
        var repeats = 0
        for (y in 100 until 200) for (x in 100 until 230) {
            val p = b.getPixel(x, y)
            values.add(p)
            val l = lum(p)
            lo = minOf(lo, l); hi = maxOf(hi, l); sum += l; n++
            if (p == b.getPixel(x + 128, y)) repeats++
        }
        val mean = sum / n
        var dev = 0f
        for (y in 100 until 200) for (x in 100 until 230) dev += Math.abs(lum(b.getPixel(x, y)) - mean)
        dev /= n
        assertTrue("grain shows (${values.size} shades)", values.size > 4)
        assertTrue("one texel per pixel: the tile repeats every 128px (${repeats * 100 / n}%)", repeats > n * 0.98)
        assertTrue("faint: mean deviation $dev / 255", dev <= 4f)
        assertTrue("faint: range ${hi - lo} / 255", hi - lo <= 16f)
    }

    @Test fun coverColourWashesThroughThePanel() {
        Ui.density = 3f
        Ui.dark = true
        Glass.wash = null
        val plain = panel()
        Glass.setWash(IntArray(4) { 0xFFE03030.toInt() })
        val washed = panel()
        // the bottom left corner (where the point colour comes from) turns red
        var dr = 0f
        for (y in 220 until 260) for (x in 60 until 120) dr += Color.red(washed.getPixel(x, y)) - Color.red(plain.getPixel(x, y))
        dr /= 40f * 60f
        assertTrue("red rises by $dr", dr > 12f)
    }
}
