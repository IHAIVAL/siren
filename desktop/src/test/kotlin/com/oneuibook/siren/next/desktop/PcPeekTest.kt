package com.oneuibook.siren.next.desktop

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.desktop.shell.Peek
import com.oneuibook.siren.next.desktop.shell.Peek.Signs
import com.oneuibook.siren.next.desktop.shell.ShellState
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_MENU_EDGE
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE_LIKED
import java.awt.EventQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** W3 (docs/PROGRESS.md): the left menu that hides itself. */
class PcPeekTest : PcWindowRig() {
    private val away = Peek()
    private val there = Peek(open = true)

    @Test fun `it comes once the mouse has been at the edge for a moment, not as it passes`() {
        val edge = Signs(edge = true)
        val waits = away.next(1000, edge)
        assertEquals(Peek(false, 1000), waits)
        assertEquals(Peek.IN_MS, waits.wait(1000))
        assertEquals(waits, waits.next(1119, edge))
        assertEquals(there, waits.next(1120, edge))
        assertEquals("it passed", away, waits.next(1050, Signs()))
        assertNull(away.wait(5))
    }

    @Test fun `it goes a moment after the mouse left it, and stays while something of it is in use`() {
        for (s in listOf(Signs(over = true), Signs(edge = true), Signs(held = true))) assertEquals(there, there.next(9000, s))
        val leaves = there.next(2000, Signs())
        assertEquals(Peek(true, 2000), leaves)
        assertEquals(leaves, leaves.next(2199, Signs()))
        assertEquals(away, leaves.next(2200, Signs()))
        assertEquals("it came back in time", there, leaves.next(2150, Signs(over = true)))
        assertEquals("a press on the page", away, there.next(2000, Signs(pressed = true)))
        assertEquals("the player covers the window", away, there.next(2000, Signs(over = true, held = true, off = true)))
        assertEquals(away, away.next(2000, Signs(edge = true, off = true)))
    }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun out() = findAll(TAG_SIDE).isNotEmpty()
    private fun to(x: Float, y: Float) = mouse(PointerEventType.Move, x, y)
    /** So long of the window's own time too. */
    private fun rest(ms: Long) { Thread.sleep(ms); pass(0.3f) }

    @Test fun `off, it stands as ever, and on, the page has its place until the mouse calls it`() {
        songs()
        shot("peek_off", 0.4f)
        assertFalse(app.shell.autoHide)
        val page = find(TAG_PAGE)
        assertTrue(out())
        ui { app.shell.autoHide(true) }
        shot("peek_on", 0.5f)
        val wide = find(TAG_PAGE)
        assertEquals(Rect(Sizes.GAP.toFloat(), page.top, page.right, page.bottom), wide)
        assertFalse(out())
        assertEquals(0, findAll(TAG_MENU_EDGE).size)
        // (past the edge and on)
        to(3f, 300f); to(200f, 300f); rest(200)
        assertFalse(out())
        to(3f, 300f); rest(250)
        shot("peek_out", 0.4f)
        assertTrue(out())
        assertEquals("the page moved", wide, find(TAG_PAGE))
        assertTrue("${find(TAG_SIDE)}", find(TAG_SIDE).run { top >= Sizes.TOP && bottom <= find(TAG_BAR).top && right <= Sizes.SIDE })
        to(150f, 300f); rest(400)
        assertTrue("over it it stays", out())
        press(words = "이 PC의 음악"); rest(100)
        assertEquals(ThisPc.KIND, (app.browse.stack().single() as Route.Listing).kind)
        assertTrue(out())
        to(700f, 300f); rest(400)
        assertFalse(out())
        assertTrue(ShellState(app.prefs).autoHide)
        // (nor at the upper row's edge or the play bar's)
        to(3f, 20f); rest(250); assertFalse(out())
        to(3f, 690f); rest(250); assertFalse(out())
        // (nor under what plays over the whole window)
        ui { app.shell.whole(true) }; pass(0.4f)
        to(3f, 300f); rest(250); assertFalse(app.shell.peek.open)
    }

    @Test fun `it stays with a text written in it, and a press on the page puts it away at once`() {
        ui { app.shell.autoHide(true) }
        pass(0.3f)
        to(3f, 300f); rest(250)
        press(words = "보관함에서 찾기"); pass(0.3f)
        write("a")
        to(700f, 300f); rest(400)
        assertTrue(out())
        click(700f, 300f); pass(0.3f)
        assertFalse(out())
    }

    @Test fun `the menu button brings it for a finger, and takes it away again`() {
        for (w in listOf(1280, 960)) {
            ui { app.shell.autoHide(true); scene.close(); scene = window(w, 700) }
            pass(0.5f)
            press(words = "메뉴"); pass(0.4f)
            to(700f, 300f); rest(400)
            shot("peek_button_$w", 0.4f)
            assertTrue(out()); assertTrue(app.shell.drawer)
            assertFalse(app.shell.folded)
            press(words = "메뉴"); pass(0.4f)
            assertFalse(out())
            press(words = "메뉴"); pass(0.4f)
            click(700f, 300f); pass(0.4f)
            assertFalse(out())
            press(words = "메뉴"); pass(0.4f)
            key(Key.Escape); pass(0.4f)
            assertFalse(out())
            press(words = "메뉴"); pass(0.4f)
            find(TAG_SIDE_LIKED).center.let { click(it.x, it.y) }; pass(0.4f)
            assertFalse(app.shell.drawer)
        }
    }

    @Test fun `the bare frame has no menu either`() {
        val s = PcSettings(java.io.File(dir, "frame"))
        Opening.keep(s, true, false, 340f, 300, auto = true)
        assertEquals("dark auto 340 300", s["window_frame"])
        assertEquals(Sizes.GAP, ShellState.side(1280f, false, 300, true, auto = true))
    }
}
