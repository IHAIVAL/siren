package com.oneuibook.siren.next.car

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Images
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.FileNotFoundException

/** The car's pictures: only those given out, by a key that says nothing of where they are from. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CarArtTest {
    private val c = RuntimeEnvironment.getApplication()
    private val was = Images.local
    @After fun back() { Images.local = was; CarArt.forget(c) }

    @Test fun onlyAPictureGivenOutIsRead() {
        val asked = ArrayList<String>()
        Images.local = { key, px -> asked += key; Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888) }
        val u = CarArt.give(c, "content://media/1", "a.car")
        assertEquals("content", u.scheme); assertEquals(c.packageName + ".carart", u.authority); assertFalse(u.toString().contains("media"))
        val f = CarArt.fileFor(c, u)!!
        assertTrue(BitmapFactory.decodeFile(f.path).width > 0); CarArt.fileFor(c, u); assertEquals("made once", listOf("content://media/1"), asked)
        val a = u.authority
        for (x in listOf("content://$a/a/" + "0".repeat(32), "content://$a/a/https%3A%2F%2Fexample.com%2Fx.jpg", "content://$a/a/..%2F..%2Fshared_prefs%2Fsiren.xml", "content://$a/i/tile/NONE", "content://$a/i/tile/..%2Fx", "content://$a/", "content://$a/a"))
            assertNull(x, CarArt.fileFor(c, Uri.parse(x)))
        // the car is gone: what it was given is nothing any more
        CarArt.forget(c); assertNull(CarArt.fileFor(c, u)); assertFalse(f.exists())
    }

    @Test fun theProviderIsClosedToOthersAndReadOnly() {
        val p = c.packageManager.getProviderInfo(android.content.ComponentName(c, CarArt::class.java), 0)
        assertFalse(p.exported); assertTrue(p.grantUriPermissions)
        val u = CarArt.icon(c, BIcon.HEART, tile = true, to = "a.car")
        assertNotNull(CarArt.fileFor(c, u)); assertNotNull(CarArt.fileFor(c, CarArt.icon(c, BIcon.HOME, tile = false, to = "a.car")))
        val r = c.contentResolver
        assertTrue(runCatching { r.openFileDescriptor(u, "w") }.isFailure)
        assertTrue(runCatching { r.openFileDescriptor(Uri.parse("content://${u.authority}/a/nothing"), "r") }.exceptionOrNull() is FileNotFoundException)
    }
}
