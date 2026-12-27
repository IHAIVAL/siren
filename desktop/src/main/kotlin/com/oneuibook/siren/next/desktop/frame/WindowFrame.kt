package com.oneuibook.siren.next.desktop.frame

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.ffi.FrameButton
import com.oneuibook.siren.next.desktop.ffi.FrameListener
import com.oneuibook.siren.next.desktop.ffi.FramePlace
import com.oneuibook.siren.next.desktop.ffi.FramePlaces
import com.oneuibook.siren.next.desktop.ffi.frameDark
import com.oneuibook.siren.next.desktop.ffi.framePlaces
import com.oneuibook.siren.next.desktop.ffi.frameSmall
import com.oneuibook.siren.next.desktop.ffi.takeFrame
import com.oneuibook.siren.next.desktop.ffi.watchPointer
import com.sun.jna.Native
import java.awt.Window
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

/**
 * The window's frame when it is the app's own: Windows' title bar is gone, the app's upper row lies in its place, and Windows is
 * told what there moves the window, which are its three buttons ([WindowButtons]) and what is the app's ([kept]). Moving,
 * filling the screen, the snap layouts and pulling at the edges stay Windows' own doing (desktop/native/src/frame.rs).
 */
class WindowFrame(private val os: Os = Windows) {
    /** Who is told; a test has its own. */
    interface Os {
        fun take(window: Long, listener: FrameListener)
        fun places(all: FramePlaces)
        fun dark(window: Long, dark: Boolean)
        /** The window lies over the others and never fills its screen ([small]). */
        fun small(window: Long, small: Boolean)
        /** The panes Java put into the window let what lies there through. */
        fun panes(window: Long)
    }

    /** False: the window has the title bar of its system (another system than Windows, or it was refused). */
    var on by mutableStateOf(false)
        private set
    /** For the status text: how it went. */
    var said = "not asked"
        private set
    /** The button under the pointer, and whether it is held down: Windows keeps the pointer to itself there. */
    var over by mutableStateOf<FrameButton?>(null)
        private set
    var down by mutableStateOf(false)
        private set

    /** Two presses on what moves the window, while it is the small one: Windows keeps those to itself too. */
    var twice: () -> Unit = {}

    private val kept = LinkedHashMap<Any, FramePlace>()
    /** What the large window keeps, while it is the small one and nothing of the large one is there to say that it went. */
    private val aside = LinkedHashMap<Any, FramePlace>()
    private var small = false
    private val buttons = HashMap<FrameButton, FramePlace>()
    private var height = 0
    private var covered = false
    private var told: FramePlaces? = null

    /** Before [window] is shown for the first time: its title bar is never seen. */
    fun of(window: Window) {
        if (window.isDisplayable) take(numberOf(window))
        else window.addHierarchyListener(object : HierarchyListener {
            override fun hierarchyChanged(e: HierarchyEvent) {
                if (e.changeFlags and HierarchyEvent.DISPLAYABILITY_CHANGED.toLong() == 0L || !window.isDisplayable) return
                window.removeHierarchyListener(this)
                take(numberOf(window))
            }
        })
    }

    private fun numberOf(window: Window): Long = try { Native.getWindowID(window) } catch (e: Exception) { 0 } catch (e: LinkageError) { 0 }

    /** [window]: as Windows numbers it. */
    internal fun take(window: Long) {
        try {
            os.take(window, object : FrameListener {
                // (on the thread that hears Windows, which waits for the answer)
                override fun over(button: FrameButton?, down: Boolean) = SwingUtilities.invokeLater { over = button; this@WindowFrame.down = down }
                override fun twice() = SwingUtilities.invokeLater { if (small) this@WindowFrame.twice() }
                override fun motion(on: Boolean) = SwingUtilities.invokeLater { Motion.on = on }
            })
            on = true
            said = "own"
        } catch (e: Exception) { said = "${e.message ?: e}" } catch (e: LinkageError) { said = "$e" }
    }

    /** Once the window is there with its panes in it. */
    fun ready(window: Window) { if (on) runCatching { os.panes(numberOf(window)) } }

