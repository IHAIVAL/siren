package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.settings.PcSettings
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.PlayerMotion
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Before
import java.awt.Color
import java.awt.EventQueue
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO

/** The whole window on a handheld's 1280×720 dp, with the user's own songs. Pictures in build/outputs/pc-shell. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
abstract class PcWindowRig {
    protected val dir: File = Files.createTempDirectory("siren").toFile()
    protected lateinit var app: PcApp
    protected lateinit var scene: ImageComposeScene
    protected lateinit var motion: PlayerMotion
    /** Where the app lies on the PC. */
    protected open val home: PcPlace by lazy { PcPlace.of(File(dir, "app")) }
    /** The user's Soloist, of which there is nothing yet. */
    protected val soloist by lazy { SoloistStage(File(dir, "app")) }
    private var clock = 0L
    /** The layout of a first start. */
    protected var first = 0

    @Before fun open() {
        Libraries.find()
        Locale.setDefault(Locale.KOREA)
        for ((i, name) in listOf("새벽 산책", "Harbour", "雨の日").withIndex()) {
            val f = File(dir, "music/가수 ${i + 1}/$name").apply { mkdirs() }
            for (n in 1..5) writeTestWav(File(f, "0$n - 노래 ${i * 5 + n}.wav").path)
            ImageIO.write(cover(i / 3f, 600), "png", File(f, "cover.png"))
        }
        EventQueue.invokeAndWait {
            app = PcApp(File(dir, "app"), spotify, home, soloist.files)
            PcSettings.page = { _, page, padding, root -> PcSettingsPage(app, page, padding, root) }
            app.browse.pickSource(Source.LOCAL)
            first = app.layout.kind
            app.layout.choose(1)
        }
        app.folders.load()
        scene = window(1280, 720)
    }

    protected fun window(w: Int, h: Int) = ImageComposeScene(w, h, Density(1f)) {
        val scope = rememberCoroutineScope()
        motion = remember { PlayerMotion(scope) }
        PcShell(app, given = motion)
    }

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
    private val spotify = Http { method, url, _, _ ->
        if (url.startsWith("https://accounts.spotify.com/")) return@Http HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
        val path = url.removePrefix(SpotifyApi.API)
        asked += "$method $path"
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

    @After fun close() { EventQueue.invokeAndWait { scene.close() }; app.close(); dir.deleteRecursively() }

    /** [seconds] of the window go by; what it shows then, also as a file by [name]. */
    protected fun shot(name: String, seconds: Float = 1.5f): Bitmap {
        lateinit var last: Image
        repeat((seconds * 30).toInt()) {
            EventQueue.invokeAndWait { clock += 33_000_000; last = scene.render(clock) }
            Thread.sleep(8)
        }
        File("build/outputs/pc-shell").mkdirs()
        File("build/outputs/pc-shell/$name.png").writeBytes(last.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        return Bitmap.makeFromImage(last)
    }

    protected fun colours(b: Bitmap, left: Int = 0, right: Int = b.width) =
        (left until right step 5).flatMap { x -> (0 until b.height step 5).map { y -> b.getColor(x, y) } }.toSet().size

    protected fun songs() {
        EventQueue.invokeAndWait { app.folders.useFolders(listOf(File(dir, "music").path)) }
        val until = System.nanoTime() + 20_000_000_000
        while (app.library.songs.size < 15 || app.folders.scan.value.unread != null) { check(System.nanoTime() < until) { "no songs" }; Thread.sleep(20) }
    }

    protected fun tap(x: Float, y: Float, type: PointerType = PointerType.Touch) = EventQueue.invokeAndWait {
        scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), type = type, timeMillis = clock / 1_000_000)
        scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), type = type, timeMillis = clock / 1_000_000 + 40)
    }

    protected fun rowPart(p: PlateauRows.Part, w: Float = 1280f, h: Float = 720f): Pair<Float, Float> {
        val b = PlayRow.box(w, h)
        val r = PlateauRows.of(b.w, 0f, PlateauRows.Form(Classic.Form.LINE, PlateauRows.LINE_H))[p].box
        return b.l + r.cx to b.t + r.cy
    }
    protected fun press(p: PlateauRows.Part, w: Float = 1280f, h: Float = 720f) = rowPart(p, w, h).let { (x, y) -> tap(x, y) }
}
