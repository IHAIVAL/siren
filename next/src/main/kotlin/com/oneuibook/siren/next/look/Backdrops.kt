package com.oneuibook.siren.next.look

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.pow

/**
 * U1 8: the backgrounds the user picked (A for both, 2026-11-30). The full window's moving background (8.1 A) is drawn
 * by `NowPlaying.drawPrismLight` without light shafts; behind lyrics / queue (8.2 A) is [stage].
 */
object Backdrops {
    /** 8.2 A: the cover's colours along the diagonal, dark enough for white lyrics, with a soft glow from the cover's side. */
    @JvmStatic
    fun stage(c: Canvas, p: Paint, rect: RectF, edgeX: Float, pal: IntArray, base: Int) {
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
    const val DIM_LINE_ALPHA = 0x99

    /** [col] darkened until the current lyric line (white) has 4.5:1 and the next lines (white at [DIM_LINE_ALPHA]) 3:1. */
    @JvmStatic
    fun forLyrics(col: Int): Int {
        var c0 = forWhite(col)
        var guard = 0
        // (a little over 3:1: the drawn backdrop is dithered and blended, a pixel or two can come out a shade lighter)
        while (contrast(Ui.mix(c0, 0xFFFFFFFF.toInt(), DIM_LINE_ALPHA / 255f), c0) < 3.1 && guard++ < 60) {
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
}
