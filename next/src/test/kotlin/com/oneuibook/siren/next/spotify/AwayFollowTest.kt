package com.oneuibook.siren.next.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.8.7 (user 12-13 "커넥트로 타기기에 보낸 후 곡 넘어갔을때 상단바에서 안바뀌는게 그대로네"; first 12-09): the device the
 * playback was sent to is asked on while the app is off screen and the phone's screen is on, so the session's card
 * (status bar, lock screen, widget) moves to its next song; nothing with the app on screen (its own poll), with the
 * screen off, or with nothing to follow.
 */
class AwayFollowTest {
    private var pollMs = 0L
    private val asks = ArrayList<Boolean>()
    private val timers = ArrayList<Pair<Long, Runnable>>()
    private val f = AwayFollow({ pollMs }, { asks += it }, { ms, r -> timers += ms to r }, { r -> timers.removeAll { it.second === r } })
    private fun fire() { val t = timers.removeAt(0); t.second.run() }

    @Test fun theSongAfterIsAskedForWithTheAppOffScreen() {
        pollMs = 20_000
        // on screen: the activity's own poll asks, nothing here
        f.changed()
        assertTrue(timers.isEmpty() && asks.isEmpty())
        // the app leaves the screen: asked just after the song's end, not at once
        f.app(false)
        assertEquals(listOf(20_000L), timers.map { it.first })
        assertTrue(asks.isEmpty())
        // the song's end: asked, and again by the rule (the answer may still name the song left)
        pollMs = 4_000
        fire()
        assertEquals(listOf(false), asks)
        assertEquals(listOf(4_000L), timers.map { it.first })
        pollMs = 90_000
        fire()
        assertEquals(2, asks.size)
        assertEquals(listOf(90_000L), timers.map { it.first })
        // every change of the player's state in between adds nothing
        f.changed(); f.changed()
        assertEquals(1, timers.size)
        // back on screen: this one stops
        f.app(true)
        assertTrue(timers.isEmpty())
        assertEquals(2, asks.size)
    }

    @Test fun nothingWithTheScreenOffAndOnceAtOnceAsItComesOn() {
        pollMs = 60_000
        f.app(false)
        f.screen(false)
        assertTrue("screen off: nothing waits", timers.isEmpty())
        f.changed()
        assertTrue(timers.isEmpty() && asks.isEmpty())
        f.screen(true)
        assertEquals("the card is brought up to date as the screen comes on", listOf(true), asks)
        assertEquals(listOf(60_000L), timers.map { it.first })
    }

    @Test fun nothingToFollowAsksNothingUntilThereIs() {
        pollMs = 0
        f.app(false)
        f.screen(false); f.screen(true)
        assertTrue(timers.isEmpty() && asks.isEmpty())
        // the playback is sent to another device with the app off screen (the widget, a headset button): followed from then
        pollMs = 30_000
        f.changed()
        assertEquals(listOf(30_000L), timers.map { it.first })
        // taken back, or stopped: the wait ends by itself
        pollMs = 0
        fire()
        assertTrue(timers.isEmpty() && asks.isEmpty())
    }
}
