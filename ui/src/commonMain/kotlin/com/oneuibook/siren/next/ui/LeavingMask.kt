package com.oneuibook.siren.next.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.hypot

/**
 * How a leaving face goes under [ArtChange]'s styles: its opacity, and the mask that wipes what it has drawn. One for the phone's
 * player, the PC's and the demo in the settings. The face draws into an offscreen layer of its own.
 */
class LeavingMask {
    /** null before Android 13: the blotches fade there instead. */
    private val shader = if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(Dissolve.AGSL) }.getOrNull() else null

    fun alpha(style: ArtChange.Style, t: Float): Float = if (style == ArtChange.Style.BLOTCH && shader == null) 1f - Dissolve.curve(t) else ArtChange.leavingAlpha(style, t)

    /**
     * After the face is drawn: at the straight progress [t] of [d]. [stage]: the part of this layer that changes, px; [middle]: the
     * cover's, [across]: its width, which has [Dissolve.CELLS] blotches.
     */
    fun DrawScope.wipe(d: Dissolve, t: Float, stage: Rect, middle: Offset, across: Float) {
        when (d.style) {
            ArtChange.Style.IRIS -> {
                val far = listOf(stage.topLeft, stage.topRight, stage.bottomLeft, stage.bottomRight).maxOf { hypot(it.x - middle.x, it.y - middle.y) }
                val edge = ArtChange.irisEdge(t, far)
                val outer = edge + ArtChange.IRIS_SOFT * far
                if (outer <= 0.5f) return
                val stops = if (edge >= 0f) arrayOf(0f to Color.Transparent, edge / outer to Color.Transparent, 1f to Color.Black)
                    else arrayOf(0f to Color.Black.copy(alpha = (-edge / (outer - edge)).coerceIn(0f, 1f)), 1f to Color.Black)
                drawRect(Brush.radialGradient(*stops, center = middle, radius = outer), blendMode = BlendMode.DstIn)
            }
            ArtChange.Style.WIPE -> {
                val e = ArtChange.wipeEdge(t)
                fun x(k: Float) = Offset(stage.left + (if (d.dir < 0) 1f - k else k) * stage.width, 0f)
                drawRect(Brush.linearGradient(0f to Color.Black, 1f to Color.Transparent, start = x(e), end = x(e + ArtChange.WIPE_SOFT)), blendMode = BlendMode.DstIn)
            }
            ArtChange.Style.BLOTCH -> if (shader != null && Build.VERSION.SDK_INT >= 33) {
                val cw = across.coerceAtLeast(1f)
                shader.setFloatUniform("size", cw, size.height)
                shader.setFloatUniform("th", Dissolve.threshold(Dissolve.curve(t)))
                shader.setFloatUniform("seed", d.seed)
                // (2.0.1 D9: this picture's own noise quantiles, so the wiped share follows the progress)
                val q = d.knots(size.width / cw * Dissolve.CELLS, size.height / cw * Dissolve.CELLS)
                shader.setFloatUniform("qa", q[0], q[1], q[2], q[3])
                shader.setFloatUniform("qb", q[4], q[5], q[6], q[7])
                shader.setFloatUniform("q8", q[8])
                shader.setFloatUniform("cells", Dissolve.CELLS)
                shader.setFloatUniform("soft", Dissolve.SOFT)
                drawRect(ShaderBrush(shader), blendMode = BlendMode.DstIn)
            }
            else -> {}
        }
    }
}
