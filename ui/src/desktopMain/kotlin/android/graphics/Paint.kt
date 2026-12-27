package android.graphics

import org.jetbrains.skia.Color4f
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin

/** Android's Paint. Pictures are drawn smoothed unless told otherwise, as on Android since 10. */
open class Paint(flags: Int) {
    constructor() : this(ANTI_ALIAS_FLAG)

    enum class Style(internal val skia: PaintMode) { FILL(PaintMode.FILL), STROKE(PaintMode.STROKE), FILL_AND_STROKE(PaintMode.STROKE_AND_FILL) }
    enum class Cap(internal val skia: PaintStrokeCap) { BUTT(PaintStrokeCap.BUTT), ROUND(PaintStrokeCap.ROUND), SQUARE(PaintStrokeCap.SQUARE) }
    enum class Join(internal val skia: PaintStrokeJoin) { MITER(PaintStrokeJoin.MITER), ROUND(PaintStrokeJoin.ROUND), BEVEL(PaintStrokeJoin.BEVEL) }
    enum class Align { LEFT, CENTER, RIGHT }

    /** What Skia paints with; [Canvas] uses it as it is. */
    internal val skia = org.jetbrains.skia.Paint()
    private class Shadow(val radius: Float, val sigma: Float, val dx: Float, val dy: Float, val color: Int)
    private var shadow: Shadow? = null

    var isAntiAlias: Boolean = flags and ANTI_ALIAS_FLAG != 0
        set(v) { field = v; skia.isAntiAlias = v }
    var isDither: Boolean = flags and DITHER_FLAG != 0
        set(v) { field = v; skia.isDither = v }
    var isFilterBitmap: Boolean = true
    var isFakeBoldText: Boolean = false
    init { skia.isAntiAlias = isAntiAlias; skia.isDither = isDither }

    var color: Int
        get() = skia.color
        set(v) { skia.color = v }
    var alpha: Int
        get() = skia.alpha
        set(v) { skia.alpha = v and 0xFF }
    var style: Style = Style.FILL
        set(v) { field = v; skia.mode = v.skia }
    var strokeWidth: Float
        get() = skia.strokeWidth
        set(v) { skia.strokeWidth = v }
    var strokeCap: Cap = Cap.BUTT
        set(v) { field = v; skia.strokeCap = v.skia }
    var strokeJoin: Join = Join.MITER
        set(v) { field = v; skia.strokeJoin = v.skia }
    var shader: Shader? = null
        set(v) { field = v; skia.shader = v?.skia }
    var colorFilter: ColorFilter? = null
        set(v) { field = v; skia.colorFilter = v?.skia }
    var pathEffect: PathEffect? = null
        set(v) { field = v; skia.pathEffect = v?.skia }
    var blendMode: BlendMode? = null
        set(v) { field = v; skia.blendMode = (v ?: BlendMode.SRC_OVER).skia }
    var xfermode: Xfermode? = null
        set(v) { field = v; blendMode = v?.mode }

    var textSize: Float = 12f
    var textAlign: Align = Align.LEFT
    var typeface: Typeface? = null
    /** Room between letters, in ems; [android.text.TextPaint] alone has it. */
    var letterSpacing: Float = 0f

    val shadowLayerRadius: Float get() = shadow?.radius ?: 0f
    /** The shadow of a text that paints itself. */
    internal fun textShadow() = shadow?.let { org.jetbrains.skia.paragraph.Shadow(it.color, it.dx, it.dy, it.sigma.toDouble()) }

    fun setShadowLayer(radius: Float, dx: Float, dy: Float, color: Int) {
        // (Android's blur radius as Skia's sigma: BlurMaskFilter's rule)
        shadow = if (radius <= 0f) null else Shadow(radius, 0.57735f * radius + 0.5f, dx, dy, color)
    }
    fun clearShadowLayer() { shadow = null }

