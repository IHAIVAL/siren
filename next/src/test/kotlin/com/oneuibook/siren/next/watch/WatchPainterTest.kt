package com.oneuibook.siren.next.watch

import android.graphics.Bitmap
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.state.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** 워치용 토대 (user 12-22 "중앙엔 맞춰", "지름의 85퍼센트"): the phone draws the square cover in the very middle of the watch's picture. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatchPainterTest {
    @Test fun theCoverIsInTheMiddle() {
        val art = Art(Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFFFF.toInt()) }, Palette(0xFF000000.toInt(), listOf(0xFFFFFFFF.toInt())))
        for (px in listOf(384, 432, 450, 480)) {
            val b = WatchPainter.picture(art, px)
            assertEquals(px, b.width); assertEquals(px, b.height)
            val c = px / 2
            fun edge(p: (Int) -> Int) = (0 until c).first { p(it) and 255 > 127 }
            val sides = listOf(edge { b.getPixel(it, c) }, edge { b.getPixel(px - 1 - it, c) }, edge { b.getPixel(c, it) }, edge { b.getPixel(c, px - 1 - it) })
            assertTrue("$px $sides", sides.max() - sides.min() <= 1)
            assertEquals(px * 0.075f, sides[0].toFloat(), 1f)
            assertTrue(WatchPainter.jpeg(art, px).size < WatchWire.MAX_BYTES)
        }
    }
}
