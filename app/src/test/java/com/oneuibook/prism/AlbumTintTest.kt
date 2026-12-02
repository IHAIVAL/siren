package com.oneuibook.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Explore page's album-colour wash (AlbumTint). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlbumTintTest {
    private val savedDensity = Ui.density
    private val savedAccent = Ui.ACCENT
    private val savedDark = Ui.dark

    @After fun restore() {
        Ui.density = savedDensity; Ui.ACCENT = savedAccent; Ui.dark = savedDark
    }

    @Test fun exploreTintWashesTheTopOnly() {
        Ui.density = 3f
        Ui.dark = true
        // a red-and-blue cover: red is the point colour, blue (farthest hue) the sub colour
        val pc = AlbumTint.pick(intArrayOf(0xFFD03030.toInt(), 0xFF803030.toInt(), 0xFF3040C0.toInt(), 0xFF402020.toInt()))
        assertTrue("point is red (${Integer.toHexString(pc[0])})", Color.red(pc[0]) > Color.blue(pc[0]))
        assertTrue("sub is blue (${Integer.toHexString(pc[1])})", Color.blue(pc[1]) > Color.red(pc[1]))
        val t = AlbumTint()
        t.setColors(pc[0], pc[1])
        t.finish()
        val w = Ui.dp(400f); val h = Ui.dp(900f)
        t.setBounds(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        t.draw(Canvas(bmp))
        val top = bmp.getPixel(Ui.dp(40f), Ui.dp(10f))
        assertTrue("the top is tinted, softly (${Integer.toHexString(top)})",
            Color.alpha(top) in 20..(255 * 0.5f).toInt())
        assertEquals("nothing below the wash", 0, Color.alpha(bmp.getPixel(w / 2, Ui.dp(AlbumTint.HEIGHT_DP + 10f))))
        assertTrue("fades on the way down",
            Color.alpha(bmp.getPixel(Ui.dp(40f), Ui.dp(300f))) < Color.alpha(top))
    }

    /** Settings > Appearance can switch the wash off (user 2026-12-01: "그라데이션 블러 주는 옵션"); on by default. */
    @Test fun washCanBeSwitchedOff() {
        val app = RuntimeEnvironment.getApplication()
        Ui.density = 3f
        assertTrue("on by default", AlbumTint.enabled(app))
        MainActivity.prefs(app).edit().putBoolean(AlbumTint.PREF, false).commit()
        try {
            val t = AlbumTint()
            t.setColors(0xFFD03030.toInt(), 0xFF3040C0.toInt())
            t.finish()
            t.onPlayer(app)
            t.finish()
            val w = Ui.dp(400f)
            t.setBounds(0, 0, w, Ui.dp(600f))
            val bmp = Bitmap.createBitmap(w, Ui.dp(600f), Bitmap.Config.ARGB_8888)
            t.draw(Canvas(bmp))
            assertEquals("switched off: no wash", 0, Color.alpha(bmp.getPixel(Ui.dp(40f), Ui.dp(10f))))
        } finally {
            MainActivity.prefs(app).edit().remove(AlbumTint.PREF).commit()
        }
    }
}
