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

/**
 * The player's stage: the album background (blur, glows, tint; old drawImmersiveBack0) over the pane, the cover's
 * mirrors as one 3×3 sheet per track ([MirrorCanvas], built with the cover) shown through the pane as a window, the
 * cover itself on top, crisp. b27 (user "전체화면 위아래 블러", "가로미러"): the old per-size strips left hard edges at
 * the top of the full window and at the cover's right and foot on its side; the sheet has none and only moves.
 *
 * The background is made off the UI thread once per cover and size; [changed] runs (main thread) when it is ready.
 *
 * [still]: one picture for a worker thread that is drawn once and whole (the pictures to share, share/ShareCard): the
 * background is made in the drawing itself, and nothing of it takes the place of what the player keeps.
 */
class Stage(private val still: Boolean = false, private val changed: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val bgFx = MusicBackgroundRenderer()

    /** What is kept for one cover. */
    private class Kept {
        var bg: Bitmap? = null
        var bgKey = ""
        /** Its backgrounds, for the sizes asked for last (the last used last): where the pane stands, and the ends of its way. */
        val made = ArrayList<Made>(MADE)
        /** The one drawn last: it stays until the one asked for is there. */
        var last: Made? = null
    }

    /** A background for a pane [w] x [h] px, once it is there. */
    private class Made(val w: Int, val h: Int, val dark: Boolean) {
        var fx: BackgroundState? = null
        /** (a pixel more or less is the same place: a pane is laid out in whole pixels, its resting place worked out in dp) */
        fun fits(w: Int, h: Int, dark: Boolean) = dark == this.dark && abs(w - this.w) <= 1 && abs(h - this.h) <= 1
    }

    /** A size the pane comes to rest in, px; [beside]: the room left and right of the cover there, dp, asked for on the way only. */
    class Rest(val w: Float, val h: Float, val beside: () -> Pair<Float, Float>)

    /**
     * The sizes the pane goes between while a finger or a spring moves it (the split's handle), the narrowest first; fewer than
     * two: its size only ever jumps. On the way from one to the next nothing is made: the backgrounds of both are laid over the
     * pane as it is, the one crossing into the other (docs/STUTTER_ROUND3_PLAN.md §9). One was made for each shape on the way
     * and put on as it came: the colours beside the cover jumped twice on the way to the full window (user's recording 12-25).
     */
    var rests: List<Rest> = emptyList()

    private val kept = object : LinkedHashMap<Bitmap, Kept>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Bitmap, Kept>?) = size > 4
    }
    private val pending = HashSet<String>()

    private fun of(cover: Bitmap) = kept.getOrPut(cover) { Kept() }

    // ---- inputs of one draw ----
    private val rect = RectF()
    private val art = RectF()
    private val edges = RectF()
    private var density = 1f
    private var statusInset = 0f
    private var phone = false

    // ---- what the cover stands as (look/CoverLook) ----
    private var look = CoverLook.FULL
    private var lookK = 0f
    private var turn = 0f
    private var foot = 0f
    private var wide = 1f
    private val roomR = RectF()
    /** Whether the cover rests, so that a record is made for the size it has here. */
    private var stands = true
    private val shapes by lazy(LazyThreadSafetyMode.NONE) { CoverShapes(changed) }

    /**
     * The cover is drawn from now on as [look], as much as [k] says (0: the full cover with its mirror, as without one; between,
     * the one over the other). [turn]: how far a record's label is turned, degrees; NaN: it is drawn by itself, over this. [foot]: the
     * share of the cover's height, from its foot up, that is not the look's; [wide]: how many of the cover's widths it has room for.
     */
    fun look(look: CoverLook, k: Float, turn: Float = 0f, foot: Float = 0f, wide: Float = 1f) {
        this.look = if (k <= 0.004f) CoverLook.FULL else look
        lookK = if (this.look == CoverLook.FULL) 0f else k.coerceAtMost(1f)
        this.turn = turn; this.foot = foot; this.wide = wide
    }

    /** What a record or a frame has of the cover's box [r]. */
    private fun room(r: RectF, inset: Float): RectF = roomR.apply {
        val x = r.width() * (wide - 1f) / 2f
        set(r.left - x, CoverForm.top(r.top, inset), r.right + x, CoverForm.foot(r.top, r.bottom, foot))
    }

    /** [k] of the mirror, less what stands without one: behind a record or a frame lies the album's background as it is. */
    private fun mirrorBy(k: Float): Float = if (k < 1f && Trial.STAGE_AT_ONCE.now) 0f else if (look == CoverLook.FULL) k else max(0f, k - lookK)

    /** The cover in [r] as it stands, at strength [a]; the full one's [halves] and [shown] as in [drawCover]. */
    fun drawFace(c: Canvas, cover: Bitmap, r: RectF, a: Float, inset: Float, density: Float, halves: Halves? = null, shown: Float = 1f) {
        if (lookK < 0.996f) wider.let { w -> if (w != null) drawWider(c, w, r, edges, a * (1f - lookK), halves, shown) else drawCover(c, cover, r, a * (1f - lookK), halves, shown) }
        if (look == CoverLook.FULL) return
        val full = if (stands) room(pourArt, inset).let { CoverForm.disc(it.width(), it.height()) } else 0f
        shapes.draw(c, look, cover, room(r, inset), density, a * lookK, turn, full, shown)
    }

    /** The picture the cover is the middle square of, where it stands wider than the cover ([edges]); null: the cover alone. */
    private var wider: Bitmap? = null

    /** [drawFace] alone, with nothing behind it: a picture on its way, a place that has a ground of its own. */
    fun drawAlone(c: Canvas, cover: Bitmap, r: RectF, a: Float, inset: Float, density: Float, halves: Halves? = null, shown: Float = 1f) {
        pourArt.set(r); stands = true; wider = null
        drawFace(c, cover, r, a, inset, density, halves, shown)
    }

    /**
     * Draws the stage for [cover] in [pane] (px, the player's rect) with the cover at [cover]Rect. [phone]: a
     * one-column player, old fullBleed (the mirror under the cover melts over its whole length, [alongMelt]). [k]: the whole stage's strength; [mirrorK]: the mirrors'.
     */
    fun draw(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet?, pane: RectF, coverRect: RectF, density: Float, statusInset: Float, phone: Boolean,
             k: Float = 1f, mirrorK: Float = 1f, dark: Boolean = true, pour: Float = 0f, pourAt: RectF? = null,
             /** The cover's own strength (a Canvas clip over it takes its place, docs/CANVAS_PLAN.md 4.1). */
             coverK: Float = 1f,
             /** ≥ 0: the cover has left its place for the album side, and how far that shows round it ([leftBehind]). */
             left: Float = -1f,
             /** What stands in the cover's place, where it is wider than the cover (a song's own video, whole): the mirrors' melts begin at its edges. */
             edges: RectF? = null,
             /** [pourAt] is on its way between two places the cover rests in ([pouredBetween]). */
             pourMoves: Boolean = false,
             /** The picture the cover is the middle square of: as much of it as [edges] has is drawn in the cover's stead. */
             wide: Bitmap? = null) {
        this.edges.set(edges ?: coverRect)
        wider = wide?.takeIf { !it.isRecycled && this.edges.width() > coverRect.width() + 0.5f }
        val t0 = com.oneuibook.siren.next.ci.FrameStats.begin("stage")
        this.pourMoves = pourMoves
        try { drawStage(c, cover, sheet, pane, coverRect, density, statusInset, phone, k, mirrorK, dark, pour, pourAt, coverK, left) }
        finally { com.oneuibook.siren.next.ci.FrameStats.end("stage", t0) }
    }

    private fun drawStage(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet?, pane: RectF, coverRect: RectF, density: Float, statusInset: Float, phone: Boolean,
             k: Float, mirrorK: Float, dark: Boolean, pour: Float, pourAt: RectF?, coverK: Float, left: Float) {
        rect.set(pane); art.set(coverRect)
        this.pour = pour; pourArt.set(pourAt ?: coverRect)
        this.density = density; this.statusInset = statusInset; this.phone = phone; stands = !pourMoves
        val clip = c.save()
        c.clipRect(rect)
        try {
            back(c, cover, k, dark)
            val a = k * mirrorBy(mirrorK)
            if (a > 0.004f && sheet != null) mirrors(c, sheet, a)
            if (left >= 0f) leftBehind(c, cover, left) else if (coverK > 0.004f) drawFace(c, cover, art, coverK, statusInset, density)
        } finally { c.restoreToCount(clip) }
    }

    // ---- the cover's deep blur ----
    private var softBmp: Bitmap? = null
    private var softFor: Bitmap? = null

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

    /**
     * The plateau's own ground (old drawPlateauLyricsBg): the album background as the player has it at the card's place
     * and, on one column ([phone], old fullBleed), the cover's mirror over it; never the cover itself. The card's glow
     * goes over this, so where the card reaches over the cover (와이드 폴드 unfolded upright, a tablet upright) the cover
     * does not show through it. Ally QA 12-06: Next's card showed the cover's columns down its whole face.
     */
    fun drawGround(c: Canvas, cover: Bitmap, sheet: MirrorCanvas.Sheet?, pane: RectF, coverRect: RectF, density: Float, phone: Boolean,
                   mirrorK: Float = 1f, dark: Boolean = true, pour: Float = 0f, pourAt: RectF? = null, edges: RectF? = null, pourMoves: Boolean = false) {
        rect.set(pane); art.set(coverRect); this.edges.set(edges ?: coverRect)
        this.pour = pour; this.pourMoves = pourMoves; pourArt.set(pourAt ?: coverRect)
        this.density = density; this.phone = phone
        val clip = c.save()
        c.clipRect(rect)
        try {
            back(c, cover, 1f, dark)
            val a = mirrorBy(mirrorK)
            if (phone && sheet != null && a > 0.004f) {
                c.clipOutRect(art); c.clipOutRect(this.edges)
                mirrors(c, sheet, a)
            }
        } finally { c.restoreToCount(clip) }
    }

    /** The background only (old drawImmersiveBack), for the page behind a pane that has no cover of its own. */
    fun drawBack(c: Canvas, cover: Bitmap, pane: RectF, density: Float, k: Float = 1f, dark: Boolean = true,
                 /** The poured cover with it (b84 T1: under a cover layer that is fading, the same as that layer's). */
                 pour: Float = 0f, pourAt: RectF? = null, pourMoves: Boolean = false) {
        rect.set(pane); this.density = density; this.pour = pour; this.pourMoves = pourMoves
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
     * Where a whole picture stood, a video's or a wide cover's, it is that one's place ([edges]). Round a record or a frame the
     * background shows as it is: it leaves nothing behind.
     */
    private fun leftBehind(c: Canvas, cover: Bitmap, left: Float) {
        if (cover.isRecycled || lookK > 0.996f) return
        val was = wider ?: cover
        if (left > 0.004f) {
            val x = edges.width() * SPILL; val y = edges.height() * SPILL
            spillAt.set(edges.left - x, edges.top - y, edges.right + x, edges.bottom + y)
            softPaint.alpha = (255f * left.coerceAtMost(1f) * (1f - lookK)).roundToInt()
            c.drawBitmap(spill(was), null, spillAt, softPaint)
        }
        softPaint.alpha = (255f * (1f - lookK)).roundToInt()
        c.drawBitmap(soft(was), null, edges, softPaint)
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
        val m = of(cover)
        val t = onWay(rect.width())
        val a = wayFrom; val b = wayTo
        val from = made(m, cover, a?.w ?: rect.width(), a?.h ?: rect.height(), dark)
        val to = if (b == null || b === a) null else made(m, cover, b.w, b.h, dark)
        if (!still) backTold(from != null || to != null)
        // (one end's not there yet: the other's; neither: what was drawn last)
        val one = from ?: to ?: m.last
        val fx = one?.fx
        if (fx == null) {
            immBg(c, cover, k)
            poured(c, cover, k * pour)
            immDark(c, k)
            return
        }
        val two = to?.takeIf { from != null && t > 0f }
        m.last = if (two != null && t > 0.5f) two else one
        bgFx.drawLayers(c, rect, fx, k, one.w, one.h)
        two?.fx?.let { bgFx.drawLayers(c, rect, it, k * t, two.w, two.h) }
        poured(c, cover, k * pour)
        bgFx.drawTint(c, rect, if (two == null) null else fx, two?.fx ?: fx, t, k)
    }

    /** The two of [rests] the pane is between, the same one twice outside them all; null: it stands in one, or has none. */
    private var wayFrom: Rest? = null
    private var wayTo: Rest? = null

    /** How far a pane [w] px wide is from [wayFrom] to [wayTo], both found here. */
    private fun onWay(w: Float): Float {
        wayFrom = null; wayTo = null
        if (rests.size < 2 || rests.any { abs(it.w - w) <= 1f }) return 0f
        val i = rests.count { it.w < w }
        val a = rests[maxOf(0, i - 1)]; val b = rests[minOf(rests.size - 1, i)]
        wayFrom = a; wayTo = b
        return if (a === b) 0f else (w - a.w) / (b.w - a.w)
    }

    // ---- the poured cover page (old pourCover / drawPouredCover): the phone's lyrics and queue background ----
    private var pour = 0f
    private var pourMoves = false
    private val pourArt = RectF()
    private val pouredAt = FloatArray(5)
    private var pouredPage: Poured.Page? = null
    /** The covers a page is being made of for this stage, one of each at a time (main thread). */
    private val pouredAsked = HashSet<Bitmap>(2)
    private val pouredPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val betweenPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val betweenM = Matrix()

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
        Poured.place(rect, pourArt, pouredAt)
        var page = pouredPage?.takeIf { it.shows(src, pouredAt) } ?: if (still) Poured.make(src, pouredAt, keep = false) else Poured.find(src, pouredAt)
        val a = (k * POURED_A).coerceIn(0f, 1f)
        if (page == null) {
            // (none is blurred in a drawing: until the page comes, those of the cover's other places lie at this one)
            val near = !(inline && !pourMoves) && pouredBetween(c, src, a)
            if (near && pourMoves) return
            if (!inline) {
                (if (near) pouredLate else pouredBare).incrementAndGet()
                if (pouredAsked.add(src)) Poured.ask(src, pouredAt) { made -> main.post { pouredAsked.remove(src); if (made != null) changed() } }
                return
            }
            page = Poured.make(src, pouredAt)
            pouredHere.incrementAndGet()
        }
        pouredPage = page
        pouredPaint.alpha = (255f * a).roundToInt()
        c.drawBitmap(page.bmp, null, rect, pouredPaint)
    }

    /**
     * On the way between two places the cover rests in: the pages of both, each laid so that its cover is where the cover
     * is now, its edges going on outwards, the one crossing into the other as the place nears it, [k] together. At either
     * end this is that end's page as it is. False with no page of [src] at all.
     */
    private fun pouredBetween(c: Canvas, src: Bitmap, k: Float): Boolean {
        val (a, b) = Poured.near(src, pouredAt) ?: return false
        val da = a.far(pouredAt)
        val t = if (b == null) 0f else da / max(1e-3f, da + b.far(pouredAt))
        // (b over a: as much of a as leaves k in all)
        lay(c, a, k * (1f - t) / max(1e-3f, 1f - k * t))
        if (b != null) lay(c, b, k * t)
        return true
    }

    private fun lay(c: Canvas, p: Poured.Page, k: Float) {
        if (k <= 0.004f) return
        val sx = pourArt.width() / max(1e-3f, p.at[2] - p.at[0]); val sy = pourArt.height() / max(1e-3f, p.at[3] - p.at[1])
        betweenM.setScale(sx, sy)
        betweenM.postTranslate(pourArt.left - p.at[0] * sx, pourArt.top - p.at[1] * sy)
        p.shader.setLocalMatrix(betweenM)
        betweenPaint.shader = p.shader
        betweenPaint.alpha = (255f * k.coerceAtMost(1f)).roundToInt()
        c.drawRect(rect, betweenPaint)
    }

    /** [cover]'s background for a pane [w] x [h] px; asked for, once, where there is none yet: null until it comes. */
    private fun made(m: Kept, cover: Bitmap, w: Float, h: Float, dark: Boolean): Made? {
        val pw = w.roundToInt(); val ph = h.roundToInt()
        if (pw < 2 || ph < 2) return null
        val i = m.made.indexOfLast { it.fits(pw, ph, dark) }
        if (i >= 0) return m.made.removeAt(i).also { m.made += it }.takeIf { it.fx != null }
        val it = Made(pw, ph, dark)
        m.made += it
        while (m.made.size > MADE) m.made.removeAt(0)
        if (still) return it.apply { fx = MusicBackgroundEffect.build(null, cover, pw, ph, density, dark, keep = false) }
        MusicBackgroundEffect.inline = inline
        var now = true
        MusicBackgroundEffect.request(null, cover, pw, ph, density, dark, { s ->
            if (s == null || kept[cover]?.made?.contains(it) != true) return@request
            it.fx = s
            if (!now) changed()
        }, { kept.containsKey(cover) })
        now = false
        return it.takeIf { it.fx != null }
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
        if (halves != null) {
            val x = r.left + (r.width() - cover.width * s) / 2f; val y = r.top + (r.height() - cover.height * s) / 2f
            coverAt.set(x, y, x + cover.width * s, y + cover.height * s)
            halves.draw(c, cover, coverAt, shown, a)
        }
        else c.drawBitmap(cover, coverM, coverP)
        c.restoreToCount(sv)
    }

    /** [picture] with its middle square on [r], as much of it as [frame] shows: the cover and what the picture has beside it, as one ([MirrorCanvas.buildWide]'s sides, sharp). */
    fun drawWider(c: Canvas, picture: Bitmap, r: RectF, frame: RectF, a: Float, halves: Halves? = null, shown: Float = 1f) {
        if (picture.isRecycled || r.width() < 1f || r.height() < 1f) return
        val w = r.height() * picture.width / picture.height
        coverAt.set(r.centerX() - w / 2f, r.top, r.centerX() + w / 2f, r.bottom)
        val sv = c.save()
        if (coverRadius > 0.5f) { coverClip.rewind(); coverClip.addRoundRect(frame, coverRadius, coverRadius, android.graphics.Path.Direction.CW); c.clipPath(coverClip) }
        else c.clipRect(frame)
        if (halves != null) halves.draw(c, picture, coverAt, shown, a)
        else { coverP.alpha = (255 * Ui.clamp(a, 0f, 1f)).roundToInt(); c.drawBitmap(picture, null, coverAt, coverP) }
        c.restoreToCount(sv)
    }

    // ---- the mirrors: one 3×3 sheet per track (look/MirrorCanvas), the window this layout shows ----
    private val bandP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val bandM = Matrix()
    private val maskP = Paint().apply { blendMode = BlendMode.DST_IN }
    private val sheetPen = MirrorCanvas.Pen()

    private val melted by lazy(LazyThreadSafetyMode.NONE) { MeltedSheet() }

    /**
     * The sheet laid so its cover cell is the cover, clipped to the pane (no sharp band at the edges any more: b30 "미러
     * 꼬라지", the mirror blurs from the cover's edge on). Where the pane
     * has room beside the cover (24dp or more), the inner half of that room is mirror and the outer half melts into the
     * album background (user 12-03 20:31). [a]: their strength. All of it is one paint ([MeltedSheet]): no layer off the screen.
     */
    private fun mirrors(c: Canvas, sheet: MirrorCanvas.Sheet, a: Float) {
        if (Without.MIRROR.now) return
        val strong = if (a < 0.999f) (255f * a).roundToInt() else 255
        // (on the way between two places it goes from as it is in the one to as it is in the other: it was there whole in the one
        // frame in which the room came to be enough, and the pane's edge took another colour, STUTTER_ROUND3_PLAN.md §9)
        val t = onWay(rect.width())
        val from = wayFrom?.beside?.invoke(); val to = wayTo?.beside?.invoke()
        val d = 1f / density; val e = t * t * (3f - 2f * t)
        val left = if (from == null || to == null) melts((edges.left - rect.left) * d) else melts(from.first) + (melts(to.first) - melts(from.first)) * e
        val right = if (from == null || to == null) melts((rect.right - edges.right) * d) else melts(from.second) + (melts(to.second) - melts(from.second)) * e
        val under = if (phone) Mirror.MELT_PHONE else Mirror.MELT
        if (!MeltedSheet.CAN || Trial.MIRROR_LAYER.now || Trial.STAGE_LAYER.now) { mirrorsInLayer(c, sheet, strong, left, right, under); return }
        val t0 = com.oneuibook.siren.next.ci.FrameStats.begin("stage.mirror")
        melted.draw(c, sheet, rect, art, edges, under, Mirror.MELT_TOP, left, right, strong)
        com.oneuibook.siren.next.ci.FrameStats.end("stage.mirror", t0)
    }

    /** The same in a layer of its own, as it was up to 26.1227.1: on an Android that cannot do it in one paint, and to be measured against ([Trial]). */
    private fun mirrorsInLayer(c: Canvas, sheet: MirrorCanvas.Sheet, strong: Int, left: Float, right: Float, under: Float) {
        val was = c.save()
        if (Trial.STAGE_LAYER.now && strong < 255) { c.saveLayerAlpha(rect, strong); c.saveLayer(rect, null) } else c.saveLayerAlpha(rect, strong)
        val t0 = com.oneuibook.siren.next.ci.FrameStats.begin("stage.mirror")
        MirrorCanvas.draw(c, sheet, art, 1f, sheetPen)
        com.oneuibook.siren.next.ci.FrameStats.end("stage.mirror", t0)
        sideMelt(c, rect.left, edges.left, left)
        sideMelt(c, rect.right, edges.right, right)
        alongMelt(c, art.bottom, rect.bottom, under)
        alongMelt(c, art.top, rect.top, Mirror.MELT_TOP)
        c.restoreToCount(was)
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
        if (abs(len) < 2f || melt <= 0f) return
        val (cols, at) = MeltedSheet.along()
        maskP.shader = LinearGradient(0f, edge, 0f, edge + MeltedSheet.length(len, art.width(), melt), cols, at, Shader.TileMode.CLAMP)
        c.drawRect(rect.left, min(edge, far), rect.right, max(edge, far), maskP)
        maskP.shader = null
    }

    /** How far the mirror melts out in [gap] dp of room beside the cover where the pane stands: whole, or in too little not at all. */
    private fun melts(gap: Float): Float = if (gap >= Mirror.SIDE_MIN_GAP_DP) 1f else 0f

    /** The room between the pane's edge [outer] and the cover's [inner]: whole up to its middle, then melting out, [k] of the way. */
    private fun sideMelt(c: Canvas, outer: Float, inner: Float, k: Float) {
        if (k <= 0f || abs(outer - inner) < 1f) return
        val (cols, at) = MeltedSheet.beside(k)
        maskP.shader = LinearGradient(inner, 0f, outer, 0f, cols, at, Shader.TileMode.CLAMP)
        c.drawRect(min(outer, inner), rect.top, max(outer, inner), rect.bottom, maskP)
        maskP.shader = null
    }

    companion object {
        /** (2.0.3 M3) Poured cover pages blurred since the frame report last read it; and how many of them by a drawing itself, on the main thread. */
        @JvmField val pouredMade = java.util.concurrent.atomic.AtomicInteger()
        @JvmField val pouredHere = java.util.concurrent.atomic.AtomicInteger()
        /**
         * For the frame record, System.nanoTime: when a background was last drawn, when one was last drawn in place of the one asked for,
         * which was not made yet, and when the right one was first drawn after that. Main thread.
         */
        @Volatile var backDrawn = 0L
            private set
        @Volatile var backMissing = 0L
            private set
        @Volatile var backThere = 0L
            private set
        internal fun backTold(there: Boolean) {
            val now = System.nanoTime()
            backDrawn = now
            if (!there) backMissing = now else if (backThere <= backMissing) backThere = now
        }
        /** Drawings that stood in a place without its page: with the cover's pages of other places laid there, and with none at all. */
        @JvmField val pouredLate = java.util.concurrent.atomic.AtomicInteger()
        @JvmField val pouredBare = java.util.concurrent.atomic.AtomicInteger()
        private const val BLACK = 0xFF000000.toInt()
        /** Old BED_DARK: the darkening over the blurred cover the album side lies on. */
        private const val BED_DARK = 0xB8141416.toInt()
        /** Old pourCover: the blurred page ([Poured]) is laid at this alpha. */
        private const val POURED_A = 0.9f
        /** Old soft(): the album side's bed is the cover this wide, blurred by this radius. */
        private const val SOFT_W = 96
        private const val SOFT_R = 8
        private const val SPILL = 0.3f
        /** Backgrounds kept for one cover: the tablet's four places beside the pages and over them, and one for a window turned. */
        private const val MADE = 5
        /** Build at once on the drawing thread (the unit tests look at a frame right after asking). */
        @JvmField var inline = false
        private val WORK = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-mirror").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    }
}
