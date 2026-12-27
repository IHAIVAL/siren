package com.oneuibook.siren.next.desktop

import android.graphics.Bitmap
import androidx.compose.runtime.tooling.ComposeToolingApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.browse.ShareSung
import com.oneuibook.siren.next.browse.TAG_TABLE_PLAY
import com.oneuibook.siren.next.browse.TAG_TABLE_ROW
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.SoundEngine
import com.oneuibook.siren.next.core.ffi.SoundEvents
import com.oneuibook.siren.next.core.ffi.SoundFile
import com.oneuibook.siren.next.core.ffi.SoundSource
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.app.saveBackup
import com.oneuibook.siren.next.desktop.app.takeBackup
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.TAG_CARD
import com.oneuibook.siren.next.desktop.design.TAG_CARD_PLAY
import com.oneuibook.siren.next.desktop.ffi.FrameSpot
import com.oneuibook.siren.next.desktop.ffi.MediaButton
import com.oneuibook.siren.next.desktop.ffi.Names
import com.oneuibook.siren.next.desktop.ffi.NamesHeard
import com.oneuibook.siren.next.desktop.ffi.TaskbarButton
import com.oneuibook.siren.next.desktop.ffi.frameSpot
import com.oneuibook.siren.next.desktop.ffi.memory
import com.oneuibook.siren.next.desktop.frame.FrameSize
import com.oneuibook.siren.next.desktop.frame.Letters
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import com.oneuibook.siren.next.desktop.share.Films
import com.oneuibook.siren.next.desktop.share.ShareOut
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.screens.settings.copy
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.lyrics.VideoOcr
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.share.ClipTimes
import com.oneuibook.siren.next.share.FileBytes
import com.oneuibook.siren.next.share.FilmSound
import com.oneuibook.siren.next.share.ShareCard
import com.oneuibook.siren.next.share.ShareClip
import com.oneuibook.siren.next.share.ShareMotion
import com.oneuibook.siren.next.share.Stretch
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmBotGuard
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmItx
import com.oneuibook.siren.next.ytm.YtmStream
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.awt.Color
import java.awt.Frame
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.WindowEvent
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import javax.imageio.ImageIO
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The app without anybody at the PC (CI's Windows machine, .github/workflows/pc-probe.yml): reads a folder of songs, plays
 * one as far as the machine has an output, takes a file as Explorer hands it over ([opened]), makes the window small ([mini]), pulls at the edge of both ([pulled]), uses the mouse and keys on the list of them ([hands]), goes
 * into the tray and comes back, shows a clip ([clips]) and a song's own video ([FilmCheck]), reads lyrics off a video ([reading]), asks Spotify's player to connect with a token it must refuse, plays a song of YouTube Music's signed out, writes `report.txt` and pictures of the window into [out], and
 * ends with 0 when everything that needs no speaker and no account worked.
 */
class SelfCheck(private val app: PcApp, private val out: File) {
    private val wrong = ArrayList<String>()

    suspend fun run(window: ComposeWindow): Unit = withContext(Dispatchers.IO) {
        out.mkdirs()
        val songs = File(out, "songs/Siren/시험").apply { mkdirs() }
        val first = File(songs, "01 - 시험 소리.wav")
        writeTestWav(first.path)
        for (n in 2..SONGS) first.copyTo(File(songs, "%02d - 곡 %d.wav".format(n, n)), overwrite = true)
        app.folders.useFolders(listOf(File(out, "songs").path))
        waitFor(30) { app.folders.state.value.songs.size == SONGS && app.folders.scan.value.unread == null }
        val list = app.folders.state.value.songs
        val song = list.firstOrNull { it.title == "시험 소리" }
        if (list.size != SONGS || song?.album != "시험" || song.trackNo != 1) wrong += "the folder was not read: ${list.size} songs"
        onWindow { app.browse.pickSource(Source.LOCAL); app.browse.select(Tab.SONGS) }
        frame(window)
        mini(window)
        pulled(window)
        hands(window)
        overPlay(window)
        card(window)
        files(window)
        if (song != null) {
            onWindow { app.play.playLocal(listOf(song), 0) }
            // (a CI machine may have no sound output; that is not the app's fault)
            var at = 0L
            waitFor(20) { at = onWindow { app.voices.positionMs() }; at > 500 || app.voices.silent }
            if (!app.voices.silent && at <= 500) wrong += "the song stands still: ${app.said}"
            waitFor(10) { app.store.value.fileQuality != null }
            if (app.store.value.track?.title != song.title) wrong += "the player does not show the song"
            if (app.store.value.fileQuality == null) wrong += "the song's quality was not read"
            delay(1500)
            picture(window, "player")
            // (Windows shows the song, and its "next" button comes back to the app)
            var seen = ""
            waitFor(15) { seen = runCatching { app.keys.pressNext() }.getOrElse { "$it" }; song.artist in seen }
            waitFor(5) { app.keys.last == MediaButton.NEXT }
            if (song.artist !in seen || app.keys.last != MediaButton.NEXT) wrong += "Windows' media controls: $seen, ${app.keys.last}, ${app.keys.said}"
            exclusive(song)
        }
        clips(window)
        reading()
        FilmCheck(out, wrong).run { lines, made -> film(window, lines, made) }
        taskbar(window, song?.artist)
        spotify()
        openSpotify()
        webSignIn()
        LyricsWebCheck(app, out, wrong, ::inFront, ::screen).run()
        youtube(window)
        minimized(window)
        opened(window)   // (the steps before go on with the song of the folder)
        app.label.go()   // (there is no Spotify app here: only that Windows answers)
        waitFor(20) { !app.label.said.isNullOrEmpty() }
        if (app.label.said != "no Spotify window") wrong += "the look for Spotify's window: ${app.label.said}"
        soloist()
        link()
        val net = runCatching { UrlHttp.request("GET", "https://api.spotify.com/v1/me", emptyMap(), null).code }
        if (net.getOrNull() != 401) wrong += "no secure way to Spotify: $net"
        // (GitHub may be tired of this machine's address: only that something was said)
        app.update.look()
        waitFor(30) { app.update.step.value.let { it != PcUpdate.Step.Idle && it != PcUpdate.Step.Asking } }
        if (app.update.step.value == PcUpdate.Step.Asking) wrong += "the look for a newer version did not end"
        measured()
        File(out, "report.txt").writeText(app.report() + "\n\n" + (if (wrong.isEmpty()) "OK" else wrong.joinToString("\n") { "FAIL $it" }) + "\n")
        app.close()
        exitProcess(if (wrong.isEmpty()) 0 else 1)
    }

    /** 독점 출력, as far as this machine has a device: [song] goes on with it, opened so or shared with the reason said, and goes on without it. */
    private suspend fun exclusive(song: LocalSong) {
        val lines = ArrayList<String>()
        suspend fun plays(what: String, there: (SoundWay) -> Boolean) {
            var at = 0L
            onWindow { app.play.playLocal(listOf(song), 0) }
            waitFor(15) { at = onWindow { app.voices.positionMs() }; at > 500 && there(app.out.way.value) }
            lines += "$what: $at ms, ${app.out.way.value}\n  ${app.out.report()}"
            if (at <= 500 || !there(app.out.way.value)) { wrong += "exclusive: $what"; lines += "FAIL" }
        }
        if (app.voices.silent) lines += "no device, skipped"
        else {
            onWindow { app.exclusive.turn(true) }
            plays("on") { it.why != null || it.alone && it.plain == true }
            onWindow { app.exclusive.turn(false) }
            plays("off") { it.device != null && !it.alone && it.why == null }
        }
        File(out, "exclusive.txt").writeText(lines.joinToString("\n") + "\n")
    }

    /**
     * The window's own frame, by the mouse as a user would: what Windows answers for each part of the upper row, the window moved by
     * it, filled by two presses there and by the button, made lower at its upper edge, put away and brought back.
     */
    private suspend fun frame(window: ComposeWindow) {
        onWindow { window.toFront() }
        delay(1500)
        val lines = arrayListOf(app.frame)
        try { frame(window, lines) } finally { File(out, "frame.txt").writeText(lines.joinToString("\n") + "\n") }
    }

    private suspend fun frame(window: ComposeWindow, lines: MutableList<String>) {
        fun bad(what: String) { wrong += "frame: $what"; lines += "FAIL $what" }
        if (app.frame != "own") { bad(app.frame); return }
        val hwnd = window.windowHandle
        val scale = window.graphicsConfiguration.defaultTransform.scaleX
        fun px(dp: Int) = (dp * scale).roundToInt()
        fun inner() = Rectangle(window.contentPane.locationOnScreen, window.contentPane.size)
        fun spot(x: Int, y: Int) = frameSpot(hwnd, px(x), px(y))
        lines += "insets ${window.insets}, window ${window.bounds}, inside ${inner()}, scale $scale"
        if (window.insets.top != 0) bad("${window.insets.top} of Windows' title bar are left")
        if (inner().y != window.y) bad("the inside begins ${inner().y - window.y} under the window's edge")
        val w = inner().width
        val button = FrameSize.BUTTON
        for ((x, y, spot) in listOf(Triple(w - button / 2, 20, FrameSpot.CLOSE), Triple(w - 1, 0, FrameSpot.CLOSE), Triple(w - button * 3 / 2, 20, FrameSpot.FILL), Triple(w - button * 5 / 2, 20, FrameSpot.MINIMIZE),
            Triple(w / 2, 1, FrameSpot.TOP), Triple(1, 1, FrameSpot.TOP_LEFT), Triple(w / 2, inner().height / 2, FrameSpot.APP))) {
            val said = spot(x, y)
            lines += "$x, $y: $said"
            if (said != spot) bad("$x, $y is $said, not $spot")
        }
        // (somewhere in the row nothing of the app's lies)
        val free = (20 until w step 10).firstOrNull { x -> (-3..3).all { spot(x + it * 10, 14) == FrameSpot.BAR } } ?: return bad("the row can be held nowhere")
        val robot = Robot().apply { autoDelay = 25 }
        suspend fun to(x: Int, y: Int) { inner().let { robot.mouseMove(it.x + x, it.y + y) }; delay(120) }
        fun down() = robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
        fun up() = robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
        suspend fun press(x: Int, y: Int) { to(x, y); down(); up(); delay(1200) }
        val was = window.bounds
        to(free, 14)
        down()
        val from = MouseInfo.getPointerInfo().location
        for (i in 1..12) { robot.mouseMove(from.x - i * 3, from.y + i * 3); delay(15) }
        up(); delay(500)
        lines += "moved: ${window.bounds}"
        if (abs(window.x - (was.x - 36)) > 6 || abs(window.y - (was.y + 36)) > 6 || window.size != was.size) bad("held at its row it went from $was to ${window.bounds}")
        val moved = window.bounds
        // (Windows' own two presses)
        to(free, 14); down(); up(); down(); up(); delay(1500)
        val screen = window.graphicsConfiguration.bounds
        val bars = Toolkit.getDefaultToolkit().getScreenInsets(window.graphicsConfiguration)
        val all = Rectangle(screen.x + bars.left, screen.y + bars.top, screen.width - bars.left - bars.right, screen.height - bars.top - bars.bottom)
        fun filled(by: String) {
            lines += "filled by $by: window ${window.bounds}, inside ${inner()}, free $all, insets ${window.insets}"
            if (window.extendedState and Frame.MAXIMIZED_BOTH != Frame.MAXIMIZED_BOTH) bad("$by did not fill the screen")
            else if (inner().let { abs(it.x - all.x) > 1 || abs(it.y - all.y) > 1 || abs(it.width - all.width) > 2 || abs(it.height - all.height) > 2 }) bad("filled by $by its inside is ${inner()}, the screen's free part $all")
        }
        filled("two presses")
        screen("frame_filled")
        val corner = inner().width
        if (spot(corner - 1, 0) != FrameSpot.CLOSE) bad("filled, the corner is ${spot(corner - 1, 0)}")
        if (spot(free, 1) != FrameSpot.BAR) bad("filled, the edge is ${spot(free, 1)}")
        press(corner - button * 3 / 2, 20)
        lines += "given back: ${window.bounds}"
        if (window.bounds != moved) bad("its button gave ${window.bounds} back, it was $moved")
        // (Windows 11 shows its layouts there after a moment)
        to(w - button * 3 / 2, 20); delay(1500)
        screen("frame_fill_over")
        press(w - button * 3 / 2, 20)
        filled("its button")
        press(inner().width - button * 3 / 2, 20)
        to(w - button / 2, 20); delay(400)
        picture(window, "frame_close_over")
        // (lower by its upper edge, and back)
        to(w / 2, 2); down()
        val edge = MouseInfo.getPointerInfo().location
        for (i in 1..10) { robot.mouseMove(edge.x, edge.y + i * 4); delay(15) }
        up(); delay(600)
        lines += "pulled: ${window.bounds}"
        if (abs(window.height - (moved.height - 40)) > 6 || abs(window.y - (moved.y + 40)) > 6) bad("pulled at its edge it is ${window.bounds}, it was $moved")
        press(w - button * 5 / 2, 20)
        waitFor(5) { window.isMinimized }
        if (!window.isMinimized) bad("its button did not put it away")
        onWindow { window.isMinimized = false; window.toFront() }
        waitFor(5) { !window.isMinimized }
        onWindow { window.bounds = was }
        delay(1000)
        lines += "again: ${window.bounds}, inside ${inner()}"
        if (inner().y != window.y) bad("brought back the inside begins ${inner().y - window.y} under the edge")
    }

    /**
     * The window made small ([SmallWindow]): over the others, held by its whole face but for its buttons, never less than its least,
     * and the large one again as it was, by two presses on the cover and, once that filled the screen, by its button.
     */
    private suspend fun mini(window: ComposeWindow) {
        val lines = ArrayList<String>()
        try { mini(window, lines) } finally { File(out, "mini.txt").writeText(lines.joinToString("\n") + "\n") }
    }

    private suspend fun mini(window: ComposeWindow, lines: MutableList<String>) {
        fun bad(what: String) { wrong += "mini: $what"; lines += "FAIL $what" }
        if (app.frame != "own") return
        val scale = window.graphicsConfiguration.defaultTransform.scaleX
        fun inner() = Rectangle(window.contentPane.locationOnScreen, window.contentPane.size)
        fun spot(x: Int, y: Int) = frameSpot(window.windowHandle, (x * scale).roundToInt(), (y * scale).roundToInt())
        fun fills() = window.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
        val robot = Robot().apply { autoDelay = 25 }
        suspend fun to(x: Int, y: Int) { inner().let { robot.mouseMove(it.x + x, it.y + y) }; delay(120) }
        fun down() = robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
        fun up() = robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
        suspend fun pull(x: Int, y: Int, dx: Int, dy: Int) {
            to(x, y); down()
            val from = MouseInfo.getPointerInfo().location
            for (i in 1..12) { robot.mouseMove(from.x + dx * i / 12, from.y + dy * i / 12); delay(15) }
            up(); delay(600)
        }
        var last: Rectangle? = null
        for (full in listOf(false, true)) {
            if (full) { onWindow { window.extendedState = window.extendedState or Frame.MAXIMIZED_BOTH }; delay(1500) }
            val was = window.bounds
            onWindow { app.shell.mini(true) }
            delay(1500)
            lines += "small${if (full) " out of the whole screen" else ""}: window ${window.bounds}, inside ${inner()}, insets ${window.insets}, on top ${window.isAlwaysOnTop}, it was $was"
            if (!window.isAlwaysOnTop) bad("it is not over the others")
            if (fills()) bad("it fills the screen")
            picture(window, if (full) "mini_bar" else "mini")
            val (w, h) = inner().width to inner().height
            if (!full) {
                val screen = window.graphicsConfiguration.bounds
                val bars = Toolkit.getDefaultToolkit().getScreenInsets(window.graphicsConfiguration)
                val i = inner()
                if (abs(w - PcWindowPlace.MINI.width) > 2 || abs(h - PcWindowPlace.MINI.height) > 2) bad("it is $w by $h inside")
                if (i.x + i.width > screen.x + screen.width - bars.right || i.y + i.height > screen.y + screen.height - bars.bottom || i.x < screen.x + screen.width / 2) bad("it is at $i on $screen")
                // (the cover, its two buttons in the corner, ▶, the edges)
                for ((x, y, what) in listOf(Triple(w / 2, h / 3, FrameSpot.BAR), Triple(20, h - 20, FrameSpot.BAR), Triple(w - 21, 21, FrameSpot.APP), Triple(w - 53, 21, FrameSpot.APP), Triple(w / 2, h - 31, FrameSpot.APP),
                    Triple(w / 2, 1, FrameSpot.TOP), Triple(1, 1, FrameSpot.TOP_LEFT))) spot(x, y).let { said -> lines += "$x, $y: $said"; if (said != what) bad("$x, $y is $said, not $what") }
                val before = window.bounds
                pull(w / 2, h / 3, -120, -90)
                lines += "moved: ${window.bounds}"
                if (abs(window.x - (before.x - 120)) > 6 || abs(window.y - (before.y - 90)) > 6 || window.size != before.size) bad("held at its cover it went from $before to ${window.bounds}")
                val moved = window.bounds
                // (by two presses it is the large one, and does not fill the screen)
                to(w / 2, h / 3); down(); up(); down(); up()
                waitFor(5) { !app.shell.mini }
                delay(1200)
                lines += "large: ${window.bounds}, on top ${window.isAlwaysOnTop}"
                if (app.shell.mini || fills() || window.bounds != was || window.isAlwaysOnTop) bad("two presses left ${window.bounds}, it was $was")
                screen("mini_left")
                onWindow { app.shell.mini(true) }
                delay(1200)
                if (window.bounds != moved) bad("it came up at ${window.bounds}, it was left at $moved")
                // (lower by its upper edge, further than it can be made)
                pull(w / 2, 2, 0, h)
                lines += "pulled: window ${window.bounds}, inside ${inner()}"
                if (abs(inner().height - PcWindowPlace.MINI_LEAST.height) > 2) bad("pulled low it is ${inner().height} high inside")
                last = window.bounds
                onWindow { app.shell.mini(false) }
                delay(1200)
                if (window.bounds != was) bad("large again it is ${window.bounds}, it was $was")
            } else {
                if (window.bounds != last) bad("it came up at ${window.bounds}, it was left at $last")
                val (x, y) = w - 20 to h / 2 + 16
                if (spot(x, y) != FrameSpot.APP) bad("its button is ${spot(x, y)}")
                to(x, y); down(); up()
                waitFor(5) { !app.shell.mini }
                delay(1500)
                lines += "large: ${window.bounds}, inside ${inner()}, fills ${fills()}"
                if (app.shell.mini || !fills() || window.bounds != was) bad("its button left ${window.bounds}, it was $was")
                screen("mini_filled")
                onWindow { window.extendedState = window.extendedState and Frame.MAXIMIZED_BOTH.inv() }
                delay(1200)
                lines += "given back: ${window.bounds}, inside ${inner()}"
                if (inner().y != window.y) bad("given back the inside begins ${inner().y - window.y} under the edge")
            }
        }
    }

    /** Pulls at the corner of the large window and of the small one, and writes down how well the picture went along (resize.txt). */
    private suspend fun pulled(window: ComposeWindow) {
        if (app.frame != "own") return
        val lines = ArrayList<String>()
        val pull = PullCheck(window, out)
        val was = window.bounds
        lines += "large: ${pull.pull("large pulled", 150, 110)}"
        pull.look("pulled_large", 150, 110)
        onWindow { app.shell.mini(true) }
        delay(1000)
        onWindow { val b = window.bounds; window.setBounds(b.x + b.width - 336, b.y + b.height - 328, 336, 328) }
        delay(1000)
        lines += "small: ${pull.pull("small pulled", -170, -150)}"
        pull.look("pulled_small", -170, -150)
        onWindow { app.shell.mini(false) }
        delay(1200)
        if (window.bounds != was) wrong += "pulled out and back it is ${window.bounds}, it was $was"
        lines += Meter.frames.lines().filter { " pulled" in it }
        File(out, "resize.txt").writeText(lines.joinToString("\n") + "\n")
    }

    /**
     * The mouse, which leaves the list where it is and turns it with its wheel; the way a finger's drag goes (the machine has none,
     * so its mouse is taken for one); the right button's menu; a song found by what is typed, the player over the whole window and away again,
     * and two presses that play a song;
     * the whole screen and back, and the mouse's button back.
     */
    private suspend fun hands(window: ComposeWindow) {
        onWindow { window.toFront() }
        delay(2000)
        val at = window.contentPane.locationOnScreen
        val (w, h) = window.contentPane.width to window.contentPane.height
        val robot = Robot().apply { autoDelay = 15 }
        // (on the page, right of the left menu, in the machine's small window too)
        val list = at.x + maxOf(w / 3, Sizes.SIDE + 60)
        suspend fun seen(name: String): BufferedImage? { robot.mouseMove(at.x + w * 3 / 4, at.y + 3); delay(1500); return picture(window, name) }
        fun pull() {
            robot.mouseMove(list, at.y + h * 3 / 4)
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
            for (i in 1..20) robot.mouseMove(list, at.y + h * 3 / 4 - h * i / 40)
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
        }
        fun press(y: Int, x: Int = list) { robot.mouseMove(x, y); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK) }
        // (the song that is pulled at later is picked already: it looks the same afterwards)
        press(at.y + h * 3 / 4)
        val before = seen("songs") ?: return
        if (app.store.value.track != null) wrong += "one press played a song"
        if (!app.touch.startsWith("ok, ") || "every" in app.touch) wrong += "touch: ${app.touch}"
        pull()
        // (nothing on the page moves by itself. A list turned by whole rows differs only in the songs' numbers)
        if (alike(before, seen("songs_mouse") ?: return) < STILL) wrong += "the mouse dragged the list"
        robot.mouseMove(list, at.y + h / 2)
        robot.mouseWheel(5)
        val turned = seen("songs_wheel") ?: return
        if (alike(before, turned) > STILL) wrong += "the wheel did not move the list"
        app.prefs.edit().putBoolean(Touch.AS_FINGER, true).apply()
        pull()
        app.prefs.edit().putBoolean(Touch.AS_FINGER, false).apply()
        if (alike(turned, seen("songs_pulled") ?: return) > STILL) wrong += "the list did not follow the finger"
        val plain = seen("songs_again") ?: return
        robot.mouseMove(list, at.y + h / 2)
        robot.mousePress(InputEvent.BUTTON3_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON3_DOWN_MASK)
        if (alike(plain, seen("menu") ?: return) > 0.98) wrong += "the right button opened no menu"
        fun key(k: Int) { robot.keyPress(k); robot.keyRelease(k) }
        key(KeyEvent.VK_ESCAPE)
        delay(700)
        fun find() { robot.keyPress(KeyEvent.VK_CONTROL); key(KeyEvent.VK_F); robot.keyRelease(KeyEvent.VK_CONTROL) }
        find(); delay(500)
        key(KeyEvent.VK_1); key(KeyEvent.VK_2); delay(500)
        seen("find")
        key(KeyEvent.VK_DOWN); key(KeyEvent.VK_ENTER)
        waitFor(5) { app.store.value.track != null }
        if (app.store.value.track?.title != "곡 12") wrong += "Ctrl+F, 12, down, Enter played ${app.store.value.track?.title}"
        // (what plays over the whole window by two presses on its cover in the play bar, and away again)
        delay(1500)
        val away = seen("away") ?: return
        val cover = (at.y + h - Sizes.FOOT / 2) to (at.x + Sizes.GAP + 40)
        press(cover.first, cover.second); press(cover.first, cover.second)
        delay(700)
        if (alike(away, seen("whole") ?: return) > 0.9) wrong += "two presses on the cover did not open the player over the window"
        key(KeyEvent.VK_ESCAPE); delay(1500)
        if (onWindow { app.shell.whole }) wrong += "Esc left the player over the window"
        // (what was typed is taken away, or an empty field is left: one Esc more would go back a page)
        find(); delay(500)
        key(KeyEvent.VK_ESCAPE); delay(700)
        press(at.y + h / 2); press(at.y + h / 2)
        // (that one was found alone; now the others are there to go on with)
        waitFor(5) { app.queueEntries().size > 1 }
        if (app.queueEntries().size <= 1) wrong += "two presses played nothing"
        seen("played")
        val was = window.bounds
        key(KeyEvent.VK_F11)
        delay(1500)
        val whole = window.graphicsConfiguration.bounds
        if (window.contentPane.width != whole.width || window.contentPane.height != whole.height) wrong += "F11: ${window.contentPane.size} on $whole, ${app.frame}"
        screen("full")
        key(KeyEvent.VK_ESCAPE)
        delay(1500)
        if (window.bounds != was) wrong += "the window came back from F11 as ${window.bounds}, was $was"
        // (over the page, and over the window's upper row, which is Windows' own place)
        for ((where, y) in listOf("the page" to at.y + h / 2, "the upper row" to at.y + 3)) {
            onWindow { app.browse.open(Route.Settings("net")) }
            robot.mouseMove(at.x + w * 3 / 4, y)
            delay(700)
            picture(window, "settings")
            robot.mousePress(InputEvent.getMaskForButton(4)); robot.mouseRelease(InputEvent.getMaskForButton(4))
            delay(700)
            if (app.browse.stack().isNotEmpty()) { wrong += "the mouse's button did not go back over $where"; onWindow { app.browse.back() } }
        }
    }

    /**
     * The ▶ that comes with the mouse over a song's row and over a cover, pressed there by the machine's mouse as it is and as one that
     * drags the lists (user 12-26: "PC판에 팝업으로 나오는 재생버튼은 싹 다 구라네, 안눌림").
     */
    @OptIn(ComposeToolingApi::class)
    private suspend fun overPlay(window: ComposeWindow) {
        val lines = ArrayList<String>()
        fun bad(what: String) { wrong += "▶ over it: $what"; lines += "FAIL $what" }
        val robot = Robot()
        suspend fun marked(tag: String): List<SemanticsNode> = onWindow {
            val found = ArrayList<SemanticsNode>()
            fun walk(n: SemanticsNode) { if (n.config.getOrNull(SemanticsProperties.TestTag) == tag && !n.boundsInWindow.isEmpty) found += n; n.children.forEach(::walk) }
            window.semanticsOwners.forEach { walk(it.unmergedRootSemanticsNode) }
            found
        }
        suspend fun words(n: SemanticsNode?): List<String> = onWindow { n?.children.orEmpty().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text } }
        suspend fun to(at: Offset) {
            val k = window.graphicsConfiguration.defaultTransform.scaleX
            val from = window.contentPane.locationOnScreen
            robot.mouseMove(from.x + (at.x / k).roundToInt(), from.y + (at.y / k).roundToInt())
            delay(400)
        }
        suspend fun press(what: String, over: SemanticsNode?, button: String, title: String?) {
            if (over == null || title == null) { bad("$what is not on the page"); return }
            val r = onWindow { over.boundsInWindow }
            to(Offset(r.left + 60f, r.center.y))
            val play = marked(button).singleOrNull()?.let { onWindow { it.boundsInWindow } }
            if (play == null || !r.contains(play.center)) { bad("$what: nothing comes with the mouse"); return }
            to(play.center)
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
            delay(250)
            val held = marked(button).size
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
            waitFor(5) { app.store.value.track?.title == title }
            delay(300)
            lines += "$what: there while pressed $held, plays ${app.store.value.track?.title}, there after it ${marked(button).size}"
            if (held != 1 || app.store.value.track?.title != title || marked(button).size != 1) bad("$what: not $title")
        }
        for ((n, drags) in listOf(false, true).withIndex()) {
            val how = if (drags) "a mouse that drags" else "the mouse"
            app.prefs.edit().putBoolean(Touch.AS_FINGER, drags).apply()
            onWindow { app.browse.pickSource(Source.LOCAL); app.browse.select(Tab.SONGS) }
            delay(1500)
            val row = marked(TAG_TABLE_ROW).getOrNull(2 + n)
            press("a row, $how", row, TAG_TABLE_PLAY, words(row).firstOrNull { t -> app.folders.state.value.songs.any { it.title == t } })
            picture(window, "over_row_$n")
            onWindow { app.browse.select(Tab.HOME) }
            delay(1500)
            press("a cover, $how", marked(TAG_CARD).firstOrNull { "시험" in words(it) }, TAG_CARD_PLAY, app.folders.state.value.songs.minByOrNull { it.trackNo }?.title)
            picture(window, "over_card_$n")
        }
        app.prefs.edit().putBoolean(Touch.AS_FINGER, false).apply()
        onWindow { app.browse.select(Tab.SONGS) }
        File(out, "over_play.txt").writeText(lines.joinToString("\n") + "\n")
    }

    /** The graphics card goes away under the window, as when its driver starts again: what comes after it is still seen. */
    private suspend fun card(window: ComposeWindow) {
        val before = picture(window, "card_before") ?: return
        val drawn = Meter.drawing.lines().first()
        val said = File(out, "card.txt")
        if ("DIRECT3D" !in drawn) { said.writeText("not tried: $drawn\n"); return }
        runCatching { onWindow { Meter.drawing.lose() } }.onFailure { wrong += "the card could not be taken away: $it"; return }
        onWindow { app.browse.open(Route.Settings("about")) }
        waitFor(5) { Meter.drawing.lost.count > 0 }
        delay(1500)
        val after = Meter.drawing.lines().first()
        said.writeText("$after\n")
        if (Meter.drawing.lost.count != 1 || "not by" in after) wrong += "a lost graphics card: $after"
        if (alike(before, picture(window, "card_after") ?: return) > STILL) wrong += "a lost graphics card: the window stood still"
        onWindow { app.browse.back() }
        delay(700)
    }

    /** A file in none of the folders, with letters this PC's code page lacks, as a second Siren hands it over. */
    private suspend fun opened(window: ComposeWindow) {
        val f = File(out, "opened/夜 🎵.wav").apply { parentFile.mkdirs() }
        writeTestWav(f.path)
        PcOpens(app.dir).ask(listOf(f.path))
        waitFor(20) { app.store.value.track?.title == "夜 🎵" }
        if (app.store.value.track?.title != "夜 🎵") wrong += "the opened file does not play: ${app.said}"
        if (app.folders.scan.value.folders.any { "opened" in it }) wrong += "the opened file's folder was added"
        delay(500)
        picture(window, "opened")
    }

    /**
     * A moving cover of the user's own on the playing song (made up by us, desktop/src/test/resources/clips/square_own.mp4: left a grey
     * that changes with every picture, right red over blue, 30 a second, with a sound track): read, shown in the cover's place, and
     * moving only while somebody can see it. Then one as tall and as large as Spotify's Canvas (tall_own.mp4, the same picture, 24 a
     * second), where those stand.
     */
    private suspend fun clips(window: ComposeWindow) {
        val lines = ArrayList<String>()
        try { clips(window, lines) } finally { File(out, "clips.txt").writeText(lines.joinToString("\n") + "\n") }
    }

    private suspend fun clips(window: ComposeWindow, lines: MutableList<String>) {
        fun bad(what: String) { wrong += "clips: $what"; lines += "FAIL $what" }
        val file = File(out, "clip.mp4")
        val song = app.store.value.track
        if (!file.isFile || song == null) { bad("nothing to try it with"); return }
        val put = app.myMotion.stage { file.inputStream() }
        lines += "read: ${put.probe}, ${put.verdict?.failed}, ${put.refused}"
        if (put.verdict?.ok != true) { app.myMotion.cancel(); bad("the video was not taken"); return }
        /** The pictures a second while [ms] go by. */
        suspend fun pace(ms: Long = 2000): Double { val n = MediaClips.pictures; val t0 = System.nanoTime(); delay(ms); return (MediaClips.pictures - n) * 1e9 / (System.nanoTime() - t0) }
        suspend fun moves(where: String) {
            waitFor(8) { MediaClips.pictures.let { n -> delay(500); MediaClips.pictures > n + 5 } }
            val a = pace()
            lines += "$where: %.1f a second".format(a) + (app.clipRest.though?.let { ", though $it" } ?: "")
            if (a < 20) bad("$where, %.1f pictures a second: ${MediaClips.report()}, unseen ${app.clipRest.unseen()}, though ${app.clipRest.though}".format(a))
        }
        suspend fun stands(where: String) {
            // (Windows is asked once a second)
            delay(1800)
            val a = pace()
            lines += "$where: %.1f a second, ${MediaClips.unseen ?: "paused"}".format(a)
            if (a > 0) bad("$where, and it moves")
        }
        val panel = app.shell.panel
        // (a machine without a sound output plays on, unheard)
        val told = app.voices.onNoOutput
        val played = app.store.value.playback.playing
        onWindow { app.voices.onNoOutput = {}; app.myMotion.bindSong(song, put); app.shell.open(PanelTab.NOW); if (!played) app.play.toggle() }
        moves("in the panel")
        val a = picture(window, "clip_panel")
        delay(400)
        val b = picture(window, "clip_panel_later")
        if (a != null && b != null) colours(a, b).let { (red, blue, over, changed) ->
            lines += "red $red, blue $blue, red over blue: $over, changed $changed"
            if (red < 3000 || blue < 3000 || !over || changed < 3000) bad("not the clip's picture: red $red, blue $blue, red over blue $over, changed $changed")
        }
        onWindow { app.shell.whole(true) }
        delay(700)
        moves("over the whole window")
        picture(window, "clip_whole")
        if (MediaClips.open.count { it.on } != 1) bad("${MediaClips.open.count { it.on }} clips move, one is seen")
        onWindow { app.shell.whole(false) }
        delay(700)
        share(window, song)
        if ("DIRECT3D" in Meter.drawing.lines().first()) {
            runCatching { onWindow { Meter.drawing.lose() } }
            moves("after the graphics card was lost")
        }
        onWindow { window.isMinimized = true }
        stands("minimized")
        onWindow { window.isMinimized = false; window.toFront() }
        moves("back again")
        val over = onWindow { Frame().apply { isUndecorated = true; background = Color.DARK_GRAY; bounds = window.bounds.apply { grow(20, 20) }; isAlwaysOnTop = true; isVisible = true } }
        stands("under another window")
        onWindow { over.dispose() }
        moves("in sight again")
        // (programs and Windows itself lay clear windows over the whole screen: what one asks of them says that they hide it)
        suspend fun laid(where: String, look: (Frame) -> Unit) {
            // (another one is in use: Siren is not seen for being the one in front)
            val used = onWindow { Frame("other").apply { setBounds(0, 0, 200, 120); isAlwaysOnTop = true; isVisible = true; toFront() } }
            val over = onWindow { Frame().apply { isUndecorated = true; focusableWindowState = false; look(this); bounds = window.bounds.apply { grow(20, 20) }; isAlwaysOnTop = true; isVisible = true } }
            delay(1800)
            moves(where)
            onWindow { over.dispose(); used.dispose() }
        }
        laid("under one that is nearly all hole") { it.shape = Rectangle(0, 0, 1, 1) }
        laid("under a clear one") { it.background = Color(0, 0, 0, 0) }
        laid("under one without a title that nobody uses") {}
        onWindow { window.toFront() }
        val tall = app.myMotion.stage { File(out, "clip_tall.mp4").inputStream() }
        lines += "read: ${tall.probe}, ${tall.verdict?.failed}, ${tall.refused}"
        if (tall.verdict?.ok != true) { app.myMotion.cancel(); bad("the tall video was not taken") } else {
            onWindow { app.myMotion.bindSong(song, tall) }
            delay(700)
            suspend fun place(where: String, name: String) {
                moves(where)
                val x = picture(window, name) ?: return
                delay(400)
                val (red, blue, above, changed) = colours(x, picture(window, "${name}_later") ?: return)
                lines += "$where: red $red, blue $blue, red over blue: $above, changed $changed"
                if (red < 6000 || blue < 6000 || !above || changed < 6000) bad("$where it is not the clip's picture: red $red, blue $blue, red over blue $above, changed $changed")
            }
            place("a tall one in the panel", "clip_tall_panel")
            onWindow { app.shell.whole(true) }
            delay(700)
            place("a tall one over the whole window", "clip_tall_whole")
            onWindow { app.shell.whole(false) }
            delay(700)
        }
        onWindow { app.play.toggle() }
        stands("paused")
        onWindow { app.myMotion.unbindSong(song); app.shell.open(panel); app.voices.onNoOutput = told; if (played) app.play.toggle() }
        delay(700)
        if (MediaClips.open.isNotEmpty()) bad("${MediaClips.open.size} clips stay open")
        lines += "clips: " + MediaClips.report()
        lines += Meter.frames.lines()
    }

    /** What is shared (docs/PC_FEATURES_PLAN.md 5.7, SHARE_SOUND_PLAN.md): films of two lines and of [song]'s clip, silent and with a note of ours to be heard, each read again, and a picture with a song file on Windows' clipboard. */
    private suspend fun share(window: ComposeWindow, song: Track) {
        val lines = ArrayList<String>()
        fun bad(what: String) { wrong += "share: $what"; lines += "FAIL $what" }
        try { share(window, song, lines, ::bad) } catch (e: Exception) { bad("$e") } finally { File(out, "share.txt").writeText(lines.joinToString("\n") + "\n") }
    }

    private suspend fun share(window: ComposeWindow, song: Track, lines: MutableList<String>, bad: (String) -> Unit) {
        val clips = MediaClips.engine ?: return bad("no decoder")
        val films = app.films ?: return bad("no encoder")
        val art = app.art.once(song, song.artUrl)
        /** [f]'s [n]-th picture, as large as it is. */
        fun still(f: File, n: Int): Bitmap = clips.open(f).use { r ->
            repeat(n) { r.next() }
            check(r.next() >= 0) { "no picture $n" }
            Bitmap.createBitmap(r.w, r.h, Bitmap.Config.ARGB_8888).also { b -> b.memory { at, pitch -> r.draw(at, pitch, b.width, b.height) } }
        }
        fun away(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))
        fun facts(f: File, w: Int, h: Int, pictures: Int, ms: Long, heard: Boolean = false) {
            val was = clips.facts(f)
            lines += "${f.name}: $was, ${f.length()} bytes, ${Films.says}"
            if (was.w != w || was.h != h || was.pictures != pictures || abs(was.ms - ms) > 100) bad("${f.name}: $was, not ${w}x$h with $pictures pictures in $ms ms")
            if (!heard) { if (hasSound(f)) bad("${f.name} has a sound track"); return }
            val at = noteAt(f)
            lines += "${f.name}: the note is heard from $at ms on"
            if (at !in QUIET_MS - 80..QUIET_MS + 80) bad("${f.name}: the note is heard at $at ms, not at $QUIET_MS")
        }

        val said = listOf("한 줄을 부르는 동안" to "while a line is sung", "글자가 하나씩 켜집니다" to null).mapIndexed { i, (t, tr) ->
            ShareLine(t, tr, ShareSung(i * 1500L, listOf(LyricsTimeline.Span(t.length, i * 1500L, i * 1500L + 1300)))) }
        val words = ShareCard.Words(song.title, song.artist, said)
        val plan = ShareCard.plan(ShareCard.Look.COVER, ShareCard.Size.CARD, words)
        val card = ShareCard.draw(plan, art)
        val motion = ShareMotion(plan, art, card, words)
        val sung = File(out, "share_lyrics.mp4")
        Films.write(films, sung, motion) {}
        facts(sung, card.width, card.height / 2 * 2, motion.frames, motion.frames * 1000L / ShareMotion.FPS.toLong())
        // (its last picture is the still one)
        still(sung, motion.frames - 1).let { b ->
            var far = 0; var n = 0
            for (x in 8 until b.width step 16) for (y in 8 until b.height step 16) { n++; if (away(b.getPixel(x, y), card.getPixel(x, y)) > 24) far++ }
            lines += "the last picture: $far of $n places are not the card's"
            if (far > n / 50) bad("the film is not the card: $far of $n places")
        }

        val clip = ShareClip.of(app, song) ?: return bad("the song has no clip")
        val alone = ShareCard.plan(ShareCard.Look.COVER, ShareCard.Size.CARD, ShareCard.Words(song.title, song.artist))
        val over = ShareCard.over(alone, art)
        val moving = File(out, "share_clip.mp4")
        Films.write(films, clips, moving, clip, over) {}
        val from = clips.facts(clip.file)
        val times = ClipTimes(0, from.ms * 1000 - from.ms * 1000 / from.pictures, from.pictures)
        facts(moving, over.picture.width, over.picture.height / 2 * 2, clips.facts(moving).pictures, times.endUs / 1000)
        still(moving, 3).let { b ->
            // (the clip's right half is red over blue; what the card pours over its foot is not looked at)
            val x = (over.at.left + over.at.width() * 0.75f).toInt()
            val c = b.getPixel(x, (over.at.top + over.at.height() * 0.25f).toInt())
            lines += "the clip's red: ${Integer.toHexString(c)}"
            if (away(c, 0xFFFF0000.toInt()) > 60) bad("not the clip's red: ${Integer.toHexString(c)}")
        }

        // (the same lines over the clip, and heard; then the song's still card for as long as its note)
        val note = note()
        val wide = ShareCard.over(plan, art)
        val lay = ShareMotion(plan, art, wide.picture, words, note.at, wide.at)
        val both = File(out, "share_lyrics_clip.mp4")
        Films.write(films, clips, both, clip, lay, note) {}
        facts(both, wide.picture.width, wide.picture.height / 2 * 2, clips.facts(both).pictures, note.ms, heard = true)
        val one = ShareMotion(alone, art, ShareCard.draw(alone, art), ShareCard.Words(song.title, song.artist), note.at)
        val heard = File(out, "share_song_heard.mp4")
        Films.write(films, heard, one, note) {}
        facts(heard, ShareCard.W, alone.h / 2 * 2, one.frames, note.ms, heard = true)

        val png = app.shareOut.picture(card, "${ShareOut.name("시험", song.artist)}.png")
        val parcel = listOf(png, app.shareOut.song(FileBytes.of(heard), "${ShareOut.name("시험", song.artist)}.m4a") {})
        app.shareOut.clipboard(ShareOut.Parcel(parcel, card))
        val board = Toolkit.getDefaultToolkit().systemClipboard
        val files = runCatching { board.getData(DataFlavor.javaFileListFlavor) }
        val image = runCatching { board.getData(DataFlavor.imageFlavor) as java.awt.Image }
        lines += "clipboard: $files, ${image.map { "${it.getWidth(null)}x${it.getHeight(null)}" }}"
        if (files.getOrNull() != parcel || image.getOrNull()?.getWidth(null) != card.width) bad("the clipboard has not got it")

        onWindow { app.sharing = ShareJob(song.title, song.artist, song.artUrl, song, said, 0, song = song) }
        delay(3000)
        picture(window, "share_window")
        onWindow { app.sharing = null }
        delay(700)
    }

    /** Three seconds of sound: [QUIET_MS] of silence, then a note. */
    private fun note(rate: Int = 48_000) = FilmSound(Stretch(0, 3000), rate, ByteBuffer.allocate(3 * rate * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
        for (i in 0 until 3 * rate) (if (i < QUIET_MS * rate / 1000) 0.0 else sin(i * 2 * PI * 440 / rate) * 12_000).toInt().toShort().let { putShort(it); putShort(it) }
    }.array())

    /** From when on [f] is heard, ms, as Siren itself reads it; -1: never. */
    private fun noteAt(f: File): Int = SoundFile.ofPath(f.path).use { s ->
        val p = s.part(0uL, 3000uL, 0u, 0u)
        val b = ByteBuffer.wrap(p.pcm).order(ByteOrder.LITTLE_ENDIAN)
        (0 until b.capacity() / 4).firstOrNull { abs(b.getShort(it * 4).toInt()) > 3000 }?.let { (it * 1000L / p.rate.toInt()).toInt() } ?: -1
    }

    /** Whether [f] says it has a sound track. */
    private fun hasSound(f: File) = String(f.readBytes(), Charsets.ISO_8859_1).let { "soun" in it || "mp4a" in it }

    /**
     * Five Korean lines burnt into a video (made up by us, desktop/src/test/resources/clips/words.mp4), read with the engine and the
     * models as they are fetched on a user's first reading. What YouTube says to this machine is written down only: it refuses many
     * a rented one.
     */
    private fun reading() {
        val lines = ArrayList<String>()
        fun bad(what: String) { wrong += "reading a video: $what"; lines += "FAIL $what" }
        val log = StringBuilder()
        val t0 = System.nanoTime()
        val read = runCatching { VideoOcr.probeFile(app, File(out, "words.mp4"), log) }.onFailure { log.append(it) }.getOrNull()
        lines += log.toString().trim() + "\n${(System.nanoTime() - t0) / 1_000_000} ms with the fetching"
        val t1 = System.nanoTime()
        runCatching { VideoOcr.probeFile(app, File(out, "words.mp4"), log) }
        lines += "${(System.nanoTime() - t1) / 1_000_000} ms the second time"
        read.orEmpty().forEach { lines += "%.1f to %.1f s, %.2f: %s".format(java.util.Locale.ROOT, it.startMs / 1000.0, it.endMs / 1000.0, it.conf, it.text) }
        if (read == null) bad("no engine: ${log.trim()}")
        else BURNT.forEachIndexed { i, want ->
            val got = read.filter { VideoOcr.similarity(it.text, want) >= 0.9f }
            if (got.size != 1 || kotlin.math.abs(got[0].startMs - (1000 + i * 4000)) > 700) bad("\"$want\" was read ${got.map { it.startMs to it.text }}")
        }
        if (read != null && read.size != BURNT.size) bad("${read.size} lines, ${BURNT.size} are there")
        fun tell(what: String, p: VideoOcr.Probe) { lines += "$what: ${p.status}, ${p.summary}\n${p.detail}" }
        tell("models", VideoOcr.probeModels(app))
        tell("search", VideoOcr.probeSearch())
        val said = VideoOcr.players(VideoOcr.PROBE_VIDEO)
        said.forEach { lines += it.line() }
        tell("picture file", VideoOcr.probeDownload(said))
        File(out, "reading.txt").writeText(lines.joinToString("\n") + "\n")
    }

    /**
     * [FilmCheck]'s video as the playing song's own, where one stands in the player: in the panel, beside the lyrics, over the window with
     * the card on it, and by itself once nobody has touched anything. What it says goes among [FilmCheck]'s lines.
     */
    private suspend fun film(window: ComposeWindow, lines: MutableList<String>, made: SongVideos) {
        fun bad(what: String) { wrong += "film: $what"; lines += "FAIL $what" }
        val robot = Robot()
        val was = app.videos
        val (panel, side) = app.shell.panel to app.shell.wholeTab
        val told = app.voices.onNoOutput
        val played = app.store.value.playback.playing
        val at = window.contentPane.locationOnScreen
        val (w, h) = window.contentPane.width to window.contentPane.height
        /** Shown and going on: how much of it there is, px. */
        suspend fun place(where: String, name: String): Int {
            val x = picture(window, name) ?: return 0
            delay(400)
            val (red, blue, above, changed) = colours(x, picture(window, "${name}_later") ?: return 0)
            lines += "$where: red $red, blue $blue, red over blue: $above, changed $changed"
            if (red < 2000 || blue < 1000 || !above || changed < 2000) bad("$where it is not the video's picture: red $red, blue $blue, red over blue $above, changed $changed")
            return red + blue
        }
        onWindow { app.voices.onNoOutput = {}; app.videos = made; made.show(true); app.shell.open(PanelTab.NOW); if (!played) app.play.toggle() }
        delay(2500)
        val small = place("in the panel", "film_panel")
        onWindow { app.shell.whole(true); if (app.shell.wholeTab != PanelTab.LYRICS) app.shell.wholeShow(PanelTab.LYRICS) }
        delay(1500)
        val beside = place("beside the lyrics", "film_beside")
        onWindow { app.shell.wholeShow(PanelTab.LYRICS) }
        // (somebody is at the mouse)
        repeat(40) { robot.mouseMove(at.x + w / 3 + it % 2 * 8, at.y + h / 3); delay(100) }
        val large = place("over the window", "film_whole")
        if (large < beside * 2 || beside < small) bad("it is not larger where there is more room: $small, $beside, $large")
        delay(5000)
        val alone = place("by itself", "film_alone")
        if (alone <= large) bad("the card does not go: $large, then $alone")
        robot.mouseMove(at.x + w / 3, at.y + h / 3 + 20)
        delay(700)
        val back = place("with the mouse back", "film_back")
        if (back >= alone) bad("the card does not come back: $alone, then $back")
        for (n in listOf("video beside", "video under the card", "video by itself")) if ((Meter.frames.of(n)?.first ?: 0) < 20) bad("few frames of \"$n\": ${Meter.frames.of(n)}")
        onWindow {
            made.show(false); app.shell.whole(false); app.videos = was; app.shell.open(panel); app.voices.onNoOutput = told; if (played != app.store.value.playback.playing) app.play.toggle()
            if (app.shell.wholeTab != side) app.shell.wholeShow(side ?: app.shell.wholeTab!!)
        }
        delay(700)
        lines += Meter.frames.lines()
    }

    private data class Seen(val red: Int, val blue: Int, val over: Boolean, val changed: Int)

    /** How much of [a] is the clip's red and its blue, whether the one stands over the other, and how much is another grey in [b]. */
    private fun colours(a: BufferedImage, b: BufferedImage): Seen {
        var red = 0; var blue = 0; var redY = 0L; var blueY = 0L; var changed = 0
        for (y in 0 until minOf(a.height, b.height)) for (x in 0 until minOf(a.width, b.width)) {
            val c = Color(a.getRGB(x, y)); val d = Color(b.getRGB(x, y))
            if (c.red > 200 && c.green < 60 && c.blue < 60) { red++; redY += y }
            if (c.blue > 200 && c.green < 60 && c.red < 60) { blue++; blueY += y }
            if (abs(c.red - c.green) < 4 && abs(c.red - c.blue) < 4 && abs(d.red - d.green) < 4 && abs(d.red - d.blue) < 4 && abs(c.red - d.red) > 4) changed++
        }
        return Seen(red, blue, red > 0 && blue > 0 && redY / red < blueY / blue, changed)
    }

    /** Windows' own windows for files, worked by the keyboard: closed, the settings saved to a file, and brought back from it. */
    private suspend fun files(window: ComposeWindow) {
        val robot = Robot().apply { autoDelay = 40 }
        fun key(k: Int) { robot.keyPress(k); robot.keyRelease(k) }
        val f = File(out, "내 설정.json")
        fun name() {
            copy(f.path)
            robot.keyPress(KeyEvent.VK_CONTROL); key(KeyEvent.VK_V); robot.keyRelease(KeyEvent.VK_CONTROL)
            Thread.sleep(500)
            key(KeyEvent.VK_ENTER)
        }
        suspend fun ask(what: String, keys: () -> Unit, go: () -> Unit): Boolean {
            onWindow { window.toFront() }
            app.forgetSaid()
            val t = thread(name = "siren-pick", isDaemon = true) { go() }
            delay(4000)
            // (the first one took longer on a busy machine, 12-25, and what was pressed too early went nowhere: once it is there, Siren's
            // own is no longer the one in front)
            waitFor(30) { !t.isAlive || !window.isActive }
            delay(500)
            screen("files_$what")
            if (!t.isAlive) { wrong += "files: no window for $what: ${app.said}"; return false }
            keys()
            waitFor(15) { !t.isAlive }
            if (t.isAlive) wrong += "files: the window for $what did not end"
            delay(1000)
            return !t.isAlive
        }
        if (!ask("closed", { key(KeyEvent.VK_ESCAPE) }) { app.saveBackup() }) return
        if (app.said != null) wrong += "files: closed, and yet: ${app.said}"
        app.prefs.edit().putBoolean(PcTray.KEEP, false).apply()
        if (!ask("save", ::name) { app.saveBackup() }) return
        if (!f.isFile) { wrong += "files: nothing was saved: ${app.said}"; return }
        app.prefs.edit().remove(PcTray.KEEP).apply()
        if (!ask("open", ::name) { app.takeBackup() }) return
        waitFor(5) { app.prefs.contains(PcTray.KEEP) }
        if (!app.prefs.contains(PcTray.KEEP)) wrong += "files: nothing came back: ${app.said}"
        app.prefs.edit().remove(PcTray.KEEP).apply()
    }

    /** The icon in the tray and the buttons over the taskbar, as far as they go without a hand; and the window into the tray and back. */
    private suspend fun taskbar(window: ComposeWindow, artist: String?) {
        val tray = app.tray
        // (how often Windows took the buttons; what it had against them would stand behind the number)
        fun placed() = Regex("buttons placed (\\d+)$").find(tray.said)?.groupValues?.get(1)?.toInt() ?: 0
        waitFor(40) { tray.said.startsWith("in the tray at") && placed() > 0 }
        File(out, "taskbar.txt").writeText("${tray.said}\n")
        if (!tray.said.startsWith("in the tray at") || placed() == 0) wrong += "the taskbar: ${tray.said}"
        val before = placed()
        tray.pretend(TaskbarButton.NEXT)
        waitFor(5) { tray.last == TaskbarButton.NEXT }
        if (tray.last != TaskbarButton.NEXT) wrong += "the taskbar's button was not heard: ${tray.last}"
        screen("taskbar")
        if (tray.keeps) wrong += "closing the window leaves Siren in the tray before anybody asked for it"
        app.prefs.edit().putBoolean(PcTray.KEEP, true).apply()
        if (!tray.keeps) { wrong += "no icon to come back by"; return }
        onWindow { window.dispatchEvent(WindowEvent(window, WindowEvent.WINDOW_CLOSING)) }
        waitFor(5) { !window.isVisible && !app.visible }
        if (window.isVisible || app.visible) wrong += "the window did not go into the tray"
        delay(1000)
        // (gone from the screen, and still Windows' player)
        if (artist != null) runCatching { app.keys.pressNext() }.getOrElse { "$it" }.let { if (artist !in it) wrong += "Windows' media controls without the window: $it" }
        tray.pretend(TaskbarButton.SHOW)
        waitFor(5) { window.isVisible && app.visible }
        delay(1500)
        if (!window.isVisible || !app.visible) wrong += "the window did not come back"
        File(out, "taskbar.txt").appendText("back: active ${window.isActive}, ${tray.said}\n")
        screen("back")
        // (its place in the taskbar is a new one, and so are the buttons)
        waitFor(5) { placed() > before }
        if (placed() <= before) wrong += "no buttons after coming back: ${tray.said}"
        app.prefs.edit().remove(PcTray.KEEP).apply()
        // another language: the icon and the buttons are asked for again with its words, and are heard as before
        val spoken = app.language.now
        onWindow { app.speak("ja") }
        delay(500)
        waitFor(20) { tray.said.startsWith("in the tray at") }
        File(out, "taskbar.txt").appendText("in Japanese: ${tray.said}\n")
        if (!tray.said.startsWith("in the tray at") || "buttons:" in tray.said) wrong += "the taskbar in another language: ${tray.said}"
        screen("japanese")
        onWindow { app.speak(spoken) }
        delay(500)
        waitFor(20) { tray.said.startsWith("in the tray at") }
        tray.pretend(TaskbarButton.PREVIOUS)
        waitFor(5) { tray.last == TaskbarButton.PREVIOUS }
        if (tray.last != TaskbarButton.PREVIOUS) wrong += "the taskbar's button was not heard after another language: ${tray.last}"
    }

    /** What the app takes of the PC's memory while it is looked at, as many covers in it as it keeps, and a while after it was minimized. */
    private suspend fun minimized(window: ComposeWindow) {
        fun now(): String {
            val m = runCatching { memory() }.getOrElse { return "$it" }
            val r = Runtime.getRuntime()
            fun mb(b: Long) = "${b / 1024 / 1024} MB"
            return "own ${mb(m.own.toLong())}, here ${mb(m.here.toLong())}, heap ${mb(r.totalMemory() - r.freeMemory())} of ${mb(r.totalMemory())}"
        }
        val lines = arrayListOf("before: ${now()}")
        // (made up: this machine's songs have none, and no account shows it any)
        val covers = (1..30).map { "https://covers.invalid/$it.png" }
        Images.fetch = { url ->
            val b = BufferedImage(640, 640, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = Color(url.hashCode()); fillRect(80, 80, 480, 480); dispose() } }
            ByteArrayOutputStream().also { ImageIO.write(b, "png", it) }.toByteArray()
        }
        onWindow { covers.forEach { Images.load(it, 640) {} } }
        fun kept() = covers.count { Images.cached(it, 640) != null }
        waitFor(20) { kept() > 25 }
        Images.fetch = null
        lines += "looked at, ${kept()} covers: ${now()}"
        onWindow { window.isMinimized = true }
        waitFor(5) { !app.visible }
        if (app.visible) wrong += "minimized, and the app did not hear of it"
        for (s in listOf(2, 8, 10)) { delay(s * 1000L); lines += "minimized, $s s on, ${kept()} covers: ${now()}" }
        if (kept() > 0) wrong += "minimized, and ${kept()} covers stay"
        onWindow { window.isMinimized = false; window.toFront() }
        waitFor(5) { app.visible }
        delay(1500)
        lines += "back: ${now()}"
        picture(window, "after_minimized")
        File(out, "memory.txt").writeText(lines.joinToString("\n") + "\n")
    }

    private suspend fun spotify() {
        val spotify = app.spotify
        waitFor(100) { spotify.widevine != null || spotify.errors.isNotEmpty() }
        if (!SecureVault.put(app.prefs, "refresh_token", "none") || SecureVault.get(app.prefs, "refresh_token") != "none") wrong += "Windows did not seal a secret"
        SecureVault.put(app.prefs, "access_token", "x".repeat(40))
        app.prefs.edit().putLong("expires_at", Long.MAX_VALUE).apply()
        onWindow { spotify.connect() }
        waitFor(30) { spotify.errors.any { "_error:" in it || it.startsWith("sdk:") } }
        if (spotify.widevine != "yes") wrong += "no Widevine: ${spotify.widevine}"
        if (spotify.errors.none { it.startsWith("authentication_error:") }) wrong += "Spotify's player did not get as far as the sign-in"
        app.auth.logout()
    }

    /**
     * The hidden page of Spotify's web player, asked as the app asks it: a song's Canvas (it is told of none while nobody is signed
     * in, 12-25: of 24 songs that have one), and an album; then it tries to go to another site and is still there. Of the answers
     * only their status, kind and host are written down.
     */
    private suspend fun openSpotify() {
        val lines = ArrayList<String>()
        val from = System.nanoTime()
        val canvas = SpotifyOpen.canvas("spotify:track:6dOtVTDdiauQNBQEDOtlAB")
        lines += "canvas: ${SpotifyOpen.canvasNote}, ${(System.nanoTime() - from) / 1_000_000} ms with the page's start"
        val album = SpotifyOpen.get("/albums/4aawyAB9vmqN3uQ7FjRGTy")
        lines += "album: " + if (album == null) "none, ${SpotifyOpen.lastFailure?.let(PcSpotifyOpen::failure)}" else "${album.optJSONObject("tracks")?.optJSONArray("items")?.length()} songs"
        onWindow { app.spotifyOpen.run("location.href = 'https://example.com/'") {} }
        waitFor(10) { app.spotifyOpen.refused.isNotEmpty() }
        delay(1000)
        var at: String? = null
        onWindow { app.spotifyOpen.run("location.host") { at = it } }
        waitFor(5) { at != null }
        lines += "sent to another site: refused ${app.spotifyOpen.refused.keys}, now at $at"
        lines += app.spotifyOpen.line()
        lines += "queries: " + SpotifyOpen.knownQueries()
        File(out, "spotify_open.txt").writeText(lines.joinToString("\n") + "\n")
        if ("example.com" !in app.spotifyOpen.refused || at != "\"open.spotify.com\"") wrong += "Spotify's web page left its site: ${app.spotifyOpen.refused}, $at"
        if (canvas == null) wrong += "no answer about a Canvas: ${app.spotifyOpen.line()}"
        if (album == null) wrong += "no album from Spotify's web page: ${app.spotifyOpen.line()}"
    }

    /**
     * Spotify's sign-in for that page: its window opens on Spotify's own page and in front of the app's, goes to no other site, and is
     * gone once the user signs out. Nobody signs in here.
     */
    private suspend fun webSignIn() {
        val web = app.spotifyOpen
        val title = "Siren: Spotify's web sign-in"
        onWindow { web.signIn(title, {}) { wrong += "Spotify's web sign-in: $it" } }
        waitFor(30) { "accounts.spotify.com" in web.line() }
        delay(3000)
        screen("web_sign_in")
        val open = web.line()
        val front = inFront()
        web.signOut()
        waitFor(10) { "> closed" in web.line() }
        File(out, "web_sign_in.txt").writeText("$open\nin front: $front\n${web.line()}\n")
        if ("sign-in: accounts.spotify.com" !in open || "refused" in open.substringAfter("sign-in: ").substringBefore(", ")) wrong += "Spotify's web sign-in did not open: $open"
        if (front != title) wrong += "Spotify's web sign-in is not in front of the app: $front"
        if ("> closed" !in web.line()) wrong += "Spotify's web sign-in stays open: ${web.line()}"
        if (web.signedIn.value) wrong += "signed in to Spotify's web page, with nobody there"
    }

    /** The title of the window Windows has in front. */
    private fun inFront(): String = runCatching {
        val user = NativeLibrary.getInstance("user32")
        val text = Memory(512)
        val n = user.getFunction("GetWindowTextW").invokeInt(arrayOf(user.getFunction("GetForegroundWindow").invokePointer(arrayOf()), text, 256))
        if (n > 0) text.getWideString(0) else ""
    }.getOrElse { "$it" }

    /** The app's record of itself, which is all that somebody whose PC is slow can send: it has to have seen the start, the wheel and what draws. */
    private fun measured() {
        if ((Meter.frames.of("scroll")?.first ?: 0) < 5) wrong += "the wheel's frames were not counted: ${Meter.frames.lines()}"
        if (Meter.drawing.software == null) wrong += "not known what draws the window"
        if ("Compose's own" in Letters.says) wrong += "the letters are not drawn as Windows draws its own: ${Letters.says}"
        for (step in listOf("java", "libraries", StartTimes.WINDOW, "players", StartTimes.SCREEN)) if (Meter.start[step] == null) wrong += "the start has no \"$step\": ${Meter.start.line()}"
    }

    /** What Soloist needs of the finished app and of Windows (Soloist itself is never here, and is off): its socket, who signed a file, a level in the mixer. */
    /**
     * Siren link: a code is shown, which opens this PC's port and has Windows announce it, and Windows finds it again by the name.
     * (No other Siren is here. The picture says whether Windows asked about the port.)
     */
    private suspend fun link() {
        val kind = "_sirenpair._tcp"
        val seen = CopyOnWriteArrayList<String>()
        val names = Names(object : NamesHeard {
            override fun found(kind: String, name: String) { seen += name }
            override fun lost(kind: String, name: String) {}
            override fun announced(kind: String, name: String) {}
            override fun trouble(kind: String, problem: String, looking: Boolean) { wrong += "Siren link, the look for names: $problem" }
            override fun moved() {}
        })
        onWindow { app.link.setOn(true); app.link.startPairing() }
        waitFor(20) { app.link.pairing.value is Pairing.Showing }
        if (app.link.pairing.value !is Pairing.Showing) wrong += "Siren link shows no code: ${app.link.pairing.value}, ${app.link.problem}"
        names.look(kind)
        waitFor(30) { seen.isNotEmpty() }
        val at = seen.firstOrNull()?.let { names.resolve(kind, it) }
        if (at == null || at.port.toInt() <= 0) wrong += "Siren link was not found by its name: $seen, $at, ${app.link.problem}"
        screen("link")
        names.quiet(kind)
        names.close()
        onWindow { app.link.cancelPairing(); app.link.setOn(false) }
    }

    private fun soloist() {
        runCatching { SoloistSocket.open(1, {}) }.let { if (it.isFailure || it.getOrNull() != null) wrong += "the socket for Soloist: $it" }
        val java = File(System.getProperty("java.home"), "bin/javaw.exe")
        val sign = runCatching { SoloistWindows.Real.signature(java) }
        if (sign.getOrNull()?.let { it.code == 0u && "Eclipse" in it.signer.orEmpty() } != true) wrong += "who signed Java: $sign"
        runCatching { SoloistWindows.Real.volume(listOf(ProcessHandle.current().pid())).use { it.watch(true); it.set(1f); it.watch(false) } }.onFailure { wrong += "the level in Windows' mixer: $it" }
        if (app.soloist.step != SpotifySoloist.Step.OFF || app.device.hifi) wrong += "Soloist is not off: ${app.soloist.step}"
    }

    /** YouTube Music as far as it goes without an account: its lists, a token of BotGuard's from the hidden page, and a song. */
    private suspend fun youtube(window: ComposeWindow) {
        val lines = ArrayList<String>()
        val found = runCatching { Ytm.catalog.searchList("Rick Astley Never Gonna Give You Up", YtmCatalog.PARAMS_SONGS) }
        lines += "search: ${found.map { it.size }}"
        if (found.getOrNull().isNullOrEmpty()) wrong += "YouTube Music's search: ${found.exceptionOrNull()}"
        val guard = YtmBotGuard(app)
        // (the page binds its token to the name it is given: any will do to see that it makes one)
        val token = guard.getPoToken(YtmStream.PROBE_VIDEOS[0], "siren-check", null)
        lines += "token: minted ${guard.minted}, ${guard.lastError ?: "ok"}"
        if (token == null) wrong += "no token of BotGuard's: ${guard.lastError}"
        guard.close()
        if (!YtmItx.warm()) wrong += "InnerTubeX was not made"
        // (all of what it is made of, also what only an account's songs need: one that lacks a class says so nowhere else, 12-23)
        Pc.unloadable(Regex("innertubex|quackjs|ktor|serialization")).let { if (it.isNotEmpty()) wrong += "${it.size} classes do not load: " + it.take(5).joinToString(" | ") }
        Pc.files().let { if ("all there" !in it) wrong += "the app's files: $it" }
        app.home.here?.let(PcPlace::missing)?.let { if (it.isNotEmpty()) wrong += "missing in its folder: $it" }
        found.getOrNull()?.firstOrNull { it.playable }?.let { song ->
            onWindow { app.browse.pickSource(Source.YTM); PcActions(app, {}, {}).playYtm(listOf(song), 0, null, null) }
            app.forgetSaid()
            var at = 0L
            waitFor(40) { at = onWindow { app.voices.positionMs() }; app.store.value.track?.id?.source == Source.YTM && (at > 3000 || app.said != null) }
            // (YouTube may refuse a machine of a computing centre, and there may be no output: told, not held against the app)
            lines += "song: at $at ms, ${app.said ?: "nothing said"}, ${app.store.value.fileQuality}, then ${app.store.value.upNext.size} more"
            delay(1500)
            picture(window, "youtube")
            onWindow { if (app.store.value.playback.playing) app.play.toggle() }
            // Its bytes without an output: the start, and past the first minute, where a stream YouTube does not trust stops
            for (at in listOf(0L, 90_000L)) lines += "samples from ${at / 1000} s: ${Bytes { YtmStream.open(song.id) }.use { samples(it, at) }}"
        }
        // The way of someone signed in, with an account that is none: YouTube refuses it, but the app has to get as far as that.
        check(YtmAuth.save("SAPISID=siren/check; __Secure-3PAPISID=siren/check; SID=siren.check; LOGIN_INFO=siren"))
        // (more than once: until 0.8.2 YouTube's page stood still in the middle here, on some PCs every time, and the song never came)
        for (n in 1..3) {
            val began = System.nanoTime()
            val asked = runCatching { YtmItx.resolve(YtmStream.PROBE_VIDEOS[0], emptySet(), null) }
            lines += "as an account: ${asked.fold({ YtmItx.lastLine }, Pc::words)}, ${(System.nanoTime() - began) / 1_000_000} ms"
            if (asked.isFailure || listOf("stopped", "no answer in", "Timeout").any { it in YtmItx.lastLine.orEmpty() })
                wrong += "a song for an account: ${asked.exceptionOrNull()?.let(Pc::words) ?: YtmItx.lastLine}"
        }
        // (and YouTube says that it does not know the account: Siren's own page there is looked at, finds nobody, and the user is told)
        runCatching { Ytm.catalog.feedHome(null, "KR") }
        lines += app.google.session.report()
        if (!app.google.session.isOver) wrong += "a sign-in YouTube does not take went unseen: " + app.google.session.report().joinToString(" | ")
        onWindow { app.google.signOut() }
        lines += YtmStream.starts.lines().takeLast(6)
        File(out, "youtube.txt").writeText(lines.joinToString("\n") + "\n")
    }

    companion object {
        private const val SONGS = 24
        /** How long the note of the films made here is waited for. */
        private const val QUIET_MS = 1000
        /** What stands in words.mp4: from the first second on, one every four. */
        private val BURNT = listOf("너의 목소리가 들려", "밤하늘에 별이 내려", "먼 도시의 불빛을 보며", "내일도 분명 노래할 테니", "우리는 다시 만날 거야")
        /** How much of two pictures of the same page is the same at least. */
        private const val STILL = 0.995

        /** Ten seconds of [source] from [at] on through a core of its own that no output listens to: how much came and how loud. */
        fun samples(source: SoundSource, at: Long, seconds: Int = 10): String {
            val engine = SoundEngine(48000u)
            val block = 4800
            val memory = Memory(block * 8L)
            var said: String? = null
            val voice = engine.openSource(source, at.toULong(), object : SoundEvents {
                override fun ready() {}
                override fun ended() { said = "ended" }
                override fun failed(why: String) { said = "failed: $why" }
                override fun unsupported(why: String) { said = "not played: $why" }
            })
            try {
                voice.play()
                val began = System.nanoTime()
                var rate = 48000; var first = -1L; var peak = 0f
                while (said == null && System.nanoTime() - began < 30_000_000_000) {
                    val f = engine.fill(Pointer.nativeValue(memory).toULong(), block.toUInt())
                    rate = f.rate.toInt()
                    for (i in 0 until f.frames.toInt() * 2) peak = maxOf(peak, abs(memory.getFloat(i * 4L)))
                    engine.tend(engine.mixed())
                    val came = voice.positionMs(engine.mixed()).toLong() - at
                    if (came > 0 && first < 0) first = (System.nanoTime() - began) / 1_000_000
                    if (came >= seconds * 1000) break
                    Thread.sleep(5)
                }
                return "${voice.positionMs(engine.mixed()).toLong() - at} ms of ${voice.durationMs()}, $rate Hz, loudest ${"%.2f".format(peak)}, first after $first ms, ${said ?: "ok"}"
            } finally { voice.release() }
        }
    }

    private suspend fun <T> onWindow(f: () -> T): T = withContext(Dispatchers.Main) { f() }

    private fun picture(window: ComposeWindow, name: String): BufferedImage? = runCatching {
        Robot().createScreenCapture(Rectangle(window.contentPane.locationOnScreen, window.contentPane.size)).also { ImageIO.write(it, "png", File(out, "$name.png")) }
    }.onFailure { File(out, "$name.txt").writeText("$it") }.getOrNull()

    /** The whole screen, with the taskbar. */
    private fun screen(name: String) {
        runCatching { ImageIO.write(Robot().createScreenCapture(Rectangle(Toolkit.getDefaultToolkit().screenSize)), "png", File(out, "$name.png")) }
    }

    /** How much of the left half is the same in both, 0–1. */
    private fun alike(a: BufferedImage, b: BufferedImage): Double {
        var same = 0; var all = 0
        for (y in 0 until minOf(a.height, b.height) step 3) for (x in 0 until minOf(a.width, b.width) / 2 step 3) { all++; if (a.getRGB(x, y) == b.getRGB(x, y)) same++ }
        return if (all == 0) 1.0 else same.toDouble() / all
    }

    private suspend fun waitFor(seconds: Int, done: suspend () -> Boolean) {
        repeat(seconds * 4) { if (done()) return; delay(250) }
    }
}
