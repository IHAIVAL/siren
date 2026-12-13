package com.oneuibook.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The settings switch is One UI's (user 2026-12-01, "원ui 실제 토글 사용"): a 32 × 20dp capsule and a plain 16dp thumb. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OneUiSwitchTest {
    private val savedDensity = Ui.density
    private val savedAccent = Ui.ACCENT
    private val savedDark = Ui.dark

    @After fun restore() { Ui.density = savedDensity; Ui.ACCENT = savedAccent; Ui.dark = savedDark }

    private fun draw(on: Boolean): Bitmap {
        val t = Widgets.Toggle(RuntimeEnvironment.getApplication(), on)
        t.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        t.layout(0, 0, t.measuredWidth, t.measuredHeight)
        val b = Bitmap.createBitmap(t.measuredWidth, t.measuredHeight, Bitmap.Config.ARGB_8888)
        t.draw(Canvas(b))
        return b
    }

    @Test fun oneUiSwitch() {
        Ui.density = 3f
        Ui.dark = true
        Ui.ACCENT = 0xFF387AFF.toInt()
        val on = draw(true)
        val w = on.width; val cy = on.height / 2
        val right = w - Ui.dp(2f); val left = right - Ui.dp(32f)
        assertEquals("easy to hit: 64 × 36dp", Ui.dp(64f), w)
        assertEquals("nothing left of the 32dp track", 0, Color.alpha(on.getPixel(left - Ui.dp(1f), cy)))
        assertEquals("on: the accent track", Ui.ACCENT, on.getPixel(left + Ui.dp(5f), cy))
        assertEquals("on: the light thumb at the right", 0xFFFCFCFF.toInt(), on.getPixel(right - Ui.dp(10f), cy))
        assertEquals("a capsule: the corner is empty", 0, Color.alpha(on.getPixel(left + 1, cy - Ui.dp(10f) + 1)))
        assertEquals("20dp tall", 0, Color.alpha(on.getPixel(left + Ui.dp(16f), cy - Ui.dp(11f))))
        val off = draw(false)
        assertEquals("off: the grey track", 0xFF636368.toInt(), off.getPixel(right - Ui.dp(5f), cy))
        assertEquals("off: the thumb at the left, no ring", 0xFFFCFCFF.toInt(), off.getPixel(left + Ui.dp(10f), cy))
        assertTrue("thumb 16dp: the track shows 2dp inside the edge",
            off.getPixel(left + Ui.dp(10f), cy - Ui.dp(9f)) != 0xFFFCFCFF.toInt())
    }
}
