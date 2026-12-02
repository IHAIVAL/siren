package com.oneuibook.prism

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF

/**
 * MusicBackgroundEffect: the glows ([GlowConfig]) over the blur, each its own radial gradient drawn over the whole
 * background. The glows are see-through ([GlowGradientGenerator]'s strengths, at most 45%), so the blurred cover always
 * shows through them. Their shaders are made once per glow and size, not per frame.
 */
class GlowBackgroundLayer {
    private val paint = Paint(Paint.DITHER_FLAG)
    /** Shaders by glow config and size (the playing cover and the one fading out). */
    private val shaders = object : java.util.LinkedHashMap<String, List<RadialGradient>>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<RadialGradient>>?): Boolean = size > 4
    }

    fun draw(c: Canvas, rect: RectF, glow: GlowConfig, alpha: Float) {
        if (alpha <= 0.004f) return
        val w = rect.width()
        val h = rect.height()
        if (w < 1f || h < 1f) return
        val key = "${System.identityHashCode(glow)}|${glow.hashCode()}|${rect.left}|${rect.top}|$w|$h"
        val list = shaders.getOrPut(key) {
            glow.spots(w, h).map { GlowGradientGenerator.shader(it, rect.left, rect.top, w, h) }
        }
        paint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        for (s in list) {
            paint.shader = s
            c.drawRect(rect, paint)
        }
        paint.shader = null
    }
}
