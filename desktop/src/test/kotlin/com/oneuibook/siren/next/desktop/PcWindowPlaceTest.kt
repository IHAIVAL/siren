package com.oneuibook.siren.next.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.awt.Point
import java.awt.Rectangle

class PcWindowPlaceTest {
    private val ally = Rectangle(0, 0, 1280, 720)
    private val left = Rectangle(-2560, -300, 2560, 1440)

    @Test fun `a window opens where it was`() {
        assertEquals(Point(40, 60), PcWindowPlace.again(40, 60, 1200, listOf(ally)))
        assertEquals(Point(-2000, 100), PcWindowPlace.again(-2000, 100, 1200, listOf(ally, left)))
        // (a snapped window stands a little out of its screen: Windows counts its unseen edge)
        assertEquals(Point(-8, 0), PcWindowPlace.again(-8, 0, 656, listOf(ally)))
    }

    @Test fun `a screen that is gone does not keep the window`() {
        assertNull(PcWindowPlace.again(-2000, 100, 1200, listOf(ally)))
        assertNull(PcWindowPlace.again(null, null, 1200, listOf(ally)))
        // (nor a bar too far out to be taken hold of)
        assertNull(PcWindowPlace.again(1230, 100, 1200, listOf(ally)))
        assertNull(PcWindowPlace.again(100, 715, 1200, listOf(ally)))
        assertNull(PcWindowPlace.again(100, -300, 1200, listOf(ally)))
    }

    @Test fun `a window that filled a screen fills the same one again`() {
        val full = Rectangle(-2568, -308, 2576, 1456)
        assertEquals(left, PcWindowPlace.screenOf(full, listOf(ally, left)))
        // (it was put there from the other one: a place on the one it filled)
        val p = PcWindowPlace.onScreen(40, 60, 1200, left)
        assertEquals(p, PcWindowPlace.again(p.x, p.y, 1200, listOf(ally, left)))
        assertEquals(left, PcWindowPlace.screenOf(Rectangle(p.x, p.y, 1200, 760), listOf(ally, left)))
        assertEquals(Point(-2000, 100), PcWindowPlace.onScreen(-2000, 100, 1200, left))
    }
}
