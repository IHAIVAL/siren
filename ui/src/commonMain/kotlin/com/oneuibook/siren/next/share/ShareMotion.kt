package com.oneuibook.siren.next.share

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.browse.ShareLine
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * When what happens on a moving picture (docs/SHARE_MOTION_PLAN.md §2), s: the still picture, its lines going dim, each
 * line sung in turn, all of them whole again, the still picture. A line takes its own time in the song, its letters filled
 * as they are sung there, but no less than [SHORT] and no more than [LONG], and all of them together [ALL] at most, or [EACH] a line where that is more; without
 * times its letters fill evenly. With the song's sound ([part] of it, docs/SHARE_SOUND_PLAN.md 4) every line is where the song has it, for
 * as long as the song does; without lines there is only that part's length. Pure.
 */
class ShareTimes(lines: List<ShareLine>, part: Stretch? = null) {
    private class Fill(val at: FloatArray, val share: FloatArray)

    /** How long each line is sung, and from when. */
    val secs: FloatArray
    val from: FloatArray
    private val fills = lines.map { fill(it) }
    /** The last line is whole. */
    val sungEnd: Float
    val length: Float
    /** The still picture stands until [head]; from [back] on its lines come back, and from [whole] on it stands again. */
    val head: Float
    private val back: Float
    val whole: Float get() = if (from.isEmpty()) length else back + UP

    init {
        if (part != null) {
            secs = FloatArray(lines.size) { i -> (lines[i].sung?.let { it.spans.last().endMs - it.startMs } ?: 0L).coerceAtLeast(1) / 1000f }
            from = FloatArray(lines.size) { i -> ((lines[i].sung?.startMs ?: 0L) - part.fromMs) / 1000f }
            sungEnd = from.indices.maxOfOrNull { from[it] + secs[it] } ?: 0f
            length = part.lenMs / 1000f
            head = ((from.minOrNull() ?: 0f) - DOWN).coerceAtLeast(0f)
            back = min(sungEnd + STAY, length - UP)
        } else {
            val own = lines.map { l ->
                l.sung?.takeIf { s -> s.spans.last().endMs > s.startMs }?.let { s -> ((s.spans.last().endMs - s.startMs) / 1000f).coerceIn(SHORT, LONG) }
                    ?: (letters(l.text, l.text.length) * LETTER).coerceIn(PLAIN_SHORT, PLAIN_LONG)
            }
            val k = min(1f, max(ALL, own.size * EACH) / own.sum().coerceAtLeast(0.001f))
            secs = FloatArray(own.size) { own[it] * k }
            from = FloatArray(own.size)
            var t = HEAD + DOWN
            for (i in own.indices) { from[i] = t; t += secs[i] + GAP }
            sungEnd = t - GAP
            length = sungEnd + STAY + UP + TAIL
            head = HEAD
            back = sungEnd + STAY
        }
    }

    /** A line's letters sung (a share of them) over its time (a share of it). */
    private fun fill(l: ShareLine): Fill {
        val s = l.sung
        val all = letters(l.text, l.text.length).toFloat()
        val long = s?.let { (it.spans.last().endMs - it.startMs).toFloat() } ?: 0f
        if (s == null || long <= 0f || all <= 0f) return Fill(floatArrayOf(0f, 1f), floatArrayOf(0f, 1f))
        val at = arrayListOf(0f)
        val share = arrayListOf(0f)
        for (p in s.spans) {
            // (never back, whatever the lyrics' times say)
            at += ((p.startMs - s.startMs) / long).coerceIn(at.last(), 1f); share += share.last()
            at += ((p.endMs - s.startMs) / long).coerceIn(at.last(), 1f); share += (letters(l.text, p.toChar) / all).coerceIn(share.last(), 1f)
        }
        at += 1f; share += 1f
        return Fill(at.toFloatArray(), share.toFloatArray())
    }

    /** The strength of a letter not being sung at [t]: whole at both ends, [DIM] between. */
    fun low(t: Float): Float = when {
        from.isEmpty() || t < head -> 1f
        t < back -> 1f + (DIM - 1f) * ease((t - head) / DOWN)
        else -> DIM + (1f - DIM) * ease((t - back) / UP)
    }

