package com.oneuibook.siren.next.desktop

import java.awt.GraphicsEnvironment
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

    private const val BAR = 32
    private const val HOLD = 120
}
