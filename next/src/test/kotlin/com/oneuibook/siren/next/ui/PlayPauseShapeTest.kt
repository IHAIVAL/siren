package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** ⏯'s one shape between the triangle and the two bars (docs/SMALL_MOTION_PLAN.md 4). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class PlayPauseShapeTest {
    private val z = 240
    private fun draw(color: Color = Color.White, f: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit): IntArray {
        val b = Bitmap.createBitmap(z, z, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b.asImageBitmap()), Size(z.toFloat(), z.toFloat())) { f(color) }
        return IntArray(z * z).also { b.getPixels(it, 0, z, 0, 0, z, z) }
    }
    private fun at(k: Float, color: Color = Color.White) = draw(color) { drawPlayPause(k, z / 2f, z / 2f, z.toFloat(), it) }
    private fun glyph(g: Glyph) = draw { drawGlyph(g, z / 2f, z / 2f, z.toFloat(), it) }
    private fun off(a: IntArray, b: IntArray) = a.indices.sumOf { abs((a[it] ushr 24) - (b[it] ushr 24)) } / 255f / (z * z)
    private fun ink(a: IntArray) = a.sumOf { it ushr 24 } / 255f / (z * z)
    /** How many separate pieces of ink the row [y] crosses. */
    private fun runs(a: IntArray, y: Int): Int { var n = 0; var on = false; for (x in 0 until z) { val i = (a[y * z + x] ushr 24) > 127; if (i && !on) n++; on = i }; return n }

    /** Whether bare ground lies shut in by ink: not to be reached from the corner. */
    private fun hole(a: IntArray): Boolean {
        val seen = BooleanArray(z * z); val todo = IntArray(z * z); var n = 0
        todo[n++] = 0; seen[0] = true
        while (n > 0) {
            val i = todo[--n]; val x = i % z; val y = i / z
            for (j in intArrayOf(if (x > 0) i - 1 else i, if (x < z - 1) i + 1 else i, if (y > 0) i - z else i, if (y < z - 1) i + z else i))
                if (!seen[j] && (a[j] ushr 24) <= 127) { seen[j] = true; todo[n++] = j }
        }
        return a.indices.any { (a[it] ushr 24) <= 127 && !seen[it] }
    }

    @Test fun atRestItIsTheGlyph() {
        assertTrue(at(0f).contentEquals(glyph(Glyph.PLAY)))
        assertTrue(at(1f).contentEquals(glyph(Glyph.PAUSE)))
        // and next to rest it is hardly another shape: nothing jumps as it starts or lands
        assertTrue("${off(at(0.002f), glyph(Glyph.PLAY))}", off(at(0.002f), glyph(Glyph.PLAY)) < 0.004f)
        assertTrue("${off(at(0.998f), glyph(Glyph.PAUSE))}", off(at(0.998f), glyph(Glyph.PAUSE)) < 0.004f)
    }

    @Test fun oneCleanShapeAllTheWay() {
        var last = at(0.002f)
        var cut = false
        for (i in 1..99) {
            val k = i / 100f
            val now = at(k)
            // one piece until it parts down its middle, then two, and never a hole or a third
            val n = (0 until z).map { runs(now, it) }
            assertTrue("$k: ${n.max()} pieces on a row", n.max() <= 2)
            val parted = n[z / 2] == 2
            assertTrue("$k: it does not close again", !cut || parted); cut = parted
            assertTrue("$k: a hole", !hole(now))
            // small steps
            assertTrue("$k: ${off(last, now)} of the box at once", off(last, now) < 0.012f)
            // the ink of the shape is between the two glyphs' at any time
            assertTrue("$k: ${ink(now)}", ink(now) in 0.185f..0.26f)
            last = now
        }
        assertTrue("two bars at the end", cut)
    }

    @Test fun faintInkIsNotDoubled() {
        for (i in 1..9) assertTrue("${i / 10f}", at(i / 10f, Color.White.copy(alpha = 0.5f)).all { (it ushr 24) <= 129 })
    }
}
