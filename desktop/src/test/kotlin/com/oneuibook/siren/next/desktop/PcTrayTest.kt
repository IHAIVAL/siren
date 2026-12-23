package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/** What needs no Windows of the tray icon and the taskbar's buttons ([PcTray]); the rest is tried by [SelfCheck]. */
class PcTrayTest {
    @Before fun libraries() = Libraries.find()

    private val dir: File = Files.createTempDirectory("siren").toFile()
    @After fun clear() { dir.deleteRecursively() }

    /** How opaque the pixels are, and the colours of those that are there at all, as 0xRRGGBB. */
    private fun ByteArray.opaque() = (3 until size step 4).map { this[it].toInt() and 0xff }
    private fun ByteArray.colours() = (0 until size step 4).filter { this[it + 3].toInt() and 0xff == 255 }
        .map { (this[it + 2].toInt() and 0xff shl 16) or (this[it + 1].toInt() and 0xff shl 8) or (this[it].toInt() and 0xff) }

    @Test fun `the pictures are the player's own, in the size and the order Windows takes`() {
        for (px in listOf(16, 24, 32)) {
            val p = PcTray.pictures(px)
            assertEquals(px, p.size.toInt())
            val glyphs = listOf(p.previous, p.play, p.pause, p.next)
            for (b in glyphs + p.app) assertEquals(px * px * 4, b.size)
            for (g in glyphs) {
                // (white on nothing: Windows' side turns them black for a light taskbar)
                assertTrue(g.opaque().count { it > 200 } > px)
                assertTrue(g.opaque().count { it == 0 } > px * px / 4)
                assertEquals(setOf(0xffffff), g.colours().toSet())
            }
            assertEquals(4, glyphs.map { it.toList() }.toSet().size)
            assertTrue(p.app.opaque().count { it == 255 } > px * px / 2)
        }
        // Red, green and blue stand where Windows looks for them
        val icon = ImageIO.read(PcApp::class.java.getResource("/siren.png"))
        val middle = icon.getRGB(icon.width / 8, icon.height / 2) and 0xffffff
        val b = PcTray.pictures(32).app
        val at = (16 * 32 + 4) * 4
        for ((shift, byte) in listOf(16 to 2, 8 to 1, 0 to 0)) assertEquals((middle shr shift and 0xff).toDouble(), (b[at + byte].toInt() and 0xff).toDouble(), 24.0)
    }

    @Test fun `a button does nothing without a song`() {
        assertFalse(PcTray.acts(PlayerState()))
        assertTrue(PcTray.acts(PlayerState(track = Track(TrackId("local:a"), "노래", "가수", "앨범", 1000))))
        assertEquals("노래 · 가수", PcTray.name("노래", "가수"))
        assertEquals("노래", PcTray.name("노래", " "))
    }

    @Test fun `closing the window ends Siren unless the user chose the tray, and there is an icon`() {
        lateinit var app: PcApp
        EventQueue.invokeAndWait { app = PcApp(dir) }
        try {
            assertFalse(app.prefs.getBoolean(PcTray.KEEP, false))
            assertFalse(app.tray.keeps)
            // (no Windows here, so no icon: the window would never come back)
            app.prefs.edit().putBoolean(PcTray.KEEP, true).apply()
            assertFalse(app.tray.keeps)
        } finally { app.close() }
    }
}