    /** Draws [f] with this paint, its shadow first (Android draws the shape itself twice, the first blurred and moved). */
    internal fun draw(c: org.jetbrains.skia.Canvas, f: org.jetbrains.skia.Canvas.(org.jetbrains.skia.Paint) -> Unit) {
        val s = shadow
        if (s != null) {
            val p = skia.makeClone()
            // (an opaque shadow colour fades with the paint, a see-through one is as given)
            p.color = if (s.color ushr 24 == 255) (s.color and 0xFFFFFF) or (skia.alpha shl 24) else s.color
            p.shader = null
            p.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, s.sigma, true)
            c.save()
            c.translate(s.dx, s.dy)
            c.f(p)
            c.restore()
        }
        c.f(skia)
    }

    internal fun font(): org.jetbrains.skia.Font = org.jetbrains.skia.Font((typeface ?: Typeface.DEFAULT).skia, textSize).also {
        it.isSubpixel = true
        it.isEmboldened = isFakeBoldText || typeface?.fakeBold == true
    }

    open fun measureText(text: String): Float = font().measureTextWidth(text, skia)

    fun getTextBounds(text: String, start: Int, end: Int, bounds: Rect) {
        val r = font().measureText(text.substring(start, end), skia)
        bounds.set(kotlin.math.floor(r.left).toInt(), kotlin.math.floor(r.top).toInt(), kotlin.math.ceil(r.right).toInt(), kotlin.math.ceil(r.bottom).toInt())
    }

    fun reset() {
        skia.reset()
        shadow = null
        isAntiAlias = true; isDither = false; isFilterBitmap = true; isFakeBoldText = false
        color = Color.BLACK
        style = Style.FILL; strokeWidth = 0f; strokeCap = Cap.BUTT; strokeJoin = Join.MITER
        shader = null; colorFilter = null; pathEffect = null; xfermode = null
        textSize = 12f; textAlign = Align.LEFT; typeface = null; letterSpacing = 0f
    }

    companion object {
        const val ANTI_ALIAS_FLAG = 1
        const val FILTER_BITMAP_FLAG = 2
        const val DITHER_FLAG = 4
    }
}

open class Shader internal constructor(private val made: org.jetbrains.skia.Shader) {
    /** As a paint takes it, at the time it is given to the paint. */
    internal open val skia: org.jetbrains.skia.Shader get() = laid
    private var laid = made
    open fun setLocalMatrix(m: Matrix?) { laid = if (m == null) made else made.makeWithLocalMatrix(m.skia()) }

    enum class TileMode(internal val skia: FilterTileMode) {
        CLAMP(FilterTileMode.CLAMP), REPEAT(FilterTileMode.REPEAT), MIRROR(FilterTileMode.MIRROR), DECAL(FilterTileMode.DECAL)
    }
    internal companion object {
        fun gradient(colors: IntArray, at: FloatArray?, tile: TileMode) = Gradient(
            Gradient.Colors(Array(colors.size) { Color4f(colors[it]) }, at, tile.skia, org.jetbrains.skia.ColorSpace.sRGB),
            Gradient.Interpolation(inPremul = Gradient.Interpolation.InPremul.YES))
    }
}

class LinearGradient(x0: Float, y0: Float, x1: Float, y1: Float, colors: IntArray, positions: FloatArray?, tile: TileMode) :
    Shader(org.jetbrains.skia.Shader.makeLinearGradient(x0, y0, x1, y1, gradient(colors, positions, tile))) {
    constructor(x0: Float, y0: Float, x1: Float, y1: Float, color0: Int, color1: Int, tile: TileMode) :
        this(x0, y0, x1, y1, intArrayOf(color0, color1), null, tile)
}

class RadialGradient(cx: Float, cy: Float, radius: Float, colors: IntArray, stops: FloatArray?, tile: TileMode) :
    Shader(org.jetbrains.skia.Shader.makeRadialGradient(cx, cy, radius, gradient(colors, stops, tile))) {
    constructor(cx: Float, cy: Float, radius: Float, center: Int, edge: Int, tile: TileMode) : this(cx, cy, radius, intArrayOf(center, edge), null, tile)
}

/** A picture as a paint, smoothed (whatever [filterMode] says), going on past its edges as [x] and [y] say. */
class BitmapShader(b: Bitmap, x: TileMode, y: TileMode) :
    Shader(b.image().makeShader(x.skia, y.skia, org.jetbrains.skia.SamplingMode.LINEAR, null)) {
    var filterMode: Int = FILTER_MODE_LINEAR
    companion object { const val FILTER_MODE_LINEAR = 2 }
}

/** Two as one: [a] is what is there and [b] what comes over it, by [mode]. As on Android it follows them to where they are laid later. */
class ComposeShader(private val a: Shader, private val b: Shader, private val mode: BlendMode) : Shader(join(a, b, mode)) {
    private var place: org.jetbrains.skia.Matrix33? = null
    override val skia: org.jetbrains.skia.Shader get() = join(a, b, mode).let { s -> place?.let { s.makeWithLocalMatrix(it) } ?: s }
    override fun setLocalMatrix(m: Matrix?) { place = m?.skia() }
    private companion object { fun join(a: Shader, b: Shader, mode: BlendMode) = org.jetbrains.skia.Shader.makeBlend(mode.skia, a.skia, b.skia) }
}

