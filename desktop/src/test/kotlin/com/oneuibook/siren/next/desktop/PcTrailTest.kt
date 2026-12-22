package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.nio.file.Files

/** Back and forward over all places, as a browser's. */
class PcTrailTest {
    private val dir = Files.createTempDirectory("siren").toFile()
    private val app: PcApp by lazy { Libraries.find(); lateinit var a: PcApp; EventQueue.invokeAndWait { a = PcApp(dir) }; a }
    private val m: BrowseModel get() = app.browse
    private val trail: PcTrail get() = app.trail
    private val a = Route.Detail(BrowseItem("album", "a", "spotify:album:a", "A"))
    private val b = Route.Detail(BrowseItem("album", "b", "spotify:album:b", "B"))

    @After fun close() { app.close(); dir.deleteRecursively() }

    // (the trail starts where the window does, before the first step)
    private fun step(f: () -> Unit) { trail.seen(); f(); trail.seen() }
    private fun at(t: Tab, vararg r: Route) = assertEquals(t to r.toList(), m.tab to m.stack().toList())

    @Test fun `back and forward go over tabs and pages`() {
        assertFalse(trail.hasBack || trail.back())
        step { m.open(a) }
        step { m.select(Tab.EXPLORE) }
        step { m.open(b) }
        trail.back(); at(Tab.EXPLORE)
        trail.back(); at(Tab.HOME, a)
        trail.back(); at(Tab.HOME)
        assertFalse(trail.hasBack)
        trail.forward(); trail.forward(); trail.forward(); at(Tab.EXPLORE, b)
        assertFalse(trail.hasForward || trail.forward())
    }

    @Test fun `a page's own way back can be gone forward from, a new page ends that`() {
        step { m.open(a) }
        step { m.back() }
        assertTrue(trail.hasForward && !trail.hasBack)
        trail.forward(); at(Tab.HOME, a)
        step { m.back() }
        step { m.open(b) }
        assertFalse(trail.hasForward)
        trail.back(); at(Tab.HOME)
    }

    @Test fun `a place chosen again is a new step, search left by its cross is not`() {
        step { m.select(Tab.EXPLORE) }
        step { m.select(Tab.HOME) }
        trail.back(); at(Tab.EXPLORE)
        step { m.select(Tab.SEARCH) }
        step { m.closeSearch() }
        at(Tab.EXPLORE)
        trail.back(); at(Tab.HOME)
    }
}
