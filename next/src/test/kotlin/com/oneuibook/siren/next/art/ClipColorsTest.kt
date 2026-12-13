package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.state.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * User 12-12 "이제 어디든 앰비언트 실시간이 없으니 커버도 걍 평균값 벹어" (Imagine Dragons' Wrecked: a white and orange Canvas
 * over a red plateau and bar, the cover's colours): while the song's Canvas plays, the player takes the colours of its
 * averaged still.
 */
class ClipColorsTest {
    private val cover = Palette(base = 0xFF300000.toInt(), glow = listOf(0xFFB00000.toInt(), 0xFF800000.toInt()))

    @Test fun theClipsStillGivesThePlayersColours() {
        // a cream still with an orange middle, black bands above and below that are left out
        val w = 18; val h = 32
        val px = IntArray(w * h) { i ->
            val y = i / w
            if (y < 4 || y >= 28) 0xFF000000.toInt() else if (i % w in 6..11 && y in 12..20) 0xFFF06020.toInt() else 0xFFF4EEE4.toInt()
        }
        val p = CoverPalette.ofFrame(px, w, h, 4, 28)
        assertNotNull(p)
        // (no quarter is black: the bands are out)
        assertTrue(p!!.corners.all { Pixels.r(it) + Pixels.g(it) + Pixels.b(it) > 3 * 70 })
        // (warm, not the cover's red: green well above zero)
        assertTrue(p.glow.all { Pixels.g(it) > 60 })
    }

    @Test fun theCanvasColoursWinOnlyWhileItsTheSongsCanvas() {
        val f = File("/tmp/clip.mp4")
        val clipPal = Palette(base = 0xFF202020.toInt(), glow = listOf(0xFFE0A070.toInt(), 0xFFF0E0D0.toInt()))
        val read = mapOf(f.path to clipPal)
        assertEquals(clipPal, ClipColors.forTrack(Clip(f, 720, 1280), true, read, cover))
        assertEquals("clips off", cover, ClipColors.forTrack(Clip(f, 720, 1280), false, read, cover))
        assertEquals("a moving cover in the cover's place keeps the cover's", cover, ClipColors.forTrack(Clip(f, 720, 720, onCover = true), true, read, cover))
        assertEquals("not read yet", cover, ClipColors.forTrack(Clip(File("/tmp/other.mp4"), 720, 1280), true, read, cover))
        assertEquals("no clip", cover, ClipColors.forTrack(null, true, read, cover))
    }
}
