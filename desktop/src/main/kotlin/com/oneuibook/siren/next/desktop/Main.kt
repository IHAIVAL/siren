package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.ffi.FrameButton
import com.oneuibook.siren.next.desktop.ffi.fillScreen
import com.oneuibook.siren.next.desktop.ffi.nameProcess
import com.oneuibook.siren.next.desktop.ffi.standIn
import com.oneuibook.siren.next.desktop.ffi.startedWith
import com.oneuibook.siren.next.desktop.ffi.systemMotion
import com.oneuibook.siren.next.desktop.frame.LocalWindowFrame
import com.oneuibook.siren.next.desktop.frame.Letters
import com.oneuibook.siren.next.desktop.frame.WindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowTop
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

/** The day this build is given, and its order that day (YY.MMDD.R): a phone and a PC build that belong together have the same one. */
const val VERSION = "27.0102.2"

/**
 * This build is for trying things out, as the phone's `BuildConfig.TEST_APP` (docs/ACCOUNT_HANDOVER_PLAN.md 5, H3). The build says so
 * (`app/siren.args`); one made with `-PsirenRelease=true`, for everyone, does not.
 */
val TEST_APP: Boolean = java.lang.Boolean.getBoolean("siren.test")

/**
 * `--check <folder>` and `--shots <folder> <size> [short or pull]`: what CI runs, see [SelfCheck] and [Shots]; `--tour <folder>`: what the build runs, see [Tour]; `--place <pid>` and
 * `--uninstall`: Siren's way onto this PC and away from it, see [PcPlace]; otherwise the app. `--within <folder>`: with all that is
 * its own in that folder, for the check of those ways. `--open <files>`, last: music files the user opens with Siren, see [PcOpens].
 */
fun main(args: Array<String>) {
    // (one that cannot start ends: without a window it would stay, keep the next one from opening, and be waited for by [placing])
    try { siren(args) } catch (e: Throwable) { e.printStackTrace(); exitProcess(1) }
}

