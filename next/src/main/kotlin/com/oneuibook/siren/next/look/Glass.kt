package com.oneuibook.siren.next.look

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Frosted glass, the old app's Glass.java (user 12-01: "glass" means a frosted blur, not a refracting liquid glass):
 * the pages behind the floating chrome are drawn into one layer ([Backdrop]); each glass surface draws that layer again,
 * a quarter the size, blurred (at least 22dp) with the colours lifted (saturation ×1.5, +15), clipped to its shape,
 * under half a frost of the theme's colour, the cover's colours washed in from two corners, and a hairline in the light
 * theme. Android 12 and 13 draw a moving surface flat instead (old movingBlurOk), as do canvases without a backdrop.
 */
class Backdrop {
    /** The pages, recorded every time they are drawn; set from a composable ([androidx.compose.ui.graphics.rememberGraphicsLayer]). */
    var layer: GraphicsLayer? = null
    var recorded = false
}

/** What the menus and sheets over the whole app are glass over: the app under them, and the cover's wash colours. */
class GlassBack(val back: Backdrop, val wash: List<Int>?)

/** Set over the layers that float above the recorded app (menus, sheets); null inside it, where glass would draw itself. */
val LocalGlassBack = androidx.compose.runtime.staticCompositionLocalOf<GlassBack?> { null }

/** Draws the content as before and records it into [b] for the glass above it (old Glass.Backdrop). */
fun Modifier.backdropOf(b: Backdrop): Modifier = drawWithContent {
    val l = b.layer
    if (l == null) { drawContent(); return@drawWithContent }
    l.record { this@drawWithContent.drawContent() }
    b.recorded = true
    drawLayer(l)
}

object Glass {
    /** Old Design.BLUR_DOWNSAMPLE: the blur runs on a copy this many times smaller per side. */
    const val DOWNSAMPLE = 4f
    const val SATURATION = 1.5f
    const val LIFT = 15f
    /** The wash's strength at its brightest corner (old WASH_DARK / WASH_LIGHT). */
    const val WASH_DARK = 0.30f
    const val WASH_LIGHT = 0.20f
    /** Old Design.NON_BLUR_LG / HAIRLINE_DP. */
    const val FLAT_A = 0.96f
    const val HAIRLINE = 0.5f

    val movingBlurOk = Build.VERSION.SDK_INT >= 34

    /** The bars' tint at the default glass level (old Ui.barTint, glassT 0.5). */
    fun barTint(dark: Boolean) = Color(if (dark) 0x801C1C1E else 0x80FAFAFC)

    /** What goes over the blur: about half a frost of the theme's own grey (old Ui.gTint). */
    fun overBlur(tint: Color, dark: Boolean): Color {
        val a = (tint.alpha * 255f).roundToInt()
        if (a >= 242) return tint
        return Color(if (dark) 0xFF3A3A3D else 0xFFFCFCFF).copy(alpha = max(a, 0x80) / 255f)
    }

