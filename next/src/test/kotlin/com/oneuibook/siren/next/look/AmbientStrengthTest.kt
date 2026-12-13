package com.oneuibook.siren.next.look

import com.oneuibook.siren.next.art.Pixels
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** User 12-08 "앰비언트 강도": the far glow follows the setting, the clip's edge never steps, 100 % is the glow as it was. */
class AmbientStrengthTest {
    private val frame = IntArray(18 * 32) { Pixels.argb(60, 120, 230) }
    private val sw = 968f; private val sh = 2376f

    private fun make(s: Float) = Ambient.make(frame, 18, 32, sw, sh, 0f, 0f, sw, 1721f, s)
    private fun at(g: Ambient.Glow, y: Float): Int = g.px[(y / sh * g.h).toInt().coerceIn(0, g.h - 1) * g.w + g.w / 2]

    @Test fun fullStrengthIsTheOldGlow() {
        assertArrayEquals(Ambient.make(frame, 18, 32, sw, sh, 0f, 0f, sw, 1721f).px, make(1f).px)
        for (d in listOf(0f, 50f, 250f, 3000f)) assertEquals(Ambient.light(d, 1000f), Ambient.light(d, 1000f, 1f), 0f)
    }

    @Test fun strengthChangesTheFarGlowOnly() {
        assertEquals(Ambient.NEAR, Ambient.light(0f, 1000f, 0f), 0f)
        assertEquals(Ambient.NEAR, Ambient.light(0f, 1000f, 2f), 0f)
        // (just past the edge nearly the same: no step)
        assertEquals(Ambient.light(5f, 1000f, 1f), Ambient.light(5f, 1000f, 0f), 0.01f)
        assertTrue(Ambient.light(5000f, 1000f, 0f) < 0.02f)
        assertTrue(Ambient.light(5000f, 1000f, 2f) > Ambient.light(5000f, 1000f, 1f) + 0.25f)
        assertTrue(Ambient.light(5000f, 1000f, 9f) <= Ambient.NEAR)
        val dim = at(make(0.3f), 2360f); val mid = at(make(1f), 2360f); val lit = at(make(1.8f), 2360f)
        assertTrue(Pixels.b(dim) < Pixels.b(mid)); assertTrue(Pixels.b(mid) < Pixels.b(lit))
        // (inside the clip the same at every strength)
        assertEquals(at(make(0.3f), 400f), at(make(1.8f), 400f))
    }

    /** b84 (user 12-12 "평균값 블러 하나만"): the clip's frames become one, each pixel their average; the glow no longer follows the clip. */
    @Test fun theFramesAveragedIntoOne() {
        val red = IntArray(4) { 0xFFFF0000.toInt() }
        val blue = IntArray(4) { 0xFF0000FF.toInt() }
        val avg = Ambient.average(listOf(red, blue))!!
        assertEquals(0xFF7F007F.toInt(), avg[0])
        assertEquals(null, Ambient.average(emptyList()))
    }
}
