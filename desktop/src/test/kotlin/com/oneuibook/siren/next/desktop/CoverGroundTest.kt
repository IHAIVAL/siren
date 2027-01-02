package com.oneuibook.siren.next.desktop

import android.graphics.BitmapFactory
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.look.CoverGround
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.look.Through
import com.oneuibook.siren.next.look.WindowGround
import com.oneuibook.siren.next.look.overCover
import com.oneuibook.siren.next.desktop.design.under
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.TrackId
import java.awt.EventQueue
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The playing cover behind the window, and the panes on it. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class CoverGroundTest : PcWindowRig() {
    private val ground get() = app.shell.ground
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)

    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!there()) { check(System.nanoTime() < end) { what }; shot("ground_wait", 0.1f) }
    }

    private fun play(album: String, at: Int = 0) {
        val l = app.library.songs.filter { it.album == album }.sortedBy { it.trackNo }
        ui { app.play.playLocal(l, at, l[0].albumKey, album) }
        until("$album $at does not play") { app.store.value.track?.title == l[at].title }
    }

    /** The playing song as something else says it is. */
    private fun track(id: String, url: String?) = ui { app.store.update { it.copy(track = it.track!!.copy(id = TrackId.of(Source.SPOTIFY, id), artUrl = url)) } }

    private fun picture(side: Int = 300, at: (Int, Int) -> Int): android.graphics.Bitmap {
        val b = BufferedImage(side, side, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until side) for (y in 0 until side) b.setRGB(x, y, at(x, y))
        val png = ByteArrayOutputStream().also { ImageIO.write(b, "png", it) }.toByteArray()
        return BitmapFactory.decodeByteArray(png, 0, png.size)!!
    }

    private fun near(a: Int, b: Int, by: Int = 3) = (0..16 step 8).all { c -> abs((a shr c and 255) - (b shr c and 255)) <= by }

    @Test fun `the quieter letters are read on every pane, whatever the cover`() {
        val covers = mapOf("white" to picture { _, _ -> 0xFFFFFF }, "black" to picture { _, _ -> 0 }, "yellow" to picture { _, _ -> 0xFFEE00 }, "red" to picture { _, _ -> 0xE00020 },
            "blue" to picture { _, _ -> 0x0020FF }, "halves" to picture { x, _ -> if (x < 150) 0xFFFFFF else 0 }, "a light in the dark" to picture { x, y -> if (x in 200..260 && y in 20..90) 0xFFFFFF else 0x050508 })
        for ((name, cover) in covers) {
            val g = CoverGround.of(cover)
            for (dark in listOf(true, false)) {
                val look = Look(dark).overCover(0.3f)
                fun least(through: Through, on: List<Color> = emptyList()): Float = g.picture(through, dark).asSkiaBitmap().let { p ->
                    (0 until p.width step 6).minOf { x -> (0 until p.height step 6).minOf { y ->
                        val l = on.fold(Color(p.getColor(x, y))) { under, c -> c.compositeOver(under) }.luminance()
                        val t = look.text2.luminance()
                        (maxOf(l, t) + 0.05f) / (minOf(l, t) + 0.05f)
                    } }
                }
                val field = Color.White.copy(alpha = if (dark) 0.08f else 0.60f)
                for ((where, much) in listOf("the search field" to least(Through.NOTHING, listOf(field)), "the menu" to least(Through.PANE), "what is picked in it" to least(Through.PANE, listOf(look.under)),
                    "the page" to least(Through.SHEET), "a row under the mouse" to least(Through.SHEET, listOf(look.under)))) assertTrue("$name ${if (dark) "dark" else "light"} $where: $much", much >= 4.5f)
            }
        }
    }

    /** What the PC drew before the ground was the phone's too (3.20.0): the same covers, seen at seven spots. */
    @Test fun `the pictures are what they were before the phone had them`() {
        val spots = listOf(0 to 0, 60 to 60, 120 to 120, 180 to 60, 60 to 180, 200 to 220, 239 to 239)
        val covers = mapOf("quarters" to picture { x, y -> if (x < 150) (if (y < 150) 0xE02040 else 0x2060D0) else if (y < 150) 0xF0D040 else 0x101418 },
            "slope" to picture(640) { x, y -> (x * 255 / 639).let { r -> (r shl 16) or (y * 255 / 639 shl 8) or (255 - r) } })
        val was = mapOf(
            "quarters true NOTHING" to "4f0713 4f0713 281b1b 4d410b 061e48 040607 040607",
            "quarters true PANE" to "4c111c 4c111c 2e2222 4b4110 10254b 101213 101213",
            "quarters true SHEET" to "231217 231217 1a1719 232013 111825 111214 111214",
            "quarters false NOTHING" to "ffbeca ffbeca ddd1d1 fef3be bdd4fe bebfc1 bebfc1",
            "quarters false PANE" to "ffd7df ffd7df ebe4e4 fff8d7 d7e6ff d9dadb d9dadb",
            "quarters false SHEET" to "ffecf0 ffecf0 f6f2f2 fffcec ecf3ff ededee ededee",
            "slope true NOTHING" to "000045 10103a 222322 390f0f 0c3535 394102 444400",
            "slope true PANE" to "0e0e45 1b1b40 292a29 3f1919 143a3a 3c410e 44440e",
            "slope true SHEET" to "111123 141421 19191b 1f1416 121e20 1e2013 212113",
            "slope false NOTHING" to "babaff cacaf9 dddddc f7c8c8 c1f0f0 f3fbba ffffba",
            "slope false PANE" to "d6d6ff dfdffd eaebea fddddd d7f7f7 f8fdd6 fefed6",
            "slope false SHEET" to "ececff f0f0fe f5f5f5 feefef ecfcfb fcfeeb ffffeb",
        )
        for ((name, cover) in covers) {
            val g = CoverGround.of(cover)
            for (dark in listOf(true, false)) for (through in Through.entries) {
                val now = g.picture(through, dark).asSkiaBitmap()
                val then = was.getValue("$name $dark $through").split(' ').map { it.toInt(16) }
                for ((i, s) in spots.withIndex()) now.getColor(s.first, s.second).let { c ->
                    assertTrue("$name $dark $through at $s: ${Integer.toHexString(c)}, was ${Integer.toHexString(then[i])}", near(c, then[i], 1))
                }
            }
        }
    }

    @Test fun `a cover's pictures are made once, for every size and either theme, and for all of an album`() {
        songs()
        shot("ground_none", 0.5f)
        assertFalse(ground.covered)
        play("Harbour")
        until("no ground") { ground.shown != null }
        val made = ground.shown!!
        shot("ground_dark", 0.6f)
        for ((w, h) in listOf(1600 to 900, 900 to 600, 720 to 480, 1280 to 720)) for (theme in listOf("light", "dark")) {
            ui { scene.close(); app.browse.app.setTheme(theme); scene = window(w, h) }
            shot("ground_${w}_$theme", 0.5f)
            assertSame("$w $theme", made, ground.shown)
        }
        play("Harbour", 1)
        until("no art") { app.art.ready.value[app.store.value.track!!.id] != null }
        shot("ground_same", 0.8f)
        assertSame(made, ground.shown)
        play("雨の日")
        until("still the last one's") { ground.shown.let { it != null && it !== made } }
        // (and drawn anew the window does not lose it)
        ui { app.shell.anew++ }
        shot("ground_anew", 0.1f)
        assertNotNull(ground.shown)
    }

    @Test fun `songs without a cover, and covers that come late or never`() {
        songs()
        play("Harbour")
        until("no ground") { ground.shown != null }
        val made = ground.shown
        val url = app.store.value.track!!.artUrl
        // (another song whose cover is not read yet: the last one stays a while, then the plain ground)
        track("late", "https://nowhere.invalid/cover")
        shot("ground_late", 0.3f)
        assertSame(made, ground.shown)
        until("it stays") { !ground.covered }
        // (a song that has none: at once)
        track("again", url)
        until("not again") { ground.shown != null }
        track("none", null)
        shot("ground_none_goes", 0.1f)
        assertNull(ground.next)
        until("it stays") { !ground.covered }
        val plain = shot("ground_plain", 0.3f)
        val dark = app.painted!!.dark
        // (the menu stands on the ground itself: no sheet under it)
        assertTrue("the menu", near(plain.getColor(3, 500), android(WindowGround.plain(dark, Through.NOTHING))))
        for ((x, through) in listOf(700 to Through.NOTHING, 12 to Through.NOTHING, find(TAG_PAGE).left.toInt() + 6 to Through.SHEET)) {
            assertTrue("$through", near(plain.getColor(x, if (through == Through.NOTHING) 3 else 500), android(WindowGround.plain(dark, through))))
        }
        assertEquals(Look(dark).card, WindowGround.plain(dark, Through.SHEET))
    }

    @Test fun `the switch for the cover's colours turns it off`() {
        songs()
        ui { Ground.set(app.prefs, Ground.NONE) }
        play("Harbour")
        until("no art") { app.art.ready.value[app.store.value.track!!.id] != null }
        shot("ground_off", 0.6f)
        assertFalse(ground.covered)
        assertNull(ground.next)
    }

    @Test fun `skipping quickly ends on the last song's cover, and nothing jumps`() {
        songs()
        shot("ground_none", 0.5f)
        val all = listOf(0xFFFFFF, 0x000000, 0xFF0000, 0x00FF00, 0xFFFFFF, 0x0000FF).map { c -> CoverGround.of(picture(64) { _, _ -> c }) }
        val seen = ArrayList<CoverGround>()
        var last = shot("ground_skip", 0.034f).getColor(700, 3)
        fun frame() {
            val now = shot("ground_skip", 0.034f).getColor(700, 3)
            assertTrue("%08x after %08x".format(now, last), near(now, last, 24))
            last = now
            ground.shown?.let { if (it !== seen.lastOrNull()) seen += it }
        }
        for (g in all) { ui { ground.next = g }; repeat(3) { frame() } }
        repeat(40) { frame() }
        // (one comes in, and then the last of those that waited: never the ones between)
        assertEquals(listOf(all.last()), seen)
        ui { ground.next = null }
        repeat(20) { frame() }
        assertFalse(ground.covered)
    }

    @Test fun `what stands over the rows hides them, on every kind of page`() {
        songs()
        play("Harbour")
        until("no ground") { ground.shown != null }
        ui { app.shell.open(PanelTab.QUEUE); app.browse.show(Tab.LIBRARY, listOf(Route.Listing("노래", com.oneuibook.siren.next.browse.LocalPages.SONGS))) }
        shot("ground_table")
        // (the page and the panel are of one kind, and neither is the plain card)
        val b = shot("ground_table", 0.2f)
        val card = android(Look(app.painted!!.dark).card)
        for (tag in listOf(TAG_PAGE, TAG_PANEL)) find(tag).let { r -> assertFalse(tag, near(b.getColor(r.left.toInt() + 5, r.bottom.toInt() - 30), card, 1)) }
        for (t in listOf(Tab.EXPLORE, Tab.HOME, Tab.SETTINGS)) { ui { app.browse.show(t, emptyList()) }; assertTrue("$t", colours(shot("ground_$t", 0.8f)) > 60) }
    }

    @Test fun `the first frame has its sheet where the window has it`() {
        for (folded in listOf(false, true)) {
            ui { app.shell.fold(folded); app.shell.open(null); app.browse.app.setTheme("dark") }
            val b = shot("ground_first_$folded", 1f)
            Opening.keep(PcSettings(File(dir, "frame")), true, folded, null)
            lateinit var f: Bitmap
            ui {
                val s = ImageComposeScene(1280, 720, Density(1f), coroutineContext = Dispatchers.Main) { Opening.Frame(PcSettings(File(dir, "frame"))) }
                s.render(0).use { f = Bitmap.makeFromImage(it) }
                s.close()
            }
            val side = if (folded) Sizes.SIDE_FOLDED else Sizes.SIDE
            // (left of the menu, in it, after it, on the page; over the menu, its foot, between it and the bar, the bar at its sides and its foot)
            val at = listOf(4 to 400, 12 to 400, side - Sizes.GAP / 2 + 1 to 400, side + 5 to 400, 12 to 41, 12 to 720 - Sizes.FOOT - 4, 12 to 720 - Sizes.FOOT + 3, 6 to 680, 1276 to 680, 1268 to 680, 640 to 716)
            for ((x, y) in at) assertTrue("$folded $x $y: %08x, first %08x".format(b.getColor(x, y), f.getColor(x, y)), near(b.getColor(x, y), f.getColor(x, y), 2))
        }
    }

    private fun android(c: Color): Int = (0xFF shl 24) or ((c.red * 255 + 0.5f).toInt() shl 16) or ((c.green * 255 + 0.5f).toInt() shl 8) or (c.blue * 255 + 0.5f).toInt()
}
