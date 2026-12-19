package com.oneuibook.siren.next.playlist

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.oneuibook.siren.next.art.CropMath
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** 3.3.0 E7 (docs/COVER_EDIT_PLAN.md 6): a shared playlist's cover is the square chosen on the edit screen, not the middle. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoverImageCutTest {
    @Test fun theChosenSquare() {
        val b = Bitmap.createBitmap(3000, 1000, Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            drawRect(0f, 0f, 1000f, 1000f, Paint().apply { color = Color.RED })
            drawRect(1000f, 0f, 3000f, 1000f, Paint().apply { color = Color.BLUE })
        }
        val left = CropMath.fit(3000, 1000, 1f, cx = 0f)
        val cut = CoverImage.cut(b, left)
        assertEquals(1000, cut.width); assertEquals(1000, cut.height)
        assertEquals(Color.RED, cut.getPixel(500, 500))
        val big = CoverImage.cut(Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888), CropMath.fit(4000, 3000, 1f))
        assertEquals(CoverImage.MAX_PX, big.width)
    }
}
