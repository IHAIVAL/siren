package com.oneuibook.siren.next.desktop

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

/** The PC's stand-in for Android's Bitmap as Compose draws it: its pixels are copied when they are first shown, and only then. */
class BitmapShownTest {
    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()
    private fun at(b: Bitmap) = b.asImageBitmap().asSkiaBitmap().getColor(5, 5)

    @Test fun `what was made ready is not copied again as it is drawn`() {
        val b = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        Canvas(b).drawColor(red)
        b.prepareToDraw()
        val one = b.asImageBitmap()
        assertSame(one, b.asImageBitmap())
        assertEquals(red, at(b))
    }

    @Test fun `drawn on again it shows the new pixels, and what is on screen keeps its own`() {
        val b = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(red)
        val one = b.asImageBitmap()
        c.drawColor(blue)
        assertNotSame(one, b.asImageBitmap())
        assertEquals(blue, at(b))
        assertEquals(red, one.asSkiaBitmap().getColor(5, 5))
        val still = Bitmap.createBitmap(b, 0, 0, 40, 40)
        val two = still.asImageBitmap()
        still.setPixel(5, 5, green)
        assertEquals(green, at(still))
        assertEquals(blue, two.asSkiaBitmap().getColor(5, 5))
    }
}
