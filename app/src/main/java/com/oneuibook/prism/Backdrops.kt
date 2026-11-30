package com.oneuibook.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * U1 8: background candidates for the user to pick from (11 대기 3). The ones not picked are removed afterwards; until
 * then [full] and [stage] stay at the current look ([FULL_NOW], [STAGE_NOW]) and the pictures set them.
 *
 * 8.1, the moving background of the full window: A no light shafts (cover colours and the slowly turning wash only),
 * B the shafts kept but soft on every side at half strength, C the large blurred cover and dark edges only.
 * 8.2, behind lyrics / queue: A a diagonal gradient of the cover's colours with a soft glow from the cover's side,
 * B the large blurred cover, darkened, turning into the plain stage colour towards the right.
 */
object Backdrops {
    const val FULL_NOW = 0
    const val FULL_A = 1
    const val FULL_B = 2
    const val FULL_C = 3
    @JvmField var full = FULL_NOW

    const val STAGE_NOW = 0
    const val STAGE_A = 1
    const val STAGE_B = 2
    @JvmField var stage = STAGE_NOW

    /**
     * 8.1 B: one light shaft from ([ox], [oy]) at [ang] ± [spread] (radians), its colours across it like the current one
     * but fading to nothing towards both sides and along its [len], so it has no edge anywhere; [a] is its peak opacity.
     */
    @JvmStatic
    fun softBeam(c: Canvas, p: Paint, rect: RectF, ox: Float, oy: Float, ang: Double, spread: Double, len: Float, a: Float, spectrum: IntArray) {
        val half = spread * 1.8
        val twoPi = 2 * PI
        var a0 = (ang - half) % twoPi
        if (a0 < 0) a0 += twoPi
        val f0 = (a0 / twoPi).toFloat()
        val f1 = (f0 + (2 * half / twoPi).toFloat()).coerceAtMost(0.999f)
        val n = 9
        val cols = IntArray(n + 2)
        val pos = FloatArray(n + 2)
        cols[0] = 0; pos[0] = 0f
        for (i in 0 until n) {
            val t = i / (n - 1f)
            val k = sin(PI * t).toFloat().pow(2)
            val col = sample(spectrum, t)
            cols[i + 1] = Ui.alpha(col, a * k)
            pos[i + 1] = f0 + (f1 - f0) * t
        }
        cols[n + 1] = 0; pos[n + 1] = 1f
        val across = SweepGradient(ox, oy, cols, pos)
        val along = RadialGradient(ox, oy, len, intArrayOf(0xFFFFFFFF.toInt(), 0x99FFFFFF.toInt(), 0x00FFFFFF),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        p.shader = ComposeShader(across, along, PorterDuff.Mode.DST_IN)
        p.alpha = 255
        p.isDither = true
        c.drawRect(rect, p)
        p.shader = null
    }

    /** 8.2 A: the cover's colours along the diagonal, dark enough for white lyrics, with a soft glow from the cover's side. */
    @JvmStatic
    fun stageA(c: Canvas, p: Paint, rect: RectF, edgeX: Float, pal: IntArray, base: Int) {
        val c0 = forLyrics(pal[0])
        val c1 = forLyrics(pal[2])
        val baseL = forLyrics(base)
        p.isDither = true
        p.alpha = 255
        p.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(c0, c1, baseL), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(rect, p)
        val glow = forLyrics(pal[1])
        p.shader = RadialGradient(edgeX, rect.centerY(), max(rect.width(), rect.height()) * 0.55f,
            intArrayOf(Ui.alpha(glow, 0.55f), Ui.alpha(glow, 0.18f), Ui.alpha(glow, 0f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(rect, p)
        p.shader = null
    }

    /** 8.2 B: the large blurred cover, darkened, becoming the plain stage colour [base] towards the right. */
    @JvmStatic
    fun stageB(c: Canvas, p: Paint, rect: RectF, soft: Bitmap?, base0: Int, m: Matrix) {
        val base = forLyrics(base0)
        p.shader = null
        p.alpha = 255
        p.color = base
        c.drawRect(rect, p)
        if (soft != null && !soft.isRecycled) {
            val s = max(rect.width(), rect.height()) / soft.width * 1.3f
            m.reset()
            m.postTranslate(-soft.width / 2f, -soft.height / 2f)
            m.postScale(s, s)
            m.postTranslate(rect.left + rect.width() * 0.35f, rect.centerY())
            p.isFilterBitmap = true
            c.save()
            c.clipRect(rect)
            c.drawBitmap(soft, m, p)
            c.restore()
            // (dark enough that the dimmer lyric lines keep 3:1 even over a white cover)
            p.color = 0xD6000000.toInt()
            c.drawRect(rect, p)
        }
        p.isDither = true
        p.shader = LinearGradient(rect.left, 0f, rect.right, 0f, intArrayOf(Ui.alpha(base, 0f), Ui.alpha(base, 0.35f), base),
            floatArrayOf(0.2f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(rect, p)
        p.shader = null
    }

    /** [col] darkened until white text on it has at least 4.5:1 contrast. */
    @JvmStatic
    fun forWhite(col: Int): Int {
        var r = (col shr 16) and 0xFF
        var g = (col shr 8) and 0xFF
        var b = col and 0xFF
        var guard = 0
        while (1.05 / (lum(r, g, b) + 0.05) < 4.5 && guard++ < 60) {
            r = (r * 0.92f).toInt(); g = (g * 0.92f).toInt(); b = (b * 0.92f).toInt()
        }
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Opacity of the lyrics' lines after the current one (white): the dimmest text the backgrounds must carry at 3:1. */
    const val DIM_LINE_ALPHA = 0x5C

    /** [col] darkened until the current lyric line (white) has 4.5:1 and the next lines (white at [DIM_LINE_ALPHA]) 3:1. */
    @JvmStatic
    fun forLyrics(col: Int): Int {
        var c0 = forWhite(col)
        var guard = 0
        while (contrast(Ui.mix(c0, 0xFFFFFFFF.toInt(), DIM_LINE_ALPHA / 255f), c0) < 3.0 && guard++ < 60) {
            val r = (((c0 shr 16) and 0xFF) * 0.9f).toInt()
            val g = (((c0 shr 8) and 0xFF) * 0.9f).toInt()
            val b = ((c0 and 0xFF) * 0.9f).toInt()
            c0 = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return c0
    }

    /** Relative luminance (WCAG) of an sRGB colour. */
    @JvmStatic
    fun lum(r: Int, g: Int, b: Int): Double {
        fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)
    }

    /** Contrast ratio between two opaque colours. */
    @JvmStatic
    fun contrast(a: Int, b: Int): Double {
        val la = lum((a shr 16) and 0xFF, (a shr 8) and 0xFF, a and 0xFF)
        val lb = lum((b shr 16) and 0xFF, (b shr 8) and 0xFF, b and 0xFF)
        return (max(la, lb) + 0.05) / (kotlin.math.min(la, lb) + 0.05)
    }

    private fun sample(cols: IntArray, t: Float): Int {
        val x = t.coerceIn(0f, 1f) * (cols.size - 1)
        val i = x.toInt().coerceAtMost(cols.size - 2)
        return Ui.mix(cols[i], cols[i + 1], x - i)
    }
}
