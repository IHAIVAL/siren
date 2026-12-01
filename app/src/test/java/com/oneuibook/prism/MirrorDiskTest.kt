package com.oneuibook.prism

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The full-bleed player's mirrors kept on disk: read back as written, named by the cover's picture, old ones trimmed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MirrorDiskTest {
    private fun solid(w: Int, h: Int, c: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }

    @Test fun stripsComeBackAsWritten() {
        Img.appContext = RuntimeEnvironment.getApplication()
        assertNull(NowPlaying.MirrorDisk.load("none"))
        NowPlaying.MirrorDisk.save("t1", arrayOf(solid(160, 300, 0xFF2050E0.toInt()), solid(40, 20, 0xFFE0208F.toInt())))
        val r = NowPlaying.MirrorDisk.load("t1")
        assertNotNull(r)
        assertEquals(160, r!![0].width)
        assertEquals(300, r[0].height)
        assertEquals(0xFF2050E0.toInt(), r[0].getPixel(80, 150))
        assertEquals(0xFFE0208F.toInt(), r[1].getPixel(5, 5))
    }

    @Test fun theSamePictureHasTheSameName() {
        assertEquals(NowPlaying.coverHash(solid(640, 640, 0xFF112233.toInt())), NowPlaying.coverHash(solid(640, 640, 0xFF112233.toInt())))
        assertNotEquals(NowPlaying.coverHash(solid(640, 640, 0xFF112233.toInt())), NowPlaying.coverHash(solid(640, 640, 0xFF112234.toInt())))
        assertNotEquals(NowPlaying.coverHash(solid(640, 640, 0xFF112233.toInt())), NowPlaying.coverHash(solid(600, 640, 0xFF112233.toInt())))
    }

    @Test fun theOldestGoFirst() {
        Img.appContext = RuntimeEnvironment.getApplication()
        val d = NowPlaying.MirrorDisk.dir()!!
        d.listFiles()?.forEach { it.delete() }
        val n = NowPlaying.MirrorDisk.MAX_FILES + 5
        for (i in 0 until n) java.io.File(d, "f$i.png").apply { writeText("x"); setLastModified(1_000_000L + i * 1000L) }
        NowPlaying.MirrorDisk.trim(d)
        assertEquals(NowPlaying.MirrorDisk.MAX_FILES, d.listFiles()!!.size)
        assertEquals(false, java.io.File(d, "f0.png").exists())
        assertEquals(true, java.io.File(d, "f${n - 1}.png").exists())
    }
}
