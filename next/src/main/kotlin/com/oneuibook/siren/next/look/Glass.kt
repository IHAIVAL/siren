package com.oneuibook.siren.next.look

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Frosted glass, the old app's Glass.java (user 12-01: "glass" means a frosted blur, not a refracting liquid glass),
 * drawn by the Haze library (user 12-06, b32 item 14): what is behind the floating chrome is a Haze source
 * ([dev.chrisbanes.haze.hazeSource] on a [HazeState]); each glass surface ([glass]) is that source blurred (at least
 * 22dp) with the colours lifted (saturation x1.5, +15), clipped to its shape, under half a frost of the theme's colour,
 * the cover's colours washed in from two corners, and a hairline in the light theme. Android 12 and 13 draw a moving
 * surface flat instead (old movingBlurOk), as do surfaces with nothing recorded behind them.
 */

/** MOCK ONLY (bottom-bar-edge rig): the bar's backdrop and its blurred picture, window sized. */
object GlassMock {
    var back: HazeState? = null
    var image by androidx.compose.runtime.mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
}

/** What the menus and sheets over the whole app are glass over: the app under them, and the cover's wash colours. */
class GlassBack(val back: HazeState, val wash: List<Int>?)

/** Set over the layers that float above the recorded app (menus, sheets); null inside it, where glass would draw itself. */
val LocalGlassBack = androidx.compose.runtime.staticCompositionLocalOf<GlassBack?> { null }

/**
 * One glass surface (old Glass.Surface.draw) behind this node's content: [shape] over [back] blurred [blurDp].
 * [alpha] is read as it is drawn.
 */
@Composable
fun Modifier.glass(
    back: HazeState?, shape: Shape, tint: Color, dark: Boolean, blurDp: Float,
    alpha: () -> Float = { 1f }, moving: Boolean = true, wash: List<Int>? = null, washScale: Float = 1f, shadow: Float = 0.16f,
    /** [tint] as given over the blur (a dark card over a light backdrop), not the theme's frost (old rawTint). */
    rawTint: Boolean = false,
): Modifier {
    val blurred = back != null && (!moving || Glass.movingBlurOk)
    val a = rememberUpdatedState(alpha)
    val style = remember(blurDp) {
        HazeBlurStyle {
            blurRadius(max(blurDp, Glass.MIN_BLUR).dp)
            noiseFactor(0f)
            colorEffects(Glass.LIFTED)
            alpha(a.value().coerceIn(0f, 1f))
        }
    }
    val input = remember(back) { back?.let { HazeInput.Sources(it) } }
    val mock = back != null && back === GlassMock.back
    var mockAt by remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    return this
        .drawWithContent {
            val k = a.value()
            if (k <= 0.001f) { drawContent(); return@drawWithContent }
            val outline = shape.createOutline(size, layoutDirection, this)
            if (shadow > 0f) drawIntoCanvas { c ->
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                p.color = 0x01FFFFFF
                p.setShadowLayer(14f * density, 0f, 4f * density, Color.Black.copy(alpha = min(1f, shadow * k * (if (dark) 2.2f else 1f))).toArgb())
                c.nativeCanvas.drawPath(outline.path().asAndroidPath(), p)
            }
            drawContent()
            if (!dark) drawOutline(outline, Color(0x12000000).copy(alpha = 0x12 / 255f * k), style = Stroke(max(1f, Glass.HAIRLINE * density)))
        }
        .clip(shape)
        // (the blur runs on the smallest copy Haze offers, half a side: the old Glass blurred a quarter-size copy, and
        // Haze's default of 0.79 a side cost frames in the menus and under the bars; Ally frame times 12-06)
        // MOCK ONLY (bottom-bar-edge rig, never to main): the test window is drawn in software, where Haze's blur does
        // not show, so the rig hands the blurred copy of what is behind (same radius, same colour lift) as a picture
        .then(if (mock) Modifier.onGloballyPositioned { mockAt = it.positionInRoot() }.drawBehind {
            GlassMock.image?.let { drawImage(it, androidx.compose.ui.geometry.Offset(-mockAt.x, -mockAt.y)) }
        // (the rig's other glass, home's cards over the page's smooth wash: no Haze, which paints a grey ground in software)
        } else if (GlassMock.back != null) Modifier else if (blurred && input != null) Modifier.hazeBlur(input, style, performanceMode = HazePerformanceMode.Performance) else Modifier)
        .drawBehind {
            val k = a.value()
            if (k <= 0.001f) return@drawBehind
            if (blurred) drawRect(if (rawTint) tint else Glass.overBlur(tint, dark), alpha = k)
            else drawRect(if (rawTint) tint.copy(alpha = 1f) else Glass.flat(tint, dark), alpha = Glass.FLAT_A * k)
            // the cover's colours from two corners: the point colour from the bottom left, the second from the top right
            if (wash != null && wash.size >= 2) {
                val wa = min(0.85f, (if (dark) Glass.WASH_DARK else Glass.WASH_LIGHT) * washScale) * k
                val rad = max(size.width, size.height)
                val c1 = Color(Glass.washColour(wash[0])); val c2 = Color(Glass.washColour(wash[1]))
                drawRect(Brush.radialGradient(listOf(c1, c1.copy(alpha = 0f)), Offset(size.width * 0.12f, size.height), rad * 0.95f), alpha = wa)
                drawRect(Brush.radialGradient(listOf(c2, c2.copy(alpha = 0f)), Offset(size.width * 0.9f, 0f), rad * 0.8f), alpha = wa * 0.75f)
            }
        }
}

