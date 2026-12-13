package com.oneuibook.siren.next.selftest

import android.graphics.Bitmap
import com.oneuibook.siren.next.layout.Box
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The old app's seam read (app/…/prism/SelfTest.kt mirrorSeams / seamScore, user 12-02 "미러 위아래 이음새·끊김"), to
 * Next's rules (plan S6): the mirror is on all four sides and blurred from the cover's edge on (user 12-05 19:03 / 20:02
 * KST), so across every edge of the cover the picture goes on smoothly; a hard line there (one step across the edge much
 * bigger than the steps beside it) is the seam a person sees. The plateau floating over an edge is left out.
 */
object Seams {
    /** Lines read on each side of an edge. */
    const val ROWS = 8
    /** Left out at the ends of an edge (the cover's rounded corners). */
    private const val END = 6

    data class Score(val across: Double, val around: Double, val texture: Double, val line: Boolean)

    /**
     * Reads the four edges of [cover] (window px) on [b], leaving out [plateau] where it lies over one. Returns a line
     * per edge and whether any is a hard line.
     */
    fun read(b: Bitmap, cover: Box, plateau: Box?): Pair<String, Boolean> {
        val out = ArrayList<String>()
        var bad = false
        val l = cover.l.toInt(); val t = cover.t.toInt(); val r = cover.r.toInt(); val bt = cover.b.toInt()
        for (edge in listOf("top", "bottom", "left", "right")) {
            val across = edge == "top" || edge == "bottom"
            val at = when (edge) { "top" -> t; "bottom" -> bt; "left" -> l; else -> r }
            val limit = if (across) b.height else b.width
            if (at - ROWS < 0 || at + ROWS > limit) { out.add("$edge: at the window's border"); continue }
            val from = max(0, (if (across) l else t) + END); val to = min(if (across) b.width else b.height, (if (across) r else bt) - END)
            if (to - from < 40) { out.add("$edge: too short"); continue }
            // the plateau over this edge is left out
            var s0 = 0; var s1 = 0
            if (plateau != null) {
                val over = if (across) plateau.t < at + ROWS && plateau.b > at - ROWS else plateau.l < at + ROWS && plateau.r > at - ROWS
                if (over) { s0 = (if (across) plateau.l else plateau.t).toInt(); s1 = (if (across) plateau.r else plateau.b).toInt() }
            }
            val lines = Array(2 * ROWS) { i -> line(b, across, at - ROWS + i, from, to, s0, s1) }
            if (lines[0].size < 20) { out.add("$edge: under the plateau"); continue }
            val s = score(lines, ROWS, outsideFirst = edge == "top" || edge == "left")
            if (s.line) bad = true
            out.add(String.format(Locale.US, "%s: across %.1f, around %.1f, mirror texture %.1f%s", edge, s.across, s.around, s.texture, if (s.line) " → hard line" else ""))
        }
        return out.joinToString("; ") to bad
    }

    /** Luminance (0..255) along one row ([across]) or column at [pos], from [from] to [to], every other pixel, without [s0]..[s1]. */
    private fun line(b: Bitmap, across: Boolean, pos: Int, from: Int, to: Int, s0: Int, s1: Int): IntArray {
        val n = to - from
        val px = IntArray(n)
        if (across) b.getPixels(px, 0, n, from, pos, n, 1) else b.getPixels(px, 0, 1, pos, from, 1, n)
        val out = ArrayList<Int>()
        for (i in px.indices step 2) {
            if (from + i in s0 until s1) continue
            val c = px[i]
            out.add(((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000)
        }
        return out.toIntArray()
    }

    /**
     * [lines] cross an edge: lines[edge - 1] and lines[edge] are its two sides. The step across the edge, the usual
     * step around it, the mirror side's texture, and whether the edge is a hard line. [outsideFirst]: the mirror is the
     * lines before the edge (top, left). (Old rule less its "the mirror has texture" part: Next's mirror is always there
     * and blurred from the edge, so even a plain picture must go on smoothly.)
     */
    internal fun score(lines: Array<IntArray>, edge: Int, outsideFirst: Boolean): Score {
        fun diff(a: IntArray, b: IntArray): Double { var s = 0.0; val n = min(a.size, b.size); for (i in 0 until n) s += abs(a[i] - b[i]); return s / max(1, n) }
        fun std(a: IntArray): Double { val m = a.average(); return sqrt(a.sumOf { (it - m) * (it - m) } / max(1, a.size)) }
        val steps = (0 until lines.size - 1).map { i -> diff(lines[i], lines[i + 1]) }
        val across = steps[edge - 1]
        val around = steps.filterIndexed { i, _ -> abs(i - (edge - 1)) > 1 }.sorted().let { s -> if (s.isEmpty()) 0.0 else s[s.size / 2] }
        val outside = if (outsideFirst) lines.take(edge) else lines.drop(edge)
        val texture = outside.map { std(it) }.average()
        val line = across >= 10 && across >= 3 * max(around, 1.5)
        return Score(Math.round(across * 10) / 10.0, Math.round(around * 10) / 10.0, Math.round(texture * 10) / 10.0, line)
    }

    /** The cover's and the plateau's boxes (dp) in the player's text ([SelfTest.playerText]). */
    fun boxes(text: String): Pair<Box?, Box?> {
        fun find(name: String) = Regex("(?m)^$name: (-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+)").find(text)?.groupValues?.drop(1)?.map { it.toFloat() }
            ?.let { (l, t, r, b) -> Box(l, t, r, b) }
        return find("cover") to find("plateau")
    }
}
