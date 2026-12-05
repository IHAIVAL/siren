package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The player's stage: the album background (blur, glows, tint; old drawImmersiveBack0) over the pane, the cover's
 * mirrors as one 3×3 sheet per track ([MirrorCanvas], built with the cover) shown through the pane as a window, the
 * cover itself on top, crisp. b27 (user "전체화면 위아래 블러", "가로미러"): the old per-size strips left hard edges at
 * the top of the full window and at the cover's right and foot on its side; the sheet has none and only moves.
 *
 * The background is made off the UI thread once per cover and size; [changed] runs (main thread) when it is ready.
 */
class Stage(private val changed: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val bgFx = MusicBackgroundRenderer()

    /** What is kept for one cover. */
    private class Kept {
        var bg: Bitmap? = null
        var bgKey = ""
        var fx: BackgroundState? = null
        var fxKey = ""
        var fxAsk = ""
    }

    private val kept = object : LinkedHashMap<Bitmap, Kept>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Bitmap, Kept>?) = size > 4
    }
    private val pending = HashSet<String>()

    private fun of(cover: Bitmap) = kept.getOrPut(cover) { Kept() }

    // ---- inputs of one draw ----
    private val rect = RectF()
    private val art = RectF()
    private var density = 1f
    private var statusInset = 0f
    private var phone = false

    /**
     * Draws the stage for [cover] in [pane] (px, the player's rect) with the cover at [cover]Rect. [phone]: the phone's
     * one-column player (the mirror melts over its whole length). [k]: the whole stage's strength; [mirrorK]: the mirrors'.
     */
    fun draw(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet?, pane: RectF, coverRect: RectF, density: Float, statusInset: Float, phone: Boolean,
             k: Float = 1f, mirrorK: Float = 1f, dark: Boolean = true, pour: Float = 0f, pourAt: RectF? = null, wash: Float = 0f) {
        rect.set(pane); art.set(coverRect)
        this.pour = pour; pourArt.set(pourAt ?: coverRect)
        this.density = density; this.statusInset = statusInset; this.phone = phone
        val clip = c.save()
        c.clipRect(rect)
        try {
            back(c, cover, k, dark)
            val a = k * mirrorK
            if (a > 0.004f && sheet != null) {
                if (a < 0.999f) { val fl = c.saveLayerAlpha(rect, (255f * a).roundToInt()); mirrors(c, cover, sheet); c.restoreToCount(fl) }
                else mirrors(c, cover, sheet)
            }
            drawCover(c, cover, art, 1f)
            sheetWash(c, cover, k * wash)
        } finally { c.restoreToCount(clip) }
    }

    // ---- the phone's queue / info sheet up: the stage washed over (old drawSheetWash) ----
    private var softBmp: Bitmap? = null
    private var softFor: Bitmap? = null
    private val washPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val washM = Matrix()
    private val veil = Paint()

    /** The cover 96px wide, box-blurred (radius 8), over the whole pane at 0.85 × [k], then black at 0.28 × [k]. */
    private fun sheetWash(c: Canvas, src: Bitmap, k: Float) {
        if (k <= 0.001f || src.isRecycled) return
        if (softFor !== src || softBmp == null) {
            val small = Blur.downscale(src, Rect(0, 0, src.width, src.height), SOFT_W)
            val w = small.width; val h = small.height
            val px = IntArray(w * h)
            small.getPixels(px, 0, w, 0, 0, w, h)
            Blur.box3(px, w, h, SOFT_R)
            Blur.dither(px, w)
            softBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
            softFor = src
        }
        val b = softBmp!!
        val w = rect.width(); val h = rect.height()
        if (w > 0f && h > 0f) {
            val sc = max(w / b.width, h / b.height)
            washM.setScale(sc, sc)
            washM.postTranslate(rect.centerX() - b.width * sc / 2f, rect.centerY() - b.height * sc / 2f)
            washPaint.alpha = (255f * 0.85f * k).roundToInt().coerceIn(0, 255)
            c.drawBitmap(b, washM, washPaint)
        }
        veil.color = ((0.28f * k * 255f).roundToInt().coerceIn(0, 255) shl 24)
        c.drawRect(rect, veil)
    }

    /** The background only (old drawImmersiveBack), for the page behind a pane that has no cover of its own. */
    fun drawBack(c: Canvas, cover: Bitmap, pane: RectF, density: Float, k: Float = 1f, dark: Boolean = true) {
        rect.set(pane); this.density = density; this.pour = 0f
        val clip = c.save()
        c.clipRect(rect)
        try { back(c, cover, k, dark) } finally { c.restoreToCount(clip) }
    }

    // ---- background (drawImmersiveBack0) ----
    private val imm = Paint(Paint.FILTER_BITMAP_FLAG)
    private val immM = Matrix()
    private val scrim = Paint()

    private fun back(c: Canvas, cover: Bitmap, k: Float, dark: Boolean) {
        val s = fxState(cover, dark)
        if (s == null) {
            immBg(c, cover, k)
            poured(c, cover, k * pour)
            immDark(c, k)
        } else {
            bgFx.drawLayers(c, rect, s, k)
            poured(c, cover, k * pour)
            bgFx.drawTint(c, rect, null, s, 1f, k)
        }
    }

    // ---- the poured cover page (old pourCover / drawPouredCover): the phone's lyrics and queue background ----
    private var pour = 0f
    private val pourArt = RectF()
    private var pouredBmp: Bitmap? = null
    private var pouredFor: Bitmap? = null
    private var pouredKey = 0
    private val pouredPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    /**
     * The phone's cover page (the cover at its resting place [pourArt] and its mirror under it) as a small blurred copy
     * (96px across, blur width / 22) over the whole pane at [k] × 0.9, under the darkening: the lyrics keep the cover
     * seen behind them (old drawPouredCover, user 12-02).
     */
    private fun poured(c: Canvas, src: Bitmap, k: Float) {
        if (k <= 0.01f || src.isRecycled || pourArt.width() < 2f || rect.width() < 2f || rect.height() < 2f) return
        val key = intArrayOf(System.identityHashCode(src), pourArt.left.roundToInt(), pourArt.top.roundToInt(), pourArt.width().roundToInt(),
            pourArt.height().roundToInt(), rect.width().roundToInt(), rect.height().roundToInt()).contentHashCode()
        if (pouredBmp == null || pouredFor !== src || pouredKey != key) {
            val sc = POURED_W / rect.width()
            val pw = POURED_W
            val ph = max(2, (rect.height() * sc).roundToInt())
            val b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            val bc = Canvas(b)
            val p = Paint(Paint.FILTER_BITMAP_FLAG)
            val d = RectF((pourArt.left - rect.left) * sc, (pourArt.top - rect.top) * sc, (pourArt.right - rect.left) * sc, (pourArt.bottom - rect.top) * sc)
            bc.drawBitmap(src, null, d, p)
            bc.save(); bc.scale(1f, -1f, 0f, d.bottom); bc.drawBitmap(src, null, d, p); bc.restore()
            val fade = Paint()
            fade.shader = android.graphics.LinearGradient(0f, d.bottom, 0f, d.bottom + d.height(), 0x00000000, 0xFF000000.toInt(), android.graphics.Shader.TileMode.CLAMP)
            fade.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
            bc.drawRect(0f, d.bottom, pw.toFloat(), ph.toFloat(), fade)
            val px = IntArray(pw * ph)
            b.getPixels(px, 0, pw, 0, 0, pw, ph)
            Blur.box3(px, pw, ph, max(1, (pw / POURED_BLUR_DIV).roundToInt()))
            b.setPixels(px, 0, pw, 0, 0, pw, ph)
            pouredBmp = b; pouredFor = src; pouredKey = key
        }
        pouredPaint.alpha = (255f * (k * POURED_A).coerceIn(0f, 1f)).roundToInt()
        c.drawBitmap(pouredBmp!!, null, rect, pouredPaint)
    }

    private fun fxState(cover: Bitmap, dark: Boolean): BackgroundState? {
        val m = of(cover)
        val w = rect.width().roundToInt(); val h = rect.height().roundToInt()
        if (w < 2 || h < 2) return m.fx
        val key = "${w}x$h${if (dark) "d" else "l"}"
        if (m.fx != null && m.fxKey == key) return m.fx
        if (m.fxAsk == key) return m.fx
        m.fxAsk = key
        MusicBackgroundEffect.inline = inline
        var now = true
        MusicBackgroundEffect.request(null, cover, w, h, density, dark, { s ->
            val mm = kept[cover] ?: return@request
            if (s == null || mm.fxAsk != key) return@request
            mm.fx = s; mm.fxKey = key
            if (!now) changed()
        }, { kept.containsKey(cover) })
        now = false
        return m.fx
    }

    private fun immBg(c: Canvas, cover: Bitmap, a: Float) {
        if (a <= 0.004f) return
        val m = of(cover)
        val W = max(1f, rect.width()); val H = max(1f, rect.height())
        val key = "${(max(W, H) / 128f).roundToInt()}"
        if (m.bg == null || m.bgKey != key) { m.bg = Mirror.background(cover, W, H, density); m.bgKey = key }
        val bg = m.bg ?: return
        val s = max(W / bg.width, H / bg.height)
        immM.setScale(s, s)
        immM.postTranslate(rect.left + (W - bg.width * s) / 2f, rect.top + (H - bg.height * s) / 2f)
        imm.alpha = (255 * Ui.clamp(a, 0f, 1f)).toInt()
        c.drawBitmap(bg, immM, imm)
    }

    private fun immDark(c: Canvas, k: Float) {
        scrim.shader = LinearGradient(0f, rect.top, 0f, rect.bottom,
            intArrayOf(Ui.alpha(BLACK, Mirror.IMM_DARK_TOP), Ui.alpha(BLACK, Mirror.IMM_DARK_MID), Ui.alpha(BLACK, Mirror.IMM_DARK_BOTTOM)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        scrim.alpha = (255 * Ui.clamp(k, 0f, 1f)).toInt()
        c.drawRect(rect, scrim)
        scrim.shader = null
    }

    // ---- the cover ----
    private val coverP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val coverM = Matrix()

    fun drawCover(c: Canvas, cover: Bitmap, r: RectF, a: Float) {
        if (r.width() < 1f || r.height() < 1f) return
        val s = max(r.width() / cover.width, r.height() / cover.height)
        coverM.setScale(s, s)
        coverM.postTranslate(r.left + (r.width() - cover.width * s) / 2f, r.top + (r.height() - cover.height * s) / 2f)
        coverP.alpha = (255 * Ui.clamp(a, 0f, 1f)).roundToInt()
        val sv = c.save()
        c.clipRect(r)
        c.drawBitmap(cover, coverM, coverP)
        c.restoreToCount(sv)
    }

    // ---- the mirrors: one 3×3 sheet per track (look/MirrorCanvas), the window this layout shows ----
    private val bandP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val bandM = Matrix()
    private val maskP = Paint().apply { blendMode = BlendMode.DST_IN }

    /**
     * The sheet laid so its cover cell is the cover, clipped to the pane; just outside each edge a thin band of the
     * full-size cover turned over, fading into the sheet, so the mirror starts as crisp as the cover ends. Where the pane
     * has room beside the cover (24dp or more), the inner half of that room is mirror and the outer half melts into the
     * album background (user 12-03 20:31).
     */
    private fun mirrors(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet) {
        val ly = c.saveLayer(rect, null)
        MirrorCanvas.draw(c, sheet, art, 1f)
        val band = BAND * min(art.width(), art.height())
        if (band >= 1f) {
            edgeBand(c, cover, band, 0); edgeBand(c, cover, band, 1); edgeBand(c, cover, band, 2); edgeBand(c, cover, band, 3)
        }
        val minGap = Mirror.SIDE_MIN_GAP_DP * density
        val gl = art.left - rect.left; val gr = rect.right - art.right
        if (gl >= minGap) sideMelt(c, rect.left, art.left)
        if (gr >= minGap) sideMelt(c, rect.right, art.right)
        c.restoreToCount(ly)
    }

    /** Edge [e] (0 top, 1 bottom, 2 left, 3 right): the cover turned over toward it, [w] px deep, fading out. */
    private fun edgeBand(c: Canvas, cover: Bitmap, w: Float, e: Int) {
        val l: Float; val t: Float; val r: Float; val b: Float
        when (e) {
            0 -> { l = art.left; r = art.right; b = art.top; t = b - w }
            1 -> { l = art.left; r = art.right; t = art.bottom; b = t + w }
            2 -> { t = art.top; b = art.bottom; r = art.left; l = r - w }
            else -> { t = art.top; b = art.bottom; l = art.right; r = l + w }
        }
        if (!RectF.intersects(rect, RectF(l, t, r, b))) return
        val ly = c.saveLayer(l, t, r, b, null)
        val sc = max(art.width() / cover.width, art.height() / cover.height)
        bandM.setScale(sc, sc)
        bandM.postTranslate(art.left + (art.width() - cover.width * sc) / 2f, art.top + (art.height() - cover.height * sc) / 2f)
        val sv = c.save()
        c.clipRect(l, t, r, b)
        when (e) {
            0 -> c.scale(1f, -1f, 0f, art.top)
            1 -> c.scale(1f, -1f, 0f, art.bottom)
            2 -> c.scale(-1f, 1f, art.left, 0f)
            else -> c.scale(-1f, 1f, art.right, 0f)
        }
        c.drawBitmap(cover, bandM, bandP)
        c.restoreToCount(sv)
        maskP.shader = when (e) {
            0 -> LinearGradient(0f, b, 0f, t, BLACK, 0, Shader.TileMode.CLAMP)
            1 -> LinearGradient(0f, t, 0f, b, BLACK, 0, Shader.TileMode.CLAMP)
            2 -> LinearGradient(r, 0f, l, 0f, BLACK, 0, Shader.TileMode.CLAMP)
            else -> LinearGradient(l, 0f, r, 0f, BLACK, 0, Shader.TileMode.CLAMP)
        }
        c.drawRect(l, t, r, b, maskP)
        maskP.shader = null
        c.restoreToCount(ly)
    }

    /** The room between the pane's edge [outer] and the cover's [inner]: whole up to its middle, then melting out. */
    private fun sideMelt(c: Canvas, outer: Float, inner: Float) {
        val n = 9
        val cols = IntArray(n + 1); val at = FloatArray(n + 1)
        cols[0] = BLACK; at[0] = 0f
        for (i in 1..n) {
            val t = i / n.toFloat()
            at[i] = 0.5f + 0.5f * t
            cols[i] = Ui.alpha(BLACK, 1f - t * t * (3f - 2f * t))
        }
        maskP.shader = LinearGradient(inner, 0f, outer, 0f, cols, at, Shader.TileMode.CLAMP)
        c.drawRect(min(outer, inner), rect.top, max(outer, inner), rect.bottom, maskP)
        maskP.shader = null
    }

    companion object {
        private const val BLACK = 0xFF000000.toInt()
        /** Old pourCover: the cover is shrunk to this width, blurred by width / div, laid at this alpha. */
        private const val POURED_W = 96
        private const val POURED_BLUR_DIV = 22f
        private const val POURED_A = 0.9f
        /** Old soft(): the sheet's wash is the cover this wide, blurred by this radius. */
        private const val SOFT_W = 96
        private const val SOFT_R = 8
        /** The crisp band of the full-size cover turned over at each edge, in covers. */
        const val BAND = 0.06f
        /** Build at once on the drawing thread (the unit tests look at a frame right after asking). */
        @JvmField var inline = false
        private val WORK = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-mirror").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    }
}
