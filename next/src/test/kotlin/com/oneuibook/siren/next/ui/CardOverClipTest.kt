package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.Box
import org.junit.Assert.assertEquals
import org.junit.Test

/** b68 N5: the plateau card takes the clip's glow only as far as it lies over the clip's column. */
class CardOverClipTest {
    private val col = Box(0f, 0f, 436f, 750f)

    @Test fun cardInTheOtherColumnTakesNone() = assertEquals(0f, cardOverClip(Box(444f, 500f, 864f, 700f), col), 0f)

    @Test fun cardUnderTheClipTakesAll() = assertEquals(1f, cardOverClip(Box(8f, 500f, 428f, 700f), col), 0f)

    @Test fun oneColumnTakesAll() = assertEquals(1f, cardOverClip(Box(8f, 500f, 428f, 700f), null), 0f)

    @Test fun movingAcrossTakesItInSteadily() {
        var last = 0f
        for (i in 0..436) {
            val l = 444f - i
            val k = cardOverClip(Box(l, 500f, l + 420f, 700f), col)
            assertEquals("never back", true, k >= last - 1e-6f)
            assertEquals("no step", true, k - last <= 1f / 420f + 1e-4f)
            last = k
        }
        assertEquals(1f, last, 1e-4f)
    }
}