    /** How much line [i] is the one sung at [t]: up as it starts, down once the next one has and it is over itself (two singers at once). */
    fun on(i: Int, t: Float): Float {
        val up = ease((t - from[i] + IN) / IN)
        return if (i == from.size - 1) up else up * (1f - ease((t - max(from[i + 1], from[i] + secs[i])) / OUT))
    }

    /** The share of line [i]'s letters sung at [t]. */
    fun sung(i: Int, t: Float): Float {
        val u = ((t - from[i]) / secs[i]).coerceIn(0f, 1f)
        val f = fills[i]
        val b = f.at.indexOfFirst { it > u }
        if (b < 0) return 1f
        if (b == 0) return 0f
        return f.share[b - 1] + (f.share[b] - f.share[b - 1]) * (u - f.at[b - 1]) / (f.at[b] - f.at[b - 1])
    }

    companion object {
        /** The still picture at the start and at the end. */
        const val HEAD = 0.7f
        const val TAIL = 1.3f
        /** All lines going dim; a line coming on, and going off once the next has started; between two lines. */
        const val DOWN = 0.45f
        const val IN = 0.25f
        const val OUT = 0.4f
        const val GAP = 0.2f
        /** The last line whole by itself, then all of them coming back. */
        const val STAY = 0.35f
        const val UP = 0.6f
        const val SHORT = 1.2f
        const val LONG = 4.5f
        const val ALL = 12f
        const val EACH = 2.4f
        /** Lyrics without times: a letter's, and a line's at least and at most. */
        const val LETTER = 0.14f
        const val PLAIN_SHORT = 1.6f
        const val PLAIN_LONG = 3.6f
        /** A letter not sung (the lyrics page's: 0.4). */
        const val DIM = 0.4f

        /** The letters of [t] before [to], without the spaces (a picture's rows are broken at them). */
        internal fun letters(t: String, to: Int): Int = (0 until min(to, t.length)).count { !t[it].isWhitespace() }
        private fun ease(x: Float): Float { val u = x.coerceIn(0f, 1f); return u * u * (3f - 2f * u) }
    }
}

/**
 * A picture that moves (docs/SHARE_MOTION_PLAN.md; user 12-25; as a silent MP4, [ShareVideo]): [plan]'s lines sung one after another as on
 * the lyrics page. Its parts are drawn once ([ShareCard.parts]); a frame is put together from them by a [Brush], the same
 * way for the picker and for the film. The first frame and the last are [still], the picture as it is shared standing still.
 * The glass card's lights drift as the player's do, out and back. [part]: the part of the song that is heard with it; a song
 * without lines stands still for so long, but for those lights. [clipAt]: the song's clip plays under it there (docs/SHARE_SOUND_PLAN.md 7),
 * [still] and every frame being open in that place ([ShareCard.over]). [seen]: the picker shows it so many px wide, and draws it of
 * copies of that size ([Shots]). Made on a worker thread.
 */
internal class ShareMotion(val plan: ShareCard.Plan, private val art: Art?, val still: Bitmap, words: ShareCard.Words, val part: Stretch? = null, val clipAt: RectF? = null, seen: Int? = null) {
    private val times = ShareTimes(words.lines, part)
    private val parts = ShareCard.parts(plan, art, clip = clipAt != null)
    /** How long it is, s. */
    val length: Float get() = times.length
    private val lines = parts.spots.mapIndexed { i, s -> Line(s, ShareTimes.letters(words.lines[i].text, words.lines[i].text.length)) }
    val frames = (times.length * FPS).roundToInt()

