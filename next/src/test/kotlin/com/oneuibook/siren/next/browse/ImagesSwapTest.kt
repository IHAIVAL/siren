package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * 3.3.0 E5 (user card 12-20 01:54 KST "재생 표시 전부 + 앨범 목록"): an album's own picture address is read as the cover
 * the user gave the album, in every list, search and the album page; other addresses as they are.
 */
@RunWith(RobolectricTestRunner::class)
class ImagesSwapTest {
    private val fetch0 = Images.fetch

    @After fun end() { Images.swap = null; Images.local = null; Images.fetch = fetch0; Images.clearMemory() }

    @Test fun anAlbumsPictureIsReadAsTheUsersCover() {
        val album = "https://i.scdn.co/image/ab67616d00001e02bbbbbbbbbbbbbbbbbbbbbbbb"
        val mine = "file:///data/covers/my_0123.jpg?v=0123"
        Images.swap = { u -> if (u == album) mine else null }
        val asked = ArrayList<String>()
        Images.local = { k, _ -> asked += k; Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888) }
        var got: Any? = null
        Images.load(album, 300) { got = it }
        val end = System.currentTimeMillis() + 5_000
        while (got == null && System.currentTimeMillis() < end) { Thread.sleep(5); shadowOf(Looper.getMainLooper()).idle() }
        assertNotNull(got)
        assertEquals(listOf(mine), asked)
        assertNotNull(Images.cached(album, 300))
        // (another address: as it is, from the network)
        var other: Any? = "none"
        Images.fetch = { null }
        Images.load("https://i.scdn.co/image/ab67616d00001e02cccccccccccccccccccccccc", 300) { other = it }
        val end2 = System.currentTimeMillis() + 5_000
        while (other == "none" && System.currentTimeMillis() < end2) { Thread.sleep(5); shadowOf(Looper.getMainLooper()).idle() }
        assertEquals(null, other)
        assertEquals(1, asked.size)
    }
}
