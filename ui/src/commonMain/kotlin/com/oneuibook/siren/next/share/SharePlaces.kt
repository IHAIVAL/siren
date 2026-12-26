package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.layout.Box

/**
 * Where the finished pictures stand in the picker (user 12-23, with a picker of large previews side by side: "이미지
 * 선택기처럼"): the first on the left and the others under each other on the right, or all in a row, each at its own height,
 * whichever shows them larger with all of them in sight. Where neither has room for pictures of [MIN], two columns that
 * scroll. Pure, dp.
 */
object SharePlaces {
    const val GAP = 14f
    /** A picture's width: under [MIN] nothing on it can be told, over [MAX] it is larger than it needs to be. */
    const val MIN = 112f
    const val MAX = 340f

    /** The pictures' places from the room's top left corner, and how tall they are together. */
    class Laid(val at: List<Box>, val h: Float)

    /** In [w] × [h], pictures [tall] times as tall as they are wide. */
    fun of(w: Float, h: Float, tall: List<Float>): Laid {
        val two = listOf(listOf(0), tall.indices.drop(1))
        val row = tall.indices.map { listOf(it) }
        val best = if (fit(row, w, h, tall) > fit(two, w, h, tall)) row else two
        val cw = fit(best, w, h, tall)
        return if (cw >= MIN) lay(best, cw, w, h, tall) else lay(two, minOf(MAX, (w - GAP) / 2f), w, h, tall)
    }

    /** How wide the pictures can be in these [cols] with all of them in sight. */
    private fun fit(cols: List<List<Int>>, w: Float, h: Float, tall: List<Float>): Float =
        minOf(MAX, (w - GAP * (cols.size - 1)) / cols.size, cols.minOf { c -> (h - GAP * (c.size - 1)) / c.sumOf { tall[it].toDouble() }.toFloat() })

    private fun lay(cols: List<List<Int>>, cw: Float, w: Float, h: Float, tall: List<Float>): Laid {
        val at = arrayOfNulls<Box>(tall.size)
        val hs = cols.map { c -> c.sumOf { (tall[it] * cw).toDouble() }.toFloat() + GAP * (c.size - 1) }
        val all = hs.max()
        val left = (w - cw * cols.size - GAP * (cols.size - 1)) / 2f
        val top = maxOf(0f, (h - all) / 2f)
        for ((n, c) in cols.withIndex()) {
            var y = top
            for (i in c) { val x = left + n * (cw + GAP); at[i] = Box(x, y, x + cw, y + tall[i] * cw); y += tall[i] * cw + GAP }
        }
        return Laid(at.map { it!! }, all)
    }
}
