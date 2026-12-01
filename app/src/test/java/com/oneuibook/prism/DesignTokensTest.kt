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

/** Design tokens (docs/DESIGN_PLAN.md D0) and the One UI switch drawn from them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignTokensTest {
    private val savedDensity = Ui.density
    private val savedAccent = Ui.ACCENT
    private val savedDark = Ui.dark

    @After fun restore() {
        Ui.density = savedDensity; Ui.ACCENT = savedAccent; Ui.dark = savedDark
    }

    @Test fun floatingBarsAreFullCapsules() {
        Ui.density = 3f
        // the phone music bar (60dp) and the tablet row (52dp): One UI's 999dp floating radius = half the height
        assertEquals(Ui.dpf(30f), Design.capsuleR(Ui.dpf(Dock.PHONE_MINI_H_DP)), 0.01f)
        assertEquals(Ui.dpf(26f), Design.capsuleR(Ui.dpf(Dock.ROW_H)), 0.01f)
        assertEquals("One UI cards, dialogs and menus", 26f, Design.CARD_R_DP, 0f)
        assertEquals("the app's card radius is One UI's", Design.CARD_R_DP, Ui.cardRadius(), 0f)
        assertEquals("concentric inner corner", 20f, Design.nestedR(30f, 10f, 4f), 0f)
        assertEquals("never below the minimum", 4f, Design.nestedR(8f, 10f, 4f), 0f)
    }

    @Test fun springsAreM3eTokens() {
        // androidx material3 tokens 41.1.19
        assertEquals(380f, Design.SPATIAL[0], 0f); assertEquals(0.8f, Design.SPATIAL[1], 0f)
        assertEquals(800f, Design.SPATIAL_FAST[0], 0f); assertEquals(0.6f, Design.SPATIAL_FAST[1], 0f)
        assertEquals(700f, Design.STD_SPATIAL[0], 0f); assertEquals(0.9f, Design.STD_SPATIAL[1], 0f)
        assertEquals(1f, Design.EFFECTS[1], 0f)
        val s = Ui.spring(Design.SPATIAL, 0.002f)
        assertEquals(380f, s.stiffness, 0f)
        assertEquals(0.8f, s.damping, 0f)
    }

    @Test fun switchIsOneUiShaped() {
        Ui.density = 3f
        Ui.dark = false
        Ui.ACCENT = 0xFF387AFF.toInt()
        val ctx = RuntimeEnvironment.getApplication()
        for (on in listOf(false, true)) {
            val t = Widgets.Toggle(ctx, on)
            t.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            t.layout(0, 0, t.measuredWidth, t.measuredHeight)
            val bmp = Bitmap.createBitmap(t.width, t.height, Bitmap.Config.ARGB_8888)
            t.draw(Canvas(bmp))
            val right = t.width - Ui.dpf(2f)
            val cy = t.height / 2
            // the thumb sits at the track's end: its middle is the light fill, its edge the ring
            val thumbCx = if (on) right - Ui.dpf(10f) else right - Ui.dpf(Design.SWITCH_TRACK_W_DP) + Ui.dpf(10f)
            val fill = bmp.getPixel(thumbCx.toInt(), cy)
            assertTrue("thumb fill is light (${Integer.toHexString(fill)})", Color.red(fill) > 240 && Color.blue(fill) > 240)
            val ring = bmp.getPixel(thumbCx.toInt(), (cy - Ui.dpf(9f)).toInt())
            // the far half of the track, away from the thumb
            val farX = if (on) right - Ui.dpf(Design.SWITCH_TRACK_W_DP) + Ui.dpf(3f) else right - Ui.dpf(3f)
            val track = bmp.getPixel(farX.toInt(), cy)
            if (on) {
                assertTrue("on: accent track (${Integer.toHexString(track)})", Color.blue(track) > 200 && Color.red(track) < 120)
                assertTrue("on: accent ring (${Integer.toHexString(ring)})", Color.blue(ring) > 200 && Color.red(ring) < 120)
            } else {
                assertTrue("off: grey track (${Integer.toHexString(track)})",
                    Math.abs(Color.red(track) - Color.blue(track)) < 12 && Color.red(track) in 140..190)
            }
            // nothing drawn left of the 32dp switch
            val outside = bmp.getPixel((right - Ui.dpf(Design.SWITCH_TRACK_W_DP) - Ui.dpf(4f)).toInt(), cy)
            assertEquals("transparent outside the switch", 0, Color.alpha(outside))
        }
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
}
