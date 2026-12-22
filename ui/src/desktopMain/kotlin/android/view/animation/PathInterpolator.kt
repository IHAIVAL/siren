package android.view.animation

import android.animation.TimeInterpolator
import androidx.compose.animation.core.CubicBezierEasing

/** Android's PathInterpolator: along a cubic curve from (0, 0) to (1, 1). */
class PathInterpolator(x1: Float, y1: Float, x2: Float, y2: Float) : TimeInterpolator {
    private val curve = CubicBezierEasing(x1, y1, x2, y2)
    override fun getInterpolation(input: Float): Float = curve.transform(input.coerceIn(0f, 1f))
}
