package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.frame.WindowFrame
import java.awt.Dimension
import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit

/**
 * The app's window made small and kept over the others, and as it was before again. It is the same window: nothing in it is made
 * anew. All of it is done at the window itself and not through its state, which reaches it a frame later and would size a window
 * that still fills its screen. Its place is kept apart from the large one's ([Main] does not write that one down meanwhile). On
 * the window's thread.
 */
internal class SmallWindow(private val window: Frame, private val settings: PcSettings, private val frame: WindowFrame) {
    private class Before(val bounds: Rectangle, val filled: Boolean)
    private var before: Before? = null

    val on: Boolean get() = before != null

    /** The least it can be made with everything in it at [zoom]. */
    fun least(zoom: Int): Dimension = PcWindowPlace.around(PcWindowPlace.MINI_LEAST, zoom, window.insets)

    fun enter(zoom: Int) {
        if (on) return
        there()
        val filled = window.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
        if (filled) window.extendedState = Frame.NORMAL
        before = Before(window.bounds, filled)
        frame.small(window, true)
        window.minimumSize = least(zoom)
        window.isAlwaysOnTop = true
        val keys = listOf(X, Y, W, H).map { settings.int(it) }
        val was = if (null in keys) null else Rectangle(keys[0]!!, keys[1]!!, keys[2]!!, keys[3]!!)
        put(PcWindowPlace.mini(was, zoom, window.insets, free(), PcWindowPlace.screens()))
    }

    /** [smallest]: what the large window can be made at least. */
    fun leave(smallest: Dimension) {
        val b = before ?: return
        there()
        keep()
        window.isAlwaysOnTop = false
        frame.small(window, false)
        val at = PcWindowPlace.again(b.bounds.x, b.bounds.y, b.bounds.width, PcWindowPlace.screens()) ?: free().let { PcWindowPlace.onScreen(null, null, b.bounds.width, it) }
        put(Rectangle(at, b.bounds.size))
        window.minimumSize = smallest
        if (b.filled) window.extendedState = window.extendedState or Frame.MAXIMIZED_BOTH
        before = null
        window.validate()
    }

    /** Writes down where the small window is. */
    fun keep() {
        if (!on || window.extendedState and Frame.ICONIFIED != 0) return
        val r = window.bounds
        settings[X] = "${r.x}"; settings[Y] = "${r.y}"; settings[W] = "${r.width}"; settings[H] = "${r.height}"
    }

    /** (one that is put away has no size to change) */
    private fun there() { if (window.extendedState and Frame.ICONIFIED != 0) window.extendedState = window.extendedState and Frame.ICONIFIED.inv() }

    /** (on a screen of another scale Windows gives it another size as it gets there) */
    private fun put(to: Rectangle) {
        repeat(2) { if (window.bounds != to) window.bounds = to }
        window.validate()
    }

    private fun free(): Rectangle {
        val s = window.graphicsConfiguration.bounds
        val bars = Toolkit.getDefaultToolkit().getScreenInsets(window.graphicsConfiguration)
        return Rectangle(s.x + bars.left, s.y + bars.top, s.width - bars.left - bars.right, s.height - bars.top - bars.bottom)
    }

    private companion object {
        const val X = "mini_x"
        const val Y = "mini_y"
        const val W = "mini_w"
        const val H = "mini_h"
    }
}
