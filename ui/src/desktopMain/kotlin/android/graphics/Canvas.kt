package android.graphics

import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.SamplingMode

/** Android's Canvas: over a [Bitmap]'s pixels, or over the canvas Compose is drawing the window with. */
class Canvas private constructor(private val c: org.jetbrains.skia.Canvas, private val on: Bitmap?) {
    constructor(b: Bitmap) : this(org.jetbrains.skia.Canvas(b.forCanvas()), b)
    constructor(window: org.jetbrains.skia.Canvas) : this(window, null)

    val width: Int get() = on?.width ?: c.localClipBounds.width.toInt()
    val height: Int get() = on?.height ?: c.localClipBounds.height.toInt()

    /** (What is drawn small and made larger where the graphics card would not do it alone: on a PC there may be none.) */
    val isHardwareAccelerated: Boolean get() = false

    /** For Compose and for a text's rows, which paint by themselves. */
    internal fun raw(): org.jetbrains.skia.Canvas { on?.writing(); return c }

    private fun paint(p: Paint, f: org.jetbrains.skia.Canvas.(org.jetbrains.skia.Paint) -> Unit) { on?.writing(); p.draw(c, f) }

    fun save(): Int = c.save()
    fun restore() { c.restore() }
    fun restoreToCount(n: Int) { c.restoreToCount(n) }
    fun saveLayer(r: RectF?, p: Paint?): Int = if (r == null) c.saveLayer(c.localClipBounds, p?.skia) else c.saveLayer(r.skia(), p?.skia)
    fun saveLayer(l: Float, t: Float, r: Float, b: Float, p: Paint?): Int = saveLayer(RectF(l, t, r, b), p)
    fun saveLayerAlpha(r: RectF?, alpha: Int): Int = saveLayer(r, Paint().also { it.alpha = alpha })
    fun saveLayerAlpha(l: Float, t: Float, r: Float, b: Float, alpha: Int): Int = saveLayerAlpha(RectF(l, t, r, b), alpha)

    fun translate(x: Float, y: Float) { c.translate(x, y) }
    fun scale(x: Float, y: Float) { c.scale(x, y) }
    fun scale(x: Float, y: Float, px: Float, py: Float) { c.translate(px, py); c.scale(x, y); c.translate(-px, -py) }
    fun rotate(deg: Float) { c.rotate(deg) }
    fun rotate(deg: Float, px: Float, py: Float) { c.rotate(deg, px, py) }

    // (whether anything is left to draw in, as Android answers)
    private fun left(): Boolean = c.localClipBounds.let { it.width > 0f && it.height > 0f }
    fun clipRect(r: RectF): Boolean { c.clipRect(r.skia()); return left() }
    fun clipRect(l: Float, t: Float, r: Float, b: Float): Boolean = clipRect(RectF(l, t, r, b))
    fun clipOutRect(r: RectF): Boolean { c.clipRect(r.skia(), ClipMode.DIFFERENCE); return left() }
    fun clipPath(p: Path): Boolean { c.clipPath(p.skia(), true); return left() }

    fun drawColor(color: Int) { on?.writing(); c.drawPaint(org.jetbrains.skia.Paint().also { it.color = color }) }
    fun drawRect(r: RectF, p: Paint) = paint(p) { drawRect(r.skia(), it) }
    fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Paint) = drawRect(RectF(l, t, r, b), p)
    fun drawRect(r: Rect, p: Paint) = drawRect(RectF(r), p)
    fun drawRoundRect(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float, p: Paint) = drawRoundRect(RectF(l, t, r, b), rx, ry, p)
    fun drawRoundRect(r: RectF, rx: Float, ry: Float, p: Paint) = paint(p) { drawRRect(Path.round(r, rx, ry), it) }
    fun drawOval(r: RectF, p: Paint) = paint(p) { drawOval(r.skia(), it) }
    fun drawCircle(x: Float, y: Float, radius: Float, p: Paint) { if (radius > 0f) paint(p) { drawCircle(x, y, radius, it) } }
    fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, p: Paint) = paint(p) { drawLine(x0, y0, x1, y1, it) }
    fun drawPath(path: Path, p: Paint) = paint(p) { drawPath(path.skia(), it) }
    fun drawArc(oval: RectF, start: Float, sweep: Float, useCenter: Boolean, p: Paint) = paint(p) {
        val r = oval.skia(); drawArc(r.left, r.top, r.right, r.bottom, start, sweep, useCenter, it)
    }

    fun drawBitmap(b: Bitmap, src: Rect?, dst: RectF, p: Paint?) {
        val from = if (src == null) org.jetbrains.skia.Rect.makeWH(b.width.toFloat(), b.height.toFloat())
            else org.jetbrains.skia.Rect(src.left.toFloat(), src.top.toFloat(), src.right.toFloat(), src.bottom.toFloat())
        on?.writing()
        c.drawImageRect(b.image(), from, dst.skia(), sampling(p), p?.skia, true)
    }
    fun drawBitmap(b: Bitmap, src: Rect?, dst: Rect, p: Paint?) = drawBitmap(b, src, RectF(dst), p)
    fun drawBitmap(b: Bitmap, x: Float, y: Float, p: Paint?) = drawBitmap(b, null, RectF(x, y, x + b.width, y + b.height), p)
    fun drawBitmap(b: Bitmap, m: Matrix, p: Paint?) {
        c.save()
        c.concat(m.skia())
        drawBitmap(b, 0f, 0f, p)
        c.restore()
    }

    fun drawText(text: String, x: Float, y: Float, p: Paint) {
        val f = p.font()
        val w = if (p.textAlign == Paint.Align.LEFT) 0f else f.measureTextWidth(text, p.skia)
        val at = when (p.textAlign) { Paint.Align.LEFT -> x; Paint.Align.CENTER -> x - w / 2f; Paint.Align.RIGHT -> x - w }
        paint(p) { drawString(text, at, y, f, it) }
    }

    internal companion object {
        val NEAREST: SamplingMode = FilterMipmap(FilterMode.NEAREST, MipmapMode.NONE)
        val LINEAR: SamplingMode = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
        /** For a file decoded smaller. */
        val SHRINK: SamplingMode = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
        private fun sampling(p: Paint?) = if (p?.isFilterBitmap == true) LINEAR else NEAREST
    }
}