    /** A cover colour made to show in the wash (old Glass.washColour: saturation 0.48–0.88, brightness 0.58–0.88). */
    fun washColour(c: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c, hsv)
        if (hsv[1] >= 0.12f) hsv[1] = hsv[1].coerceIn(0.48f, 0.88f)
        hsv[2] = hsv[2].coerceIn(0.58f, 0.88f)
        return android.graphics.Color.HSVToColor(hsv)
    }

    private var effectFor = -1f
    private var effect: androidx.compose.ui.graphics.RenderEffect? = null

    private fun effect(radiusPx: Float): androidx.compose.ui.graphics.RenderEffect {
        effect?.let { if (effectFor == radiusPx) return it }
        val sat = ColorMatrix().apply { setSaturation(SATURATION) }
        sat.postConcat(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, LIFT, 0f, 1f, 0f, 0f, LIFT, 0f, 0f, 1f, 0f, LIFT, 0f, 0f, 0f, 1f, 0f)))
        val e = RenderEffect.createChainEffect(
            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(sat)),
            RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)).asComposeRenderEffect()
        effect = e; effectFor = radiusPx
        return e
    }

    /**
     * One glass surface (old Glass.Surface.draw): [shape] and its [bounds] in this scope's pixels, the backdrop drawn at
     * this scope's origin. [blurLayer] is the surface's own layer for the blurred copy.
     */
    fun DrawScope.frost(
        back: Backdrop?, blurLayer: GraphicsLayer?, shape: Path, bounds: Rect, tint: Color, dark: Boolean,
        blurDp: Float, padDp: Float, alpha: Float = 1f, moving: Boolean = true, wash: List<Int>? = null,
        washScale: Float = 1f, shadow: Float = 0.16f,
        /** [tint] as given over the blur (a dark card over a light backdrop), not the theme's frost (old rawTint). */
        rawTint: Boolean = false,
        /** Where the backdrop's origin is in this scope (px). */
        backAt: Offset = Offset.Zero,
    ) {
        if (alpha <= 0.001f || bounds.width < 1f || bounds.height < 1f) return
        val dp = density
        if (shadow > 0f) drawIntoCanvas { c ->
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.color = 0x01FFFFFF
            p.setShadowLayer(14f * dp, 0f, 4f * dp, Color.Black.copy(alpha = min(1f, shadow * alpha * (if (dark) 2.2f else 1f))).toArgb())
            c.nativeCanvas.drawPath(shape.asAndroidPath(), p)
        }
        val src = back?.layer
        val hw = src != null && back.recorded && blurLayer != null && (!moving || movingBlurOk)
        if (hw) {
            val pad = blurDp * dp * 2f + padDp * dp
            val ds = 1f / DOWNSAMPLE
            val ox = bounds.left - pad
            val oy = bounds.top - pad
            val w = max(1, ceil((bounds.width + pad * 2f) * ds).toInt())
            val h = max(1, ceil((bounds.height + pad * 2f) * ds).toInt())
            blurLayer!!.renderEffect = effect(max(blurDp, 22f) * dp * ds)
            blurLayer.alpha = alpha
            blurLayer.record(IntSize(w, h)) {
                scale(ds, ds, Offset.Zero) { translate(-ox + backAt.x, -oy + backAt.y) { drawLayer(src!!) } }
            }
            clipPath(shape) {
                translate(ox, oy) { scale(DOWNSAMPLE, DOWNSAMPLE, Offset.Zero) { drawLayer(blurLayer) } }
            }
            drawPath(shape, if (rawTint) tint else overBlur(tint, dark), alpha = alpha)
        } else {
            val base = if (rawTint) tint.copy(alpha = 1f) else lerpColor(Color(if (dark) 0xFF010102 else 0xFFF2F2F5), tint.copy(alpha = 1f), 0.55f)
            drawPath(shape, base, alpha = FLAT_A * alpha)
        }
        // the cover's colours from two corners: the point colour from the bottom left, the second from the top right
        if (wash != null && wash.size >= 2) clipPath(shape) {
            val wa = min(0.85f, (if (dark) WASH_DARK else WASH_LIGHT) * washScale) * alpha
            val rad = max(bounds.width, bounds.height)
            val a = Color(washColour(wash[0])); val b = Color(washColour(wash[1]))
            drawRect(Brush.radialGradient(listOf(a, a.copy(alpha = 0f)), Offset(bounds.left + bounds.width * 0.12f, bounds.bottom), rad * 0.95f),
                bounds.topLeft, bounds.size, alpha = wa)
            drawRect(Brush.radialGradient(listOf(b, b.copy(alpha = 0f)), Offset(bounds.right - bounds.width * 0.1f, bounds.top), rad * 0.8f),
                bounds.topLeft, bounds.size, alpha = wa * 0.75f)
        }
        if (!dark) drawPath(shape, Color(0x12000000).copy(alpha = 0x12 / 255f * alpha), style = Stroke(max(1f, HAIRLINE * dp)))
    }

    private fun lerpColor(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k,
        a.blue + (b.blue - a.blue) * k, 1f)
}
