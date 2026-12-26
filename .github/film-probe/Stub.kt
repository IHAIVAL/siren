package com.oneuibook.siren.next.share
import android.graphics.*
import kotlin.math.*
internal object ShareCard { const val W = 1080; class Over(val picture: Bitmap, val at: RectF); class Plan(val h: Int) }
/** In place of the real one (it needs the whole app; Robolectric tests it): a bar that grows over the time, a white square from 1.0 s to 1.2 s; open where the clip is. */
internal class ShareMotion(val plan: ShareCard.Plan, val length: Float, val clipAt: RectF? = null) {
    class Frame(val x: Int, val flash: Boolean) { fun same(o: Frame) = x == o.x && flash == o.flash }
    val frames = (length * FPS).roundToInt()
    fun frame(i: Int) = at(if (i >= frames - 1) length else i / FPS)
    fun at(s: Float) = min(s, length).let { Frame((1080 * it / length).toInt(), it >= 0.999f && it < 1.199f) }
    inner class Brush { fun draw(c: Canvas, f: Frame) {
        if (clipAt == null) c.drawColor(0xFF204080.toInt()) else c.drawRect(0f, plan.h * 0.6f, 1080f, plan.h.toFloat(), Paint().apply { color = 0xA3000000.toInt() })
        c.drawRect(0f, plan.h * 0.7f, f.x.toFloat(), plan.h * 0.8f, Paint().apply { color = -1 })
        if (f.flash) c.drawRect(300f, 200f, 780f, 600f, Paint().apply { color = -1 })
    } }
    companion object { const val FPS = 30f }
}
