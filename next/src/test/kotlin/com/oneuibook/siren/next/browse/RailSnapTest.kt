package com.oneuibook.siren.next.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Where a rail comes to rest ([RailSnap], docs/CIDER_MOTION_PLAN.md 8-1): a card on the page margin, or the end. */
class RailSnapTest {
    private val pitch = 324
    private val max = 5000f // (15.43 cards: the end stands between two stops)
    private val fling = 1050f

    private fun to(at: Float, v: Float) = RailSnap.target(at, v, pitch, max, fling)

    @Test fun everyStopIsACardOnTheMarginOrTheEnd() {
        var s = 0f
        while (s <= max) {
            for (v in listOf(-9000f, -1200f, -300f, 0f, 300f, 1200f, 9000f)) {
                val t = to(s, v)
                assertTrue("$s at $v -> $t", t in 0f..max && (abs(t % pitch) < 0.01f || t == max))
                assertTrue("$s at $v -> $t: a card at most", abs(t - s) <= pitch)
            }
            s += 13.7f
        }
    }

    @Test fun aFlingGoesOnNeverBack() {
        var s = 0f
        while (s <= max) {
            assertTrue("on from $s", to(s, 2000f) >= s - 0.5f)
            assertTrue("back from $s", to(s, -2000f) <= s + 0.5f)
            s += 13.7f
        }
        assertEquals("the next card", 2f * pitch, to(pitch + 3f, 2000f), 0f)
        assertEquals("the one before", 1f * pitch, to(2f * pitch - 3f, -2000f), 0f)
        // (standing on a card already, as the free part of the fling may leave it)
        assertEquals(3f * pitch, to(3f * pitch, 2000f), 0f)
        assertEquals(3f * pitch, to(3f * pitch + 0.3f, -2000f), 0f)
    }

    @Test fun letGoWithoutAFlingItGoesToTheNearer() {
        assertEquals(1f * pitch, to(1.4f * pitch, 0f), 0f)
        assertEquals(2f * pitch, to(1.6f * pitch, 0f), 0f)
        assertEquals("a slow finger is no fling", 1f * pitch, to(1.4f * pitch, 900f), 0f)
    }

    @Test fun theEndIsAStopAndHolds() {
        assertEquals("at the end it stays, the last card whole", max, to(max, 0f), 0f)
        assertEquals(max, to(max, 5000f), 0f)
        assertEquals("near it, the end", max, to(max - 20f, 0f), 0f)
        assertEquals("on past the last card that can stand on the margin", max, to(15.1f * pitch, 2000f), 0f)
        assertEquals("back from it", 15f * pitch, to(max - 20f, -2000f), 0f)
    }

    @Test fun aRowThatFitsStays() {
        assertEquals(0f, RailSnap.target(0f, 3000f, pitch, 0f, fling), 0f)
    }

    /** The free part leaves the last card's way to the spring, as measured (0.89 of a card short of the free end). */
    @Test fun theSpringTakesTheLastCard() {
        assertEquals(1000f - pitch, RailSnap.approach(1000f, pitch), 0f)
        assertEquals(-(1000f - pitch), RailSnap.approach(-1000f, pitch), 0f)
        assertEquals("less than a card: all of it", 0f, RailSnap.approach(200f, pitch), 0f)
    }
}
