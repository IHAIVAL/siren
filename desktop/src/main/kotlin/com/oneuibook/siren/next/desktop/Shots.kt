package com.oneuibook.siren.next.desktop

import androidx.compose.ui.awt.ComposeWindow
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import com.oneuibook.siren.next.desktop.screens.library.Keeps
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.state.Source
import java.awt.Point
import java.awt.Rectangle
import java.awt.Robot
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * What the app looks like and how it moves on a real Windows (`--shots <folder> <width>x<height>`, the window's size in px;
 * CI's machine, .github/workflows/pc-probe.yml, once for each scale a PC may have): pictures of the window itself, not of a
 * test's drawing, then a long list turned with the wheel and the player opened and shut, and what [Meter] had to say of it.
 * [how] "short": only the start and three pages, looked at and not kept, to do it many times over; "pull": the large and the small window
 * pulled at the corner ([PullCheck]).
 */
class Shots(private val app: PcApp, private val out: File, private val size: String, how: String) {
    private val short = how == "short"
    private val pull = how == "pull"
    private val seen = HashMap<Int, String>()
    private val twice = ArrayList<String>()
    private val wrong = ArrayList<String>()

    suspend fun run(window: ComposeWindow): Unit = withContext(Dispatchers.IO) {
        out.mkdirs()
        // (nobody is there to close a window that stays)
        val broke = runCatching { take(window) }.exceptionOrNull()
        if (broke != null) File(out, "shot_failed_$size.txt").writeText(broke.stackTraceToString())
        // (each shows something else: two that are the same are of a window that stood still)
        if (twice.isNotEmpty()) File(out, "shot_failed_$size.txt").writeText(twice.joinToString("\n"))
        exitProcess(if (broke == null && twice.isEmpty() && wrong.isEmpty()) 0 else 1)
    }

    private suspend fun take(window: ComposeWindow) {
        while (Meter.start[StartTimes.SCREEN] == null) delay(20)
        val scale = window.graphicsConfiguration.defaultTransform.scaleX
        val (w, h) = size.split('x').map { (it.toInt() / scale).roundToInt() }
        val name = "${(scale * 100).roundToInt()}_$size"
        val robot = Robot()
        onWindow { window.setBounds(0, 0, w, h); window.toFront(); app.browse.pickSource(Source.LOCAL) }
        MadeUp.into(app, File(out, "made-up"), SONGS)
        val songs = app.folders.state.value.songs
        // ([still]: the pointer stays, what it opened stays with it)
        fun picture(of: String, still: Boolean = false) {
            // (the pointer is out of the way: what lies under it is lit)
            val on = window.bounds
            if (!still) robot.mouseMove(on.x + on.width / 2, on.y + 8)
            Thread.sleep(700)
            // (as the screen has it, pixel by pixel: the plain way gives a picture in dp)
            runCatching {
                val all = robot.createMultiResolutionScreenCapture(Rectangle(window.locationOnScreen, window.size)).resolutionVariants.last() as BufferedImage
                seen.put(all.getRGB(0, 0, all.width, all.height, null, 0, all.width).contentHashCode(), of)?.let { twice += "$of looks as $it did" }
                if (!short) ImageIO.write(all, "png", File(out, "shot_${name}_$of.png"))
            }
        }
        fun near(at: Point) = robot.mouseMove(window.x + at.x, window.y + at.y)
        step(1500) { app.play.playLocal(songs, 0) }
        if (pull) return pulled(window, "${(scale * 100).roundToInt()}")
        step(2000) { app.browse.select(Tab.HOME) }; picture("home")
        val idle = if (short) "" else still()
        step(1500) { app.browse.show(Tab.LIBRARY, listOf(ThisPc.route(app))) }; picture("this_pc")
        if (short) {
            step(1500) { app.browse.select(Tab.SONGS) }; picture("songs")
            File(out, "start_$name.txt").appendText("${Meter.drawing.lines().first()}\n")
            onWindow { app.close() }
            return
        }
        step(1500) { Keeps.open(app, Keeps.PLAYLISTS) }; picture("library")
        step(1500) { app.shell.search(); app.browse.search.type("Song") }; picture("search")
        step(1500) { app.browse.closeSearch(); app.browse.select(Tab.SONGS) }; picture("songs")
        // (the list by the wheel, a notch every tenth of a second as a finger turns it, there and back)
        val on = window.bounds
        robot.mouseMove(on.x + on.width / 3, on.y + on.height / 2)
        for (way in listOf(1, 1, 1, -1, -1)) { repeat(10) { robot.mouseWheel(way); delay(100) }; delay(500) }
        // (a menu, at the row under the pointer)
        robot.mousePress(InputEvent.BUTTON3_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON3_DOWN_MASK)
        delay(700)
        picture("menu", still = true)
        robot.keyPress(KeyEvent.VK_ESCAPE); robot.keyRelease(KeyEvent.VK_ESCAPE)
        // (what comes with the mouse over a list: the row's buttons, the scroll bar)
        delay(400)
        robot.mouseWheel(1)
        picture("list_mouse", still = true)
        step(1500) { app.shell.open(PanelTab.LYRICS) }; picture("lyrics")
        step(1500) { app.shell.open(PanelTab.QUEUE) }; picture("queue")
        // (its way out is seen for three seconds, and again with the mouse near it, in what would else be the window's title bar)
        step(3500) { app.shell.whole(true) }; picture("whole")
        near(Point(150, 20)); picture("whole_near", still = true)
        // (over a dark cover, a bright one and one of many small things; in the window's first size, for the others show no more)
        if (size == FIRST) for (n in 1..MadeUp.SHAPES) {
            val of = songs.filter { it.album == "Album $n" }
            step(2500) { app.play.playLocal(of, 0) }; picture("whole_$n")
        }
        delay(3000)
        for (n in 1..3) { step(900) { app.shell.whole(false) }; step(900) { app.shell.whole(true) } }
        step(900) { app.shell.whole(false); app.shell.open(PanelTab.NOW) }
        step(1500) { app.browse.open(Route.Settings("playback")) }; picture("settings")
        // (a question in the middle of the window; opened, it asks nobody for anything)
        step(900) { app.shell.setup = true }; picture("dialog")
        step(600) { app.shell.setup = false }
        if (size == FIRST) {
            // (over the whole screen, F11, whose way out is at the right)
            step(3500) { app.shortcuts.fill() }; picture("full")
            near(Point(window.width - 60, 60)); picture("full_near", still = true)
            step(1500) { app.shortcuts.fill() }
            step(1500) { app.browse.app.setTheme("dark"); app.shell.open(null); app.browse.show(Tab.HOME, emptyList()) }; picture("home_dark")
            step(1500) { app.browse.show(Tab.SONGS, emptyList()); app.shell.open(PanelTab.NOW) }; picture("songs_dark")
        }
        step(6000) { if (app.store.value.playback.playing) app.play.toggle() }
        File(out, "shot_$name.txt").writeText("$idle\n${app.report()}\n")
        onWindow { app.close() }
    }

    /** How well the picture goes along with the window while an edge of it is pulled at (resize_….txt, and what was to be seen meanwhile). */
    private suspend fun pulled(window: ComposeWindow, name: String) {
        val lines = ArrayList(Meter.drawing.lines())
        val check = PullCheck(window)
        suspend fun one(what: String, dx: Int, dy: Int) {
            val how = check.pull(what, dx, dy)
            lines += "$what: $how"
            ImageIO.write(check.look(dx, dy), "png", File(out, "resize_${name}_$what.png"))
            if (how.pictures == 0 || how.apart > APART || how.pictures > how.drawn * ONCE) wrong += "$what: $how"
        }
        // (at its lower right corner as it comes up)
        suspend fun small(w: Int, h: Int) = step(1500) { val b = window.bounds; val i = window.insets; window.setBounds(b.x + b.width - w - i.left - i.right, b.y + b.height - h - i.bottom, w + i.left + i.right, h + i.bottom) }
        step(1500) { app.browse.select(Tab.SONGS) }
        one("large", 150, 110)
        step(1500) { app.shell.mini(true) }
        small(320, 320); one("square", -170, -150)
        small(300, 440); one("tall", -60, -150)
        small(380, 100); one("bar", -120, 0)
        val given = check.given()
        lines += "given a size by the app while it is held: ${if (given) "took it" else "stands still"}"
        if (!given) wrong += "the app stands still"
        File(out, "resize_$name.txt").writeText((lines + Meter.frames.lines() + wrong).joinToString("\n") + "\n")
        // (nothing can be asked of it any more)
        if (!given) Runtime.getRuntime().halt(1)
        step(1500) { app.shell.mini(false) }
        onWindow { app.close() }
    }

    /** Nobody does anything and nothing moves: nothing is to be drawn either. */
    private suspend fun still(): String {
        delay(1500)
        val before = Meter.frames.idle
        delay(STILL_MS)
        return "home stood still for ${STILL_MS / 1000} s: ${Meter.frames.idle - before} frames"
    }

    private suspend fun step(ms: Long, f: () -> Unit) { onWindow(f); delay(ms) }
    private suspend fun onWindow(f: () -> Unit) = withContext(Dispatchers.Main) { f() }

    private companion object {
        const val SONGS = 500
        const val STILL_MS = 8000L
        /** For how much of a pull the picture may have another size than the window. */
        const val APART = 0.25
        /** How many pictures there may be for each size (a few more come whenever the hand rests). */
        const val ONCE = 1.5
        /** The window as it opens for the first time, 1200 by 760 dp, on a notebook at 125 %. */
        const val FIRST = "1500x950"
    }
}
