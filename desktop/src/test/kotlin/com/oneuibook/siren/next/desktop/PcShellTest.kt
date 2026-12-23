package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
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
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.settings.PcSettings
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.PlayerMotion
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.awt.Color
import java.awt.EventQueue
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.Executors
import javax.imageio.ImageIO

/** The whole window on a handheld's 1280×720 dp, with the user's own songs. Pictures in build/outputs/pc-shell. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcShellTest {
    private val dir: File = Files.createTempDirectory("siren").toFile()
    private lateinit var app: PcApp
    private lateinit var scene: ImageComposeScene
    private lateinit var motion: PlayerMotion
    private var clock = 0L
    /** The layout of a first start. */
    private var first = 0

    @Before fun open() {
        Libraries.find()
        Locale.setDefault(Locale.KOREA)
        for ((i, name) in listOf("새벽 산책", "Harbour", "雨の日").withIndex()) {
            val f = File(dir, "music/가수 ${i + 1}/$name").apply { mkdirs() }
            for (n in 1..5) writeTestWav(File(f, "0$n - 노래 ${i * 5 + n}.wav").path)
            ImageIO.write(cover(i / 3f, 600), "png", File(f, "cover.png"))
        }
        EventQueue.invokeAndWait {
            app = PcApp(File(dir, "app"), spotify)
            PcSettings.page = { _, page, padding, root -> PcSettingsPage(app, page, padding, root) }
            app.browse.pickSource(Source.LOCAL)
            first = app.layout.kind
            app.layout.choose(1)
        }
        app.folders.load()
        scene = window(1280, 720)
    }

    private fun window(w: Int, h: Int) = ImageComposeScene(w, h, Density(1f)) {
        val scope = rememberCoroutineScope()
        motion = remember { PlayerMotion(scope) }
        PcShell(app, given = motion)
    }

    /** Signed in to a Spotify that answers from [answers]. */
    private fun signIn() = EventQueue.invokeAndWait {
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        Images.fetch = { u -> ByteArrayOutputStream().also { ImageIO.write(cover(u.hashCode().mod(12) / 12f, 200), "png", it) }.toByteArray() }
        app.auth.switchClient("client123")
        SecureVault.put(app.prefs, "refresh_token", "RT")
        app.browse.pickSource(Source.SPOTIFY)
        app.browse.refresh++
        app.browse.loadProfile()
    }

    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    private val spotify = Http { method, url, _, _ ->
        if (url.startsWith("https://accounts.spotify.com/")) return@Http HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
        val path = url.removePrefix(SpotifyApi.API)
        asked += "$method $path"
        answers[path]?.let { HttpResponse(200, it) } ?: HttpResponse(404, """{"error":{"status":404,"message":"none"}}""")
    }
    private val answers: Map<String, String> by lazy {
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
    private fun shot(name: String, seconds: Float = 1.5f): Bitmap {
        lateinit var last: Image
        repeat((seconds * 30).toInt()) {
            EventQueue.invokeAndWait { clock += 33_000_000; last = scene.render(clock) }
            Thread.sleep(8)
        }
        File("build/outputs/pc-shell").mkdirs()
        File("build/outputs/pc-shell/$name.png").writeBytes(last.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        return Bitmap.makeFromImage(last)
    }

    private fun colours(b: Bitmap, left: Int = 0, right: Int = b.width) =
        (left until right step 5).flatMap { x -> (0 until b.height step 5).map { y -> b.getColor(x, y) } }.toSet().size

    private fun songs() {
        EventQueue.invokeAndWait { app.folders.useFolders(listOf(File(dir, "music").path)) }
        val until = System.nanoTime() + 20_000_000_000
        while (app.library.songs.size < 15 || app.folders.scan.value.unread != null) { check(System.nanoTime() < until) { "no songs" }; Thread.sleep(20) }
    }

    private fun tap(x: Float, y: Float, type: PointerType = PointerType.Touch) = EventQueue.invokeAndWait {
        scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), type = type, timeMillis = clock / 1_000_000)
        scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), type = type, timeMillis = clock / 1_000_000 + 40)
    }

    @Test fun `the first start leads to the user's own folders`() {
        assertTrue(colours(shot("first_start")) > 20)
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("main")) }
        assertTrue(colours(shot("settings")) > 20)
        assertTrue(app.browse.stack().isNotEmpty())
        EventQueue.invokeAndWait { BackStack.back() }
        assertTrue(app.browse.stack().isEmpty())
        for (p in listOf("account", "guide", "appearance", "playback", "lyrics", "about")) {
            EventQueue.invokeAndWait { app.browse.open(Route.Settings(p)) }
            assertTrue(p, colours(shot("settings_$p", 0.8f)) > 20)
            EventQueue.invokeAndWait { BackStack.back() }
        }
    }

    @Test fun `a song of the user's plays beside the pages, with its cover and menus`() {
        songs()
        assertTrue(colours(shot("home_files")) > 100)
        EventQueue.invokeAndWait { app.browse.select(Tab.LIBRARY) }
        shot("library_files")
        EventQueue.invokeAndWait { app.browse.select(Tab.ALBUMS) }
        shot("albums_files")
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        val b = shot("player_files", 3f)
        assertEquals(l[0].trackId, app.store.value.track?.id)
        // (the cover and its mirror fill the player's third)
        assertTrue("${colours(b, 900)}", colours(b, 900) > 300)
        // (⋮ of the player)
        tap(1244f, 32f)
        shot("player_more")
        EventQueue.invokeAndWait { BackStack.back() }
        shot("player_again")
    }

    @Test fun `layout 2 has the places above and the library at the left, layout 1 the bar below`() {
        songs()
        EventQueue.invokeAndWait { app.layout.choose(2) }
        shot("2_home")
        // (the first album in the library's column, then back and forward in the row)
        tap(140f, 150f)
        shot("2_album")
        val page = app.browse.stack().single()
        EventQueue.invokeAndWait { BackStack.back() }
        assertTrue(app.browse.stack().isEmpty())
        shot("2_back", 1f)
        assertTrue(app.trail.hasForward)
        tap(FORWARD, 38f)
        assertEquals(listOf(page), app.browse.stack().toList())
        // (another place, and back to the page left there, as a browser does)
        shot("2_forward", 0.3f)
        EventQueue.invokeAndWait { app.browse.go(NavTabs.EXPLORE) }
        shot("2_explore")
        tap(BACK, 38f)
        assertEquals(Tab.HOME to listOf(page), app.browse.tab to app.browse.stack().toList())
        shot("2_back_home", 0.3f)
        tap(FORWARD, 38f)
        assertEquals(Tab.EXPLORE, app.browse.tab)
        // (Ctrl+K, and what is typed is searched for)
        EventQueue.invokeAndWait { app.layout.search(app.browse); app.browse.search.type("Harbour") }
        shot("2_search", 2f)
        assertEquals(Tab.SEARCH, app.browse.tab)
        EventQueue.invokeAndWait { app.browse.closeSearch(); app.browse.select(Tab.HOME) }
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("2_player", 3f)
        EventQueue.invokeAndWait { app.browse.accountOpen = true }
        shot("2_account")
        // (a press on the library beside the open card only closes the card)
        tap(140f, 200f)
        assertTrue(!app.browse.accountOpen)
        assertEquals(listOf(page), app.browse.stack().toList())
        EventQueue.invokeAndWait { app.layout.narrow(true) }
        shot("2_narrow")
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("appearance")) }
        shot("2_settings")
        EventQueue.invokeAndWait { app.layout.narrow(false); app.layout.choose(1) }
        shot("2_to_1")
        val again = PcLayout(app.prefs)
        assertEquals(1 to false, again.kind to again.narrow)
    }

    @Test fun `layout 2 is the first choice, with the user's Spotify library in its column`() {
        assertEquals(2, first)
        EventQueue.invokeAndWait { app.layout.choose(first) }
        signIn()
        shot("3_home", 3f)
        assertTrue("$asked", "GET /me/playlists?limit=50" in asked)
        // (the first playlist, under the liked songs)
        tap(140f, 206f)
        shot("3_playlist", 2f)
        assertEquals("p1", (app.browse.stack().single() as Route.Detail).item.id)
        // (＋: a new one, by its name)
        tap(196f, 38f)
        shot("3_new", 1f)
        EventQueue.invokeAndWait { BackStack.back() }
        shot("3_new_closed", 1f)
        assertEquals(1, app.browse.stack().size)
        val t = Track(TrackId.of(Source.SPOTIFY, "t1"), "Supernova Love", "IVE", "I've IVE", 201_000, "https://i.scdn.co/image/b1")
        EventQueue.invokeAndWait { app.store.update { it.copy(track = t) } }
        shot("3_player", 3f)
        // (lyrics open: the pages are a third, the library its covers and the search field its glass)
        EventQueue.invokeAndWait { motion.run(motion.lyrics, 1f) }
        shot("3_lyrics", 2f)
        tap(PcLayout.COVERS + 4 + 8 + 88 + 4 + 104 + 22, 38f)
        shot("3_lyrics_search", 1f)
        assertEquals(Tab.SEARCH, app.browse.tab)
    }

    @Test fun `YouTube Music asks for its account in its pages, its library and the settings`() {
        EventQueue.invokeAndWait { app.layout.choose(2); app.browse.pickSource(Source.YTM); app.browse.select(Tab.LIBRARY) }
        assertTrue(colours(shot("5_ytm_library", 2f)) > 20)
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("ytm_account")) }
        assertTrue(colours(shot("5_ytm_account", 1f)) > 20)
        // (no browser engine here: said, nothing opened)
        EventQueue.invokeAndWait { PcActions(app, {}, {}).signIn(Source.YTM) }
        shot("5_ytm_sign_in", 1f)
        val t = Track(TrackId.of(Source.YTM, "dQw4w9WgXcQ"), "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", 213_000, null, artistId = "UCx")
        EventQueue.invokeAndWait { app.store.update { it.copy(track = t, fileQuality = Quality("Opus", 256, 0, 48f)) } }
        shot("5_ytm_player", 3f)
    }

    @Test fun `layout 2 in other windows and in the dark`() {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.layout.choose(2); app.browse.app.setTheme("dark"); app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("4_dark", 3f)
        for ((w, h) in listOf(1440 to 900, 900 to 700, 700 to 720)) {
            EventQueue.invokeAndWait { scene.close(); scene = window(w, h) }
            assertTrue(colours(shot("4_${w}x$h", 3f)) > 100)
        }
    }

    /** Lines of a song's own, a second and a half each. */
    private fun sing() = EventQueue.invokeAndWait {
        val lines = listOf("Every street is a river now", "And we are lanterns drifting down", "Say my name when the signal clears", "I'll be the first one at the door",
            "Hold on, the morning is close", "Open your eyes and let it in", "The city hums, and so do we", "Nothing here is out of tune")
        app.lyrics = LyricsStore(File(dir, "lyrics"), Executors.newSingleThreadExecutor(), { _, _ ->
            Lyrics(lines.mapIndexed { i, t -> Line(i * 1500L, i * 1500L + 1400, t, trans = "모든 거리가 이제 강이 되고") }, true, "test")
        })
    }

    private fun rowPart(p: PlateauRows.Part, w: Float = 1280f, h: Float = 720f): Pair<Float, Float> {
        val b = PlayRow.box(w, h)
        val r = PlateauRows.of(b.w, 0f, PlateauRows.Form(Classic.Form.LINE, PlateauRows.LINE_H))[p].box
        return b.l + r.cx to b.t + r.cy
    }
    private fun press(p: PlateauRows.Part, w: Float = 1280f, h: Float = 720f) = rowPart(p, w, h).let { (x, y) -> tap(x, y) }

    @Test fun `layout 3 plays along the foot, with the lyrics and the queue in a panel at the right`() {
        songs()
        sing()
        EventQueue.invokeAndWait { app.layout.choose(3) }
        shot("5_empty")
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("5_home", 3f)
        // (it plays, and the player stays shut under its row)
        assertEquals(0f, motion.open.value)
        press(PlateauRows.Part.NEXT)
        shot("5_next", 0.5f)
        assertEquals(l[1].trackId, app.store.value.track?.id)
        press(PlateauRows.Part.WORDS)
        shot("5_lyrics", 2.5f)
        assertEquals(Panel.LYRICS, motion.panel())
        press(PlateauRows.Part.QUEUE)
        shot("5_queue")
        assertEquals(Panel.QUEUE, motion.panel())
        EventQueue.invokeAndWait { motion.show(Panel.INFO) }
        shot("5_info")
        // (back closes it before the pages go anywhere)
        val tab = app.browse.tab
        EventQueue.invokeAndWait { BackStack.back(); BackStack.back() }
        shot("5_shut")
        assertEquals(null to tab, motion.panel() to app.browse.tab)
        // (the cover opens the player over the window, with what was open)
        press(PlateauRows.Part.WORDS)
        shot("5_lyrics_again")
        press(PlateauRows.Part.COVER)
        shot("5_opening", 0.12f)
        shot("5_open", 2f)
        assertEquals(1f, motion.open.value)
        EventQueue.invokeAndWait { BackStack.back() }
        shot("5_open_cover")
        assertEquals(1f to 0f, motion.open.value to motion.lyrics.value)
        EventQueue.invokeAndWait { BackStack.back() }
        shot("5_closed")
        assertEquals(0f, motion.open.value)
        // (how loud: tapped in the middle of its line, and kept)
        val v = rowPart(PlateauRows.Part.VOLUME)
        tap(v.first, v.second)
        assertEquals(0.5f, app.volume, 0.02f)
        assertEquals(app.volume, app.prefs.getFloat("pc_volume", 1f))
        shot("5_volume", 0.5f)
    }

    @Test fun `what another device plays is shown with its name, and the list of devices has this PC first`() {
        signIn()
        val item = org.json.JSONObject(answers.getValue("/me/top/tracks?limit=50&time_range=short_term")).getJSONArray("items").getJSONObject(1)
        val player = org.json.JSONObject("""{"device":{"id":"phone1","name":"거실 폰","type":"Smartphone","is_active":true,"is_restricted":false,"volume_percent":50},
            "is_playing":true,"progress_ms":61000,"currently_playing_type":"track","shuffle_state":false,"repeat_state":"off"}""").put("item", item)
        for (layout in 1..3) {
            EventQueue.invokeAndWait { app.layout.choose(layout); app.connect.applyApi(player, android.os.SystemClock.elapsedRealtime()) }
            shot("7_remote_$layout", 2f)
        }
        assertEquals("거실 폰" to true, app.store.value.output.run { name to remote })
        press(PlateauRows.Part.DEVICE)
        shot("7_devices", 1f)
        assertTrue("$asked", asked.any { it == "GET /me/player/devices" })
    }

    @Test fun `the song, the page and the open lyrics stay as the layout is chosen`() {
        songs()
        sing()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.layout.choose(2); app.play.playLocal(l, 0, l[0].albumKey, "Harbour"); app.browse.open(Route.Settings("appearance")) }
        shot("6_two", 2f)
        EventQueue.invokeAndWait { motion.toggleLyrics() }
        shot("6_two_lyrics", 2f)
        val page = app.browse.stack().toList()
        EventQueue.invokeAndWait { app.layout.choose(3) }
        shot("6_to_three", 0.04f)
        shot("6_three")
        assertEquals(0f to Panel.LYRICS, motion.open.value to motion.panel())
        EventQueue.invokeAndWait { app.layout.choose(1) }
        shot("6_one")
        assertEquals(listOf(1f, 0f, 1f), listOf(motion.open.value, motion.expand.value, motion.lyrics.value))
        assertEquals(page, app.browse.stack().toList())
        assertEquals(l[0].trackId, app.store.value.track?.id)
        // (the whole window stays the whole window)
        EventQueue.invokeAndWait { motion.run(motion.expand, 1f) }
        shot("6_one_full")
        EventQueue.invokeAndWait { app.layout.choose(3) }
        shot("6_three_full")
        assertEquals(1f, motion.open.value)
    }

    @Test fun `layout 3 in other windows and in the dark`() {
        songs()
        sing()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.layout.choose(3); app.browse.app.setTheme("dark"); app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("7_dark", 3f)
        EventQueue.invokeAndWait { motion.toggleLyrics() }
        shot("7_dark_lyrics", 2f)
        for ((w, h) in listOf(1440 to 900, 960 to 700, 840 to 600, 700 to 720)) {
            EventQueue.invokeAndWait { scene.close(); scene = window(w, h) }
            assertTrue(colours(shot("7_${w}x$h", 3f)) > 100)
        }
        EventQueue.invokeAndWait { app.browse.app.setTheme("light"); scene.close(); scene = window(960, 700) }
        shot("7_light", 1f)
        EventQueue.invokeAndWait { motion.toggleLyrics() }
        shot("7_light_lyrics", 2f)
    }

    @Test fun `the library gives way to the pages`() {
        assertEquals(PcLayout.LIBRARY, PcLayout.library(1280f, 853f, false))
        assertEquals(PcLayout.COVERS, PcLayout.library(1280f, 853f, true))
        assertEquals(PcLayout.COVERS, PcLayout.library(1000f, 1000f, false))
        // (lyrics open: the pages are a third)
        assertEquals(PcLayout.COVERS, PcLayout.library(1280f, 427f, false))
    }

    private companion object {
        /** The row's first two buttons beside the open library, across. */
        const val BACK = PcLayout.LIBRARY + 4 + 8 + 22
        const val FORWARD = BACK + 44
    }
}
