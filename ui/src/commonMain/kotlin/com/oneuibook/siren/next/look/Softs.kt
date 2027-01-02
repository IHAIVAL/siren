package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.os.Looper
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The small blurred pictures of a cover that a [Stage] draws besides the poured page ([Poured]), one of each kind for a cover
 * whichever stage draws it: the album side's [BED], what runs out over the mirror round it ([SPILL]), and the ground that
 * stands until the album background is there ([ground]). None is made in a drawing (docs/FULL_SPEC_PLAN.md 3.3): what is
 * likely to be drawn is asked for [ahead]; what a drawing misses it asks for, and is drawn again when it is there.
 */
internal object Softs {
    const val BED = "bed"
    const val SPILL = "spill"
    private const val GROUND = "ground "

    /** Kept, up to 95 KB each and about 200 KB for a cover: the shown one, its clip's or wide picture's, and the next ones'. */
    private const val MOST = 24
    /** Old soft(): the cover this wide, blurred by this radius. */
    private const val BED_W = 96
    private const val BED_R = 8
    /** How far the bed runs out past its edges, of its side. */
    const val RUNS_OUT = 0.3f

    /** Made since the frame report last read it; and those of them on the main thread, in a drawing (the mistake): each kind's. */
    @JvmField val made = AtomicInteger()
    @JvmField val bedHere = AtomicInteger()
    @JvmField val spillHere = AtomicInteger()
    @JvmField val groundHere = AtomicInteger()
    val here: Int get() = bedHere.get() + spillHere.get() + groundHere.get()
    fun reset() { made.set(0); bedHere.set(0); spillHere.set(0); groundHere.set(0) }

    private class Kept(src: Bitmap, val kind: String, val bmp: Bitmap) {
        private val src = WeakReference(src)
        fun of(s: Bitmap) = src.get() === s
        val gone: Boolean get() = src.get()?.isRecycled != false
    }
    /** The last used last. */
    private val kept = ArrayList<Kept>()
    /** Who waits for what is asked for and not there yet (held with [kept]). */
    private val asked = HashMap<Pair<Bitmap, String>, ArrayList<(Bitmap?) -> Unit>>()

    /** The kind of a cover's ground for a pane [w] x [h] px: it is blurred by the pane's size. */
    fun ground(w: Float, h: Float, density: Float): String = "$GROUND${(max(w, h) / 128f).roundToInt()} $density"

    fun find(src: Bitmap, kind: String): Bitmap? = synchronized(kept) {
        val i = kept.indexOfLast { it.kind == kind && it.of(src) }
        if (i < 0) null else kept.removeAt(i).also { kept.add(it) }.bmp
    }

    /** [src]'s ground for any pane, the last used first. */
    fun anyGround(src: Bitmap): Bitmap? = synchronized(kept) { kept.lastOrNull { it.kind.startsWith(GROUND) && it.of(src) }?.bmp }

    /** Has them made on [Poured]'s thread, unless they are there (any thread). [next]: as [Poured.ahead]'s. */
    fun ahead(src: Bitmap, vararg kinds: String, next: Boolean = false) {
        for (k in kinds) if (find(src, k) == null) { if (next) Moving.atRest { ask(src, k) } else ask(src, k) }
    }

    /** One asked for already is not made twice. [then] is told on that thread, with null where it could not be made. */
    fun ask(src: Bitmap, kind: String, then: ((Bitmap?) -> Unit)? = null) {
        val key = src to kind
        synchronized(kept) {
            val waiting = asked[key]
            if (waiting != null) { if (then != null) waiting += then; return }
            asked[key] = ArrayList<(Bitmap?) -> Unit>(1).also { if (then != null) it += then }
        }
        Poured.WORK.execute {
            val b = try { find(src, kind) ?: if (src.isRecycled) null else make(src, kind) } catch (_: Throwable) { null }
            val then1 = synchronized(kept) { asked.remove(key) }.orEmpty()
            for (t in then1) t(b)
        }
    }

    /** Makes it on this thread; [keep]: for the next one who asks, too. */
    fun make(src: Bitmap, kind: String, keep: Boolean = true): Bitmap {
        val b = when (kind) {
            BED -> bed(src)
            SPILL -> spill(find(src, BED) ?: make(src, BED, keep))
            else -> kind.split(' ').let { (_, side, density) -> (side.toFloat() * 128f).let { Mirror.background(src, it, it, density.toFloat()) } }
        }
        made.incrementAndGet()
        if (Looper.myLooper() != null && Looper.myLooper() == Looper.getMainLooper()) (when (kind) { BED -> bedHere; SPILL -> spillHere; else -> groundHere }).incrementAndGet()
        if (keep) synchronized(kept) {
            kept.removeAll { it.gone || it.kind == kind && it.of(src) }
            kept.add(Kept(src, kind, b))
            while (kept.size > MOST) kept.removeAt(0)
        }
        return b
    }

    /** Old soft(): the cover 96px wide, box-blurred (radius 8). */
    private fun bed(src: Bitmap): Bitmap {
        val small = Blur.downscale(src, android.graphics.Rect(0, 0, src.width, src.height), BED_W)
        val w = small.width; val h = small.height
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        Blur.box3(px, w, h, BED_R)
        Blur.dither(px, w)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
    }

    /** The bed [b] going on past its edges, turned over at each, whole there and gone at [RUNS_OUT] of its side. */
    private fun spill(b: Bitmap): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        val ex = (w * RUNS_OUT).roundToInt(); val ey = (h * RUNS_OUT).roundToInt(); val ow = w + 2 * ex
        fun back(i: Int, n: Int) = if (i < 0) -1 - i else if (i >= n) 2 * n - 1 - i else i
        fun keep(i: Int, n: Int, e: Int): Float {
            val t = ((if (i < 0) -i else if (i >= n) i - n + 1 else 0) / e.toFloat()).coerceIn(0f, 1f)
            return 1f - t * t * (3f - 2f * t)
        }
        val out = IntArray(ow * (h + 2 * ey)) { o ->
            val x = o % ow - ex; val y = o / ow - ey
            ((255f * keep(x, w, ex) * keep(y, h, ey)).roundToInt() shl 24) or (px[back(y, h) * w + back(x, w)] and 0xFFFFFF)
        }
        return Bitmap.createBitmap(ow, h + 2 * ey, Bitmap.Config.ARGB_8888).apply { setPixels(out, 0, ow, 0, 0, ow, h + 2 * ey) }
    }

    /** Forgets every picture (tests). */
    internal fun clear() = synchronized(kept) { kept.clear() }
}