    /** One of a line's texts on a picture of its own at [x], [y], with room round it for its shadow. */
    private class Text(l: StaticLayout, atX: Float, atY: Float) {
        /** The room (a shadow is a blur of about 0.58 of its radius, gone after three of those). */
        val m = if (l.paint.shadowLayerRadius > 0f) ceil(l.paint.shadowLayerRadius * 1.8f + 2f).toInt() else 12
        val x = floor(atX).toInt() - m
        val y = floor(atY).toInt() - m
        /** Whole pixels away from the picture: its letters are as sharp as drawn in place. */
        val inX = atX - x
        val inY = atY - y
        val b: Bitmap = Bitmap.createBitmap(l.width + 2 * m + 1, l.height + 2 * m + 1, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).apply { translate(inX, inY); l.draw(this) }
            b.setHasMipMap(true)
        }
    }

    private class Line(s: ShareCard.Spot, private val all: Int) {
        private val l = s.main
        val main = Text(l, s.x, s.y)
        /** What lights up with the line as a whole: its translation, its background vocals. */
        val under = listOfNotNull(s.sub?.let { Text(it, s.x, s.subY) }, s.behind?.let { Text(it, s.x, s.behindY) })
        val rows = l.lineCount
        /** The letters there are to fill: none of those cut off a line with too many rows. */
        private val letters: List<Int> = run {
            val last = rows - 1
            val end = if (l.getEllipsisCount(last) > 0) l.getLineStart(last) + l.getEllipsisStart(last) + 1 else l.getLineVisibleEnd(last)
            (0 until end).filter { !l.text[it].isWhitespace() }
        }

        /** Row [r] of its letters on [main]'s picture. */
        fun row(r: Int) = Rect(0, if (r == 0) 0 else (main.inY + l.getLineTop(r)).roundToInt(), main.b.width, if (r == rows - 1) main.b.height else (main.inY + l.getLineBottom(r)).roundToInt())
        fun rightToLeft(r: Int) = l.getParagraphDirection(r) == Layout.DIR_RIGHT_TO_LEFT

        /** The row being filled with [share] of the letters sung, and the middle of the fill's edge there, px on [main]'s picture. The edge is wholly before a row as it starts on it and wholly past it at its end. */
        fun edge(share: Float): Pair<Int, Int> {
            val at = share * all
            val i = min(at.toInt(), letters.size - 1)
            if (i < 0) return 0 to 0
            val ch = letters[i]
            val r = l.getLineForOffset(ch)
            val back = rightToLeft(r)
            val left = l.getLineLeft(r)
            val right = l.getLineRight(r)
            val a = l.getPrimaryHorizontal(ch)
            val b = if (ch + 1 < l.getLineVisibleEnd(r)) l.getPrimaryHorizontal(ch + 1) else if (back) left else right
            val x = a + (b - a) * (at - i).coerceIn(0f, 1f)
            val k = if (right > left) ((x - left) / (right - left)).coerceIn(0f, 1f) else 1f
            return r to (main.inX + x + EDGE * (k - 0.5f)).roundToInt()
        }
    }

    /** What a frame is made of, in whole steps: two of them the [same] look the same. [strong]: a line's sung letters and what is under them; [low]: the rest. */
    class Frame(val low: Int, val strong: IntArray, val row: IntArray, val x: IntArray, val glow: Float) {
        val still get() = low == 255 && glow == 0f
        fun same(o: Frame) = low == o.low && glow == o.glow && (still || strong.contentEquals(o.strong) && row.contentEquals(o.row) && x.contentEquals(o.x))
    }

    /** Frame [i] of [frames]. */
    fun frame(i: Int): Frame = look(if (i >= frames - 1) times.length else i / FPS)

    /** The one [s] seconds into it: a clip's pictures come at times of their own. */
    fun at(s: Float): Frame = look(min(s, times.length))

    private fun look(t: Float): Frame {
        val low = times.low(t)
        val n = lines.size
        val edges = List(n) { lines[it].edge(times.sung(it, t)) }
        return Frame((low * 255).roundToInt(), IntArray(n) { ((low + (1f - low) * times.on(it, t)) * 255).roundToInt() },
            IntArray(n) { edges[it].first }, IntArray(n) { edges[it].second }, if (parts.at != null) glow(t) else 0f)
    }

    /** The time of the glass card's lights: they go out and come back, so that the last frame meets the first. */
    private fun glow(t: Float): Float {
        val span = times.whole - times.head
        val u = (t - times.head) / span
        return if (u <= 0f || u >= 1f) 0f else LIGHTS * span / (2f * PI.toFloat()) * (1f - cos(2f * PI.toFloat() * u))
    }

    private val pictures get() = listOfNotNull(still, parts.under, parts.over) + lines.flatMap { l -> listOf(l.main.b) + l.under.map { it.b } }
    /** What the picker draws in the place of each; none: the file's own, got ready for it here. */
    private val copies: Map<Bitmap, Bitmap> = if (seen == null) emptyMap() else pictures.associateWith { ShareCard.shown(it, ceil(it.width * seen.toFloat() / ShareCard.W).toInt()) }

    init { if (seen == null) pictures.forEach { it.prepareToDraw() } }

    /**
     * Draws frames, one after another; one of these for each thread that does. [coarse]: for the picker, where a picture is a quarter
     * as wide as its file: the lights, which have no edges, are drawn half as fine (on the PC they are drawn on the window's own thread),
     * and the rest of the [copies] if there are any.
     */
    inner class Brush(private val coarse: Boolean = false) {
        private val fine = if (coarse) ShareCard.COARSE else ShareCard.SMALL
        private val p = Paint(Paint.FILTER_BITMAP_FLAG)
        private val cut = Paint().apply { blendMode = BlendMode.DST_IN }
        private var small: Bitmap? = null
        private val src = Rect()
        private val dst = Rect()

        /** [f] onto [c]; over a clip, onto an empty one: its open place stays open. */
        fun draw(c: Canvas, f: Frame) {
            p.alpha = 255
            if (f.still) { put(c, still); return }
            put(c, parts.under)
            // (the phone's screen draws the lights at their full size by itself)
            parts.at?.let { at -> ShareCard.face(c, at, art, f.glow.toDouble(), if (c.isHardwareAccelerated) null else small ?: ShareCard.small(at, fine).also { small = it }, fine) }
            parts.over?.let { put(c, it) }
            parts.hole?.let { ShareCard.cut(c, it) }
            for ((i, l) in lines.withIndex()) {
                val strong = f.strong[i]
                for (u in l.under) { p.alpha = strong; put(c, u.b, u.x, u.y) }
                if (strong == f.low) { p.alpha = strong; put(c, l.main.b, l.main.x, l.main.y); continue }
                val n = f.row[i]
                band(c, l, 0, l.row(n).top, strong)
                band(c, l, l.row(n).bottom, l.main.b.height, f.low)
                val at = l.row(n).apply { offset(l.main.x, l.main.y) }
                val layer = c.saveLayer(at.left.toFloat(), at.top.toFloat(), at.right.toFloat(), at.bottom.toFloat(), null)
                band(c, l, l.row(n).top, l.row(n).bottom, 255)
                val x = l.main.x + f.x[i].toFloat()
                val back = l.rightToLeft(n)
                cut.shader = LinearGradient(x - EDGE / 2f, 0f, x + EDGE / 2f, 0f, (if (back) f.low else strong) shl 24, (if (back) strong else f.low) shl 24, Shader.TileMode.CLAMP)
                c.drawRect(at, cut)
                c.restoreToCount(layer)
            }
        }

        /** The picture [b] at [x], [y], or its copy in the same place. */
        private fun put(c: Canvas, b: Bitmap, x: Int = 0, y: Int = 0) {
            val s = if (coarse) copies[b] else null
            if (s == null) { c.drawBitmap(b, x.toFloat(), y.toFloat(), p); return }
            dst.set(x, y, x + b.width, y + b.height)
            c.drawBitmap(s, null, dst, p)
        }

        /** [l]'s letters between [top] and [bottom] of their picture. */
        private fun band(c: Canvas, l: Line, top: Int, bottom: Int, alpha: Int) {
            if (bottom <= top) return
            src.set(0, top, l.main.b.width, bottom)
            dst.set(src); dst.offset(l.main.x, l.main.y)
            p.alpha = alpha
            if (!coarse || copies.isEmpty()) { c.drawBitmap(l.main.b, src, dst, p); return }
            // (a copy's rows do not end between two of its pixels: it is cut where it is drawn)
            c.save()
            c.clipRect(dst.left.toFloat(), dst.top.toFloat(), dst.right.toFloat(), dst.bottom.toFloat())
            put(c, l.main.b, l.main.x, l.main.y)
            c.restore()
        }
    }

    companion object {
        const val FPS = 30f
        /** The fill's soft edge, px (the lyrics page's caption: 14dp). */
        private const val EDGE = 37
        /** The lights at their fastest, against the player's. */
        private const val LIGHTS = 1.6f
    }
}