/**
 * The one frosted material (2.5.1 design C, user's spec 12-11): the bottom bar's glass as it already was, shared as is by
 * the tab pill, the music bar and home's cards, so none of them sets a blur, saturation, tint or rim of its own: the
 * bars' tint ([Glass.barTint]) over the blur at [Glass.MIN_BLUR] (22dp) with the colours lifted ([Glass.SATURATION]),
 * the light theme's hairline, the same in both themes by the same rule. [alpha], [moving], [wash] and [shadow] are where
 * the surface is and how it shows, not the material.
 */
@Composable
fun Modifier.frosted(
    back: HazeState?, shape: Shape, dark: Boolean,
    alpha: () -> Float = { 1f }, moving: Boolean = true, wash: List<Int>? = null, shadow: Float = 0.16f,
): Modifier = glass(back, shape, Glass.barTint(dark), dark, Glass.MIN_BLUR, alpha, moving, wash, shadow = shadow)

private fun Outline.path(): Path = when (this) {
    is Outline.Generic -> path
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
    is Outline.Rectangle -> Path().apply { addRect(rect) }
}

object Glass {
    const val SATURATION = 1.5f
    const val LIFT = 15f
    /** The least blur a glass surface has (old Glass: max(blur, 22dp)). */
    const val MIN_BLUR = 22f
    /** The wash's strength at its brightest corner (old WASH_DARK / WASH_LIGHT). */
    const val WASH_DARK = 0.30f
    const val WASH_LIGHT = 0.20f
    /** Old Design.NON_BLUR_LG / HAIRLINE_DP. */
    const val FLAT_A = 0.96f
    const val HAIRLINE = 0.5f

    val movingBlurOk = Build.VERSION.SDK_INT >= 34

    /** The blurred copy's colours: saturation x1.5, every channel +15 (old Glass's colour matrix). */
    internal val LIFTED: List<HazeColorEffect> = listOf(HazeColorEffect.colorFilter(ColorFilter.colorMatrix(
        ColorMatrix().apply { setToSaturation(SATURATION); this[0, 4] = LIFT; this[1, 4] = LIFT; this[2, 4] = LIFT })))

    /** A surface without a blur behind it (old non-blur glass): the tint mixed into the theme's ground. */
    internal fun flat(tint: Color, dark: Boolean) = lerpColor(Color(if (dark) 0xFF010102 else 0xFFF2F2F5), tint.copy(alpha = 1f), 0.55f)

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

    private fun lerpColor(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k,
        a.blue + (b.blue - a.blue) * k, 1f)
}
