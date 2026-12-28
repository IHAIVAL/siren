package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The colour of the gap between the pages and the player ([CardsGround]) is worked out point by point: it is the one home's ground is drawn in there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w800dp-h600dp-mdpi")
class CardsGroundTest {
    private fun same(dark: Boolean) {
        val bg = Look(dark).bg
        val cols = AlbumWash.three(listOf(0xFF2E8B57.toInt(), 0xFFE08030.toInt(), 0xFF3050C0.toInt()), dark)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize().background(bg).albumWash(Wash { cols }, dark)) }
        Frames.run(100)
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); act.finish()
        val w = b.width.toFloat(); val h = b.height.toFloat()
        for (kx in listOf(0.02f, 0.3f, 0.65f, 0.99f)) for (ky in listOf(0.02f, 0.25f, 0.5f, 0.75f, 0.98f)) {
            val x = (w * kx).toInt(); val y = (h * ky).toInt()
            val drawn = b.getPixel(x, y); val said = AlbumWash.at(cols, dark, bg, x + 0.5f, y + 0.5f, w, h).toArgb()
            for (s in listOf(16, 8, 0)) assertTrue("dark $dark at $kx, $ky: drawn ${Integer.toHexString(drawn)}, said ${Integer.toHexString(said)}", abs((drawn shr s and 255) - (said shr s and 255)) <= 5)
        }
    }

    @Test fun itIsHomesGroundInTheLight() = same(false)
    @Test fun andInTheDark() = same(true)
    @Test fun withNoWashItIsTheThemesColour() = assertEquals(Color(0xFFF2F2F5), AlbumWash.at(List(3) { Color.Transparent }, false, Color(0xFFF2F2F5), 5f, 5f, 100f, 100f))
}
