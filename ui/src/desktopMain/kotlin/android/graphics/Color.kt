package android.graphics

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Android's Color: ARGB in one Int, and the same sums as Skia's for hue, saturation and value. */
object Color {
    const val BLACK = 0xFF000000.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val TRANSPARENT = 0

    @JvmStatic fun alpha(c: Int): Int = c ushr 24
    @JvmStatic fun red(c: Int): Int = (c shr 16) and 0xFF
    @JvmStatic fun green(c: Int): Int = (c shr 8) and 0xFF
    @JvmStatic fun blue(c: Int): Int = c and 0xFF
    @JvmStatic fun rgb(r: Int, g: Int, b: Int): Int = BLACK or (r shl 16) or (g shl 8) or b
    @JvmStatic fun argb(a: Int, r: Int, g: Int, b: Int): Int = (a shl 24) or (r shl 16) or (g shl 8) or b

    @JvmStatic fun colorToHSV(c: Int, hsv: FloatArray) = RGBToHSV(red(c), green(c), blue(c), hsv)

    @JvmStatic
    fun RGBToHSV(r: Int, g: Int, b: Int, hsv: FloatArray) {
        val lo = min(r, min(g, b))
        val hi = max(r, max(g, b))
        val d = hi - lo
        val v = hi / 255f
        if (d == 0) { hsv[0] = 0f; hsv[1] = 0f; hsv[2] = v; return }
        val h = when (hi) {
            r -> (g - b) / d.toFloat()
            g -> 2f + (b - r) / d.toFloat()
            else -> 4f + (r - g) / d.toFloat()
        } * 60f
        hsv[0] = if (h < 0f) h + 360f else h
        hsv[1] = d / hi.toFloat()
        hsv[2] = v
    }

    @JvmStatic fun HSVToColor(hsv: FloatArray): Int = HSVToColor(0xFF, hsv)

    @JvmStatic
    fun HSVToColor(alpha: Int, hsv: FloatArray): Int {
        val s = hsv[1].coerceIn(0f, 1f)
        val v = hsv[2].coerceIn(0f, 1f)
        val vb = (v * 255f).roundToInt()
        if (s <= 1f / 4096f) return argb(alpha, vb, vb, vb)
        val hx = if (hsv[0] < 0f || hsv[0] >= 360f) 0f else hsv[0] / 60f
        val w = hx.toInt()
        val f = hx - w
        val p = ((1f - s) * v * 255f).roundToInt()
        val q = ((1f - s * f) * v * 255f).roundToInt()
        val t = ((1f - s * (1f - f)) * v * 255f).roundToInt()
        return when (w) {
            0 -> argb(alpha, vb, t, p)
            1 -> argb(alpha, q, vb, p)
            2 -> argb(alpha, p, vb, t)
            3 -> argb(alpha, p, q, vb)
            4 -> argb(alpha, t, p, vb)
            else -> argb(alpha, vb, p, q)
        }
    }
}
