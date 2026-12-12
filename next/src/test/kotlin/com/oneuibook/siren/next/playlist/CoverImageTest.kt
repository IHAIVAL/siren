package com.oneuibook.siren.next.playlist

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A picked photo made into a playlist cover (b83 item 9): centre square, at most 1024 a side, a JPEG. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoverImageTest {
    @Test fun theCentreSquareOfWideTallAndSquarePictures() {
        assertArrayEquals(intArrayOf(50, 0, 200), CoverImage.centreSquare(300, 200))
        assertArrayEquals(intArrayOf(0, 100, 300), CoverImage.centreSquare(300, 500))
        assertArrayEquals(intArrayOf(0, 0, 64), CoverImage.centreSquare(64, 64))
    }

    @Test fun aBigPhotoIsThinnedWhileReadButKeepsEnoughPixels() {
        assertEquals(1, CoverImage.sampleSize(1500, 1200))
        assertEquals(2, CoverImage.sampleSize(4032, 3024))
        assertEquals(4, CoverImage.sampleSize(8000, 6000))
        assertEquals(1, CoverImage.sampleSize(300, 200))
    }

    @Test fun aWidePhotoBecomesItsMiddleSquare() {
        val b = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.RED)
        for (x in 50 until 250) for (y in 0 until 200) b.setPixel(x, y, Color.BLUE)
        val sq = CoverImage.square(b)
        assertEquals(200, sq.width); assertEquals(200, sq.height)
        assertEquals("only the middle is kept", Color.BLUE, sq.getPixel(0, 0))
        assertEquals(Color.BLUE, sq.getPixel(199, 199))
    }

    @Test fun aBigSquareIsScaledDownTo1024() {
        val sq = CoverImage.square(Bitmap.createBitmap(2000, 1500, Bitmap.Config.ARGB_8888))
        assertEquals(CoverImage.MAX_PX, sq.width); assertEquals(CoverImage.MAX_PX, sq.height)
    }

    @Test fun theCoverIsWrittenAsAJpegWithNoTemporaryFileLeft() {
        val dir = File(RuntimeEnvironment.getApplication().filesDir, "cover_img").also { it.deleteRecursively() }
        val out = File(dir, "covers/upl_x.jpg")
        assertTrue(CoverImage.write(CoverImage.square(Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)), out))
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(out.path, o)
        assertEquals(30, o.outWidth); assertEquals(30, o.outHeight)
        assertEquals("image/jpeg", o.outMimeType)
        assertFalse(File(out.parentFile, out.name + ".tmp").exists())
    }
}
