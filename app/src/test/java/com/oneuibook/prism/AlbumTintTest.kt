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

    @Test fun albumTintCoversTheScreenWithoutAnEdge() {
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
        // (user 2026-12-02 "탐색창 배경 블러 좀 더 과감하게 (삼성뮤직 원본만큼)": strongly coloured, no longer a faint tint)
        assertTrue("the top is strongly coloured (${Integer.toHexString(top)})", Color.alpha(top) >= (255 * 0.7f).toInt())
        assertTrue("in the point colour (${Integer.toHexString(top)})", Color.red(top) > Color.blue(top))
        val mid = bmp.getPixel(w / 2, h / 2)
        assertTrue("the middle is coloured too (${Integer.toHexString(mid)})", Color.alpha(mid) >= (255 * 0.5f).toInt())
        // (user 2026-12-02 "그라데이션 전체 화면으로 적용": the wash covers the whole screen and never ends in a line)
        val bottom = bmp.getPixel(w - Ui.dp(40f), h - Ui.dp(10f))
        assertTrue("the bottom is tinted too, in the sub colour (${Integer.toHexString(bottom)})",
            Color.alpha(bottom) >= 20 && Color.blue(bottom) > Color.red(bottom))
        for (x in intArrayOf(Ui.dp(10f), w / 2, w - Ui.dp(10f))) {
            var last = Color.alpha(bmp.getPixel(x, 0))
            for (y in 1 until h) {
                val now = Color.alpha(bmp.getPixel(x, y))
                assertTrue("no edge at x=$x y=$y ($last -> $now)", Math.abs(now - last) <= 3)
                last = now
            }
        }
    }

    /**
     * As bold as it is, the page's text reads on it (user 2026-12-02, Samsung Music's strength): over the page background,
     * black text at 10:1 or more in the light theme, white text at 8:1 or more in the dark one, everywhere on the screen,
     * for a vivid, a dark and a light cover.
     */
    @Test fun boldWashKeepsTextReadable() {
        Ui.density = 3f
        val covers = arrayOf(intArrayOf(0xFF22C55E.toInt(), 0xFF14B8A6.toInt(), 0xFFA3E635.toInt()),
            intArrayOf(0xFF1E1B4B.toInt(), 0xFF3B0764.toInt(), 0xFF7F1D1D.toInt()),
            intArrayOf(0xFFFDE68A.toInt(), 0xFFFBCFE8.toInt(), 0xFFFFFFFF.toInt()))
        for (dark in booleanArrayOf(false, true)) for (cv in covers) {
            Ui.dark = dark
            val t = AlbumTint()
            t.setColors(cv[0], cv[1], cv[2])
            t.finish()
            val w = Ui.dp(400f); val h = Ui.dp(900f)
            t.setBounds(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Ui.bg())
            t.draw(c)
            // (pictures for the comparison with Samsung Music's: build/outputs/ui-screens/album_wash_*.png)
            val dir = (System.getProperty("prism.output")?.let { java.io.File(it) } ?: java.io.File("build/outputs/ui-screens")).apply { mkdirs() }
            java.io.FileOutputStream(java.io.File(dir, "album_wash_${Integer.toHexString(cv[0] and 0xFFFFFF)}_${if (dark) "dark" else "light"}.png")).use {
                Bitmap.createScaledBitmap(bmp, w / 3, h / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            var x = 0
            while (x < w) {
                var y = 0
                while (y < h) {
                    val p = bmp.getPixel(x, y)
                    val k = Backdrops.contrast(p, Ui.text())
                    assertTrue("${if (dark) "dark" else "light"} ${Integer.toHexString(cv[0])}: text at $x,$y on ${Integer.toHexString(p)} is $k:1",
                        k >= if (dark) 8.0 else 10.0)
                    y += Ui.dp(20f)
                }
                x += Ui.dp(20f)
            }
        }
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
