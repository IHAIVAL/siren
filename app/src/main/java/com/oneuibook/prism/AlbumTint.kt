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
 * Siren D, Explore (user 2026-12-01 "그래" to: a subtle wash at the top of the Explore page in the playing album's point
 * colour and sub colour, fading into the page background further down, low opacity, slow crossfade when the song changes,
 * so it never fights the covers on the page).
 *
 * Drawn behind the whole page, fixed to the screen (the background of the page's scroll view, so it stays put while the
 * page scrolls): the point colour glows from the top left and the sub colour from the bottom right, each fading to
 * nothing across the screen, so there is no edge anywhere (user 2026-12-02 "그라데이션 전체 화면으로 적용": the wash had
 * stopped in a hard line under the first section).
 */
class AlbumTint : Drawable() {
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private var from = intArrayOf(0, 0)
    private var to = intArrayOf(0, 0)
    /** 0 = showing [from], 1 = showing [to]. */
    private var mix = 1f
    private var anim: ValueAnimator? = null
    private var url: String? = null
    /** The inputs each paint's shader was made from (a new shader only when they change, not every frame). */
    private val keys = HashMap<Shader, String>()

    /** Follows the playing song: call on every player change; loads the cover only when the song's art changes. */
    fun onPlayer(c: android.content.Context?) {
        if (c != null && !enabled(c)) { url = null; setColors(0, 0); return }   // switched off in Settings > Appearance
        val u = Player.track?.artSmall
        if (u == url) return
        url = u
        if (u == null) { setColors(0, 0); return }
        Img.load(u) { b: Bitmap? -> if (u == url) setColors(b) }
    }

    private fun setColors(b: Bitmap?) {
        if (b == null) { setColors(0, 0); return }
        val pc = pick(Img.palette(b))
        setColors(pc[0], pc[1])
    }

    /** Crossfades from what is on screen now to [point]/[sub] (0 = nothing). */
    fun setColors(point: Int, sub: Int) {
        if (point == to[0] && sub == to[1]) return
        // start from the blend on screen now
        from = intArrayOf(Ui.mix(from[0], to[0], mix), Ui.mix(from[1], to[1], mix))
        to = intArrayOf(point, sub)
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
        val a = if (Ui.dark) ALPHA_DARK else ALPHA_LIGHT
        val point = Ui.mix(from[0], to[0], mix)
        val sub = Ui.mix(from[1], to[1], mix)
        if (Color.alpha(point) == 0 && Color.alpha(sub) == 0) return
        // each glow reaches across the screen and is gone exactly at its radius, so nothing ends in a line
        val diag = Math.hypot(w.toDouble(), h.toDouble()).toFloat()
        glow(c, pointPaint, bounds.left + w * 0.12f, bounds.top.toFloat(), diag * 0.85f, point, a, w, h)
        glow(c, subPaint, bounds.left + w * 0.88f, bounds.bottom.toFloat(), diag * 0.75f, sub, a * 0.85f, w, h)
    }

    private fun glow(c: Canvas, p: Paint, cx: Float, cy: Float, r: Float, color: Int, a: Float, w: Float, h: Float) {
        if (Color.alpha(color) == 0) return
        val strong = Ui.alpha(color, a * Color.alpha(color) / 255f)
        val mid = Ui.alpha(color, a * 0.45f * Color.alpha(color) / 255f)
        val key = "$cx,$cy,$r,$strong,$mid"
        val last = p.shader?.let { keys[it] }
        if (last != key) {
            p.shader?.let { keys.remove(it) }
            val sh = RadialGradient(cx, cy, r, intArrayOf(strong, mid, strong and 0xFFFFFF),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            keys[sh] = key
            p.shader = sh
        }
        c.drawRect(bounds.left.toFloat(), bounds.top.toFloat(), bounds.left + w, bounds.top + h, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        // (user 2026-12-01: the wash was hard to see; a little stronger)
        const val ALPHA_DARK = 0.40f
        const val ALPHA_LIGHT = 0.30f
        const val FADE_MS = 1200L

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
