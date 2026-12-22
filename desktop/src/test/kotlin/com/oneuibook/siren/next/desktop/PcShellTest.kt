package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.settings.PcSettings
import com.oneuibook.siren.next.state.Source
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
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO

/** The whole window on a handheld's 1280×720 dp, with the user's own songs. Pictures in build/outputs/pc-shell. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcShellTest {
    private val dir: File = Files.createTempDirectory("siren").toFile()
    private lateinit var app: PcApp
    private lateinit var scene: ImageComposeScene
    private var clock = 0L

    @Before fun open() {
        Libraries.find()
        Locale.setDefault(Locale.KOREA)
        for ((i, name) in listOf("새벽 산책", "Harbour", "雨の日").withIndex()) {
            val f = File(dir, "music/가수 ${i + 1}/$name").apply { mkdirs() }
            for (n in 1..5) writeTestWav(File(f, "0$n - 노래 ${i * 5 + n}.wav").path)
            val b = BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB)
            b.createGraphics().apply {
                paint = GradientPaint(0f, 0f, Color.getHSBColor(i / 3f, 0.7f, 0.9f), 600f, 600f, Color.getHSBColor(i / 3f + 0.15f, 0.8f, 0.4f))
                fillRect(0, 0, 600, 600)
                color = Color.WHITE; fillOval(180, 180, 240, 240)
            }
            ImageIO.write(b, "png", File(f, "cover.png"))
        }
        EventQueue.invokeAndWait {
            app = PcApp(File(dir, "app"))
            PcSettings.page = { _, page, padding, root -> PcSettingsPage(app, page, padding, root) }
            app.browse.pickSource(Source.LOCAL)
            app.layout.choose(1)
        }
        app.folders.load()
        scene = ImageComposeScene(1280, 720, Density(1f)) { PcShell(app) }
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
        for (p in listOf("account", "guide", "appearance", "lyrics", "about")) {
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
        assertTrue(app.browse.stack().isEmpty() && app.browse.hasForward)
        shot("2_back", 1f)
        tap(280f + 4 + 8 + 44 + 22, 38f)
        assertEquals(listOf(page), app.browse.stack().toList())
        // (Ctrl+K, and what is typed is searched for)
        EventQueue.invokeAndWait { app.layout.search(app.browse); app.browse.search.type("Harbour") }
        shot("2_search", 2f)
        assertEquals(Tab.SEARCH, app.browse.tab)
        EventQueue.invokeAndWait { app.browse.closeSearch(); app.browse.select(Tab.HOME) }
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("2_player", 3f)
        EventQueue.invokeAndWait { app.layout.narrow(true) }
        shot("2_narrow")
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("appearance")) }
        shot("2_settings")
        EventQueue.invokeAndWait { app.layout.narrow(false); app.layout.choose(1) }
        shot("2_to_1")
        val again = PcLayout(app.prefs)
        assertEquals(1 to false, again.kind to again.narrow)
    }

    @Test fun `the library gives way to the pages`() {
        assertEquals(PcLayout.LIBRARY, PcLayout.library(1280f, 853f, false))
        assertEquals(PcLayout.COVERS, PcLayout.library(1280f, 853f, true))
        assertEquals(PcLayout.COVERS, PcLayout.library(1000f, 1000f, false))
        // (lyrics open: the pages are a third)
        assertEquals(PcLayout.COVERS, PcLayout.library(1280f, 427f, false))
    }
}
