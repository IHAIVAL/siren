package com.oneuibook.siren.next.desktop

import androidx.compose.ui.awt.ComposeWindow
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.PlayerMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Rectangle
import java.awt.Robot
import java.awt.image.RenderedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.system.exitProcess

/**
 * What the app looks like and how it moves on a real Windows (`--shots <folder> <width>x<height>`, the window's size in px;
 * CI's machine, .github/workflows/pc-probe.yml, once for each scale a PC may have): pictures of the window itself, not of a
 * test's drawing, then a long list turned with the wheel and the player opened and shut, and what [Meter] had to say of it.
 */
class Shots(private val app: PcApp, private val motion: PlayerMotion, private val out: File, private val size: String) {
    suspend fun run(window: ComposeWindow): Unit = withContext(Dispatchers.IO) {
        out.mkdirs()
        // (nobody is there to close a window that stays)
        val broke = runCatching { take(window) }.exceptionOrNull()
        if (broke != null) File(out, "shot_failed_$size.txt").writeText(broke.stackTraceToString())
        exitProcess(if (broke == null) 0 else 1)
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
        fun picture(of: String) {
            // (the pointer is out of the way: what lies under it is lit)
            val on = window.bounds
            robot.mouseMove(on.x + on.width / 2, on.y + 8)
            Thread.sleep(700)
            // (as the screen has it, pixel by pixel: the plain way gives a picture in dp)
            runCatching { ImageIO.write(robot.createMultiResolutionScreenCapture(Rectangle(window.locationOnScreen, window.size)).resolutionVariants.last() as RenderedImage, "png", File(out, "shot_${name}_$of.png")) }
        }
        step(2000) { app.browse.select(Tab.HOME) }; picture("home")
        step(1500) { app.browse.select(Tab.SONGS) }; picture("songs")
        // (the list by the wheel, a notch every tenth of a second as a finger turns it, there and back)
        val on = window.bounds
        robot.mouseMove(on.x + on.width / 3, on.y + on.height / 2)
        for (way in listOf(1, 1, 1, -1, -1)) { repeat(10) { robot.mouseWheel(way); delay(100) }; delay(500) }
        step(1500) { app.play.playLocal(songs, 0) }
        step(1500) { motion.run(motion.open, 1f) }; picture("player")
        step(2500) { if (motion.lyrics.targetValue < 0.5f) motion.show(Panel.LYRICS) }; picture("lyrics")
        delay(4000)
        step(1000) { motion.show(Panel.LYRICS) }
        for (n in 1..3) { step(900) { motion.run(motion.open, 0f) }; step(900) { motion.run(motion.open, 1f) } }
        step(1500) { app.browse.open(Route.Settings("playback")) }; picture("settings")
        step(6000) { if (app.store.value.playback.playing) app.play.toggle() }
        File(out, "shot_$name.txt").writeText(app.report() + "\n")
        onWindow { app.close() }
    }

    private suspend fun step(ms: Long, f: () -> Unit) { onWindow(f); delay(ms) }
    private suspend fun onWindow(f: () -> Unit) = withContext(Dispatchers.Main) { f() }

    private companion object { const val SONGS = 500 }
}
