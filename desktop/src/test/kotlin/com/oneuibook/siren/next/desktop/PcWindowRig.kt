package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.AppleWeb
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.link.LinkNet
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ui.PlayerMotion
import java.awt.Color
import java.awt.EventQueue
import java.awt.GradientPaint
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Before

/** The whole window on a handheld's 1280×720 dp, with the user's own songs. Pictures in build/outputs/pc-shell. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
abstract class PcWindowRig {
    protected val dir: File = Files.createTempDirectory("siren").toFile()
    protected lateinit var app: PcApp
    protected lateinit var scene: ImageComposeScene
    protected lateinit var menus: MenuHost
    /** Where the app lies on the PC. */
    protected open val home: PcPlace by lazy { PcPlace.of(File(dir, "app")) }
    /** The user's Soloist, of which there is nothing yet. */
    protected open val soloist by lazy { SoloistStage(File(dir, "app")) }
    /** Where the user's other Sirens would be; nobody is there. */
    internal open val net: LinkNet = Wifi().net
    private var clock = 0L
    /** The machine's own, which the other tests of this process read their texts in. */
    private val language = Locale.getDefault()

    @Before fun open() {
        Libraries.find()
        Locale.setDefault(Locale.KOREA)
        for ((i, name) in listOf("새벽 산책", "Harbour", "雨の日").withIndex()) {
            val f = File(dir, "music/가수 ${i + 1}/$name").apply { mkdirs() }
            for (n in 1..5) writeTestWav(File(f, "0$n - 노래 ${i * 5 + n}.wav").path)
            ImageIO.write(cover(i / 3f, 600), "png", File(f, "cover.png"))
        }
        // (Apple is asked for nothing here)
        AppleMotion.net = AppleMotion.Net { _, _ -> null }
        AppleWeb.net = AppleWeb.Net { _, _, _ -> null }
        before()
        EventQueue.invokeAndWait {
            app = made()
            app.browse.pickSource(Source.LOCAL)
        }
        app.folders.load()
        scene = window(1280, 720)
    }

    /** What is there already when the app starts. */
    protected open fun before() {}

    // (its effects on the window's own thread, as in the app: by itself such a scene goes on wherever they come back, and changes what is being drawn)
    protected fun window(w: Int, h: Int) = ImageComposeScene(w, h, Density(1f), coroutineContext = Dispatchers.Main + Motion) {
        PcShell(app, menus = remember { MenuHost().also { menus = it } })
    }

    /** The app over what is kept in [dir]. */
    protected fun made() = PcApp(File(dir, "app"), spotify, home, soloist.files, scrobbles = scrobbles, names = net, out = output(), places = places)
    /** What the songs sound at. */
    protected open fun output() = SongOut()
    /** The outputs this PC has; none is plugged in. */
    internal open val places = FakePlaces()
    /** Last.fm and ListenBrainz. */
    protected open val scrobbles = Http { _, _, _, _ -> HttpResponse(404, "") }

    /** Signed in to a Spotify that answers from [answers]. */
    protected fun signIn() = EventQueue.invokeAndWait {
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        Images.fetch = { u -> ByteArrayOutputStream().also { ImageIO.write(cover(u.hashCode().mod(12) / 12f, 200), "png", it) }.toByteArray() }
        app.auth.switchClient("client123")
        SecureVault.put(app.prefs, "refresh_token", "RT")
        app.browse.pickSource(Source.SPOTIFY)
        app.browse.refresh++
        app.browse.loadProfile()
    }

    protected val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    /** A Spotify that keeps what it is told, asked before [answers] with the method, the path and the body; null: not its path. */
    @Volatile protected var spotifyKeeps: ((String, String, String?) -> HttpResponse?)? = null
    private val spotify = Http { method, url, _, body ->
        if (url.startsWith("https://accounts.spotify.com/")) return@Http HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
        val path = url.removePrefix(SpotifyApi.API)
        asked += "$method $path"
        spotifyKeeps?.invoke(method, path, body)?.let { return@Http it }
        answers[path]?.let { HttpResponse(200, it) } ?: HttpResponse(404, """{"error":{"status":404,"message":"none"}}""")
    }
    protected open val answers: Map<String, String> by lazy {
        fun pic(id: String) = """[{"url":"https://i.scdn.co/image/$id","width":300,"height":300}]"""
        val lists = listOf("드라이브", "Workout", "보카로", "새벽", "Vaundy 모음", "비 오는 날", "J-Rock", "공부할 때", "여름 노래", "Lo-fi", "명곡", "러닝")
            .mapIndexed { i, n -> """{"type":"playlist","id":"p${i + 1}","uri":"spotify:playlist:p${i + 1}","name":"$n","description":"","images":${pic("p$i")},"owner":{"display_name":"맨하탄","id":"me"},"items":{"total":24}}""" }
        val tracks = listOf("Supernova Love" to "IVE", "밤양갱" to "비비", "アイドル" to "YOASOBI", "Magnetic" to "ILLIT", "Hype Boy" to "NewJeans", "Shooting Star" to "XG").mapIndexed { i, (n, a) ->
            """{"type":"track","id":"t${i + 1}","uri":"spotify:track:t${i + 1}","name":"$n","duration_ms":201000,"artists":[{"name":"$a","id":"a$i","uri":"spotify:artist:a$i"}],
                "album":{"type":"album","id":"b$i","uri":"spotify:album:b$i","name":"$n","images":${pic("b$i")},"artists":[{"name":"$a"}]}}"""
        }
        mapOf("/me" to """{"id":"me","display_name":"맨하탄","product":"premium","images":${pic("me")}}""",
            "/me/player/devices" to """{"devices":[{"id":"phone1","name":"거실 폰","type":"Smartphone","is_active":true,"is_restricted":false},{"id":"tv","name":"TV","type":"TV","is_active":false,"is_restricted":false},
                {"id":"other","name":"Siren (Tab)","type":"Tablet","is_active":false,"is_restricted":false}]}""",
            "/me/playlists?limit=50" to """{"items":[${lists.joinToString()}],"next":null}""",
            "/me/player/recently-played?limit=50" to """{"items":[${tracks.joinToString { """{"track":$it}""" }}]}""",
            "/me/tracks?limit=50" to """{"items":[${tracks.joinToString { """{"track":$it}""" }}],"total":6}""",
            "/me/top/tracks?limit=50&time_range=short_term" to """{"items":[${tracks.joinToString()}]}""",
            "/me/top/tracks?limit=50&time_range=medium_term" to """{"items":[${tracks.joinToString()}]}""",
            "/playlists/p1" to lists[0].replace("\"items\":{\"total\":24}", "\"items\":{\"total\":6,\"items\":[${tracks.joinToString { """{"item":$it,"track":$it}""" }}]}"))
    }

    private fun cover(hue: Float, side: Int) = BufferedImage(side, side, BufferedImage.TYPE_INT_RGB).also { b ->
        val s = side.toFloat()
        b.createGraphics().apply {
            paint = GradientPaint(0f, 0f, Color.getHSBColor(hue, 0.7f, 0.9f), s, s, Color.getHSBColor(hue + 0.15f, 0.8f, 0.4f))
            fillRect(0, 0, side, side)
            color = Color.WHITE; fillOval(side * 3 / 10, side * 3 / 10, side * 2 / 5, side * 2 / 5)
        }
    }

    private val spoken = Locale.getDefault()
    // (the language too is as it was: another test reads what is said in English)
    @After fun close() { Locale.setDefault(spoken); EventQueue.invokeAndWait { scene.close() }; app.close(); dir.deleteRecursively(); Locale.setDefault(language); AppleMotion.net = null; AppleWeb.net = null }

    /** [seconds] of the window go by; what it shows then, also as a file by [name]. (Each picture is closed: they are megabytes the collector does not see.) */
    protected fun shot(name: String, seconds: Float = 1.5f): Bitmap {
        var last: Image? = null
        repeat((seconds * 30).toInt()) {
            EventQueue.invokeAndWait { clock += 33_000_000; last?.close(); last = scene.render(clock) }
            Thread.sleep(8)
        }
        File("build/outputs/pc-shell").mkdirs()
        val picture = last!!
        File("build/outputs/pc-shell/$name.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        return Bitmap.makeFromImage(picture).also { picture.close() }
    }

    /** How well the player card's soft words (white, 68 %) are read on what it is of in [b], where that is worst: along its four sides, where nothing stands on it. */
    protected fun softest(b: Bitmap, card: Rect): Double {
        fun light(c: Double) = (c / 255).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        fun read(x: Float, y: Float): Double {
            val c = b.getColor(x.toInt(), y.toInt()).let { p -> listOf(p shr 16 and 255, p shr 8 and 255, p and 255).map { it.toDouble() } }
            fun lum(l: List<Double>) = 0.2126 * light(l[0]) + 0.7152 * light(l[1]) + 0.0722 * light(l[2])
            return (lum(c.map { it * 0.32 + 255 * 0.68 }) + 0.05) / (lum(c) + 0.05)
        }
        // (not where its corners are round)
        val across = (0..20).map { card.left + 48 + (card.width - 96) * it / 20 }; val down = (0..8).map { card.top + 48 + (card.height - 96) * it / 8 }
        return (across.flatMap { listOf(read(it, card.top + 6), read(it, card.bottom - 6)) } + down.flatMap { listOf(read(card.left + 6, it), read(card.right - 6, it)) }).min()
    }

    /** [seconds] of the window go by, and no picture is kept of them. */
    protected fun pass(seconds: Float) = repeat((seconds * 30).toInt()) {
        EventQueue.invokeAndWait { clock += 33_000_000; scene.render(clock).close() }
        Thread.sleep(8)
    }

    /**
     * Drawn until [there] is so, 20 s at the most: what a service is asked for comes in the clock's time and not in this scene's
     * (Spotify is asked one thing after another, a quarter of a second apart), so on a quick machine a number of frames is too short.
     */
    protected fun shotUntil(name: String, there: () -> Boolean) {
        val until = System.nanoTime() + 20_000_000_000
        do shot(name, 0.3f) while (!there() && System.nanoTime() < until)
    }

    protected fun colours(b: Bitmap, left: Int = 0, right: Int = b.width) =
        (left until right step 5).flatMap { x -> (0 until b.height step 5).map { y -> b.getColor(x, y) } }.toSet().size

    protected fun songs() {
        EventQueue.invokeAndWait { app.folders.useFolders(listOf(File(dir, "music").path)) }
        val until = System.nanoTime() + 20_000_000_000
        while (app.library.songs.size < 15 || app.folders.scan.value.unread != null) { check(System.nanoTime() < until) { "no songs" }; Thread.sleep(20) }
    }

    protected fun tap(x: Float, y: Float, type: PointerType = PointerType.Touch) = EventQueue.invokeAndWait {
        // (as the window hands a press on, a finger's too: [Touch])
        scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), type = type, timeMillis = clock / 1_000_000, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), type = type, timeMillis = clock / 1_000_000 + 40, buttons = PointerButtons(), button = PointerButton.Primary)
    }

    /** The mouse, as Windows' own: moved, with its buttons down or not, or its wheel turned by [wheel] notches. */
    protected fun mouse(what: PointerEventType, x: Float, y: Float, left: Boolean = false, right: Boolean = false, wheel: Float = 0f, ctrl: Boolean = false, shift: Boolean = false, middle: Boolean = false) = EventQueue.invokeAndWait {
        app.desk.mouse = true
        val button = when { what != PointerEventType.Press && what != PointerEventType.Release -> null; right -> PointerButton.Secondary; middle -> PointerButton.Tertiary; else -> PointerButton.Primary }
        scene.sendPointerEvent(what, Offset(x, y), scrollDelta = Offset(0f, wheel), type = PointerType.Mouse, timeMillis = clock / 1_000_000 + ++after,
            buttons = PointerButtons(isPrimaryPressed = left && what != PointerEventType.Release, isSecondaryPressed = right && what != PointerEventType.Release, isTertiaryPressed = middle && what != PointerEventType.Release), button = button,
            keyboardModifiers = PointerKeyboardModifiers(isCtrlPressed = ctrl, isShiftPressed = shift))
    }

    private val hand by lazy { Touch.Hand(app.desk) { app.prefs.getBoolean(Touch.AS_FINGER, false) } }

    /** What Java hears of the first button and of moves, handed on as the window does it ([Touch]). [finger]: one made it, not the mouse. */
    protected fun java(id: Int, x: Float, y: Float, finger: Boolean = false) = EventQueue.invokeAndWait {
        val move = id == MouseEvent.MOUSE_MOVED
        val at = clock / 1_000_000 + ++after
        fun send(what: PointerEventType, by: PointerType, down: Boolean): Boolean {
            scene.sendPointerEvent(what, Offset(x, y), type = by, timeMillis = at, buttons = PointerButtons(isPrimaryPressed = down), button = if (move || what == PointerEventType.Exit || what == PointerEventType.Move) null else PointerButton.Primary)
            return true
        }
        when (val to = hand.of(id, if (move) MouseEvent.NOBUTTON else MouseEvent.BUTTON1, x.toInt(), y.toInt(), at, finger)) {
            Touch.Hand.To.MOUSE -> send(when (id) { MouseEvent.MOUSE_PRESSED -> PointerEventType.Press; MouseEvent.MOUSE_RELEASED -> PointerEventType.Release; else -> PointerEventType.Move }, PointerType.Mouse, id == MouseEvent.MOUSE_PRESSED)
            Touch.Hand.To.NOBODY, Touch.Hand.To.GONE -> {}
            else -> Touch.give(to, !finger, ::send)
        }
    }

    protected fun click(x: Float, y: Float, right: Boolean = false, ctrl: Boolean = false, shift: Boolean = false) {
        mouse(PointerEventType.Move, x, y, ctrl = ctrl, shift = shift)
        mouse(PointerEventType.Press, x, y, left = !right, right = right, ctrl = ctrl, shift = shift)
        mouse(PointerEventType.Release, x, y, left = !right, right = right, ctrl = ctrl, shift = shift)
    }

    protected fun twice(x: Float, y: Float) { click(x, y); click(x, y) }

    /** [text] written into the field that has the keyboard, letter by letter as Windows sends them. */
    protected fun write(text: String) = EventQueue.invokeAndWait {
        for (c in text) {
            val typed = java.awt.event.KeyEvent(javax.swing.JPanel(), java.awt.event.KeyEvent.KEY_TYPED, clock / 1_000_000, 0, java.awt.event.KeyEvent.VK_UNDEFINED, c)
            scene.sendKeyEvent(KeyEvent(Key.Unknown, KeyEventType.Unknown, codePoint = c.code, nativeEvent = typed))
        }
    }

    /** Pressed at [x], [y0] and drawn to [x1], [y1], by a finger or by the mouse. */
    protected fun draw(x: Float, y0: Float, y1: Float, finger: Boolean, x1: Float = x) {
        val steps = 12
        for (i in 0..steps) {
            val at = Offset(x + (x1 - x) * i / steps, y0 + (y1 - y0) * i / steps)
            val what = if (i == 0) PointerEventType.Press else PointerEventType.Move
            if (!finger) mouse(what, at.x, at.y, left = true)
            else EventQueue.invokeAndWait { app.desk.mouse = false; scene.sendPointerEvent(what, at, type = PointerType.Touch, timeMillis = clock / 1_000_000 + ++after) }
            frame()
        }
        if (!finger) mouse(PointerEventType.Release, x1, y1, left = true)
        else EventQueue.invokeAndWait { scene.sendPointerEvent(PointerEventType.Release, Offset(x1, y1), type = PointerType.Touch, timeMillis = clock / 1_000_000 + ++after) }
    }

    /** A key as the window has it ([Main]): the app's own first, what is in the window, the rest. */
    protected fun key(k: Key, ctrl: Boolean = false, alt: Boolean = false, shift: Boolean = false, up: Boolean = true): Boolean {
        var taken = false
        EventQueue.invokeAndWait {
            for (what in if (up) listOf(KeyEventType.KeyDown, KeyEventType.KeyUp) else listOf(KeyEventType.KeyDown)) {
                val e = KeyEvent(k, what, isCtrlPressed = ctrl, isAltPressed = alt, isShiftPressed = shift)
                val by = app.shortcuts.first(e) || scene.sendKeyEvent(e) || app.shortcuts.rest(e)
                if (what == KeyEventType.KeyDown) taken = by
            }
        }
        return taken
    }

    private var after = 0L
    /** The window's next picture, [ms] after the last one. */
    protected fun frame(ms: Int) { EventQueue.invokeAndWait { clock += ms * 1_000_000L; scene.render(clock).close() }; Thread.sleep(2) }
    private fun frame() { EventQueue.invokeAndWait { clock += 16_000_000; scene.render(clock).close() } }
    /** The same, and what is seen in it. */
    protected fun picture(ms: Int): Bitmap {
        lateinit var seen: Bitmap
        EventQueue.invokeAndWait { clock += ms * 1_000_000L; scene.render(clock).let { seen = Bitmap.makeFromImage(it); it.close() } }
        Thread.sleep(2)
        return seen
    }

    /** Where what is marked [tag] (or says [words]) stands in the window, in its pixels: the first of them, or the one that [which] takes. */
    protected fun find(tag: String? = null, words: String? = null, which: (SemanticsNode) -> Boolean = { true }): Rect =
        findAll(tag, words, which).firstOrNull() ?: throw AssertionError("nothing ${tag ?: words} in the window")

    protected fun findAll(tag: String? = null, words: String? = null, which: (SemanticsNode) -> Boolean = { true }): List<Rect> {
        val found = ArrayList<Rect>()
        EventQueue.invokeAndWait {
            fun walk(n: SemanticsNode) {
                val c = n.config
                // (kept, but not there for anyone: under what lies over the whole window)
                if (c.isClearingSemantics) return
                val hit = (tag == null || c.getOrNull(SemanticsProperties.TestTag) == tag) &&
                    (words == null || c.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == words } || words in c.getOrNull(SemanticsProperties.ContentDescription).orEmpty())
                if (hit && !n.boundsInWindow.isEmpty && which(n)) found += n.boundsInWindow
                n.children.forEach(::walk)
            }
            for (o in scene.semanticsOwners) walk(o.unmergedRootSemanticsNode)
        }
        return found
    }

    /** What says something of itself within [tag]: its words or its name, and where it stands. Of one inside another only the inner one. */
    protected fun parts(tag: String): List<Pair<String, Rect>> {
        val out = ArrayList<Pair<String, Rect>>()
        EventQueue.invokeAndWait {
            fun name(n: SemanticsNode) = n.config.let { c -> c.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: c.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text }
            fun inside(n: SemanticsNode): Boolean {
                val within = n.children.map(::inside).any { it }
                if (within) return true
                val says = name(n)?.takeIf { it.isNotEmpty() } ?: return false
                if (!n.boundsInWindow.isEmpty) out += says to n.boundsInWindow
                return true
            }
            fun walk(n: SemanticsNode) { if (n.config.getOrNull(SemanticsProperties.TestTag) == tag) inside(n) else n.children.forEach(::walk) }
            for (o in scene.semanticsOwners) walk(o.unmergedRootSemanticsNode)
        }
        return out
    }

    /** The mouse on what is marked [tag] or says [words]. */
    protected fun press(tag: String? = null, words: String? = null, right: Boolean = false) = find(tag, words).center.let { click(it.x, it.y, right) }
}
