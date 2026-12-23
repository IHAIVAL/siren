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
     * Draws the stage for [cover] in [pane] (px, the player's rect) with the cover at [cover]Rect. [phone]: a
     * one-column player, old fullBleed (the mirror under the cover melts over its whole length, [alongMelt]). [k]: the whole stage's strength; [mirrorK]: the mirrors'.
     */
    fun draw(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet?, pane: RectF, coverRect: RectF, density: Float, statusInset: Float, phone: Boolean,
             k: Float = 1f, mirrorK: Float = 1f, dark: Boolean = true, pour: Float = 0f, pourAt: RectF? = null, wash: Float = 0f,
             /** The cover's own strength (a Canvas clip over it takes its place, docs/CANVAS_PLAN.md 4.1). */
             coverK: Float = 1f,
             /** ≥ 0: the cover has left its place for the album side, and how far that shows round it ([leftBehind]). */
             left: Float = -1f) {
        val t0 = com.oneuibook.siren.next.ci.FrameStats.begin("stage")
        try { drawStage(c, cover, sheet, pane, coverRect, density, statusInset, phone, k, mirrorK, dark, pour, pourAt, wash, coverK, left) }
        finally { com.oneuibook.siren.next.ci.FrameStats.end("stage", t0) }
    }

    private fun drawStage(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet?, pane: RectF, coverRect: RectF, density: Float, statusInset: Float, phone: Boolean,
             k: Float, mirrorK: Float, dark: Boolean, pour: Float, pourAt: RectF?, wash: Float, coverK: Float, left: Float) {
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
            if (left >= 0f) leftBehind(c, cover, left) else if (coverK > 0.004f) drawCover(c, cover, art, coverK)
            sheetWash(c, cover, k * wash)
        } finally { c.restoreToCount(clip) }
    }

    // ---- the phone's queue / info sheet up: the stage washed over (old drawSheetWash) ----
    private var softBmp: Bitmap? = null
    private var softFor: Bitmap? = null
    private val washPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val washM = Matrix()
    private val veil = Paint()

    /** Old soft(): the cover 96px wide, box-blurred (radius 8). */
    private fun soft(src: Bitmap): Bitmap {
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
        return softBmp!!
    }

    // ---- what the album side lies on (old drawFlipBed / drawBedImage) ----
    private val bedPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
        // (old soft()'s artBgPaint filter: saturation 1.45, contrast 1.12, 6 % darker)
        val cm = android.graphics.ColorMatrix().apply { setSaturation(1.45f) }
        val k = 1.12f; val b = -0.06f * 255f
        cm.postConcat(android.graphics.ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, b, 0f, k, 0f, 0f, b, 0f, 0f, k, 0f, b, 0f, 0f, 0f, 1f, 0f)))
        colorFilter = android.graphics.ColorMatrixColorFilter(cm)
    }
    private val bedM = Matrix()
    private val softPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    /** 3.7.2: makes [drawBed]'s blur of [cover] ahead, while the long press counts, so its first frame has it. */
    fun warmBed(cover: Bitmap) { if (!cover.isRecycled) soft(cover) }

    /** The album side's ground: the cover's deep blur, darkened ([BED_DARK]), over [region] (px), the whole player. */
    fun drawBed(c: Canvas, cover: Bitmap, region: RectF) {
        if (cover.isRecycled || region.width() <= 0f || region.height() <= 0f) return
        val b = soft(cover)
        val k = max(region.width() / b.width, region.height() / b.height)
        bedM.setScale(k, k)
        bedM.postTranslate(region.centerX() - b.width * k / 2f, region.centerY() - b.height * k / 2f)
        val sc = c.save()
        c.clipRect(region)
        c.drawBitmap(b, bedM, bedPaint)
        c.drawColor(BED_DARK)
        c.restoreToCount(sc)
    }

    /** The cover 96px wide, box-blurred (radius 8), over the whole pane at 0.85 × [k], then black at 0.28 × [k]. */
    private fun sheetWash(c: Canvas, src: Bitmap, k: Float) {
        if (k <= 0.001f || src.isRecycled) return
        val b = soft(src)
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

    /**
     * The plateau's own ground (old drawPlateauLyricsBg): the album background as the player has it at the card's place
     * and, on one column ([phone], old fullBleed), the cover's mirror over it; never the cover itself. The card's glow
     * goes over this, so where the card reaches over the cover (와이드 폴드 unfolded upright, a tablet upright) the cover
     * does not show through it. Ally QA 12-06: Next's card showed the cover's columns down its whole face.
     */
    fun drawGround(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet?, pane: RectF, coverRect: RectF, density: Float, phone: Boolean,
                   mirrorK: Float = 1f, dark: Boolean = true, pour: Float = 0f, pourAt: RectF? = null) {
        rect.set(pane); art.set(coverRect)
        this.pour = pour; pourArt.set(pourAt ?: coverRect)
        this.density = density; this.phone = phone
        val clip = c.save()
        c.clipRect(rect)
        try {
            back(c, cover, 1f, dark)
            if (phone && sheet != null && mirrorK > 0.004f) {
                c.clipOutRect(art)
                if (mirrorK < 0.999f) { val fl = c.saveLayerAlpha(rect, (255f * mirrorK).roundToInt()); mirrors(c, cover, sheet); c.restoreToCount(fl) }
                else mirrors(c, cover, sheet)
            }
        } finally { c.restoreToCount(clip) }
    }

    /** The background only (old drawImmersiveBack), for the page behind a pane that has no cover of its own. */
    fun drawBack(c: Canvas, cover: Bitmap, pane: RectF, density: Float, k: Float = 1f, dark: Boolean = true,
                 /** The poured cover with it (b84 T1: under a cover layer that is fading, the same as that layer's). */
                 pour: Float = 0f, pourAt: RectF? = null) {
        rect.set(pane); this.density = density; this.pour = pour
        if (pourAt != null) pourArt.set(pourAt)
        val clip = c.save()
        c.clipRect(rect)
        try { back(c, cover, k, dark) } finally { c.restoreToCount(clip) }
    }

    /**
     * The cover's place with the cover gone to the album side (docs/COVER_TURN_PLAN.md 3-2): its own deep blur. The mirror
     * sheet has the cover in its middle, so a second one of it stood there; the stage's plain background there ended in
     * hard lines against the mirror. The mirror is sharp where it meets the cover, so as the cover leaves ([left] 0..1)
     * the blur also runs out over it, mirrored as it is and fading ([SPILL] of the cover's side): no line at the cover's foot.
     */
    private fun leftBehind(c: Canvas, cover: Bitmap, left: Float) {
        if (cover.isRecycled) return
        if (left > 0.004f) {
            val x = art.width() * SPILL; val y = art.height() * SPILL
            spillAt.set(art.left - x, art.top - y, art.right + x, art.bottom + y)
            softPaint.alpha = (255f * left.coerceAtMost(1f)).roundToInt()
            c.drawBitmap(spill(cover), null, spillAt, softPaint)
        }
        softPaint.alpha = 255
        c.drawBitmap(soft(cover), null, art, softPaint)
    }

    private var spillBmp: Bitmap? = null
    private var spillFor: Bitmap? = null
    private val spillAt = RectF()

    /** [soft] going on past its edges, turned over at each, whole there and gone at [SPILL] of its side. */
    private fun spill(cover: Bitmap): Bitmap {
        spillBmp?.let { if (spillFor === cover) return it }
        val b = soft(cover); val w = b.width; val h = b.height
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        val ex = (w * SPILL).roundToInt(); val ey = (h * SPILL).roundToInt(); val ow = w + 2 * ex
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
            .also { spillBmp = it; spillFor = cover }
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
        // (2.0.3 M1: the cover's place against the pane's, never either alone: the plateau's ground is drawn in the
        // plateau's own coordinates, so as the plateau moved (the lyrics page's controls dipping 12dp) both moved alike
        // and the same picture was blurred again on the main thread every frame, RenderThread sample 2.0.2)
        val key = intArrayOf(System.identityHashCode(src), (pourArt.left - rect.left).roundToInt(), (pourArt.top - rect.top).roundToInt(),
            pourArt.width().roundToInt(), pourArt.height().roundToInt(), rect.width().roundToInt(), rect.height().roundToInt()).contentHashCode()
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
            Blur.dither(px, pw)
            b.setPixels(px, 0, pw, 0, 0, pw, ph)
            pouredBmp = b; pouredFor = src; pouredKey = key
            pouredMade.incrementAndGet()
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
    private val coverAt = RectF()
    private val coverP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val coverM = Matrix()

    /** The cover's corners, px (the lyrics page's small cover is rounded, b42 "좌상단 커버 썸네일 모서리 라운딩"); 0: square. */
    var coverRadius = 0f
    private val coverClip = android.graphics.Path()

    fun drawCover(c: Canvas, cover: Bitmap, r: RectF, a: Float, halves: Halves? = null, shown: Float = 1f) {
        if (r.width() < 1f || r.height() < 1f) return
        val s = max(r.width() / cover.width, r.height() / cover.height)
        coverM.setScale(s, s)
        coverM.postTranslate(r.left + (r.width() - cover.width * s) / 2f, r.top + (r.height() - cover.height * s) / 2f)
        coverP.alpha = (255 * Ui.clamp(a, 0f, 1f)).roundToInt()
        val sv = c.save()
        if (coverRadius > 0.5f) { coverClip.rewind(); coverClip.addRoundRect(r, coverRadius, coverRadius, android.graphics.Path.Direction.CW); c.clipPath(coverClip) }
        else c.clipRect(r)
        if (halves != null) { coverAt.set(0f, 0f, cover.width.toFloat(), cover.height.toFloat()); coverM.mapRect(coverAt); halves.draw(c, cover, coverAt, shown) }
        else c.drawBitmap(cover, coverM, coverP)
        c.restoreToCount(sv)
    }

    // ---- the mirrors: one 3×3 sheet per track (look/MirrorCanvas), the window this layout shows ----
    private val bandP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val bandM = Matrix()
    private val maskP = Paint().apply { blendMode = BlendMode.DST_IN }

    /**
     * The sheet laid so its cover cell is the cover, clipped to the pane (no sharp band at the edges any more: b30 "미러
     * 꼬라지", the mirror blurs from the cover's edge on). Where the pane
     * has room beside the cover (24dp or more), the inner half of that room is mirror and the outer half melts into the
     * album background (user 12-03 20:31).
     */
    private fun mirrors(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet) {
        val ly = c.saveLayer(rect, null)
        val t0 = com.oneuibook.siren.next.ci.FrameStats.begin("stage.mirror")
        MirrorCanvas.draw(c, sheet, art, 1f)
        com.oneuibook.siren.next.ci.FrameStats.end("stage.mirror", t0)
        val minGap = Mirror.SIDE_MIN_GAP_DP * density
        val gl = art.left - rect.left; val gr = rect.right - art.right
        if (gl >= minGap) sideMelt(c, rect.left, art.left)
        if (gr >= minGap) sideMelt(c, rect.right, art.right)
        alongMelt(c, art.bottom, rect.bottom, if (phone) Mirror.MELT_PHONE else Mirror.MELT)
        alongMelt(c, art.top, rect.top, Mirror.MELT_TOP)
        c.restoreToCount(ly)
    }

    /**
     * Old mirrorEnd: the mirror under (over) the cover melts into the album background along its own length, whole at
     * the cover's [edge], gone by [melt] of the way to the pane's [far] edge (a short one, under three quarters of the
     * cover's width, over its whole length), a smooth ease. The sheet's own melt is by the distance in covers alone, so
     * on a window that ends sooner the mirror stood whole and at its darkest down to the foot: Ally QA 12-06, light theme,
     * the strip and the room under it far darker than old (와이드 폴드 cover screen: V .28 against .72).
     */
    private fun alongMelt(c: Canvas, edge: Float, far: Float, melt: Float) {
        val len = far - edge
        val al = kotlin.math.abs(len)
        if (al < 2f || melt <= 0f) return
        val meltLen = max(al * melt, min(al, art.width() * 0.75f))
        val end = edge + kotlin.math.sign(len) * meltLen
        val n = 32
        val cols = IntArray(n + 1); val at = FloatArray(n + 1)
        for (i in 0..n) {
            val u = i / n.toFloat()
            at[i] = u
            cols[i] = Ui.alpha(BLACK, 1f - u * u * (3f - 2f * u))
        }
        maskP.shader = LinearGradient(0f, edge, 0f, end, cols, at, Shader.TileMode.CLAMP)
        c.drawRect(rect.left, min(edge, far), rect.right, max(edge, far), maskP)
        maskP.shader = null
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
        /** (2.0.3 M3) Poured cover pages blurred since the frame report last read it. */
        @JvmField val pouredMade = java.util.concurrent.atomic.AtomicInteger()
        private const val BLACK = 0xFF000000.toInt()
        /** Old BED_DARK: the darkening over the blurred cover the album side lies on. */
        private const val BED_DARK = 0xB8141416.toInt()
        /** Old pourCover: the cover is shrunk to this width, blurred by width / div, laid at this alpha. */
        private const val POURED_W = 96
        private const val POURED_BLUR_DIV = 22f
        private const val POURED_A = 0.9f
        /** Old soft(): the sheet's wash is the cover this wide, blurred by this radius. */
        private const val SOFT_W = 96
        private const val SOFT_R = 8
        private const val SPILL = 0.3f
        /** Build at once on the drawing thread (the unit tests look at a frame right after asking). */
        @JvmField var inline = false
        private val WORK = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-mirror").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    }
}
