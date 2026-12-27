package com.oneuibook.siren.next.desktop

import androidx.compose.ui.awt.ComposeWindow
import com.oneuibook.siren.next.desktop.meter.Meter
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.Robot
import java.awt.event.InputEvent
import java.awt.image.BufferedImage
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * [Shots]' look at a window that is pulled at its upper left corner, out and back as a hand does it: Windows moves the edge at
 * once, and what is in the window follows when it is drawn. As long as the two are not of one size, the window trembles. They
 * are compared in Windows' own pixels.
 */
internal class PullCheck(private val window: ComposeWindow) {
    /** One size the window or its picture had since [at] (System.nanoTime). */
    class Size(val at: Long, val w: Int, val h: Int) { infix fun like(o: Size) = abs(w - o.w) <= 1 && abs(h - o.h) <= 1 }

    /**
     * How a pull went: how many sizes the window had, how many pictures were drawn and of how many sizes, the times from one size to the next
     * in the picture (ms), how much of the time the picture had another size than the window (0–1) and the longest of these stretches (ms).
     */
    class Pulled(val sizes: Int, val pictures: Int, val drawn: Int, val middle: Double, val most: Double, val apart: Double, val longest: Double) {
        override fun toString() = String.format(Locale.ROOT, "%d sizes, %d pictures of %d sizes, from size to size %.1f ms in the middle, %.1f at 95 %%; picture and window apart %.0f %% of the time, %.1f ms at the longest",
            sizes, pictures, drawn, middle, most, apart * 100, longest)
    }

    private val user = NativeLibrary.getInstance("user32")
    private val client = user.getFunction("GetClientRect")
    private val handle = Pointer(window.windowHandle)
    private fun now(all: Memory): Size { client.invokeInt(arrayOf(handle, all)); return Size(System.nanoTime(), all.getInt(8), all.getInt(12)) }

    private val times = ConcurrentLinkedQueue<String>()
    private fun quiet() {
        if (System.getProperty("siren.quiet") == null) return
        javax.swing.RepaintManager.setCurrentManager(object : javax.swing.RepaintManager() {
            override fun addDirtyRegion(c: javax.swing.JComponent, x: Int, y: Int, w: Int, h: Int) {}
            override fun addDirtyRegion(c: java.awt.Window, x: Int, y: Int, w: Int, h: Int) {}
        })
        fun all(c: java.awt.Component) { c.ignoreRepaint = true; (c as? java.awt.Container)?.components?.forEach(::all) }
        all(window)
    }

    /** Pulls the corner by [dx], [dy] and back, [ROUNDS] times. [name]: as what the frames are counted. */
    fun pull(name: String, dx: Int, dy: Int): Pulled {
        val sizes = ArrayList<Size>()
        val pictures = ConcurrentLinkedQueue<Size>()
        val going = AtomicBoolean(true)
        quiet(); times.clear()
        val from = held { robot, x, y ->
            val move = Meter.frames.began(name)
            Meter.drawing.each = { w, h -> pictures += Size(System.nanoTime(), w, h); times += java.time.Instant.now().let { String.format(Locale.ROOT, "%.1f %dx%d", (it.epochSecond * 1_000_000 + it.nano / 1000) % 1_000_000_000 / 1000.0, w, h) } }
            val t0 = System.nanoTime()
            val watch = thread(isDaemon = true, name = "pull") {
                val all = Memory(16)
                while (going.get()) { val s = now(all); if (sizes.isEmpty() || sizes.last().let { it.w != s.w || it.h != s.h }) sizes += s; Thread.sleep(1) }
            }
            while (true) {
                val t = (System.nanoTime() - t0) / 1e9 / ROUND
                if (t >= ROUNDS) break
                val k = (1 - cos(t * 2 * PI)) / 2
                robot.mouseMove(x + (dx * k).roundToInt(), y + (dy * k).roundToInt())
                Thread.sleep(4)
            }
            robot.mouseMove(x, y)
            Thread.sleep(150)
            going.set(false)
            watch.join()
            Meter.drawing.each = null
            Meter.frames.ended(move)
            t0
        }
        times.toList().let { t -> t.drop(t.size / 3).take(30).forEach { System.err.println("PIC $it") } }
        return pulled(from, sizes, pictures.toList())
    }

    /** What is on the screen while the corner goes out: [SHOTS] looks at it, each just after a jump of the mouse, side by side in one picture. */
    fun look(dx: Int, dy: Int): BufferedImage {
        val at = Rectangle(window.bounds).apply { add(x + dx, y + dy) }.intersection(window.graphicsConfiguration.bounds)
        val shots = held { robot, x, y ->
            (1..SHOTS).map { i ->
                robot.mouseMove(x + dx * i / SHOTS, y + dy * i / SHOTS)
                Thread.sleep(5)
                robot.createScreenCapture(at).also { Thread.sleep(40) }
            }.also { robot.mouseMove(x, y); Thread.sleep(300) }
        }
        val (w, h) = at.width / 2 to at.height / 2
        val all = BufferedImage(w * ACROSS, h * ((SHOTS + ACROSS - 1) / ACROSS), BufferedImage.TYPE_INT_RGB)
        all.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            shots.forEachIndexed { i, s -> drawImage(s, i % ACROSS * w, i / ACROSS * h, w - 4, h - 4, null) }
            dispose()
        }
        return all
    }

    /** With the corner held, which was at x, y. */
    private fun <T> held(what: (Robot, Int, Int) -> T): T {
        // (a server's Windows only draws a line where the window would be, until it is let go)
        user.getFunction("SystemParametersInfoW").invokeInt(arrayOf(SPI_SETDRAGFULLWINDOWS, 1, null, 0))
        val robot = Robot()
        val (x, y) = window.contentPane.locationOnScreen.let { it.x + 2 to it.y + 2 }
        robot.mouseMove(x, y)
        Thread.sleep(300)
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
        Thread.sleep(200)
        return try { what(robot, x, y) } finally { robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(500) }
    }

    companion object {
        private const val ROUND = 1.2
        private const val ROUNDS = 3
        private const val SHOTS = 12
        private const val ACROSS = 4
        private const val SPI_SETDRAGFULLWINDOWS = 0x25

        /** [window], [picture]: the sizes each had, in order; [from]: when the pull began. */
        fun pulled(from: Long, window: List<Size>, picture: List<Size>): Pulled {
            val changed = picture.filterIndexed { i, p -> i == 0 || picture[i - 1].let { it.w != p.w || it.h != p.h } }
            val steps = changed.zipWithNext { a, b -> (b.at - a.at) / 1e6 }.sorted()
            fun share(part: Double) = if (steps.isEmpty()) 0.0 else steps[((steps.size - 1) * part).roundToInt()]
            var apart = 0L; var longest = 0L; var since: Long? = null
            val times = (window + picture).sortedBy { it.at }
            var w: Size? = null; var p = window.firstOrNull()
            val of = window.toSet()
            for (s in times) {
                if (s in of) w = s else p = s
                val one = w == null || p == null || w like p
                if (one) { since?.let { val t = s.at - it; apart += t; longest = maxOf(longest, t) }; since = null } else if (since == null) since = s.at
            }
            val all = (times.lastOrNull()?.at ?: from) - from
            return Pulled(window.size - 1, picture.size, changed.size, share(0.5), share(0.95), if (all <= 0) 0.0 else apart.toDouble() / all, longest / 1e6)
        }
    }
}
