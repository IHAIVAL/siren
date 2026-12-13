package com.oneuibook.siren.next.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/LYRICS_CONTROLS_PLAN.md §4: when the lyrics page's controls leave and come back (user 12-07 "영상처럼 띄웠다가 가사만"). */
class ControlsClockTest {
    private val t0 = 100_000L

    @Test fun goneSoonAfterOpening() {
        val c = ControlsClock()
        c.opened(t0)
        assertTrue(c.shown(t0))
        assertEquals(t0 + 2700, c.hideAt(t0))
        assertTrue("2.6 s", c.shown(t0 + 2600))
        assertFalse("2.7 s (+ 0.3 s fade = 3 s)", c.shown(t0 + 2700))
        assertNull("gone: nothing more to wait for", c.hideAt(t0 + 2700))
    }

    @Test fun aTouchMovesItToAfterTheFingerLifts() {
        val c = ControlsClock()
        c.opened(t0)
        c.touchDown(t0 + 2000)
        assertNull("kept while the finger is down", c.hideAt(t0 + 2000))
        assertTrue("finger held past the first 2.7 s", c.shown(t0 + 9000))
        c.touchUp(t0 + 9500)
        assertTrue(c.shown(t0 + 12_100))
        assertFalse(c.shown(t0 + 12_200))
    }

    @Test fun backAtOnceOnTouchDown() {
        val c = ControlsClock()
        c.opened(t0)
        assertFalse(c.shown(t0 + 6000))
        c.touchDown(t0 + 7000)
        assertTrue(c.shown(t0 + 7000))
        c.touchUp(t0 + 7100)
        assertTrue(c.shown(t0 + 9700))
        assertFalse(c.shown(t0 + 9800))
    }

    @Test fun neverWhileHeld() {
        // (paused, a menu or sheet open, TalkBack on, no lyrics: one hold)
        val c = ControlsClock()
        c.opened(t0)
        c.hold(true, t0 + 1000)
        assertTrue(c.shown(t0 + 60_000))
        assertNull(c.hideAt(t0 + 60_000))
        // let go: 2.7 s from then (resume / menu closed)
        c.hold(false, t0 + 60_000)
        assertTrue(c.shown(t0 + 62_600))
        assertFalse(c.shown(t0 + 62_700))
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
        // (B6: a turn or a fold: the 2.7 s again from then)
        val c = ControlsClock()
        c.opened(t0)
        assertFalse(c.shown(t0 + 6000))
        c.opened(t0 + 7000)
        assertTrue(c.shown(t0 + 9600))
        assertFalse(c.shown(t0 + 9700))
    }

    @Test fun aMenuFromTheLyricsButtonsKeepsThemAway() {
        // (2.5.0 round LB1: Aa / Sing / queue tapped while the controls were gone: the menu holds, nothing comes back)
        val c = ControlsClock()
        c.opened(t0)
        assertFalse(c.shown(t0 + 8000))
        c.hold(true, t0 + 8000, show = false)
        assertFalse(c.shown(t0 + 8000))
        assertNull(c.hideAt(t0 + 30_000))
        c.hold(false, t0 + 30_000)
        assertFalse(c.shown(t0 + 30_000))
    }
}
