package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.desktop.design.Through
import com.oneuibook.siren.next.desktop.design.WindowGround
import com.oneuibook.siren.next.desktop.shell.ShellState
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files

/** What the window shows before the app is made. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class OpeningTest {
    private val file = File(Files.createTempDirectory("siren").toFile(), "settings")

    @Test fun `the bare frame has the window's last parts and colours`() {
        val app = PcSettings(file)
        val settings = PcSettings(file)
        for (dark in listOf(false, true)) for (folded in listOf(false, true)) for (panel in listOf(null, 340f)) {
            Opening.keep(app, dark, folded, panel)
            val side = ShellState.side(1200f, folded)
            // (the menu's middle, a pane like the play bar, the page just beside it, the row above, the play bar, where the panel begins, and in it)
            val at = listOf(side / 2 to 400, side + 6 to 400, 700 to 20, 700 to 740, 1200 - 340 - 12 to 400, 1000 to 400)
            assertEquals("$dark $folded $panel", Look(dark).run { listOf(pane, card, bg, pane, if (panel == null) card else bg, card) }, frame(PcSettings(file), 1200, at))
        }
        // (under the width for it the panel is over the page, and comes with the app)
        Opening.keep(app, true, false, 340f)
        assertEquals(Look(true).run { listOf(pane, card, card) }, frame(PcSettings(file), 800, listOf(30 to 400, 800 - 340 - 12 to 400, 700 to 400)))
        app["window_frame"] = "something else"
        assertTrue("what cannot be read is passed over", frame(PcSettings(file), 1200, listOf(2 to 400)).single() == Look(false).bg)
        assertEquals(null, settings["window_frame"])
    }

    private val Look.pane get() = Color(WindowGround.plain(dark, Through.PANE).toArgb())

    private fun frame(settings: PcSettings, width: Int, at: List<Pair<Int, Int>>): List<Color> {
        var seen = emptyList<Color>()
        EventQueue.invokeAndWait {
            val scene = ImageComposeScene(width, 760, Density(1f), coroutineContext = Dispatchers.Main) { Opening.Frame(settings) }
            scene.render(0).use { image -> Bitmap.makeFromImage(image).use { b -> seen = at.map { (x, y) -> Color(b.getColor(x, y)) } } }
            scene.close()
        }
        return seen.map { Color(it.toArgb()) }
    }
}
