package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The poured cover pages ([Stage], the lyrics' and the queue's ground on one column), one for a cover at a place on its
 * pane, whichever stage draws it. The player has four of those (the cover's layer, the ground under it, the plateau's own,
 * the look behind the status bar) and the cover's is a new one with each opening, and each blurred the same page again, on
 * the main thread as the movement began (docs/CIDER_MOTION_PLAN.md §7 step 3, frame record of 3.13.0: 13 in 45 s).
 *
 * The player asks for the places it can come to rest in while nothing moves ([ahead]). On the way from one to the other
 * the pages of both ends are laid at the cover's place ([Stage]'s pouredBetween), none is blurred for a place between.
 * A drawing that finds no page blurs none either: it has one made here ([ask]), and is drawn again when it is there.
 */
object Poured {
    /** Old pourCover: the pane is shrunk to this width, blurred by width / div. */
    private const val W = 96
    private const val BLUR_DIV = 22f
    /** The same place: within this much of a dot of the small page (2.5 px of a 폴드 울트라's cover screen), blurred over nine. */
    private const val SAME = 0.25f
    /** Pages kept, 80 KB each on a tall screen: the song before, this one and the next two, at both ends of the split's way. */
    private const val MOST = 12

    /** A cover's page: [at] the cover's left, top, right and bottom and the pane's height, in dots of the page. */
    class Page internal constructor(cover: Bitmap, internal val at: FloatArray, internal val bmp: Bitmap) {
        private val cover = WeakReference(cover)
        internal val shader by lazy(LazyThreadSafetyMode.NONE) { BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        internal fun of(c: Bitmap) = cover.get() === c
        internal val gone: Boolean get() = cover.get()?.isRecycled != false
        internal fun shows(c: Bitmap, place: FloatArray) = of(c) && at.indices.all { abs(at[it] - place[it]) <= SAME }
        internal fun far(place: FloatArray): Float { var d = 0f; for (i in at.indices) d += abs(at[i] - place[i]); return d }
    }

    /** The last used last. */
    private val pages = ArrayList<Page>()
    /** A page asked for and not there yet; [then]: who is told. */
    private class Job(val cover: Bitmap, val place: FloatArray) {
        var begun = false
        val then = ArrayList<(Page?) -> Unit>(1)
        fun makes(c: Bitmap, at: FloatArray) = cover === c && place.indices.all { abs(place[it] - at[it]) <= SAME }
    }
    /** What is asked for, in the order it is made in (held with [pages]). */
    private val jobs = ArrayList<Job>()
    /** Also [Softs]'. */
    internal val WORK = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-poured").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }

    /** [cover]'s place on [pane] as a page has it, into [out] (5). Px or dp, both alike. */
    internal fun place(pane: RectF, cover: RectF, out: FloatArray) {
        val sc = W / pane.width()
        out[0] = (cover.left - pane.left) * sc; out[1] = (cover.top - pane.top) * sc
        out[2] = (cover.right - pane.left) * sc; out[3] = (cover.bottom - pane.top) * sc
        out[4] = pane.height() * sc
    }

    internal fun find(cover: Bitmap, place: FloatArray): Page? = synchronized(pages) {
        val i = pages.indexOfFirst { it.shows(cover, place) }
        if (i < 0) null else pages.removeAt(i).also { pages.add(it) }
    }

    /** The two pages of [cover] nearest to [place], the nearer first: the ends it is on its way between. */
    internal fun near(cover: Bitmap, place: FloatArray): Pair<Page, Page?>? = synchronized(pages) {
        var a: Page? = null; var b: Page? = null
        for (p in pages) if (p.of(cover)) {
            val d = p.far(place)
            if (a == null || d < a!!.far(place)) { b = a; a = p } else if (b == null || d < b!!.far(place)) b = p
        }
        a?.let { it to b }
    }

    /**
     * Has the page of [cover] at its place on a pane made on a thread of its own, unless it is there (any thread). [next]:
     * a song's that is not shown yet, which waits while anything moves ([Moving]).
     */
    fun ahead(cover: Bitmap, pane: RectF, at: RectF, next: Boolean = false) {
        if (pane.width() < 2f || pane.height() < 2f || at.width() < 2f) return
        val place = FloatArray(5).also { place(pane, at, it) }
        if (find(cover, place) != null) return
        if (next) Moving.atRest { ask(cover, place) } else ask(cover, place)
    }

    /**
     * Has the page of [cover] at [place] made on the thread of its own; one asked for already is not made twice. [then]: a
     * drawing waits for it, so it comes before those made ahead; told on that thread, with null where none could be made.
     */
    internal fun ask(cover: Bitmap, place: FloatArray, then: ((Page?) -> Unit)? = null) {
        synchronized(pages) {
            val same = jobs.firstOrNull { it.makes(cover, place) }
            val job = same ?: Job(cover, place.copyOf())
            if (then != null) job.then += then
            if (same == null || then != null && !job.begun) { jobs.remove(job); jobs.add(if (then != null) 0 else jobs.size, job) }
            if (same != null) return
        }
        WORK.execute { work() }
    }

    private fun work() {
        val job = synchronized(pages) { jobs.firstOrNull { !it.begun }?.also { it.begun = true } } ?: return
        val page = try { find(job.cover, job.place) ?: if (job.cover.isRecycled) null else make(job.cover, job.place) } catch (_: Throwable) { null }
        val then = synchronized(pages) { jobs.remove(job); job.then.toList() }
        for (t in then) t(page)
    }

    /**
     * Old drawPouredCover: the cover at its resting place and its mirror under it, fading over the cover's height, blurred.
     * Not [keep]: for one drawing only (a [Stage] that is still), neither kept nor counted.
     */
    internal fun make(src: Bitmap, place: FloatArray, keep: Boolean = true): Page {
        val ph = max(2, place[4].roundToInt())
        val b = Bitmap.createBitmap(W, ph, Bitmap.Config.ARGB_8888)
        val bc = Canvas(b)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        val d = RectF(place[0], place[1], place[2], place[3])
        bc.drawBitmap(src, null, d, p)
        bc.save(); bc.scale(1f, -1f, 0f, d.bottom); bc.drawBitmap(src, null, d, p); bc.restore()
        val fade = Paint()
        fade.shader = LinearGradient(0f, d.bottom, 0f, d.bottom + d.height(), 0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
        fade.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        bc.drawRect(0f, d.bottom, W.toFloat(), ph.toFloat(), fade)
        val px = IntArray(W * ph)
        b.getPixels(px, 0, W, 0, 0, W, ph)
        Blur.box3(px, W, ph, max(1, (W / BLUR_DIV).roundToInt()))
        Blur.dither(px, W)
        b.setPixels(px, 0, W, 0, 0, W, ph)
        if (!keep) return Page(src, place.copyOf(), b)
        Stage.pouredMade.incrementAndGet()
        return Page(src, place.copyOf(), b).also { page ->
            synchronized(pages) {
                pages.removeAll { it.gone }
                pages.add(page)
                while (pages.size > MOST) pages.removeAt(0)
            }
        }
    }

    /** Forgets every page (tests). */
    internal fun clear() = synchronized(pages) { pages.clear() }
}