private fun siren(all: Array<String>) {
    // (what comes after it are files, whatever they are called)
    val args = all.takeWhile { it != PcOpens.WORD }
    Meter.start.mark("java")
    Libraries.find()
    fun after(asked: String) = args.indexOf(asked).takeIf { it >= 0 }?.let { args.getOrElse(it + 1) { "." } }
    val check = after("--check")?.let(::File)
    val tour = after("--tour")?.let(::File)
    val shots = after("--shots")?.let(::File)
    val within = after("--within")?.let(::File)
    val dir = (check ?: tour ?: shots ?: within)?.resolve("data") ?: PcApp.dataDir
    val home = PcPlace.of(within ?: check ?: tour ?: shots)
    // (Windows then knows the window, its place in the taskbar and the music by the entry in the Start menu)
    if (home.installed) runCatching { nameProcess(PcPlace.ID) }
    if ("--place" in args) return placing(home, asked(after("--place")), dir)
    if ("--uninstall" in args) return leaving(home, dir)
    val opens = PcOpens(dir)
    if (PcOpens.WORD in all) {
        opens.ask(startedWith(PcOpens.WORD))
        // (Windows started it in the files' folder, which could not be moved or taken away while Siren stands in it)
        home.here?.let { runCatching { standIn(it.path) } }
    }
    val one = OnlyOne.of(dir) ?: return
    Meter.start.mark("libraries")
    Opening.ahead()
    Meter.begin()
    if (Pc.windows) Motion.on = runCatching { systemMotion() }.getOrDefault(true)
    Letters.set()
    WindowFrame.together()
    // (never larger than the screen: a handheld has 1280×720 dp, less its taskbar)
    val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val settings = PcSettings(File(dir, "settings"))
    val size = DpSize(
        (settings.int("window_w") ?: 1200).coerceIn(MIN_W, maxOf(MIN_W, screen.width)).dp,
        (settings.int("window_h") ?: 760).coerceIn(MIN_H, maxOf(MIN_H, screen.height)).dp,
    )
    val full = if (settings["window_full"] == "true") WindowPlacement.Maximized else WindowPlacement.Floating
    application {
        // (null: the window is there first, with the bare frame in it, and what it shows is made behind it)
        var made by remember { mutableStateOf<PcApp?>(null) }
        val was = remember { PcWindowPlace.again(settings.int("window_x"), settings.int("window_y"), size.width.value.toInt(), PcWindowPlace.screens()) }
        val state = rememberWindowState(full, position = was?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition(Alignment.Center), size = size)
        // (false: it is in the tray, and plays on)
        var shown by remember { mutableStateOf(true) }
        var calls by remember { mutableIntStateOf(0) }
        // (over the whole screen, F11: nothing of that is kept, but how the window was before)
        var covers by remember { mutableStateOf(false) }
        val frame = remember { WindowFrame() }
        // (set with the window: nothing else of it is written down while it is the small one)
        var small by remember { mutableStateOf<SmallWindow?>(null) }
        fun remembered() {
            if (covers) return
            small?.takeIf { it.on }?.let { it.keep(); return }
            settings["window_full"] = "${state.placement == WindowPlacement.Maximized}"
            val at = state.position.takeIf { it.isSpecified }?.let { Rectangle(it.x.value.toInt(), it.y.value.toInt(), state.size.width.value.toInt(), state.size.height.value.toInt()) }
            if (state.placement == WindowPlacement.Floating) {
                settings["window_w"] = "${state.size.width.value.toInt()}"
                settings["window_h"] = "${state.size.height.value.toInt()}"
                if (at != null) { settings["window_x"] = "${at.x}"; settings["window_y"] = "${at.y}" }
            } else if (at != null) PcWindowPlace.screenOf(at, PcWindowPlace.screens())?.let { s ->
                // (it fills the same screen again)
                val p = PcWindowPlace.onScreen(settings.int("window_x"), settings.int("window_y"), settings.int("window_w") ?: size.width.value.toInt(), s)
                settings["window_x"] = "${p.x}"; settings["window_y"] = "${p.y}"
            }
        }
        fun quit() { remembered(); made?.close(); exitApplication() }
        fun show() { shown = true; state.isMinimized = false; calls++ }
        // (from the tray: whatever stands over the page is seen to first)
        fun mini() { made?.let { if (it.shell.mini || !it.shortcuts.over()) it.shell.mini(!it.shell.mini) }; show() }
        LaunchedEffect(Unit) {
            while (true) {
                delay(500)
                when (one.called()) { OnlyOne.Call.SHOW -> show(); OnlyOne.Call.QUIT -> quit(); null -> {} }
            }
        }
        // (out here: nothing inside a hidden window is asked again until it is back)
        made?.let { app -> LaunchedEffect(app, state.isMinimized, shown) { app.visible = shown && !state.isMinimized; Meter.frames.seen = app.visible; app.browse.onScreen(app.visible) } }
        made?.let { app -> LaunchedEffect(app) { app.opened.follow(opens) } }
        SirenWindow(
            state = state,
            visible = shown,
            title = "Siren",
            smallest = smallest(Zoom.of(settings)),
            drawing = Meter.drawing,
            onClose = { if (made?.tray?.keeps == true) { remembered(); shown = false } else quit() },
            onPreviewKeyEvent = { made?.shortcuts?.first(it) ?: false },
            // (what a text field did not take)
            onKeyEvent = { made?.shortcuts?.rest(it) ?: false },
            // (the phone's icon: next/src/main/res/drawable/ic_launcher_siren_*.xml)
            first = { it.iconImage = ImageIO.read(PcApp::class.java.getResource("/siren.png")); Opening.ground(it, settings); Letters.on(it); frame.of(it) },
        ) {
            CompositionLocalProvider(LocalWindowFrame provides frame) {
            remember { Meter.drawing.on(window); Meter.drawing.onFirst = { Meter.start.mark(StartTimes.WINDOW) } }
            val app = made
            if (app == null) {
                Zoomed(Zoom.of(settings)) { Opening.Frame(settings, frame, filled = state.placement == WindowPlacement.Maximized) }
                LaunchedEffect(Unit) {
                    frame.ready(window)
                    // (the second is asked for when the first one has been drawn)
                    repeat(2) { withFrameNanos {} }
                    // (one that cannot be made ends, as one without a window does: [main])
                    made = try { PcApp(dir, home = home, settings = settings) } catch (e: Throwable) { e.printStackTrace(); exitProcess(1) }
                        .also { it.tray.show = ::show; it.tray.quit = ::quit; it.tray.mini = ::mini; it.begin() }
                }
                return@CompositionLocalProvider
            }
            if (check != null) LaunchedEffect(Unit) { SelfCheck(app, check).run(window) }
            LaunchedEffect(Unit) {
                repeat(2) { withFrameNanos {} }
                Meter.start.mark(StartTimes.SCREEN)
                Meter.thread.started = true
                home.isUp()
                app.startPlayers()
                if (Pc.windows) app.startClips(window.windowHandle)
                app.keys.start(window.windowHandle)
                app.tray.start(window.windowHandle, window.graphicsConfiguration.defaultTransform.scaleX)
                app.started(Meter.start[StartTimes.SCREEN]!!, user = check == null && tour == null && shots == null)
                app.sayIfSoftware(Meter.drawing.software)
                app.startAhead(window.graphicsConfiguration.defaultTransform.scaleX.toFloat())
                app.own.lookForMissing()
                withContext(Dispatchers.IO) { home.dateJars() }
                if (FELL_BACK in args) app.own.fellBack(after(FELL_BACK)?.takeUnless { it.startsWith("-") || it == "." })
                // (once the start is over: what an update left behind goes, and a newer one is looked for)
                delay(20_000)
                withContext(Dispatchers.IO) { home.tidy() }
                // (again: an antivirus takes its time)
                app.own.lookForMissing()
                while (true) { app.own.lookForUpdate(); delay(3_600_000) }
            }
            // (after its first frame: before that a window that was hidden cannot be brought to the front)
            LaunchedEffect(calls) { if (calls > 0) { window.toFront(); window.requestFocus() } }
            DisposableEffect(Unit) {
                val seen = object : WindowAdapter() {
                    override fun windowGainedFocus(e: WindowEvent) { app.ahead.front = true; app.inFront() }
                    override fun windowLostFocus(e: WindowEvent) { app.ahead.front = false; app.shortcuts.left() }
                }
                window.addWindowFocusListener(seen)
                val sized = object : ComponentAdapter() { override fun componentResized(e: ComponentEvent) = FrameStats.moveTouched(if (app.shell.mini) "mini window resized" else "window resized") }
                window.addComponentListener(sized)
                // (it has the keyboard already when Siren was just opened)
                app.ahead.front = window.isFocused
                onDispose { window.removeWindowFocusListener(seen); window.removeComponentListener(sized) }
            }
            LaunchedEffect(Unit) { app.touch = Touch.on(window, app.desk, { app.prefs.getBoolean(Touch.AS_FINGER, false) }) { if (!app.shell.mini) app.trail.forward() } }
            app.painted?.let { look ->
                LaunchedEffect(look.dark) { frame.dark(window, look.dark); window.background = java.awt.Color(look.bg.toArgb()); app.frame = frame.said }
                val shell = app.shell
                val panel = shell.panelW.takeIf { shell.panel != null }
                // (as much room inside at every size; a smaller window than that grows)
                LaunchedEffect(app.zoom.now) { window.minimumSize = small?.takeIf { it.on }?.least(app.zoom.now) ?: smallest(app.zoom.now) }
                LaunchedEffect(look.dark, shell.folded, panel, shell.menuW, shell.autoHide) { Opening.keep(settings, look.dark, shell.folded, panel, shell.menuW.toInt(), shell.autoHide) }
            }
            remember {
                app.shortcuts.full = { covers }
                app.shortcuts.fill = {
                    if (!covers) remembered()
                    runCatching { fillScreen(window.windowHandle, !covers) }.onSuccess { covers = !covers }.onFailure { app.frame += ", F11: ${it.message}" }
                }
                val mini = SmallWindow(window, settings, frame).also { small = it }
                app.shell.small = { on ->
                    // (first out of the whole screen, and the large one's place is written down)
                    if (on) { if (covers) app.shortcuts.fill(); remembered(); mini.enter(app.zoom.now) } else mini.leave(smallest(app.zoom.now))
                    app.tray.small(on)
                }
                app.shell.shut = { window.dispatchEvent(WindowEvent(window, WindowEvent.WINDOW_CLOSING)) }
                frame.twice = { app.shell.mini(false) }
            }
            if (tour != null) LaunchedEffect(Unit) { Tour(app, tour).run(window) }
            if (shots != null) LaunchedEffect(Unit) { Shots(app, shots, args[args.indexOf("--shots") + 2], args.last()).run(window) }
            PcShell(app, full = covers, top = {
                WindowTop(frame, filled = state.placement == WindowPlacement.Maximized, covers, leave = { app.shortcuts.fill() }, mini = app.shell.mini) { b ->
                    when (b) {
                        FrameButton.MINIMIZE -> state.isMinimized = true
                        FrameButton.FILL -> state.placement = if (state.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                        FrameButton.CLOSE -> app.shell.shut()
                    }
                }
            })
            }
        }
    }
}

private const val MIN_W = 720
private const val MIN_H = 480

/** The least the window can be made, with everything in it at [zoom]. */
internal fun smallest(zoom: Int) = Dimension(Zoom.smallest(MIN_W, zoom), Zoom.smallest(MIN_H, zoom))
