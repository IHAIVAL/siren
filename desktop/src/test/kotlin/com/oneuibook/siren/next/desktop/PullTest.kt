package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.PullCheck.Size
import org.junit.Assert.assertEquals
import org.junit.Test

/** What [PullCheck] makes of the times it wrote down. */
class PullTest {
    private fun ms(at: Int, w: Int) = Size(at * 1_000_000L, w, 300)

    @Test fun aPictureThatComesAfterTheWindowIsApartUntilThen() {
        val p = PullCheck.pulled(0, listOf(ms(0, 320), ms(10, 330), ms(30, 340), ms(50, 350)), listOf(ms(18, 330), ms(20, 330), ms(38, 340), ms(70, 350)))
        assertEquals(3, p.sizes)
        assertEquals(4, p.pictures)
        assertEquals(3, p.drawn)
        // (8, 8 and 20 of the 70 ms)
        assertEquals(36 / 70.0, p.apart, 1e-6)
        assertEquals(20.0, p.longest, 1e-6)
        assertEquals(32.0, p.most, 1e-6)
    }

    @Test fun aPictureThatComesWithTheWindowIsNot() {
        val p = PullCheck.pulled(0, listOf(ms(0, 320), ms(10, 330), ms(20, 340)), listOf(ms(10, 330), ms(20, 341)))
        assertEquals(0.0, p.apart, 1e-6)
        assertEquals(10.0, p.middle, 1e-6)
    }
}
