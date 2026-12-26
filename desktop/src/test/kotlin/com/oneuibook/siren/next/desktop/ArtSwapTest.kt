package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.desktop.design.ArtSwap
import com.oneuibook.siren.next.desktop.design.SongChange
import com.oneuibook.siren.next.ui.ArtChange
import com.oneuibook.siren.next.ui.Dissolve
import java.awt.EventQueue
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Test

/** One song's picture gives way to the next one's, also when the next one's comes twice: the cover first, its whole mirror after it. */
class ArtSwapTest {
    private data class Shown(val song: Int, val colour: Color)
    private var now by mutableStateOf(Shown(1, Color.Red))
    private var clock = 0L

    @Test fun theChangeGoesOnWhenABetterPictureOfTheSameSongComes() {
        lateinit var scene: ImageComposeScene
        EventQueue.invokeAndWait {
            scene = ImageComposeScene(200, 20, coroutineContext = Dispatchers.Main) {
                ArtSwap(now, now.colour, { was -> if (was.song == now.song) SongChange.plain() else Dissolve(null, null, null, 0f, false, ArtChange.Style.WIPE, 1, 600) },
                    { Offset(it.width / 2, it.height / 2) }, { it.width }, Modifier.fillMaxSize(), better = { it.song == now.song }) { Box(Modifier.fillMaxSize().background(it.colour)) }
            }
        }
        fun after(ms: Int, x: Int): Int {
            var c = 0
            repeat(ms / 20) {
                EventQueue.invokeAndWait { clock += 20_000_000; scene.render(clock).use { p -> c = Bitmap.makeFromImage(p).use { b -> b.getColor(x, 10) } } }
                Thread.sleep(3)
            }
            return c
        }
        fun turn(to: Shown) = EventQueue.invokeAndWait { now = to }
        val (red, green, blue) = listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt())
        assertEquals(red, after(100, 4))
        turn(Shown(2, Color.Green))
        assertEquals("the new one comes in from the right", green, after(300, 196))
        turn(Shown(2, Color.Blue))
        assertEquals("the one before is still there", red, after(40, 4))
        assertEquals("the better one stands where the new one was", blue, after(20, 196))
        assertEquals(blue, after(600, 4))
        // (with nothing going it comes as any other picture of the song's)
        turn(Shown(2, Color.Red))
        after(100, 4).let { assertEquals("half red, half blue", true, it != red && it != blue) }
        assertEquals(red, after(400, 4))
        EventQueue.invokeAndWait { scene.close() }
    }
}
