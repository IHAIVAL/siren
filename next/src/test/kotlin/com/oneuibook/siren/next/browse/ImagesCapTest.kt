package com.oneuibook.siren.next.browse

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream

/** 12-12 (upstream Prism A1B8): a picture larger than 12 MB is dropped while it is read, whatever length the server said. */
@RunWith(RobolectricTestRunner::class)
class ImagesCapTest {
    @Test fun aPictureUpToTheCapIsReadWhole() {
        val b = ByteArray(40_000) { (it % 251).toByte() }
        assertArrayEquals(b, Images.capped(ByteArrayInputStream(b), 40_000))
        assertEquals(0, Images.capped(ByteArrayInputStream(ByteArray(0)))!!.size)
    }

    @Test fun oneByteOverAndItIsDropped() {
        assertNull(Images.capped(ByteArrayInputStream(ByteArray(40_001)), 40_000))
        assertEquals(12 * 1024 * 1024, Images.MAX_BYTES)
    }
}
