package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.LocalDesk
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.design.Segments
import com.oneuibook.siren.next.desktop.design.TAG_RAISED
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import java.awt.EventQueue
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What moves in the window (docs/DESIGN.md 14), looked at in every picture on its way and not only at its ends. */
class PcMotionTest : PcWindowRig() {
    private fun open(t: PanelTab?) = EventQueue.invokeAndWait { app.shell.open(t) }
    private fun page() = find(TAG_PAGE)
    private fun panel(): Rect? = findAll(TAG_PANEL).firstOrNull()

    @After fun moves() { Motion.on = true }

    /** What [look] sees in each of the pictures of the next [ms]. */
    private fun <T> film(ms: Int, look: () -> T): List<T> = List(ms / FRAME) { frame(FRAME); look() }

    private fun List<Float>.falls() = zipWithNext().all { (a, b) -> b <= a }
    private fun List<Float>.rises() = zipWithNext().all { (a, b) -> b >= a }

    @Test fun `the page's sheet ends at the panel all the way in and out`() {
        open(null); pass(0.5f)
        val whole = page()
        assertEquals(1280f - GAP, whole.right)
        for ((to, ms) in listOf(PanelTab.NOW to Times.PANEL_IN, null to Times.PANEL_OUT)) {
            open(to)
            val way = film(ms + 4 * FRAME) { page() to panel() }
            for ((page, panel) in way) {
                if (panel != null) assertEquals("$way", page.right + GAP, panel.left) else assertEquals("$way", whole.right, page.right)
                assertEquals(whole.left, page.left)
            }
            val ends = way.map { it.first.right }
            assertTrue("$ends", if (to != null) ends.falls() else ends.rises())
            assertTrue("in one go: $ends", ends.distinct().size > 6)
        }
        assertNull(panel())
        open(PanelTab.NOW); pass(0.5f)
        // (as wide as it is, and the window's gap)
        assertEquals(1280f - GAP - app.shell.panelW, panel()!!.left)
    }

    @Test fun `over a narrow window's page the panel slides and the page stays`() {
        EventQueue.invokeAndWait { scene.close(); scene = window(860, 640) }
        open(null); pass(0.5f)
        val whole = page()
        open(PanelTab.QUEUE)
        val way = film(Times.PANEL_IN + 4 * FRAME) { assertEquals(whole, page()); assertNull(app.shell.pageStep.old); panel()?.left ?: 860f }
        assertTrue("$way", way.falls() && way.distinct().size > 6)
        assertEquals(860f - GAP - app.shell.panelW, way.last())
    }

    @Test fun `asked back in the middle, the panel goes back from where it is`() {
        open(null); pass(0.5f)
        open(PanelTab.NOW)
        val there = film(4 * FRAME) { panel()?.left ?: 1280f }.last()
        assertTrue("$there", there < 1280f && there > 1280f - app.shell.panelW - GAP)
        open(null)
        val back = film(Times.PANEL_OUT + 4 * FRAME) { panel()?.left ?: 1280f }
        // (one picture further on its first way, and round)
        assertTrue("$there, $back", back.first() in there - 60f..there)
        assertTrue("$back", back.rises())
        assertEquals(1280f, back.last())
        assertEquals(1280f - GAP, page().right)
    }

    @Test fun `the pages' old look is there while it goes over, and is dropped then`() {
        open(null); pass(0.5f)
        for (to in listOf(PanelTab.NOW, null)) {
            open(to); frame(FRAME)
            assertNotNull(app.shell.pageStep.old)
            film(Times.PAGE + 3 * FRAME) {}
            assertNull(app.shell.pageStep.old)
        }
        // (a hand at the panel's edge is followed at once, and nothing is kept of what was there)
        open(PanelTab.NOW); pass(0.5f)
        val before = panel()!!
        EventQueue.invokeAndWait { app.shell.widen(400f, false) }
        frame(FRAME)
        assertEquals(before.left - 80f, panel()!!.left)
        assertEquals(before.left - 80f - GAP, page().right)
        assertNull(app.shell.pageStep.old)
    }

    @Test fun `what is raised under the picked name glides there and not past it`() {
        var now by mutableStateOf(0)
        EventQueue.invokeAndWait {
            scene.close()
            scene = ImageComposeScene(600, 200, Density(1f), coroutineContext = Dispatchers.Main) { CompositionLocalProvider(LocalDesk provides app.desk) { Segments(listOf(0 to "a", 1 to "b", 2 to "c"), now) {} } }
        }
        pass(0.3f)
        val from = find(TAG_RAISED)
        EventQueue.invokeAndWait { now = 2 }
        val way = film(Times.TAB + 4 * FRAME) { find(TAG_RAISED).left }
        assertTrue("$way", way.rises() && way.distinct().size > 5)
        assertEquals(from.left + 2 * from.width, way.last(), 1.5f)
        EventQueue.invokeAndWait { now = 1 }
        val back = film(Times.TAB + 4 * FRAME) { find(TAG_RAISED).left }
        assertTrue("$back", back.falls())
        assertEquals(from.left + from.width, back.last(), 1.5f)
        Motion.on = false
        EventQueue.invokeAndWait { now = 2 }; frame(FRAME)
        assertEquals("with the animations off at once", from.left + 2 * from.width, find(TAG_RAISED).left, 1.5f)
    }

    @Test fun `the panel has no row of names over what it holds`() {
        for (t in PanelTab.entries) { open(t); pass(0.4f); assertTrue("$t", findAll(TAG_RAISED).isEmpty()) }
    }

    @Test fun `with Windows' animations off everything is there in the next picture`() {
        open(null); pass(0.5f)
        Motion.on = false
        frame(FRAME)
        open(PanelTab.NOW); frame(FRAME)
        assertEquals(1280f - GAP - app.shell.panelW, panel()!!.left)
        assertEquals(panel()!!.left - GAP, page().right)
        assertNull(app.shell.pageStep.old)
        val words = parts(TAG_PANEL)
        open(PanelTab.QUEUE); frame(FRAME)
        val queue = parts(TAG_PANEL)
        film(10 * FRAME) { assertEquals(queue, parts(TAG_PANEL)) }
        open(PanelTab.INFO); frame(FRAME)
        val info = parts(TAG_PANEL)
        assertTrue("$info", info != queue)
        film(10 * FRAME) { assertEquals(info, parts(TAG_PANEL)) }
        open(PanelTab.NOW); frame(FRAME)
        assertEquals(words, parts(TAG_PANEL))
        open(null); frame(FRAME)
        assertNull(panel())
        assertEquals(1280f - GAP, page().right)
    }

    @Test fun `a tab's content is alone again when its way is over`() {
        songs()
        open(PanelTab.NOW); pass(0.5f)
        val now = parts(TAG_PANEL).map { it.first }
        open(PanelTab.QUEUE); film(Times.TAB + 6 * FRAME) {}
        val queue = parts(TAG_PANEL)
        pass(0.5f)
        assertEquals(queue, parts(TAG_PANEL))
        open(PanelTab.INFO); film(Times.TAB + 6 * FRAME) {}
        open(PanelTab.NOW); film(Times.TAB + 6 * FRAME) {}
        assertEquals(now, parts(TAG_PANEL).map { it.first })
    }

    private companion object {
        const val FRAME = 16
        const val GAP = 8f
    }
}
