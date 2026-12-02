package com.oneuibook.prism

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Siren D, Explore (user 2026-12-01 "그래" to: a wash in the playing album's colours behind the Explore page, slow
 * crossfade when the song changes). User 2026-12-02: "그라데이션 전체 화면으로 적용" (the whole screen, no hard line),
 * then every page opened from Explore ([Page.albumWash]), then "탐색창 배경 블러 좀 더 과감하게 (삼성뮤직 원본만큼)": as bold as
 * Samsung Music's own background, the whole page in the cover's colours rather than a faint tint at the top.
 *
 * Drawn behind the whole page, fixed to the screen (the background of the page's scroll view, so it stays put while the
 * page scrolls): the cover's main colour cast over all of it, then three wide glows (main colour from the top left,
 * second from the bottom right, the most vivid from the right side), the colours the player background picks
 * ([AlbumColorExtractor]). Light theme: lit up to pastels, so the page's black text reads; dark theme: deep colours,
 * so its white text reads ([page]). No grain: smooth gradients only.
 */
class AlbumTint : Drawable() {
    private val paints = Array(3) { Paint(Paint.DITHER_FLAG) }
    private val base = Paint()
    private var from = intArrayOf(0, 0, 0)
    private var to = intArrayOf(0, 0, 0)
    /** 0 = showing [from], 1 = showing [to]. */
    private var mix = 1f
    private var anim: ValueAnimator? = null
    private var url: String? = null
    /** The inputs each paint's shader was made from (a new shader only when they change, not every frame). */
    private val keys = arrayOfNulls<String>(3)

    /** Follows the playing song: call on every player change; loads the cover only when the song's art changes. */
    fun onPlayer(c: android.content.Context?) {
        if (c != null && !enabled(c)) { url = null; setColors(0, 0, 0); return }   // switched off in Settings > Appearance
        val u = Player.track?.artSmall
        if (u == url) return
        url = u
        if (u == null) { setColors(0, 0, 0); return }
        Img.load(u) { b: Bitmap? -> if (u == url) setColors(b) }
    }

    private fun setColors(b: Bitmap?) {
        if (b == null || b.isRecycled) { setColors(0, 0, 0); return }
        // (the player background's colours, MusicBackgroundEffect: main, second and most vivid, kept apart)
        val e = AlbumColorExtractor.extract(b, BlurBitmapCache.contentKey(b))
        setColors(e.primary, e.secondary, e.accent)
    }

    /** Two colours: the third (the middle glow) is their blend. */
    fun setColors(point: Int, sub: Int) = setColors(point, sub, if (point == 0 || sub == 0) point or sub else Ui.mix(point, sub, 0.5f))

