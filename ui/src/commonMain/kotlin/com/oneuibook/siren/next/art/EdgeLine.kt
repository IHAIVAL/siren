package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max

/**
 * A cover file whose outermost row or column of pixels is a line of its own, a little darker or lighter than the picture
 * right beside it all along (a shop's resizing leaves one). At the window's edge it is not seen, but the cover meets its
 * mirror there, so it stood as a thin line across the player (user 12-23 20:47 KST, LOOM on the 폴드 울트라 cover screen: the
 * first row 14 % darker than its neighbours, the first column 10 %). That row takes the one beside it.
 */
object EdgeLine {
    /** The line's light against the row beside it: at least this share off it … */
    private const val OFF = 0.045f
    /** … and this many times what the next two rows differ by (a picture that gets darker toward its edge is no line). */
    private const val STEP = 3f
    /** Along how much of the side the line is on the same side of its neighbour. */
    private const val ALONG = 0.8f
    /** A mirror sheet made from a cover with its line still on is this far off that cover's edge ([stale]). */
    private const val STALE = 0.015f

    enum class Side { TOP, LEFT, BOTTOM, RIGHT }

    /** [b]'s row (or column) [i] in from [side]. */
    private fun row(b: Bitmap, side: Side, i: Int): IntArray = when (side) {
        Side.TOP -> IntArray(b.width).also { b.getPixels(it, 0, b.width, 0, i, b.width, 1) }
        Side.BOTTOM -> IntArray(b.width).also { b.getPixels(it, 0, b.width, 0, b.height - 1 - i, b.width, 1) }
        Side.LEFT -> IntArray(b.height).also { b.getPixels(it, 0, 1, i, 0, 1, b.height) }
        Side.RIGHT -> IntArray(b.height).also { b.getPixels(it, 0, 1, b.width - 1 - i, 0, 1, b.height) }
    }

    private fun light(p: Int): Float = 0.299f * (p shr 16 and 255) + 0.587f * (p shr 8 and 255) + 0.114f * (p and 255)
    private fun mean(px: IntArray): Float { var s = 0f; for (p in px) s += light(p); return s / px.size }

    /** The sides of [b] that end in such a line. */
    fun sides(b: Bitmap): List<Side> = if (b.width < 8 || b.height < 8) emptyList() else Side.entries.filter { side ->
        val a = row(b, side, 0); val n = row(b, side, 1); val n2 = row(b, side, 2)
        val m = mean(n)
        val off = mean(a) - m
        if (abs(off) < max(max(1.5f, OFF * m), STEP * abs(m - mean(n2)))) false
        else a.indices.count { (light(a[it]) - light(n[it])) * off > 0f } >= ALONG * a.size
    }

    /** [b] without its lines: itself where it has none. */
    fun without(b: Bitmap): Bitmap {
        val at = sides(b)
        if (at.isEmpty()) return b
        val out = b.copy(Bitmap.Config.ARGB_8888, true) ?: return b
        for (side in at) {
            val n = row(out, side, 1)
            when (side) {
                Side.TOP -> out.setPixels(n, 0, out.width, 0, 0, out.width, 1)
                Side.BOTTOM -> out.setPixels(n, 0, out.width, 0, out.height - 1, out.width, 1)
                Side.LEFT -> out.setPixels(n, 0, 1, 0, 0, 1, out.height)
                Side.RIGHT -> out.setPixels(n, 0, 1, out.width - 1, 0, 1, out.height)
            }
        }
        return out
    }

    /**
     * Whether the mirror sheet [bmp] ([cell] px of the cover at [margin]) was made from [cover] before its line at [sides]
     * was taken off: the sheet's own copy of the cover ends in it.
     */
    fun stale(bmp: Bitmap, cell: Int, margin: Int, cover: Bitmap, sides: List<Side>): Boolean {
        if (sides.isEmpty() || bmp.width < margin + cell || bmp.height < margin + cell) return false
        val c = Bitmap.createBitmap(bmp, margin, margin, cell, cell)
        // (as many of the cover's rows as one of the cell's is made of)
        val n = max(1, Math.round(cover.width / cell.toFloat()))
        return sides.any { side ->
            val want = (0 until n).map { mean(row(cover, side, it)) }.average().toFloat()
            abs(mean(row(c, side, 0)) - want) > max(1f, STALE * want)
        }
    }
}
