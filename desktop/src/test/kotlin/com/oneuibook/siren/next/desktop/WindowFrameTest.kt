package com.oneuibook.siren.next.desktop

import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.ffi.FrameButton
import com.oneuibook.siren.next.desktop.ffi.FrameListener
import com.oneuibook.siren.next.desktop.ffi.FramePlace
import com.oneuibook.siren.next.desktop.ffi.FramePlaces
import com.oneuibook.siren.next.desktop.frame.LocalWindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowTop
import com.oneuibook.siren.next.desktop.frame.kept
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.MenuHost
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skiko.SkikoProperties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue

/** What Windows is told of the window's upper row, and what the app draws there. The native part's own rules are tested in Rust. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class WindowFrameTest : PcWindowRig() {
    private class Asked(private val refuse: Boolean = false) : WindowFrame.Os {
        var listener: FrameListener? = null
        val told = ArrayList<FramePlaces>()
        override fun take(window: Long, listener: FrameListener) { if (refuse) error("no Windows"); this.listener = listener }
        override fun places(all: FramePlaces) { told += all }
        override fun dark(window: Long, dark: Boolean) {}
        override fun panes(window: Long) {}
        override fun small(window: Long, small: Boolean) { sizes += small }
        val sizes = ArrayList<Boolean>()
    }

    private val os = Asked()
    private val frame = WindowFrame(os)

    /** Skiko reads this once, by a name of its own: another version may have another one. */
    @Test fun whatIsInTheWindowIsDrawnWithItsNewSize() {
        WindowFrame.together()
        assertTrue(SkikoProperties.direct3DSynchronousLiveResize)
    }

    @Test fun `Windows' switch for animations is heard while the window is there`() {
        val asked = Asked()
        val frame = WindowFrame(asked)
        frame.take(7)
        try {
            for (on in listOf(false, true)) {
                asked.listener!!.motion(on)
                EventQueue.invokeAndWait {}
                assertEquals(on, Motion.on)
                assertEquals(if (on) 1f else 0f, Motion.scaleFactor)
                assertEquals(if (on) 1f else 0f, Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f))
            }
        } finally { Motion.on = true }
    }

    @Test fun `windows knows the row, what is the app's in it and the three buttons, on a PC at 125 percent`() {
        frame.take(7)
        scene.close()
        draw(framed(1500, 940, 1.25f))
        val now = os.told.last()
        assertEquals("44 dp", 55, now.height)
        assertEquals(FramePlace(1442, 0, 1500, 55), now.close)
        assertEquals("the buttons lie beside each other", now.close!!.left, now.fill!!.right)
        assertEquals(now.fill!!.left, now.minimize!!.right)
        // (the menu, back and forward, the search field, the account, the lyrics, the queue, the panel's button; the window is moved by what lies between them)
        assertEquals("$now", 7, now.kept.size)
        val across = now.kept.sortedBy { it.left }
        for ((a, b) in across.zipWithNext()) assertTrue("$a $b", a.right <= b.left)
        assertTrue("room to take the window by", across.last().right <= now.minimize!!.left && across.zipWithNext().any { (a, b) -> b.left - a.right > 200 })
        val n = os.told.size
        draw(scene)
        assertEquals("nothing moved, nothing is told", n, os.told.size)
        shot("window_frame").close()
    }

    @Test fun `an open menu takes every press, and full screen has no buttons but the way out`() {
        frame.take(7)
        scene.close()
        draw(framed(1280, 720, 1f))
        EventQueue.invokeAndWait { menus.pop(listOf(MenuEntry("하나") {})) }
        draw(scene)
        assertEquals("the row would move the window from under the menu", 0, os.told.last().height)
        assertTrue(os.told.last().close != null)
        EventQueue.invokeAndWait { menus.dismiss() }
        for (i in 1..40) draw(scene)
        assertEquals(44, os.told.last().height)

        covers = true
        draw(scene)
        assertEquals(FramePlaces(0, os.told.last().kept, null, null, null), os.told.last())
        assertEquals(0, left)
        EventQueue.invokeAndWait {
            for (e in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) scene.sendPointerEvent(e, Offset(1258f, 22f))
        }
        draw(scene)
        assertEquals("the button at the right leaves it", 1, left)
    }

    @Test fun `a button lights up when windows says the pointer is on it`() {
        frame.take(7)
        scene.close()
        val before = pixel(framed(1280, 720, 1f), 1262, 4)
        os.listener!!.over(FrameButton.CLOSE, false)
        EventQueue.invokeAndWait {}
        assertEquals(Color(0xFFC42B1C).toArgb(), pixel(scene, 1262, 4))
        assertEquals("only that one", before, pixel(scene, 1200, 4))
        os.listener!!.over(null, false)
        EventQueue.invokeAndWait {}
        assertEquals(before, pixel(scene, 1262, 4))
    }

    @Test fun `with its system's title bar the window has no second row of buttons`() {
        val refused = Asked(refuse = true)
        val f = WindowFrame(refused).apply { take(7) }
        assertFalse(f.on)
        assertEquals("no Windows", f.said)
        scene.close()
        draw(framed(1280, 720, 1f, f))
        assertEquals(emptyList<FramePlaces>(), refused.told)
    }

    @Test fun `what leaves the row is the row's again`() {
        frame.take(7)
        scene.close()
        var there by mutableStateOf(true)
        scene = ImageComposeScene(400, 100, Density(1f), coroutineContext = Dispatchers.Main) {
            CompositionLocalProvider(LocalWindowFrame provides frame) {
                Box(Modifier.fillMaxSize()) { if (there) Box(Modifier.offset(20.dp, 6.dp).size(100.dp, 32.dp).kept()) }
            }
        }
        draw(scene)
        assertEquals(listOf(FramePlace(20, 6, 120, 38)), os.told.last().kept)
        EventQueue.invokeAndWait { there = false }
        draw(scene)
        assertEquals(emptyList<FramePlace>(), os.told.last().kept)
    }

    @Test fun `the small window keeps its own places, and the large one has its own again after`() {
        frame.take(7)
        val a = Any(); val b = Any(); val c = Any()
        var twice = 0
        frame.twice = { twice++ }
        frame.kept(a, Rect(0f, 0f, 10f, 10f)); frame.kept(b, Rect(20f, 0f, 30f, 10f))
        os.listener!!.twice(); EventQueue.invokeAndWait {}
        assertEquals("the large one is windows' to fill the screen with", 0, twice)
        frame.small(7, true)
        assertEquals(emptyList<FramePlace>(), os.told.last().kept)
        frame.kept(c, Rect(5f, 5f, 6f, 6f))
        assertEquals(listOf(FramePlace(5, 5, 6, 6)), os.told.last().kept)
        os.listener!!.twice(); EventQueue.invokeAndWait {}
        assertEquals(1, twice)
        // (one that goes meanwhile does not come back)
        frame.kept(b, null)
        frame.small(7, false)
        assertEquals(listOf(FramePlace(0, 0, 10, 10)), os.told.last().kept)
        assertEquals(listOf(true, false), os.sizes)
    }

    private var covers by mutableStateOf(false)
    private var left = 0
    private var clock = 0L

    private fun framed(w: Int, h: Int, scale: Float, f: WindowFrame = frame): ImageComposeScene {
        scene = ImageComposeScene(w, h, Density(scale), coroutineContext = Dispatchers.Main) {
            CompositionLocalProvider(LocalWindowFrame provides f) {
                PcShell(app, menus = remember { MenuHost().also { menus = it } }, top = { WindowTop(f, filled = false, covers, leave = { left++ }) {} })
            }
        }
        return scene
    }

    private fun draw(s: ImageComposeScene) = EventQueue.invokeAndWait { repeat(2) { clock += 16_000_000; s.render(clock).close() } }

    private fun pixel(s: ImageComposeScene, x: Int, y: Int): Int {
        var c = 0
        draw(s)
        EventQueue.invokeAndWait { clock += 16_000_000; s.render(clock).use { i -> Bitmap.makeFromImage(i).use { c = it.getColor(x, y) } } }
        return c
    }
}
