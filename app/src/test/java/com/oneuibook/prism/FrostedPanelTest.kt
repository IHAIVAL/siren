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
 * 블러를 넣기"): no light rim in the dark theme and the playing cover's colours washed through (the grain was taken out again).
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

    /** (User 2026-12-02, "플래토 그레인 효과 뺘 그냥 이상해") No grain: without a cover's wash the panel is one even colour. */
    @Test fun noGrain() {
        Ui.density = 3f
        Ui.dark = true
        Glass.wash = null
        val b = panel()
        val ref = b.getPixel(200, 150)
        for (y in 100 until 200) for (x in 100 until 300)
            assertTrue("one even colour at $x,$y", b.getPixel(x, y) == ref)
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

    /** (User 2026-12-02, approved) A dark or muddy cover still tints the glass; a grey stays grey. */
    @Test fun washColoursShowOnDarkCovers() {
        val hsv = FloatArray(3)
        Color.colorToHSV(Glass.washColour(0xFF2A1A14.toInt()), hsv)   // a dark brown
        assertTrue("bright enough (${hsv[2]})", hsv[2] >= 0.58f - 0.01f)
        assertTrue("coloured enough (${hsv[1]})", hsv[1] >= 0.48f - 0.01f)
        Color.colorToHSV(Glass.washColour(0xFF303030.toInt()), hsv)   // a grey
        assertTrue("a grey stays grey (${hsv[1]})", hsv[1] < 0.05f)
    }
}