    fun dark(window: Window, dark: Boolean) { if (on) runCatching { os.dark(numberOf(window), dark) }.onFailure { said = "own, dark: ${it.message}" } }

    /** [window] is the small one now, or the large one again: before it gets that one's size. */
    fun small(window: Window, on: Boolean) = small(numberOf(window), on)

    internal fun small(window: Long, on: Boolean) {
        if (on == small) return
        small = on
        if (on) aside.putAll(kept)
        kept.clear()
        if (!on) { kept.putAll(aside); aside.clear() }
        if (this.on) runCatching { os.small(window, on) }.onFailure { said = "own, small: ${it.message}" }
        tell()
    }

    /** How far down the window can be held to move it, in pixels. */
    fun height(px: Int) { if (px != height) { height = px; tell() } }

    /** Something lies over all of the window, as an open menu does: a press beside it is the app's, and closes it. */
    fun covered(on: Boolean) { if (on != covered) { covered = on; tell() } }

    /** [what] wants the pointer to itself at [at]; null: it is gone. */
    fun kept(what: Any, at: Rect?) { if (at == null) aside -= what; if (put(kept, what, at)) tell() }

    fun button(b: FrameButton, at: Rect?) { if (put(buttons, b, at)) tell() }

    private fun <K : Any> put(all: MutableMap<K, FramePlace>, what: K, at: Rect?): Boolean {
        val place = at?.takeIf { it.width > 0f && it.height > 0f }?.let { FramePlace(it.left.roundToInt(), it.top.roundToInt(), it.right.roundToInt(), it.bottom.roundToInt()) }
        return (if (place == null) all.remove(what) else all.put(what, place)) != place
    }

    private fun tell() {
        if (!on) return
        val now = FramePlaces(if (covered) 0 else height, if (covered) emptyList() else kept.values.toList(), buttons[FrameButton.MINIMIZE], buttons[FrameButton.FILL], buttons[FrameButton.CLOSE])
        if (now == told) return
        told = now
        runCatching { os.places(now) }.onFailure { said = "own, places: ${it.message}" }
    }

    companion object {
        private const val TOGETHER = "skiko.rendering.windows.direct3DSynchronousLiveResize"

        /**
         * Once, before the first window: while an edge is pulled at, what is in the window is drawn in its new size within the very
         * step that gives the window that size. Skiko's own way else is to let the window go ahead and draw afterwards, up to
         * twice for a size and each waiting for the screen: the window trembles, the smaller it is the more of it. (Skiko puts
         * itself in front of the window's procedure for this when it begins to draw, and has to be told the size this frame
         * makes of it: [of] is there before that.)
         */
        fun together() { if (System.getProperty(TOGETHER) == null) System.setProperty(TOGETHER, "true") }
    }

    private object Windows : Os {
        override fun take(window: Long, listener: FrameListener) = takeFrame(window, listener)
        override fun places(all: FramePlaces) = framePlaces(all)
        override fun dark(window: Long, dark: Boolean) = frameDark(window, dark)
        override fun small(window: Long, small: Boolean) = frameSmall(window, small)
        override fun panes(window: Long) { watchPointer(window) }
    }
}

/** Null: nothing here belongs to a window's frame (a test, or a window with its system's title bar). */
val LocalWindowFrame = staticCompositionLocalOf<WindowFrame?> { null }

/** In the window's upper row: this hears the pointer itself, and does not move the window. */
fun Modifier.kept(): Modifier = this then KeptElement

private data object KeptElement : ModifierNodeElement<KeptNode>() {
    override fun create() = KeptNode()
    override fun update(node: KeptNode) {}
    override fun InspectorInfo.inspectableProperties() { name = "kept" }
}

private class KeptNode : Modifier.Node(), GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var frame: WindowFrame? = null
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val f = currentValueOf(LocalWindowFrame)
        if (f !== frame) { frame?.kept(this, null); frame = f }
        f?.kept(this, coordinates.boundsInWindow())
    }
    override fun onDetach() { frame?.kept(this, null); frame = null }
}
