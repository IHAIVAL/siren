package com.oneuibook.siren.next.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.5.0 round BB1 (user 12-09 "33이 제목을 밀어냄"): the count goes up to the top line only when the row is too narrow. */
class StripCountTest {
    @Test fun theCountGoesUpOnlyWhenTheNameAndItDontFit() {
        assertFalse("room for both: after the name", countOnTop(120f, 30f, 200f, true))
        assertTrue("the name would be squeezed: up to the top line", countOnTop(190f, 30f, 200f, true))
        assertFalse("no count: nothing to move", countOnTop(400f, 0f, 200f, false))
    }
}
