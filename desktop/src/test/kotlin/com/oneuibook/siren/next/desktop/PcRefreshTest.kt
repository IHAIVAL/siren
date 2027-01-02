package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_ABOUT
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_FACE
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE_ROW
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.awt.Color
import java.awt.EventQueue
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.pow
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The PC's look since 2027-01-02, by what the user said of it (docs/DESIGN.md 10). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcRefreshTest : PcWindowRig() {
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)

    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!there()) { check(System.nanoTime() < end) { what }; shot("refresh_wait", 0.1f) }
    }

    /** A song whose cover is [colour] all over. */
    private fun plays(colour: Color) {
        val id = "c${colour.rgb}"
        val f = File(dir, "$id.png").also { ImageIO.write(BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = colour; fillRect(0, 0, 300, 300); dispose() } }, "png", it) }
        val t = Track(TrackId.of(Source.SPOTIFY, id), "어떤 노래", "가수", "앨범", 210_000, f.toURI().toString().replace("file:/", "file:///"))
        ui { app.store.update { it.copy(track = t, playback = it.playback.copy(playing = true)) } }
        until("no cover") { app.art.ready.value[t.id]?.whole == true }
    }

    private fun light(argb: Int): Double {
        fun of(c: Int) = (c / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * of(argb shr 16 and 255) + 0.7152 * of(argb shr 8 and 255) + 0.0722 * of(argb and 255)
    }
    private fun read(a: Int, b: Int): Double = listOf(light(a), light(b)).sorted().let { (it[1] + 0.05) / (it[0] + 0.05) }

    /** How well words at [at] are read: what is furthest from the ground beside them, against that ground. */
    private fun read(b: Bitmap, at: Rect): Double {
        val rows = (at.top.toInt() + 2 until at.bottom.toInt() - 2)
        return rows.flatMap { y -> val ground = b.getColor(at.left.toInt() - 4, y); (at.left.toInt() until at.right.toInt()).map { read(b.getColor(it, y), ground) } }.max()
    }

    @Test fun `the song's names are read on the mirror of a cover as bright or as dark as can be`() {
        for ((theme, colour) in listOf("dark" to Color.WHITE, "dark" to Color.BLACK, "light" to Color.BLACK, "light" to Color.WHITE)) {
            ui { app.browse.app.setTheme(theme); app.shell.open(PanelTab.NOW) }
            plays(colour)
            val b = shot("refresh_names_${theme}_${colour.red}", 1.5f)
            val panel = find(TAG_PANEL)
            for (w in listOf("어떤 노래", "가수")) {
                val at = parts(TAG_PANEL).first { w in it.first }.second
                assertTrue("$at under ${find(TAG_FACE)} in $panel", at.top > find(TAG_FACE).top + panel.width * 0.8f)
                val r = read(b, at)
                assertTrue("$theme, ${colour.red}, $w: $r", r >= 4.5)
            }
        }
    }

    @Test fun `scrolling down leads from the cover into the song's info, which is asked for only then`() {
        plays(Color.BLUE)
        ui { app.shell.open(PanelTab.NOW) }
        shot("refresh_now", 1.5f)
        val face = find(TAG_FACE)
        val panel = find(TAG_PANEL)
        assertTrue("$face in $panel", face.width > panel.width - 17f)
        // (words of the info's own, under the line that leads to it)
        fun below() = parts(TAG_PANEL).filter { it.second.top >= find(TAG_ABOUT).bottom - 1f }.map { it.first }
        assertTrue("${below()}", below().isEmpty())
        press(TAG_ABOUT)
        shot("refresh_about", 1.5f)
        assertTrue("${parts(TAG_PANEL)}", below().size > 2)
        assertEquals(PanelTab.NOW, app.shell.panel)
    }

    /** What is drawn around the play button's sign, inside where its round ground was (not at its foot: the wave of the time's line rises to there). */
    private fun ring(b: Bitmap): List<Int> = find("pc_play").let { at ->
        val r = at.width / 2f - 2f
        listOf(0.0, 180.0, 270.0).map { Math.toRadians(it) }.map { b.getColor((at.center.x + r * Math.cos(it)).toInt(), (at.center.y + r * Math.sin(it)).toInt()) }
    }

    @Test fun `there is no circle behind play`() {
        plays(Color.GRAY)
        for (whole in listOf(false, true)) {
            ui { app.shell.whole(whole) }
            val b = shot("refresh_play_$whole", 1.5f)
            val at = find("pc_play")
            val beside = b.getColor((at.left - 2f).toInt(), at.center.y.toInt())
            val seen = ring(b)
            assertTrue("whole $whole: $seen on $beside", seen.all { c -> listOf(16, 8, 0).all { abs((c shr it and 255) - (beside shr it and 255)) < 14 } })
            // (and the sign is there, and large)
            val sign = (at.left.toInt()..at.right.toInt()).count { read(b.getColor(it, at.center.y.toInt()), beside) > 4.0 }
            assertTrue("whole $whole: $sign", sign > 8)
            assertTrue(find(if (whole) TAG_WHOLE_ROW else TAG_BAR).contains(at.center))
        }
    }

    @Test fun `menu, panel and play bar stand on the ground, and the page alone on a sheet`() {
        plays(Color(120, 60, 40))
        ui { app.shell.open(PanelTab.NOW) }
        val b = shot("refresh_bare", 2f)
        val page = find(TAG_PAGE)
        fun far(x0: Float, y0: Float, x1: Float, y1: Float): Int { val (p, q) = b.getColor(x0.toInt(), y0.toInt()) to b.getColor(x1.toInt(), y1.toInt()); return listOf(16, 8, 0).maxOf { abs((p shr it and 255) - (q shr it and 255)) } }
        // (over the edge where the sheets were, and over the page's)
        assertTrue("the menu", far(3f, 560f, 11f, 560f) < 5)
        assertTrue("the bar", far(300f, 720f - Sizes.BAR - 3f, 300f, 720f - Sizes.BAR + 12f) < 8 || page.bottom > 720f - Sizes.BAR - 3f)
        assertTrue("the panel", far(1277f, 560f, 1266f, 560f) < 5)
        assertTrue("the page has none", far(page.left - 4f, 400f, page.left + 6f, 400f) > 5)
    }

    @Test fun `the explore page's cards have the PC's size in every window`() {
        signIn()
        for (w in listOf(1280, 1920)) {
            ui { runCatching { scene.close() }; scene = window(w, 720); app.shell.open(null); app.browse.show(Tab.EXPLORE, emptyList()) }
            shot("refresh_explore_$w", 1.5f)
            val page = find(TAG_PAGE)
            // (the first shelf's cards: squares side by side)
            val cards = findAll().filter { page.contains(it.center) && abs(it.width - Sizes.EXPLORE_CARD) < 1f && it.height >= it.width }.groupBy { it.top.toInt() }.values.maxByOrNull { it.size }
            assertTrue("$w: ${findAll().filter { page.contains(it.center) }.map { it.width }.distinct()}", (cards?.size ?: 0) >= 2)
        }
    }

    /** A file of the user's plays; what is pressed in [place] of its names, and the page that stands then. */
    private fun opens(place: String, words: String): String? {
        ui { app.browse.show(Tab.HOME, emptyList()) }
        shot("refresh_names", 1f)
        val at = find(place)
        findAll(words = words).filter { at.contains(it.center) }.maxBy { it.top }.center.let { click(it.x, it.y) }
        shot("refresh_opened", 1f)
        return (app.browse.stack().lastOrNull() as? Route.Detail)?.item?.uri
    }
    private fun file(): LocalSong {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        ui { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        until("no song") { app.store.value.track?.title == l[0].title }
        return l[0]
    }

    // (user 2027-01-02, what is written of the playing song opens its pages wherever it stands)
    @Test fun `in the panel the song's title opens its album, as the album's name does, and the artist theirs`() {
        val f = file()
        ui { app.shell.open(PanelTab.NOW) }
        assertEquals(f.albumKey, opens(TAG_PANEL, f.title))
        assertEquals(f.albumKey, opens(TAG_PANEL, f.album))
        assertEquals(f.artistKey, opens(TAG_PANEL, f.artist))
    }

    @Test fun `over the whole window the song's title opens its album, and the window is left for it`() {
        val f = file()
        ui { app.shell.whole(true) }
        assertEquals(f.albumKey, opens(TAG_WHOLE_ROW, f.title))
        assertFalse(app.shell.whole)
    }

    @Test fun `over the whole window artist and album are two, and each opens its own page`() {
        val f = file()
        for ((words, page) in listOf(f.artist to f.artistKey, f.album to f.albumKey)) {
            ui { app.shell.whole(true) }
            assertEquals(words, page, opens(TAG_WHOLE_ROW, words))
            assertFalse(app.shell.whole)
        }
    }
}
