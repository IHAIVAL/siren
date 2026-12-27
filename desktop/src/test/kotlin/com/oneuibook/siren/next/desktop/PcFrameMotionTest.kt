package com.oneuibook.siren.next.desktop

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_SEARCH
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE
import java.awt.EventQueue
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What else moves in the window's frame beside its right panel ([PcMotionTest]): the left menu, the queue's rows, the player over all of it. */
class PcFrameMotionTest : PcWindowRig() {
    private fun ui(run: () -> Unit) = EventQueue.invokeAndWait(run)
    private fun page() = find(TAG_PAGE)

    @After fun moves() { Motion.on = true }

    private fun <T> film(ms: Int, look: () -> T): List<T> = List(ms / FRAME) { frame(FRAME); look() }
    private fun List<Float>.falls() = zipWithNext().all { (a, b) -> b <= a }
    private fun List<Float>.rises() = zipWithNext().all { (a, b) -> b >= a }

    @Test fun `the left menu folds and opens in one go, and the page stands where it will all the way`() {
        ui { app.shell.open(null) }; pass(0.5f)
        val open = page()
        assertEquals(Sizes.SIDE.toFloat(), open.left)
        for (fold in listOf(true, false)) {
            ui { app.shell.fold(fold) }
            frame(FRAME)
            assertNotNull(app.shell.pageStep.old); assertNotNull(app.shell.menuStep.old)
            // (what the sheet's left end does not show yet is cut there)
            fun inside() = parts(TAG_PAGE).associate { (says, at) -> says to (at.right to at.top) }
            val inside = inside()
            val field = find(TAG_SEARCH).left
            val way = film(Times.MENU + 4 * FRAME) { inside().let { now -> inside.forEach { (says, at) -> assertEquals(says, at, now[says]) } }; page() to find(TAG_SEARCH).left }
            val lefts = way.map { it.first.left }
            assertTrue("$lefts", if (fold) lefts.falls() else lefts.rises())
            assertTrue("in one go: $lefts", lefts.distinct().size > 6)
            assertTrue("$field, ${way.map { it.second }}", way.map { it.second }.let { if (fold) it.falls() else it.rises() })
            assertEquals(setOf(open.right), way.map { it.first.right }.toSet())
            assertEquals(if (fold) Sizes.SIDE_FOLDED.toFloat() else open.left, lefts.last())
            assertNull(app.shell.pageStep.old); assertNull(app.shell.menuStep.old)
        }
        assertEquals(open, page())
    }

    @Test fun `folded while the panel comes, nothing of the frame is apart`() {
        ui { app.shell.open(null) }; pass(0.5f)
        ui { app.shell.open(PanelTab.NOW) }; film(4 * FRAME) {}
        ui { app.shell.fold(true) }
        film(Times.MENU + 6 * FRAME) { page() }.let { way -> assertTrue("$way", way.map { it.left }.falls() && way.map { it.right }.falls()) }
        assertEquals(Rect(Sizes.SIDE_FOLDED.toFloat(), page().top, 1280f - 2 * Sizes.GAP - app.shell.panelW, page().bottom), page())
    }

    @Test fun `over a narrow window's page the menu slides in from beyond the edge`() {
        ui { scene.close(); scene = window(860, 640) }
        pass(0.5f)
        val whole = page()
        ui { app.shell.drawer = true }
        fun menu() = findAll(TAG_SIDE).map { it.right }.maxOrNull() ?: 0f
        val way = film(Times.PANEL_IN + 4 * FRAME) { assertEquals(whole, page()); menu() }
        // (the icons beside the page are there all the while)
        val comes = way.filter { it > Sizes.SIDE_FOLDED }
        assertTrue("$way", comes.rises() && comes.distinct().size > 4)
        ui { app.shell.drawer = false }
        film(Times.PANEL_OUT + 4 * FRAME) { menu() }.let { back -> assertTrue("$back", back.falls() && back.last() <= Sizes.SIDE_FOLDED) }
    }

    @Test fun `with Windows' animations off the menu is folded in the next picture`() {
        ui { app.shell.open(null) }; pass(0.5f)
        Motion.on = false
        frame(FRAME)
        ui { app.shell.fold(true) }; frame(FRAME)
        assertEquals(Sizes.SIDE_FOLDED.toFloat(), page().left)
        assertNull(app.shell.pageStep.old); assertNull(app.shell.menuStep.old)
    }

    private companion object { const val FRAME = 16 }
}
