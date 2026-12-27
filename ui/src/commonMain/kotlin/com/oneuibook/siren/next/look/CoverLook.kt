package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * What the player's cover is where it stands at rest (user's card 12-26 14:24 KST): itself with its mirror, a record that has it
 * as its label, or a print in a white frame. The small covers (the bottom bar's, the lyrics page's, the album side's) are always
 * the cover itself, and one becomes the other on the way ([much]).
 */
enum class CoverLook(val key: String) {
    FULL("full"), LP("lp"), FRAME("frame");

    companion object {
        /** One not known is the cover itself. */
        fun of(key: String?): CoverLook = entries.firstOrNull { it.key == key } ?: FULL

        /** The player comes up from the bottom bar's cover: by this share of its way the look is there. */
        private const val OPEN_BY = 0.35f

        /** The title goes up over the cover with the queue: white on a frame's paper nobody could read it, and by this share of its way there is none. */
        private const val RAISED_BY = 0.5f

        /**
         * How much of [look] there is (0: the cover itself, 1: the record or the frame) where the cover's mirror stands at [mirror]
         * and the player is [open]; [over]: how much of a moving cover or a video has the cover's place, which stands as it always
         * has; [raised]: how far the title is up over the cover.
         */
        fun much(look: CoverLook, mirror: Float, open: Float, over: Float, raised: Float): Float = if (look == FULL) 0f else
            (mirror * eased(open / OPEN_BY) * (1f - over) * (if (look == FRAME) 1f - eased(raised / RAISED_BY) else 1f)).coerceIn(0f, 1f)

        private fun eased(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    }
}

/** Where a record and a frame stand in the cover's place, in the unit that is given in: in its middle, under the status bar and over the lyrics' line. */
internal object CoverForm {
    /** A record's width: of the room's width, and at most of its height. */
    private const val DISC_W = 0.84f
    private const val DISC_H = 0.94f
    /** Its label's width, of its own. */
    const val LABEL = 0.385f
    /** The paper's width of the room's, its height of its width, and at most of the room's height. */
    private const val PAPER_W = 0.74f
    const val PAPER_TALL = 1.17f
    private const val PAPER_H = 0.92f
    /** The print on it: its side, and how far in it lies at the left, the top and the right, of the paper's width. */
    const val PRINT = 0.89f
    const val PRINT_IN = (1f - PRINT) / 2f

    fun top(top: Float, inset: Float): Float = max(top, inset)
    /** The place's foot at [bottom], less the share [foot] of its height from [top] that the lyrics' line has. */
    fun foot(top: Float, bottom: Float, foot: Float): Float = bottom - (bottom - top) * foot
    fun disc(w: Float, h: Float): Float = min(w * DISC_W, h * DISC_H)
    fun paper(w: Float, h: Float): Float = min(w * PAPER_W, h * PAPER_H / PAPER_TALL)
}

/** Draws the record and the frame, for one [Stage]; [ready]: a record asked for is there, draw again. */
internal class CoverShapes(private val ready: () -> Unit) {
    private val label = RecordLabelFace()
    private val halves = Halves()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val at = RectF()
    private val m = Matrix()

    /**
     * [cover] in [look] in the middle of the room [r] (px), at strength [a]. [turn]: how far the record's label is turned, degrees;
     * NaN: it is drawn over this, by itself. [full]: a record's width where it rests, px (it is made for that size), or 0: on its way,
     * take what there is.
     */
    fun draw(c: Canvas, look: CoverLook, cover: Bitmap, r: RectF, density: Float, a: Float, turn: Float, full: Float, shown: Float) {
        if (cover.isRecycled || a <= 0.004f) return
        val w = r.width(); val h = r.height()
        if (w < 1f || h < 1f) return
        val cx = r.centerX(); val cy = r.centerY()
        if (look == CoverLook.LP) record(c, cover, cx, cy, CoverForm.disc(w, h) / 2f, a, turn, full, shown)
        else if (look == CoverLook.FRAME) frame(c, cover, cx, cy, CoverForm.paper(w, h), density, a, shown)
    }

    private fun record(c: Canvas, cover: Bitmap, cx: Float, cy: Float, r: Float, a: Float, turn: Float, full: Float, shown: Float) {
        val s = SHADE
        m.setScale(r, r); m.postTranslate(cx, cy + r * DISC_DOWN)
        s.setLocalMatrix(m)
        fill.shader = s; fill.alpha = (255f * a).roundToInt()
        c.drawCircle(cx, cy + r * DISC_DOWN, r * SHADE_OUT, fill)
        fill.shader = null
        at.set(cx - r, cy - r, cx + r, cy + r)
        val disc = RecordDisc.of((if (full > 0f) full else 2f * r).roundToInt(), full > 0f, ready)
        if (disc != null) { paint.alpha = (255f * a).roundToInt(); c.drawBitmap(disc, null, at, paint) }
        else { fill.color = RecordDisc.BLACK; fill.alpha = (255f * a).roundToInt(); c.drawCircle(cx, cy, r, fill) }
        if (!turn.isNaN()) label.draw(c, cover, cx, cy, r * CoverForm.LABEL, turn, a, 2f * r * CoverForm.LABEL * shown)
    }

    private fun frame(c: Canvas, cover: Bitmap, cx: Float, cy: Float, w: Float, density: Float, a: Float, shown: Float) {
        val h = w * CoverForm.PAPER_TALL
        val l = cx - w / 2f; val t = cy - h / 2f
        val alpha = (255f * a).roundToInt()
        val o = w * PAPER_OUT; val down = w * PAPER_DOWN
        at.set(l - o, t - o + down, l + w + o, t + h + o + down)
        paint.alpha = alpha
        c.drawBitmap(paperShade, null, at, paint)
        val round = max(w * CORNER, 2f * density)
        fill.color = PAPER; fill.alpha = alpha
        c.drawRoundRect(l, t, l + w, t + h, round, round, fill)
        val i = w * CoverForm.PRINT_IN; val side = w * CoverForm.PRINT
        at.set(l + i, t + i, l + i + side, t + i + side)
        // (the whole cover, as the full one has it: one not square fills the print)
        val b = halves.near(cover, side * shown)
        val s = max(side / b.width, side / b.height)
        m.setScale(s, s)
        m.postTranslate(at.centerX() - b.width * s / 2f, at.centerY() - b.height * s / 2f)
        val sv = c.save()
        c.clipRect(at)
        c.drawBitmap(b, m, paint)
        c.restoreToCount(sv)
        line.strokeWidth = max(1f, w * 0.0015f)
        line.color = HAIR; line.alpha = (HAIR_A * a).roundToInt()
        c.drawRect(at, line)
    }

    companion object {
        private const val PAPER = 0xFFF8F6F1.toInt()
        private const val HAIR = 0xFF000000.toInt()
        private const val HAIR_A = 0.08f * 255f
        private const val CORNER = 0.013f

        // A shadow is what a blur of the shape leaves; both are worked out, a circle's as rings, a sheet's as its two sides' product.
        /** How soft the record's shadow is, how far down it lies and how far out it goes, of its radius. */
        private const val DISC_SOFT = 2f * 0.045f / 0.84f
        private const val DISC_DOWN = 2f * 0.03f / 0.84f
        private const val SHADE_OUT = 1f + 3f * DISC_SOFT
        private const val DISC_DARK = 0.75f
        /** … and the paper's, of its width. */
        private const val PAPER_SOFT = 0.04f / 0.74f
        private const val PAPER_DOWN = 0.03f / 0.74f
        private const val PAPER_OUT = 3f * PAPER_SOFT
        private const val PAPER_DARK = 0.60f

        /** How much is left, by a blur of [soft], [x] inside an edge. */
        private fun left(x: Float, soft: Float): Float = 1f / (1f + exp(-1.7f * x / soft))

        private val SHADE by lazy(LazyThreadSafetyMode.NONE) {
            val n = 24; val from = (1f - 3f * DISC_SOFT) / SHADE_OUT
            val at = FloatArray(n + 1) { from + (1f - from) * it / n }
            RadialGradient(0f, 0f, SHADE_OUT, IntArray(n + 1) { i -> if (i == n) 0 else Ui.alpha(HAIR, DISC_DARK * left(1f - at[i] * SHADE_OUT, DISC_SOFT)) }, at, Shader.TileMode.CLAMP)
        }

        /** The paper's shadow, small and drawn large: the same for every size. */
        private val paperShade: Bitmap by lazy(LazyThreadSafetyMode.NONE) {
            val w = 128; val px = (1f + 2f * PAPER_OUT) / w
            val h = ((CoverForm.PAPER_TALL + 2f * PAPER_OUT) / px).roundToInt()
            fun side(i: Int, long: Float): Float { val x = (i + 0.5f) * px - PAPER_OUT; return left(x, PAPER_SOFT) * left(long - x, PAPER_SOFT) }
            val across = FloatArray(w) { side(it, 1f) }; val down = FloatArray(h) { side(it, CoverForm.PAPER_TALL) }
            // (nothing at its own edge)
            val none = across[0]
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(IntArray(w * h) { ((255f * PAPER_DARK * max(0f, across[it % w] * down[it / w] - none) / (1f - none)).roundToInt()) shl 24 }, 0, w, 0, 0, w, h)
            }
        }
    }
}

/** The cover as a record's label: its middle in a circle with a dark edge, and the hole. */
internal class RecordLabelFace {
    private val halves = Halves()
    private val cover = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val m = Matrix()
    private var of: Bitmap? = null
    private var shader: BitmapShader? = null

    /** [src] in a circle of [r] px round [cx], [cy], turned by [turn] degrees, at strength [a]; it goes on the screen [px] wide. */
    fun draw(c: Canvas, src: Bitmap, cx: Float, cy: Float, r: Float, turn: Float, a: Float, px: Float) {
        if (src.isRecycled || r < 0.5f) return
        val b = halves.near(src, px)
        val s = shader?.takeIf { of === b } ?: BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { shader = it; of = b }
        val k = 2f * r / min(b.width, b.height)
        m.setScale(k, k)
        m.postTranslate(cx - b.width * k / 2f, cy - b.height * k / 2f)
        s.setLocalMatrix(m)
        cover.shader = s; cover.alpha = (255f * a).roundToInt()
        val sv = c.save()
        if (turn != 0f) c.rotate(turn, cx, cy)
        c.drawCircle(cx, cy, r, cover)
        line.color = EDGE; line.alpha = (EDGE_A * a).roundToInt(); line.strokeWidth = r * EDGE_W
        c.drawCircle(cx, cy, r * (1f - EDGE_W / 2f), line)
        fill.color = HOLE; fill.alpha = (255f * a).roundToInt()
        c.drawCircle(cx, cy, r * HOLE_R, fill)
        line.color = RIM; line.alpha = (255f * a).roundToInt(); line.strokeWidth = r * RIM_W
        c.drawCircle(cx, cy, r * HOLE_R, line)
        c.restoreToCount(sv)
    }

    private companion object {
        const val EDGE = 0xFF000000.toInt()
        const val EDGE_A = 120f
        const val EDGE_W = 0.012f
        const val HOLE = 0xFF101014.toInt()
        const val RIM = 0xFFD2D2DC.toInt()
        const val RIM_W = 0.007f
        /** The hole is 0.022 of the record. */
        const val HOLE_R = 0.022f / CoverForm.LABEL
    }
}

/**
 * The record without its label: grooves, the gaps between songs and the light that lies across them, which stays where it is as the
 * label turns. One picture, made once on a thread of its own for the size it rests in, at most [MAX] px; a few sizes are kept.
 * Asked from the drawing thread alone.
 */
internal object RecordDisc {
    const val MAX = 1024
    const val BLACK = 0xFF0D0D10.toInt()
    private const val KEEP = 3
    /** Made in the drawing itself (the tests look at a frame right after asking). */
    @JvmField var inline = false
    /** How many were made, for the tests. */
    @Volatile var count = 0
        private set

    private val made = ArrayList<Bitmap>(KEEP + 1)
    private val asked = HashMap<Int, ArrayList<() -> Unit>>()
    private val main by lazy(LazyThreadSafetyMode.NONE) { Handler(Looper.getMainLooper()) }
    private val work by lazy(LazyThreadSafetyMode.NONE) {
        Executors.newSingleThreadExecutor { r -> Thread(r, "siren-record").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    }

    /** One for a record [px] wide; until it is there the one nearest to it, or null. Asked for only where it [rests]. */
    fun of(px: Int, rests: Boolean, ready: () -> Unit): Bitmap? {
        val w = px.coerceIn(8, MAX)
        val i = made.indexOfFirst { abs(it.width - w) <= 1 }
        if (i >= 0) return made.removeAt(i).also { made += it }
        if (rests && inline) return picture(w).also(::keep)
        if (rests) {
            val who = asked[w]
            if (who != null) { if (ready !in who) who += ready }
            else {
                asked[w] = arrayListOf(ready)
                work.execute { val b = picture(w); main.post { keep(b); asked.remove(w)?.forEach { it() } } }
            }
        }
        return made.minByOrNull { max(it.width / w.toFloat(), w / it.width.toFloat()) }
    }

    private fun keep(b: Bitmap) { made += b; while (made.size > KEEP) made.removeAt(0) }

    private fun picture(w: Int): Bitmap {
        count++
        return Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels(w), 0, w, 0, 0, w, w)
            // (on its way it is drawn smaller than it was made)
            setHasMipMap(true)
        }
    }

    /** How far out the grooves go and where the gaps between songs lie, of the radius. */
    private const val IN = 0.40f
    private const val OUT = 0.985f
    private val GAPS = floatArrayOf(OUT, 0.70f, 0.56f)
    /** From one groove to the next, px. */
    private const val STEP = 2.2f
    private const val FINE = 8

    /** The record [w] px wide: what is told by the distance from its middle is worked out once along one line. */
    internal fun pixels(w: Int): IntArray {
        val r = w / 2f
        val n = (r * FINE).roundToInt() + 2 * FINE
        // (how light it is, 0..255, and how much of the light lies there, on every eighth of a pixel from the middle out)
        val fine = FloatArray(n) { BASE }; val glossy = FloatArray(n) { if (it > IN * r * FINE && it < OUT * r * FINE) 1f else 0f }
        fun ring(at: Float, wide: Float, light: Float) {
            for (i in max(0, ((at - wide) * FINE).roundToInt()) until min(n, (at * FINE).roundToInt())) fine[i] = light
        }
        var i = 0
        var at = OUT * r
        while (at > IN * r) { ring(at, 1f, GROOVES[i % 3]); at = OUT * r - STEP * ++i }
        for ((j, g) in GAPS.withIndex()) ring(g * r, if (j == 0) 2f else 1.5f, GAP)
        for (k in ((r - 1.5f) * FINE).roundToInt() until min(n, ((r - 0.5f) * FINE).roundToInt())) fine[k] += (255f - fine[k]) * EDGE
        val light = wide(fine); val gloss = wide(glossy)
        val out = IntArray(w * w)
        for (y in 0 until w) for (x in 0 until w) {
            val dx = x + 0.5f - r; val dy = y + 0.5f - r
            val d2 = dx * dx + dy * dy
            val d = sqrt(d2)
            val a = (r - d + 0.5f).coerceIn(0f, 1f)
            if (a <= 0f) continue
            val k = min(n - 1, (d * FINE).toInt())
            var v = light[k]; var b = v * BLUE
            if (gloss[k] > 0f) {
                // (cos 2(θ − 50° up), 1 along the one pair of lights and −1 along the other, square to it)
                val dot = dx * LIGHT_X + dy * LIGHT_Y
                val s = 255f * gloss[k] * sheen(2f * dot * dot / max(1e-3f, d2) - 1f)
                v += s; b += s
            }
            val g = min(255, v.roundToInt())
            out[y * w + x] = ((255f * a).roundToInt() shl 24) or (g shl 16) or (g shl 8) or min(255, b.roundToInt())
        }
        return out
    }

    /** Over a pixel's width, so that no groove breaks up into steps. */
    private fun wide(v: FloatArray): FloatArray {
        val out = FloatArray(v.size); var sum = 0f
        for (i in v.indices) {
            sum += v[i]; if (i >= FINE) sum -= v[i - FINE]
            out[max(0, i - FINE / 2)] = sum / min(i + 1, FINE)
        }
        for (i in v.size - FINE / 2 until v.size) out[i] = v[i]
        return out
    }

    /** The two pairs of lights: one broad from the upper right to the lower left, one faint and narrow across it. */
    private fun sheen(cos: Float): Float {
        val c2 = cos * cos; val c4 = c2 * c2; val c8 = c4 * c4
        return if (cos > 0f) 0.20f * c8 * c2 else 0.06f * c8 * c8 * c8
    }

    private const val BASE = 13f
    private const val BLUE = 16f / 13f
    private val GROOVES = floatArrayOf(27f, 9f, 18f)
    private const val GAP = 44f
    private const val EDGE = 0.12f
    // (50° up from the right)
    private const val LIGHT_X = 0.64278764f
    private const val LIGHT_Y = -0.76604444f
}
