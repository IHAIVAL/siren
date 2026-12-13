package com.oneuibook.siren.next.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** N6 (§3): where a released drag goes and how long it takes to get there (time-based, no overshoot). */
class SettleTest {
    @Test fun slowReleaseGoesToTheNearerEnd() {
        assertEquals(1f, Settle.target(0.6f, 0f))
        assertEquals(0f, Settle.target(0.4f, 0.5f))
        assertEquals(1f, Settle.target(0.5f, 0f))
    }

    @Test fun flingWinsOverPosition() {
        assertEquals(1f, Settle.target(0.1f, 2f))
        assertEquals(0f, Settle.target(0.9f, -2f))
    }

    @Test fun durationFollowsTheDistanceWithAFloor() {
        assertEquals(Settle.FULL_MS, Settle.durationMs(0f, 1f))
        assertEquals(Settle.FULL_MS / 2, Settle.durationMs(1f, 0.5f))
        assertEquals(Settle.MIN_MS, Settle.durationMs(0.98f, 1f))
    }
}
