package com.oneuibook.siren.next.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** 0.0.9 check 4: the bottom bar's time follows the full-length switch as the plateau's does (one function for both). */
class LooksTest {
    private fun c(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    @Test fun endTimeIsTheLengthOrTheTimeLeft() {
        assertEquals("3:21", Looks.endTime(201_000, 60_000, ::c, total = true))
        assertEquals("-2:21", Looks.endTime(201_000, 60_000, ::c, total = false))
        assertEquals("-0:00", Looks.endTime(1000, 5000, ::c, total = false))
    }
}