    /** Crossfades from what is on screen now to [a], [b], [c] (the cover's colours; 0 = nothing). */
    fun setColors(a: Int, b: Int, c: Int) {
        if (a == to[0] && b == to[1] && c == to[2]) return
        // start from the blend on screen now
        from = IntArray(3) { blend(from[it], to[it], mix) }
        to = intArrayOf(a, b, c)
        mix = 0f
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FADE_MS
            interpolator = Ui.STANDARD
            addUpdateListener { mix = it.animatedValue as Float; invalidateSelf() }
            start()
        }
        invalidateSelf()
    }

    /** Snaps to the target (tests, first show). */
    fun finish() { anim?.end() }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val dark = Ui.dark
        val cols = IntArray(3) { blend(from[it], to[it], mix) }
        if (cols.all { Color.alpha(it) == 0 }) return
        val l = bounds.left.toFloat()
        val t = bounds.top.toFloat()
        // (user 2026-12-02 "탐색창 배경 블러 좀 더 과감하게 (삼성뮤직 원본만큼)": the whole screen in the cover's colours, as
        // Samsung Music's own player background, not a faint wash at the top: a light cast of the main colour over all
        // of it, then three wide glows in the cover's colours, each gone exactly at its radius, so nothing ends in a line)
        val lit = IntArray(3) { if (Color.alpha(cols[it]) == 0) 0 else page(cols[it], dark) }
        val first = lit.firstOrNull { it != 0 } ?: return
        base.color = Ui.alpha(first, (if (dark) BASE_DARK else BASE_LIGHT) * Color.alpha(cols.first { Color.alpha(it) != 0 }) / 255f)
        c.drawRect(l, t, l + w, t + h, base)
        val diag = Math.hypot(w.toDouble(), h.toDouble()).toFloat()
        val a = if (dark) ALPHA_DARK else ALPHA_LIGHT
        glow(c, 0, l + w * 0.10f, t, diag * 0.95f, lit[0], a * Color.alpha(cols[0]) / 255f, w, h)
        glow(c, 1, l + w * 0.95f, t + h, diag * 0.90f, lit[1], a * Color.alpha(cols[1]) / 255f, w, h)
        glow(c, 2, l + w * 1.0f, t + h * 0.42f, diag * 0.55f, lit[2], a * 0.75f * Color.alpha(cols[2]) / 255f, w, h)
    }

    private fun glow(c: Canvas, i: Int, cx: Float, cy: Float, r: Float, color: Int, a: Float, w: Float, h: Float) {
        if (color == 0 || a <= 0.004f) return
        val p = paints[i]
        val key = "$cx,$cy,$r,$color,$a"
        if (keys[i] != key) {
            keys[i] = key
            // (1 - t²)² from the middle to nothing at the radius: no slope left at the edge, no ring anywhere
            val cs = IntArray(STOPS + 1) { val u = it / STOPS.toFloat(); val q = 1f - u * u; Ui.alpha(color, a * q * q) }
            val pos = FloatArray(STOPS + 1) { it / STOPS.toFloat() }
            p.shader = RadialGradient(cx, cy, Math.max(1f, r), cs, pos, Shader.TileMode.CLAMP)
        }
        c.drawRect(bounds.left.toFloat(), bounds.top.toFloat(), bounds.left + w, bounds.top + h, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        // (user 2026-12-02 "좀 더 과감하게 (삼성뮤직 원본만큼)": was 0.40 / 0.30 at the top fading to nothing)
        const val ALPHA_DARK = 0.85f
        const val ALPHA_LIGHT = 0.90f
        /** The main colour's cast over the whole page, under the glows. */
        const val BASE_DARK = 0.55f
        const val BASE_LIGHT = 0.50f
        const val FADE_MS = 1200L
        private const val STOPS = 8
        /**
         * The page's text stays readable on the wash: light theme, a pastel at least this bright (relative luminance),
         * black text over it at 10:1 or more; dark theme, a deep colour at most this bright, white text at 8:1 or more.
         */
        const val MIN_LUM_LIGHT = 0.55
        const val MAX_LUM_DARK = 0.08

        /**
         * A cover colour as the page wash: its hue, clear but not loud. Light theme: lit up to a pastel as Samsung
         * Music's (mint, lime, teal); dark theme: deep. A grey stays grey.
         */
        @JvmStatic
        fun page(col: Int, dark: Boolean): Int {
            val h = FloatArray(3)
            Color.colorToHSV(col, h)
            val grey = h[1] < 0.12f
            if (!dark) {
                if (!grey) h[1] = (h[1] * 1.1f).coerceIn(0.38f, 0.62f)
                h[2] = 0.97f
                var v = HSV(h)
                while (lum(v) < MIN_LUM_LIGHT && h[1] > 0.05f) { h[1] -= 0.03f; v = HSV(h) }
                return v
            }
            if (!grey) h[1] = h[1].coerceIn(0.55f, 0.85f)
            h[2] = 0.60f
            var v = HSV(h)
            while (lum(v) > MAX_LUM_DARK && h[2] > 0.05f) { h[2] -= 0.02f; v = HSV(h) }
            return v
        }

        private fun HSV(h: FloatArray): Int = Color.HSVToColor(h)
        private fun lum(c: Int): Double = Backdrops.lum(Color.red(c), Color.green(c), Color.blue(c))

        /** [a] to [b] by [k]; 0 (nothing) fades in and out by its alpha. */
        private fun blend(a: Int, b: Int, k: Float): Int = when {
            a == 0 && b == 0 -> 0
            a == 0 -> Ui.alpha(b, k * Color.alpha(b) / 255f)
            b == 0 -> Ui.alpha(a, (1f - k) * Color.alpha(a) / 255f)
            else -> Ui.mix(a, b, k)
        }

        /** Settings > Appearance switch (user 2026-12-01: "앨범컬러에서 뽑아온 몇가지 색으로 그라데이션 블러 주는 옵션"); on by default. */
        const val PREF = "explore_album_wash"

        @JvmStatic
        fun enabled(c: android.content.Context): Boolean = MainActivity.prefs(c).getBoolean(PREF, true)

        /**
         * Point colour = the most colourful of the cover's four corner colours; sub colour = the one whose hue is farthest
         * from it (or the point colour itself, darker, for a single-colour cover). Both softened so the wash stays calm.
         */
        @JvmStatic
        fun pick(pal: IntArray): IntArray {
            val hsv = Array(pal.size) { FloatArray(3) }
            for (i in pal.indices) Color.colorToHSV(pal[i], hsv[i])
            var pi = 0
            for (i in pal.indices) if (hsv[i][1] * hsv[i][2] > hsv[pi][1] * hsv[pi][2]) pi = i
            var si = -1
            var best = 0f
            for (i in pal.indices) {
                if (i == pi) continue
                var d = Math.abs(hsv[i][0] - hsv[pi][0])
                if (d > 180f) d = 360f - d
                val score = d * Math.max(0.2f, hsv[i][1])
                if (score > best) { best = score; si = i }
            }
            val point = soften(hsv[pi])
            val sub = if (si < 0 || best < 12f) soften(floatArrayOf(hsv[pi][0], hsv[pi][1], hsv[pi][2] * 0.7f)) else soften(hsv[si])
            return intArrayOf(point, sub)
        }

        private fun soften(h: FloatArray): Int {
            val s = Math.min(0.75f, h[1])
            val v = Ui.clamp(h[2], 0.35f, 0.85f)
            return Color.HSVToColor(floatArrayOf(h[0], s, v))
        }
    }
}
