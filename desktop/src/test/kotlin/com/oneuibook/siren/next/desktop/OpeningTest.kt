package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.Look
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

    @Test fun `the bare frame has the window's last layout and colours`() {
        val app = PcSettings(file)
        val settings = PcSettings(file)
        for (dark in listOf(false, true)) for (narrow in listOf(false, true)) {
            app["window_frame"] = "${if (dark) "dark" else "light"} 2 ${if (narrow) "narrow" else "open"}"
            val library = PcLayout.library(1200f, 1200f, narrow)
            val at = listOf(2 to 400, library.toInt() / 2 to 400, library.toInt() to 400, 700 to 38, 700 to 400)
            assertEquals("$dark $narrow", Look(dark).run { listOf(bg, card, bg, card, bg) }, frame(PcSettings(file), 1200, at))
        }
        app["window_frame"] = "dark 1 open"
        assertEquals("layout 1 has nothing at the left and above", List(3) { Look(true).bg }, frame(PcSettings(file), 1200, listOf(100 to 400, 700 to 38, 700 to 400)))
        app["window_frame"] = "dark 2 open"
        assertEquals("nor has a small window", List(2) { Look(true).bg }, frame(PcSettings(file), 500, listOf(100 to 400, 300 to 38)))
        app["window_frame"] = "something else"
        assertTrue("what cannot be read is passed over", frame(PcSettings(file), 1200, listOf(2 to 400)).single() == Look(false).bg)
        assertEquals(null, settings["window_frame"])
    }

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
