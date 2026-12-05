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
 * The old player's stage, drawn as NowPlaying drew it (IMMERSIVE, V4_UNIFIED): the album background (blur, glows, tint)
 * over the player, the cover turned over above it up to the top (sharp, a soft copy under the status bar), the cover,
 * its mirror below (two strips, melting into the background) and, where the cover has room beside it, the side mirrors.
 * Ported from drawImmersiveBack0, drawImmTop, drawImmRefl, mirrorEnd, featherEnd, drawV4Sides and drawV4Side.
 *
 * Everything heavy (mirrors, background) is made off the UI thread, once per cover and size; until then the last one of
 * the same cover is drawn stretched, or the old stand-ins. [changed] runs (main thread) when something new is ready.
 */
class Stage(private val changed: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val bgFx = MusicBackgroundRenderer()

    /** What is kept for one cover. */
    private class Kept {
        val strips = HashMap<String, Array<Bitmap>>()
        var lastDown: Array<Bitmap>? = null
        var quick: Bitmap? = null
        var quickKey = ""
        var quickShown = false
        var realAt = 0L
        var bg: Bitmap? = null
        var bgKey = ""
        var soft: Bitmap? = null
        var sideSoft: Bitmap? = null
        var sides: Pair<Array<Bitmap>, Array<Bitmap>>? = null
        var sidesKey = ""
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
    fun draw(c: Canvas, cover: Bitmap, pane: RectF, coverRect: RectF, density: Float, statusInset: Float, phone: Boolean,
             k: Float = 1f, mirrorK: Float = 1f, dark: Boolean = true, pour: Float = 0f, pourAt: RectF? = null, wash: Float = 0f) {
        rect.set(pane); art.set(coverRect)
        this.pour = pour; pourArt.set(pourAt ?: coverRect)
        this.density = density; this.statusInset = statusInset; this.phone = phone
        val clip = c.save()
        c.clipRect(rect)
        try {
            back(c, cover, k, dark)
            val a = k * mirrorK
            if (a > 0.004f) top(c, cover, a)
            drawCover(c, cover, art, 1f)
            if (a > 0.004f) { refl(c, cover, a); sides(c, cover, a) }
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

    // ---- above the cover (drawImmTop) ----
    private val topFlipM = Matrix()
    private val softM = Matrix()
    private val topFlipP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val softMask = Paint().apply { blendMode = BlendMode.DST_IN }

    private fun top(c: Canvas, cover: Bitmap, a: Float) {
        val h = art.top - rect.top
        if (h < 0.5f) return
        val b = art.top
        val sc = max(art.width() / cover.width, art.height() / cover.height)
        topFlipM.setScale(sc, sc)
        topFlipM.postTranslate(art.left + (art.width() - cover.width * sc) / 2f, art.top + (art.height() - cover.height * sc) / 2f)
        val fl = if (featherMirrors()) layer(c, art.left, b - h, art.right, b) else -1
        val sv = c.save()
        c.clipRect(art.left, b - h, art.right, b + 0.5f)
        c.scale(1f, -1f, 0f, b)
        topFlipP.alpha = (255 * min(1f, a)).roundToInt()
        c.drawBitmap(cover, topFlipM, topFlipP)
        c.restoreToCount(sv)
        val bt = b - h
        val be = min(b, bt + statusInset + 16f * density)
        // (not beside the side mirrors: a soft band over the cover's column only read as a box at the top)
        val soft = if (sideW() >= 1f) null else of(cover).let { m -> m.soft ?: Mirror.softCover(cover).also { m.soft = it } }
        if (soft != null && be > bt + 1f) {
            val ly = c.saveLayer(art.left, bt, art.right, be, null)
            val sv2 = c.save()
            c.clipRect(art.left, bt, art.right, be)
            c.scale(1f, -1f, 0f, b)
            softM.set(topFlipM)
            softM.preScale(cover.width / soft.width.toFloat(), cover.height / soft.height.toFloat())
            c.drawBitmap(soft, softM, topFlipP)
            c.restoreToCount(sv2)
            softMask.shader = LinearGradient(0f, bt, 0f, be, intArrayOf(BLACK, BLACK, 0),
                floatArrayOf(0f, min(0.99f, statusInset / max(1f, be - bt)), 1f), Shader.TileMode.CLAMP)
            c.drawRect(art.left, bt, art.right, be, softMask)
            softMask.shader = null
            c.restoreToCount(ly)
        }
        if (fl >= 0) mirrorEnd(c, fl, art.left, b - h, art.right, b, b, b - h, 0f)
    }

    // ---- below the cover (drawImmRefl) ----
    private val reflP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val reflSrc = Rect()
    private val stretchDst = RectF()

    private fun refl(c: Canvas, cover: Bitmap, a: Float) {
        val aw = art.width(); val ah = art.height()
        val mh = max(0f, rect.bottom - art.bottom)
        if (mh < 2f || aw < 2f || ah < 2f) return
        val st = strips(cover, aw, ah, mh)
        val im = of(cover)
        var quickA = 0f
        var realK = 1f
        if (st == null) { im.quickShown = true; im.realAt = 0; quickA = 1f; realK = 0f }
        else if (im.quickShown) {
            val now = SystemClock.uptimeMillis()
            if (im.realAt == 0L) im.realAt = now
            realK = Ui.clamp((now - im.realAt) / Mirror.QUICK_FADE_MS.toFloat(), 0f, 1f)
            if (realK >= 1f) im.quickShown = false else { quickA = 1f - realK; main.post(changed) }
        }
        val t = floor(art.bottom)
        val h = mh
        val fl = layer(c, art.left, t, art.right, t + h)
        if (quickA > 0f) {
            val qk = "${(aw / max(1f, ah) * 100).roundToInt()}/${(mh / ah * 100).roundToInt()}"
            if (im.quick == null || im.quickKey != qk) { im.quick = Mirror.quick(cover, aw, ah, mh); im.quickKey = qk }
            stretched(c, im.quick, art.left, t, art.right, t + h, a * quickA)
        }
        if (st != null) {
            stretched(c, st[0], art.left, t, art.right, t + h, a * realK)
            stretched(c, st[1], art.left, t, art.right, t + h * Mirror.SHARP_SHARE, a * realK)
        }
        mirrorEnd(c, fl, art.left, t, art.right, t + h, t, t + h, if (phone) Mirror.MIRROR_MELT_PHONE else Mirror.MIRROR_MELT)
    }

    private fun stretched(c: Canvas, b: Bitmap?, l: Float, t: Float, r: Float, bt: Float, alpha: Float) {
        if (b == null || alpha <= 0.004f || r - l < 0.5f || bt - t < 0.5f) return
        reflSrc.set(0, 0, b.width, b.height)
        stretchDst.set(l, t, r, bt)
        reflP.alpha = (255 * Ui.clamp(alpha, 0f, 1f)).toInt()
        c.drawBitmap(b, reflSrc, stretchDst, reflP)
    }

    /** The bottom mirror's strips for this size, or the last ones of this cover (stretched) until they are built. */
    private fun strips(cover: Bitmap, aw: Float, ah: Float, mh: Float): Array<Bitmap>? {
        val m = of(cover)
        val key = "${aw.roundToInt()}x${ah.roundToInt()}/${mh.roundToInt()}"
        m.strips[key]?.let { return it }
        val d = density
        if (inline) {
            val s = Mirror.strips(cover, aw, ah, mh, false, Mirror.IMM_BOTTOM_BLUR_SHARE, Mirror.IMM_DARK_END, Mirror.IMM_BG_BLUR, d)
            m.strips[key] = s; m.lastDown = s
            return s
        }
        val pk = "${System.identityHashCode(cover)}/$key"
        if (pending.add(pk)) WORK.execute {
            val s = runCatching {
                Mirror.strips(cover, aw, ah, mh, false, Mirror.IMM_BOTTOM_BLUR_SHARE, Mirror.IMM_DARK_END, Mirror.IMM_BG_BLUR, d)
            }.getOrNull()
            main.post {
                pending.remove(pk)
                val mm = kept[cover] ?: return@post
                if (s != null) {
                    mm.strips[key] = s; mm.lastDown = s
                    // (only a few sizes kept per cover)
                    while (mm.strips.size > 3) mm.strips.remove(mm.strips.keys.first { it != key })
                    changed()
                }
            }
        }
        return m.lastDown
    }

    // ---- melt and feather (mirrorEnd, featherEnd) ----
    private val featherP = Paint()

    /** A mirror narrower than the player melts out at its sides (old featherMirrors). */
    private fun featherMirrors() = art.width() < rect.width() - 8f * density

    private fun layer(c: Canvas, l: Float, t: Float, r: Float, b: Float): Int =
        if (r - l < 2f || b - t < 2f) -1 else c.saveLayer(l, t, r, b, null)

    private fun mirrorEnd(c: Canvas, layer: Int, l: Float, t: Float, r: Float, b: Float, edgeY: Float, farY: Float, melt: Float) {
        if (layer < 0) return
        if (melt <= 0f) {
            if (featherMirrors()) featherEnd(c, l, t, r, b)
            c.restoreToCount(layer)
            return
        }
        val len = farY - edgeY
        val al = abs(len)
        val meltLen = max(al * melt, min(al, (r - l) * 0.75f))
        val endY = edgeY + sign(len) * meltLen
        val n = 32
        val cols = IntArray(n + 1)
        val at = FloatArray(n + 1)
        for (i in 0..n) {
            val u = i / n.toFloat()
            at[i] = u
            cols[i] = Ui.alpha(BLACK, 1f - u * u * (3f - 2f * u))
        }
        featherP.blendMode = BlendMode.DST_IN
        featherP.shader = LinearGradient(0f, edgeY, 0f, endY, cols, at, Shader.TileMode.CLAMP)
        c.drawRect(l, t, r, b, featherP)
        featherP.shader = null
        if (featherMirrors()) featherEnd(c, l, t, r, b)
        c.restoreToCount(layer)
    }

    private fun featherEnd(c: Canvas, l: Float, t: Float, r: Float, b: Float) {
        val g = 24f * density
        val kl = Ui.clamp((art.left - rect.left - 8f * density) / g, 0f, 1f)
        val kr = Ui.clamp((rect.right - art.right - 8f * density) / g, 0f, 1f)
        if (kl <= 0f && kr <= 0f) return
        val fl = 0.22f * kl
        val fr = 0.22f * kr
        featherP.blendMode = BlendMode.DST_IN
        featherP.shader = LinearGradient(l, 0f, r, 0f,
            intArrayOf(Ui.alpha(BLACK, 1f - kl), BLACK, BLACK, Ui.alpha(BLACK, 1f - kr)),
            floatArrayOf(0f, max(fl, 0.0001f), min(1f - fr, 0.9999f), 1f), Shader.TileMode.CLAMP)
        c.drawRect(l, t, r, b, featherP)
        featherP.shader = null
    }

    // ---- beside the cover (drawV4Sides / drawV4Side) ----
    private val v4Mask = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val v4Dark = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
    private val v4Paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val v4Src = Rect()
    private val v4Dst = RectF()

    /** The side mirror's length: [Mirror.SIDE_REACH] of the empty strip beside the cover, none under 24dp. */
    private fun sideW(): Float {
        val gap = min(art.left - rect.left, rect.right - art.right)
        return if (gap < Mirror.SIDE_MIN_GAP_DP * density) 0f else gap * Mirror.SIDE_REACH
    }

    private fun sides(c: Canvas, cover: Bitmap, a: Float) {
        val sw = sideW()
        if (sw < 1f || art.width() < 2f || art.height() < 2f) return
        val al = (255 * Ui.clamp(a, 0f, 1f)).roundToInt()
        val T = art.top + 0.5f
        val B = art.bottom - 0.5f
        val th = T - rect.top
        val bh2 = min(rect.bottom - B, art.height())
        val top = T - max(0f, th)
        val bot = B + max(0f, bh2)
        val m = of(cover)
        val soft = m.sideSoft ?: Mirror.sideSoft(cover).also { m.sideSoft = it }
        val ss = sideStrips(cover, art.width(), art.height(), sw)
        side(c, soft, ss?.first, true, sw, top, bot, th, bh2, al)
        side(c, soft, ss?.second, false, sw, top, bot, th, bh2, al)
    }

    private fun sideStrips(cover: Bitmap, w: Float, h: Float, sw: Float): Pair<Array<Bitmap>, Array<Bitmap>>? {
        val m = of(cover)
        val key = "${w.roundToInt()}x${h.roundToInt()}/${sw.roundToInt()}"
        if (m.sidesKey == key) return m.sides
        val d = density
        if (inline) { m.sides = Mirror.sideStrips(cover, w, h, sw, d); m.sidesKey = key; return m.sides }
        val pk = "${System.identityHashCode(cover)}/side/$key"
        if (pending.add(pk)) WORK.execute {
            val s = runCatching { Mirror.sideStrips(cover, w, h, sw, d) }.getOrNull()
            main.post {
                pending.remove(pk)
                val mm = kept[cover] ?: return@post
                if (s != null) { mm.sides = s; mm.sidesKey = key; changed() }
            }
        }
        return m.sides
    }

    private fun side(c: Canvas, soft: Bitmap, ss: Array<Bitmap>?, left: Boolean, sw: Float, top: Float, bot: Float, th: Float, bh2: Float, al: Int) {
        val L = art.left + 0.5f; val R = art.right - 0.5f; val T = art.top + 0.5f; val B = art.bottom - 0.5f
        val w = art.width()
        val bw = soft.width; val bh = soft.height
        val sws = max(1, (bw * min(sw, w * 0.12f) / w).roundToInt())
        val x0 = if (left) L - sw else R
        val x1 = if (left) L else R + sw
        val edge = if (left) L else R
        val sc = c.saveLayerAlpha(x0, top, x1, bot, al)
        if (left) v4Src.set(0, 0, sws, bh) else v4Src.set(bw - sws, 0, bw, bh)
        v4Dst.set(if (left) L else R - sw, T, if (left) L + sw else R, B)
        if (ss != null) {
            for (f in 0 until 3) {
                if ((f == 1 && th < 1f) || (f == 2 && bh2 < 1f)) continue
                val s1 = c.save()
                if (f == 1) c.scale(1f, -1f, 0f, T) else if (f == 2) c.scale(1f, -1f, 0f, B)
                if (left) { c.translate(L, T); c.rotate(90f) } else { c.translate(R, B); c.rotate(-90f) }
                stretched(c, ss[0], -1f, 0f, B - T + 1f, sw, 1f)
                stretched(c, ss[1], -1f, 0f, B - T + 1f, sw * Mirror.SHARP_SHARE, 1f)
                c.restoreToCount(s1)
            }
        } else {
            val sv = c.save()
            c.scale(-1f, 1f, edge, 0f)
            c.drawBitmap(soft, v4Src, v4Dst, v4Paint)
            if (th >= 1f) { val s2 = c.save(); c.scale(1f, -1f, 0f, T); c.drawBitmap(soft, v4Src, v4Dst, v4Paint); c.restoreToCount(s2) }
            if (bh2 >= 1f) { val s2 = c.save(); c.scale(1f, -1f, 0f, B); c.drawBitmap(soft, v4Src, v4Dst, v4Paint); c.restoreToCount(s2) }
            c.restoreToCount(sv)
        }
        // melting outward, and down along the mirror below as it does
        v4Mask.shader = if (left) LinearGradient(art.left, 0f, art.left - sw, 0f, Mirror.SIDE_FADE_COLS, Mirror.SIDE_FADE_POS, Shader.TileMode.CLAMP)
        else LinearGradient(art.right, 0f, art.right + sw, 0f, Mirror.SIDE_FADE_COLS, Mirror.SIDE_FADE_POS, Shader.TileMode.CLAMP)
        c.drawRect(x0, top, x1, bot, v4Mask)
        if (bh2 >= 1f) {
            val ab = art.bottom
            v4Mask.shader = LinearGradient(0f, ab, 0f, max(ab + 1f, ab + (rect.bottom - ab) * MIRROR_FADE_K),
                Mirror.SMOOTH_FADE_COLS, Mirror.SMOOTH_FADE_POS, Shader.TileMode.CLAMP)
            c.drawRect(x0, B, x1, bot, v4Mask)
            v4Dark.shader = LinearGradient(0f, B, 0f, B + bh2, 0, Ui.alpha(BLACK, Mirror.IMM_DARK_END), Shader.TileMode.CLAMP)
            c.drawRect(x0, B, x1, bot, v4Dark)
            v4Dark.shader = null
        }
        v4Mask.shader = null
        c.restoreToCount(sc)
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
        /** The mirrors above / below fade out over this share of their room (old MIRROR_FADE_K). */
        const val MIRROR_FADE_K = 0.7f
        /** Build at once on the drawing thread (the unit tests look at a frame right after asking). */
        @JvmField var inline = false
        private val WORK = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-mirror").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    }
}