enum class BlendMode(internal val skia: org.jetbrains.skia.BlendMode) {
    CLEAR(org.jetbrains.skia.BlendMode.CLEAR), SRC(org.jetbrains.skia.BlendMode.SRC), DST(org.jetbrains.skia.BlendMode.DST),
    SRC_OVER(org.jetbrains.skia.BlendMode.SRC_OVER), DST_OVER(org.jetbrains.skia.BlendMode.DST_OVER),
    SRC_IN(org.jetbrains.skia.BlendMode.SRC_IN), DST_IN(org.jetbrains.skia.BlendMode.DST_IN),
    SRC_OUT(org.jetbrains.skia.BlendMode.SRC_OUT), DST_OUT(org.jetbrains.skia.BlendMode.DST_OUT), PLUS(org.jetbrains.skia.BlendMode.PLUS),
}

object PorterDuff {
    enum class Mode(internal val blend: BlendMode) {
        CLEAR(BlendMode.CLEAR), SRC(BlendMode.SRC), SRC_OVER(BlendMode.SRC_OVER), SRC_IN(BlendMode.SRC_IN), DST_IN(BlendMode.DST_IN), DST_OUT(BlendMode.DST_OUT)
    }
}
open class Xfermode internal constructor(internal val mode: BlendMode)
class PorterDuffXfermode(mode: PorterDuff.Mode) : Xfermode(mode.blend)

open class PathEffect internal constructor(internal val skia: org.jetbrains.skia.PathEffect)
class CornerPathEffect(radius: Float) : PathEffect(org.jetbrains.skia.PathEffect.makeCorner(radius))

open class ColorFilter internal constructor(internal val skia: org.jetbrains.skia.ColorFilter)
class ColorMatrixColorFilter(m: ColorMatrix) : ColorFilter(org.jetbrains.skia.ColorFilter.makeMatrix(m.skia()))

/** Android's ColorMatrix: 4 rows of 5, the last of each added on a scale of 255. */
class ColorMatrix() {
    val array: FloatArray = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
    constructor(src: FloatArray) : this() { src.copyInto(array, 0, 0, 20) }

    fun setSaturation(sat: Float) {
        val r = 0.213f * (1 - sat); val g = 0.715f * (1 - sat); val b = 0.072f * (1 - sat)
        floatArrayOf(r + sat, g, b, 0f, 0f, r, g + sat, b, 0f, 0f, r, g, b + sat, 0f, 0f, 0f, 0f, 0f, 1f, 0f).copyInto(array)
    }

    /** This matrix, then [after]. */
    fun postConcat(after: ColorMatrix) {
        val a = after.array; val b = array.copyOf()
        for (row in 0 until 4) for (col in 0 until 5) {
            var v = if (col == 4) a[row * 5 + 4] else 0f
            for (k in 0 until 4) v += a[row * 5 + k] * b[k * 5 + col]
            array[row * 5 + col] = v
        }
    }

    internal fun skia(): org.jetbrains.skia.ColorMatrix =
        org.jetbrains.skia.ColorMatrix(FloatArray(20) { if (it % 5 == 4) array[it] / 255f else array[it] })
}

/** Android's Typeface: the system's own letters by family and weight. */
class Typeface internal constructor(internal val skia: org.jetbrains.skia.Typeface?, internal val family: String?, internal val weight: Int, internal val fakeBold: Boolean) {
    companion object {
        const val NORMAL = 0
        /**
         * Windows' fonts, the first that has a letter draws it. Japanese before Korean: Malgun Gothic has some of a Japanese title's
         * characters and not others, which then stood in two hands within one word. No language misses one of the two weights.
         */
        val FAMILIES = listOf("Segoe UI", "Yu Gothic UI", "Malgun Gothic", "Microsoft YaHei UI", "Microsoft JhengHei UI")
        const val BOLD = 1
        @JvmField val DEFAULT: Typeface = make(null, 400)
        @JvmField val DEFAULT_BOLD: Typeface = make(null, 700)
        @JvmField val MONOSPACE: Typeface = make("Consolas", 400)

        private fun make(family: String?, weight: Int): Typeface {
            val style = org.jetbrains.skia.FontStyle(org.jetbrains.skia.FontWeight(weight), org.jetbrains.skia.FontWidth.NORMAL, org.jetbrains.skia.FontSlant.UPRIGHT)
            val fonts = org.jetbrains.skia.FontMgr.default
            val t = fonts.matchFamilyStyle(family ?: "Segoe UI", style) ?: fonts.legacyMakeTypeface("", style)
            return Typeface(t, family, weight, weight >= 600 && t?.isBold != true)
        }

        @JvmStatic fun create(family: String?, style: Int): Typeface = make(family, if (style and BOLD != 0) 700 else 400)
        @JvmStatic fun create(family: Typeface?, style: Int): Typeface = create(family?.family, style)
        @JvmStatic fun create(family: Typeface?, weight: Int, italic: Boolean): Typeface = make(family?.family, weight)
    }
}
