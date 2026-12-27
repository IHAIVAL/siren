package com.oneuibook.siren.next.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.awt.Insets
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

    @Test fun `the small window comes up in the lower right, over the taskbar and not on it`() {
        val none = Insets(0, 0, 0, 0)
        val free = Rectangle(0, 0, 1280, 672)
        assertEquals(Rectangle(944, 336, 320, 320), PcWindowPlace.mini(null, 100, none, free, listOf(ally)))
        // (larger with everything in it, and Windows' unseen edge does not count)
        assertEquals(Rectangle(1280 - 16 - 480, 672 - 16 - 480, 480, 480), PcWindowPlace.mini(null, 150, none, free, listOf(ally)))
        assertEquals(Rectangle(1280 - 16 - 320 - 8, 672 - 16 - 320, 336, 328), PcWindowPlace.mini(null, 100, Insets(0, 8, 8, 8), free, listOf(ally)))
    }

    @Test fun `the small window comes up where it was, as large as it was`() {
        val none = Insets(0, 0, 0, 0)
        val free = Rectangle(0, 0, 1280, 672)
        val was = Rectangle(-2000, 100, 460, 96)
        assertEquals(was, PcWindowPlace.mini(was, 100, none, free, listOf(ally, left)))
        // (its screen is gone: the same size in the corner)
        assertEquals(Rectangle(1280 - 16 - 460, 672 - 16 - 96, 460, 96), PcWindowPlace.mini(was, 100, none, free, listOf(ally)))
        // (never less than its parts need, nor more than its screen)
        assertEquals(Rectangle(40, 40, 420, 144), PcWindowPlace.mini(Rectangle(40, 40, 280, 96), 150, none, free, listOf(ally)))
        assertEquals(Rectangle(0, 0, 1280, 720), PcWindowPlace.mini(Rectangle(0, 0, 2000, 1400), 100, none, free, listOf(ally)))
    }
}
