package android.graphics

import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.PathOp

/** Android's Rect: whole pixels. */
data class Rect(@JvmField var left: Int, @JvmField var top: Int, @JvmField var right: Int, @JvmField var bottom: Int) {
    constructor() : this(0, 0, 0, 0)
    constructor(r: Rect) : this(r.left, r.top, r.right, r.bottom)
    fun width(): Int = right - left
    fun height(): Int = bottom - top
    fun centerX(): Int = (left + right) shr 1
    fun centerY(): Int = (top + bottom) shr 1
    val isEmpty: Boolean get() = left >= right || top >= bottom
    fun set(l: Int, t: Int, r: Int, b: Int) { left = l; top = t; right = r; bottom = b }
    fun set(o: Rect) = set(o.left, o.top, o.right, o.bottom)
    fun offset(dx: Int, dy: Int) { left += dx; right += dx; top += dy; bottom += dy }
}

/** Android's RectF. */
data class RectF(@JvmField var left: Float, @JvmField var top: Float, @JvmField var right: Float, @JvmField var bottom: Float) {
    constructor() : this(0f, 0f, 0f, 0f)
    constructor(r: RectF) : this(r.left, r.top, r.right, r.bottom)
    constructor(r: Rect) : this(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
    fun width(): Float = right - left
    fun height(): Float = bottom - top
    fun centerX(): Float = (left + right) * 0.5f
    fun centerY(): Float = (top + bottom) * 0.5f
    val isEmpty: Boolean get() = !(left < right && top < bottom)
    fun set(l: Float, t: Float, r: Float, b: Float) { left = l; top = t; right = r; bottom = b }
    fun set(o: RectF) = set(o.left, o.top, o.right, o.bottom)
    fun offset(dx: Float, dy: Float) { left += dx; right += dx; top += dy; bottom += dy }
    fun inset(dx: Float, dy: Float) { left += dx; right -= dx; top += dy; bottom -= dy }
    fun contains(x: Float, y: Float): Boolean = left < right && top < bottom && x >= left && x < right && y >= top && y < bottom

    /** (Skia refuses a rectangle turned inside out; Android draws it as if sorted) */
    internal fun skia() = org.jetbrains.skia.Rect(minOf(left, right), minOf(top, bottom), maxOf(left, right), maxOf(top, bottom))
}

/** Android's Matrix, as far as the shared drawing goes: scaled and moved. */
class Matrix {
    internal var sx = 1f; internal var sy = 1f; internal var tx = 0f; internal var ty = 0f
    fun reset() { sx = 1f; sy = 1f; tx = 0f; ty = 0f }
    fun setScale(x: Float, y: Float) { sx = x; sy = y; tx = 0f; ty = 0f }
    fun setTranslate(x: Float, y: Float) { sx = 1f; sy = 1f; tx = x; ty = y }
    fun postScale(x: Float, y: Float): Boolean { sx *= x; sy *= y; tx *= x; ty *= y; return true }
    fun postTranslate(x: Float, y: Float): Boolean { tx += x; ty += y; return true }
    /** [r] is where this lays it. */
    fun mapRect(r: RectF): Boolean {
        val x0 = r.left * sx + tx; val x1 = r.right * sx + tx; val y0 = r.top * sy + ty; val y1 = r.bottom * sy + ty
        r.set(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1))
        return true
    }
    internal fun skia() = org.jetbrains.skia.Matrix33(sx, 0f, tx, 0f, sy, ty, 0f, 0f, 1f)
}

/** Android's Path. */
class Path internal constructor(private var b: PathBuilder, fill: FillType) {
    constructor() : this(PathBuilder(), FillType.WINDING)
    constructor(src: Path?) : this(if (src == null) PathBuilder() else PathBuilder(src.skia()), src?.fillType ?: FillType.WINDING)
    internal constructor(p: org.jetbrains.skia.Path) :
        this(PathBuilder(p), if (p.fillMode == PathFillMode.EVEN_ODD) FillType.EVEN_ODD else FillType.WINDING)

    enum class Direction(internal val skia: PathDirection) { CW(PathDirection.CLOCKWISE), CCW(PathDirection.COUNTER_CLOCKWISE) }
    enum class FillType(internal val skia: PathFillMode) { WINDING(PathFillMode.WINDING), EVEN_ODD(PathFillMode.EVEN_ODD) }
    enum class Op(internal val skia: PathOp) {
        DIFFERENCE(PathOp.DIFFERENCE), INTERSECT(PathOp.INTERSECT), UNION(PathOp.UNION), XOR(PathOp.XOR), REVERSE_DIFFERENCE(PathOp.REVERSE_DIFFERENCE)
    }

    var fillType: FillType = fill
        set(v) { field = v; made = null }
    private var made: org.jetbrains.skia.Path? = null

    /** The path as it is now, for Skia. */
    internal fun skia(): org.jetbrains.skia.Path = made ?: b.setFillType(fillType.skia).snapshot().also { made = it }

    private inline fun put(f: PathBuilder.() -> Unit) { made = null; b.f() }

    fun reset() { made = null; b = PathBuilder(); fillType = FillType.WINDING }
    /** (keeps nothing, as [reset], but on Android the fill type stays) */
    fun rewind() { made = null; b = PathBuilder() }
    val isEmpty: Boolean get() = skia().isEmpty
    fun moveTo(x: Float, y: Float) = put { moveTo(x, y) }
    fun lineTo(x: Float, y: Float) = put { lineTo(x, y) }
    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) = put { quadTo(x1, y1, x2, y2) }
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = put { cubicTo(x1, y1, x2, y2, x3, y3) }
    fun arcTo(oval: RectF, start: Float, sweep: Float, forceMoveTo: Boolean = false) = put { arcTo(oval.skia(), start, sweep, forceMoveTo) }
    fun close() = put { closePath() }
    fun addRect(r: RectF, dir: Direction) = put { addRect(r.skia(), dir.skia, 0) }
    fun addRect(l: Float, t: Float, r: Float, b: Float, dir: Direction) = addRect(RectF(l, t, r, b), dir)
    fun addOval(r: RectF, dir: Direction) = put { addOval(r.skia(), dir.skia, 1) }
    fun addCircle(x: Float, y: Float, radius: Float, dir: Direction) = put { addCircle(x, y, radius, dir.skia) }
    fun addRoundRect(r: RectF, rx: Float, ry: Float, dir: Direction) = put { addRRect(round(r, rx, ry), dir.skia, if (dir == Direction.CW) 6 else 7) }
    fun addPath(src: Path) { val p = src.skia(); put { addPath(p) } }

    /** This path [op] [other], put in this path. */
    fun op(other: Path, op: Op): Boolean {
        val out = org.jetbrains.skia.Path.makeCombining(skia(), other.skia(), op.skia) ?: return false
        b = PathBuilder(out)
        fillType = if (out.fillMode == PathFillMode.EVEN_ODD) FillType.EVEN_ODD else FillType.WINDING
        return true
    }

    internal companion object {
        /** A rounded rectangle, its corners made smaller together where they would not fit (as Android's). */
        fun round(r: RectF, rx: Float, ry: Float): org.jetbrains.skia.RRect {
            val s = r.skia()
            val x = rx.coerceAtLeast(0f); val y = ry.coerceAtLeast(0f)
            val k = minOf(1f, if (x > 0f) s.width / (2 * x) else 1f, if (y > 0f) s.height / (2 * y) else 1f)
            return org.jetbrains.skia.RRect.makeLTRB(s.left, s.top, s.right, s.bottom, x * k, y * k)
        }
    }
}
