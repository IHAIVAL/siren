package com.oneuibook.siren.next.desktop

import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Insets
import java.awt.Point
import java.awt.Rectangle

/** Where on the user's screens the window opens: where it was, if that is still on one of them. */
internal object PcWindowPlace {
    fun screens(): List<Rectangle> = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }

    /** The window's corner as it was, or null: the middle of the first screen. A bar too far out to be taken hold of does not count as being there. */
    fun again(x: Int?, y: Int?, width: Int, screens: List<Rectangle>): Point? {
        if (x == null || y == null) return null
        val bar = Rectangle(x, y, width, BAR)
        return Point(x, y).takeIf { screens.any { s -> s.intersection(bar).let { it.width >= HOLD && it.height >= BAR / 2 } } }
    }

    /** The screen most of a window at [at] is on. */
    fun screenOf(at: Rectangle, screens: List<Rectangle>): Rectangle? =
        screens.map { it to it.intersection(at) }.filter { (_, i) -> !i.isEmpty }.maxByOrNull { (_, i) -> i.width.toLong() * i.height }?.first

    /** What is kept of a window that fills [screen] and was at [x], [y] before: a place on that screen, so it fills the same one next time. */
    fun onScreen(x: Int?, y: Int?, width: Int, screen: Rectangle): Point =
        again(x, y, width, listOf(screen)) ?: Point(screen.x + 40, screen.y + 40)

    /** What the small window has inside at first, and at least, dp ([com.oneuibook.siren.next.desktop.shell.MiniWindow]). */
    val MINI = Dimension(320, 320)
    val MINI_LEAST = Dimension(280, 96)

    /** A window with [inside] in it, everything [zoom] hundredths as large, and Windows' [frame] around it. */
    fun around(inside: Dimension, zoom: Int, frame: Insets) =
        Dimension(Zoom.smallest(inside.width, zoom) + frame.left + frame.right, Zoom.smallest(inside.height, zoom) + frame.top + frame.bottom)

    /**
     * Where the small window goes: where it was ([was]) if that is still on a screen, never larger than that screen, else in the lower
     * right corner of [free], the part of the large one's screen that no taskbar has. [frame]: what of Windows' own lies around it,
     * out of sight.
     */
    fun mini(was: Rectangle?, zoom: Int, frame: Insets, free: Rectangle, screens: List<Rectangle>): Rectangle {
        val least = around(MINI_LEAST, zoom, frame)
        val first = around(MINI, zoom, frame)
        val at = was?.let { again(it.x, it.y, it.width, screens) }
        val room = at?.let { screenOf(was, screens) } ?: free
        val w = (was?.width ?: first.width).coerceIn(least.width, maxOf(least.width, room.width))
        val h = (was?.height ?: first.height).coerceIn(least.height, maxOf(least.height, room.height))
        if (at != null) return Rectangle(at.x, at.y, w, h)
        return Rectangle(free.x + free.width - CORNER - w + frame.right, free.y + free.height - CORNER - h + frame.bottom, w, h)
    }

    /** As far from the screen's edges the small window begins, dp. */
    private const val CORNER = 16
    private const val BAR = 32
    private const val HOLD = 120
}
