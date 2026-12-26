package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.Touch.Hand.To
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.event.MouseEvent

/** Who is at the window, by what Windows says of each of its mouse's messages ([Touch.Hand]). */
class TouchTest {
    private val desk = PcDesk()
    private var asFinger = false
    private val hand = Touch.Hand(desk) { asFinger }
    private var now = 10_000L

    private fun on(id: Int, finger: Boolean?, x: Int = 100, y: Int = 100, button: Int = 0) = hand.of(id, button, x, y, now, finger).also { now += 16 }
    private fun press(finger: Boolean?, x: Int = 100, y: Int = 100, button: Int = 1) = on(MouseEvent.MOUSE_PRESSED, finger, x, y, button)
    private fun drag(finger: Boolean?, x: Int = 100, y: Int = 100) = on(MouseEvent.MOUSE_DRAGGED, finger, x, y)
    private fun release(finger: Boolean?, x: Int = 100, y: Int = 100, button: Int = 1) = on(MouseEvent.MOUSE_RELEASED, finger, x, y, button)

    @Test fun `a finger drags the lists, and leaves no mouse behind it`() {
        assertEquals(To.NOBODY, on(MouseEvent.MOUSE_MOVED, true))
        assertEquals(listOf(To.DOWN, To.DRAG, To.DRAG, To.UP), listOf(press(true), drag(true, 100, 99), drag(true, 100, 40), release(true, 100, 40)))
        assertEquals(To.NOBODY, on(MouseEvent.MOUSE_MOVED, true))
        assertFalse(desk.mouse)
    }

    @Test fun `the mouse stays a mouse, and a click with a shaking hand is no drag`() {
        assertEquals(To.MOUSE, on(MouseEvent.MOUSE_MOVED, false))
        assertTrue(desk.mouse)
        assertEquals(listOf(To.MOUSE, To.NOBODY, To.NOBODY, To.MOUSE), listOf(press(false), drag(false, 101, 100), drag(false, 100, 104), release(false, 100, 104)))
        // (once it has gone further it is one, back near the press too)
        assertEquals(listOf(To.MOUSE, To.MOUSE, To.MOUSE, To.MOUSE), listOf(press(false), drag(false, 100, 110), drag(false, 100, 101), release(false, 100, 101)))
    }

    @Test fun `where Windows does not say, every press is a finger's, as it was before`() {
        assertEquals(listOf(To.DOWN, To.DRAG, To.UP), listOf(press(null), drag(null, 100, 40), release(null, 100, 40)))
        assertEquals(To.MOUSE, on(MouseEvent.MOUSE_MOVED, null))
        assertEquals(To.MOUSE, press(null, button = 3))
    }

    @Test fun `the user can have the mouse drag as a finger does`() {
        asFinger = true
        assertEquals(listOf(To.DOWN, To.DRAG, To.UP), listOf(press(false), drag(false, 100, 40), release(false, 100, 40)))
        // (it is the mouse still: its bars and its right button stay)
        assertTrue(desk.mouse)
        assertEquals(listOf(To.MOUSE, To.MOUSE), listOf(press(false, button = 3), release(false, button = 3)))
    }

    @Test fun `the right button Windows makes of a held finger does not come after the finger's own hold`() {
        // (the finger is given on as it goes down, so the screens know its hold by themselves)
        press(true)
        assertEquals(To.NOBODY, press(true, button = 3))
        assertEquals(To.NOBODY, release(true, button = 3))
        assertEquals(To.UP, release(true))
        // (Windows may hold the press back until the finger lifts, and send the right button right after)
        assertEquals(To.NOBODY, press(true, button = 3))
        assertEquals(To.NOBODY, release(true, button = 3))
        // (nothing of a finger's went before it: then it is the menu, and nothing stays lit)
        now += 5_000
        assertEquals(listOf(To.MOUSE, To.GONE), listOf(press(true, button = 3), release(true, button = 3)))
    }

    @Test fun `the wheel is the mouse's, and bars come and go with who is there`() {
        assertEquals(To.MOUSE, hand.of(MouseEvent.MOUSE_WHEEL, 0, 5, 5, now, null, wheel = true))
        assertTrue(desk.mouse)
        press(true); release(true)
        assertFalse(desk.mouse)
        on(MouseEvent.MOUSE_MOVED, false)
        assertTrue(desk.mouse)
    }
}
