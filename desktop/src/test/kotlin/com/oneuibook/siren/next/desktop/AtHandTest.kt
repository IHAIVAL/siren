package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.design.SEEN_MS
import com.oneuibook.siren.next.desktop.frame.TAG_LEAVE
import com.oneuibook.siren.next.desktop.frame.WindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowTop
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE_CLOSE
import com.oneuibook.siren.next.ui.MenuHost
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import kotlin.math.abs

/** The two ways out are out of sight until they are wanted (user 12-25: "전체화면 나가기버튼은 항상 띄우지 말고 주변 호버할때만"). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class AtHandTest : PcWindowRig() {
    private lateinit var at: Rect
    /** The button's place without it. */
    private lateinit var bare: Bitmap

    private fun differ(a: Bitmap, b: Bitmap): Boolean {
        var n = 0
        for (x in at.left.toInt() until at.right.toInt()) for (y in at.top.toInt() until at.bottom.toInt()) {
            val p = a.getColor(x, y); val q = b.getColor(x, y)
            if (intArrayOf(0, 8, 16).any { abs((p shr it and 255) - (q shr it and 255)) > 6 }) n++
        }
        return n > at.width * at.height / 50
    }

    private fun seen(name: String) = differ(bare, shot(name, 0.5f))

    /** Drawn until what it is seen for without the mouse is over. Its time is the clock's. */
    private fun rest(name: String) { val until = System.nanoTime() + (SEEN_MS + 500) * 1_000_000; while (System.nanoTime() < until) shot(name, 0.2f) }

    /** It came with what it leads out of, and goes by itself; [x], [y]: near it, [far]: not. */
    private fun comesAndGoes(tag: String, name: String, x: Float, y: Float) {
        val first = shot("${name}_first", 0.5f)
        at = find(tag)
        rest("${name}_rest")
        bare = shot("${name}_bare", 0.2f)
        assertTrue("seen as it comes", differ(bare, first))
        mouse(PointerEventType.Move, 640f, 300f)
        assertFalse("the mouse is far", seen("${name}_far"))
        mouse(PointerEventType.Move, x, y)
        assertFalse("near, and not on it", at.contains(androidx.compose.ui.geometry.Offset(x, y)))
        assertTrue("the mouse is near", seen("${name}_near"))
        rest("${name}_near_rest")
        assertTrue("for as long as the mouse is", seen("${name}_near_still"))
        mouse(PointerEventType.Move, 640f, 300f)
        assertFalse("it has left", seen("${name}_left"))
        // (a finger is near nothing: wherever it touches calls it, for a while)
        tap(640f, 300f)
        assertTrue("a finger's touch", seen("${name}_touch"))
        rest("${name}_touch_rest")
        assertFalse(seen("${name}_touch_over"))
    }

    @Test fun `the whole window's way out is seen as it opens, near the mouse, at the keyboard and after a finger's touch`() {
        songs()
        EventQueue.invokeAndWait { app.play.playLocal(app.library.songs.filter { it.album == "Harbour" }, 0); app.toggle() }
        shot("hand_before", 1f)
        EventQueue.invokeAndWait { app.shell.whole(true) }
        comesAndGoes(TAG_WHOLE_CLOSE, "hand_whole", 160f, 70f)
        // (a finger on its place while it is not seen calls it, and only the next one goes out)
        tap(at.center.x, at.center.y)
        assertTrue("called", seen("hand_whole_called"))
        assertTrue("and nothing left", app.shell.whole)
        rest("hand_whole_called_rest")
        key(Key.Tab, shift = true)
        assertTrue("the keyboard is at it", seen("hand_whole_key"))
        rest("hand_whole_key_rest")
        assertTrue("and stays", seen("hand_whole_key_still"))
        key(Key.Enter)
        shot("hand_whole_out", 0.6f)
        assertFalse(app.shell.whole)
        EventQueue.invokeAndWait { app.shell.whole(true) }
        shot("hand_whole_again", 0.5f)
        tap(at.center.x, at.center.y)
        assertFalse("seen, a finger's first touch goes out", app.shell.whole)
    }

    @Test fun `the full screen's way out is seen the same, and what lies near it is still the page's`() {
        songs()
        scene.close()
        var covers by mutableStateOf(false)
        var left = 0
        val frame = WindowFrame()
        scene = ImageComposeScene(1280, 720, Density(1f), coroutineContext = Dispatchers.Main) {
            PcShell(app, full = covers, menus = remember { MenuHost().also { menus = it } }, top = { WindowTop(frame, filled = false, covers, leave = { left++ }) {} })
        }
        shot("hand_window", 1f)
        assertTrue(findAll(TAG_LEAVE).isEmpty())
        EventQueue.invokeAndWait { covers = true }
        comesAndGoes(TAG_LEAVE, "hand_full", 1230f, 80f)
        // (the queue's button stands within what is near)
        val queue = find(words = app.getString(R.string.pc_queue)) { it.boundsInWindow.top < 44f }.center
        assertTrue("$queue by $at", at.left - queue.x < 64f)
        val was = app.shell.panel
        click(queue.x, queue.y)
        shot("hand_full_queue", 0.6f)
        assertEquals("it opens", PanelTab.QUEUE, app.shell.panel)
        EventQueue.invokeAndWait { app.shell.open(was) }
        shot("hand_full_queue_shut", 0.6f)
        assertEquals(0, left)
        mouse(PointerEventType.Move, 640f, 300f)
        rest("hand_full_again")
        tap(at.center.x, at.center.y)
        assertEquals("only called", 0, left)
        tap(at.center.x, at.center.y)
        assertEquals(1, left)
        click(at.center.x, at.center.y, false)
        assertEquals("the mouse's", 2, left)
        // (over the player that fills the window too, whose own ground takes presses)
        EventQueue.invokeAndWait { app.shell.whole(true) }
        shot("hand_full_whole", 0.6f)
        click(at.center.x, at.center.y, false)
        assertEquals("over the whole window's player", 3, left)
        press(TAG_WHOLE_CLOSE)
        shot("hand_full_whole_out", 0.6f)
        assertFalse(app.shell.whole)
    }

    /** With [type] a finger's: what a tap is in this rig. */
    private fun tap(x: Float, y: Float) { EventQueue.invokeAndWait { app.desk.mouse = false }; tap(x, y, PointerType.Touch); shot("hand_tap", 0.1f) }
}
