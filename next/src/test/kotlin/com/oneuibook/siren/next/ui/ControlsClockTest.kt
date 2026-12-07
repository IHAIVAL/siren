package com.oneuibook.siren.next.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/LYRICS_CONTROLS_PLAN.md §4: when the lyrics page's controls leave and come back (user 12-07 "영상처럼 띄웠다가 가사만"). */
class ControlsClockTest {
    private val t0 = 100_000L

    @Test fun goneFiveSecondsAfterOpening() {
        val c = ControlsClock()
        c.opened(t0)
        assertTrue(c.shown(t0))
        assertEquals(t0 + 5000, c.hideAt(t0))
        assertTrue("4.9 s", c.shown(t0 + 4900))
        assertFalse("5 s", c.shown(t0 + 5000))
        assertNull("gone: nothing more to wait for", c.hideAt(t0 + 5000))
    }

    @Test fun aTouchMovesItToFiveSecondsAfterTheFingerLifts() {
        val c = ControlsClock()
        c.opened(t0)
        c.touchDown(t0 + 4000)
        assertNull("kept while the finger is down", c.hideAt(t0 + 4000))
        assertTrue("finger held past the first 5 s", c.shown(t0 + 9000))
        c.touchUp(t0 + 9500)
        assertTrue(c.shown(t0 + 14_400))
        assertFalse(c.shown(t0 + 14_500))
    }

    @Test fun backAtOnceOnTouchDown() {
        val c = ControlsClock()
        c.opened(t0)
        assertFalse(c.shown(t0 + 6000))
        c.touchDown(t0 + 7000)
        assertTrue(c.shown(t0 + 7000))
        c.touchUp(t0 + 7100)
        assertFalse(c.shown(t0 + 12_100))
    }

    @Test fun neverWhileHeld() {
        // (paused, a menu or sheet open, TalkBack on, no lyrics: one hold)
        val c = ControlsClock()
        c.opened(t0)
        c.hold(true, t0 + 1000)
        assertTrue(c.shown(t0 + 60_000))
        assertNull(c.hideAt(t0 + 60_000))
        // let go: 5 s from then (resume / menu closed)
        c.hold(false, t0 + 60_000)
        assertTrue(c.shown(t0 + 64_900))
        assertFalse(c.shown(t0 + 65_000))
    }

    @Test fun aHoldComingOnShowsThemAtOnce() {
        // (B4: pause → shown at once)
        val c = ControlsClock()
        c.opened(t0)
        assertFalse(c.shown(t0 + 8000))
        c.hold(true, t0 + 8000)
        assertTrue(c.shown(t0 + 8000))
    }

    @Test fun heldFromTheStart() {
        // (TalkBack on, or the lyrics opened while paused)
        val c = ControlsClock()
        c.hold(true, t0)
        c.opened(t0)
        assertTrue(c.shown(t0 + 30_000))
    }

    @Test fun openedAgainStartsOver() {
        // (B6: a turn or a fold: the 5 s again from then)
        val c = ControlsClock()
        c.opened(t0)
        assertFalse(c.shown(t0 + 6000))
        c.opened(t0 + 7000)
        assertTrue(c.shown(t0 + 11_900))
        assertFalse(c.shown(t0 + 12_000))
    }
}
