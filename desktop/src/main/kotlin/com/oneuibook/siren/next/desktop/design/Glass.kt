package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/*
 * A MOCK-UP (user 12-25 12:57 KST "PC 앱 시안 만들기"), not part of the app: the playing cover behind the whole window, the left menu
 * and the play bar as panes of glass on it. The idea is Glassify's (github.com/noa-panfil/Glassify); none of its code is here.
 * [Glass.way] is OFF everywhere but where the pictures are drawn. Nothing here blurs while the window is drawn: two pictures are made
 * when the cover changes, a quarter of the window large (docs/PC_FOUNDATION_PLAN.md 4.3), and everything else only draws them.
 */

/** How much of it there is. [sheet]: how solid the page's and the right panel's sheets stay. */
enum class GlassWay(val sheet: Float) { OFF(1f), BARS(0.95f), HALF(0.72f), ALL(0.42f) }

object Glass { var way by mutableStateOf(GlassWay.OFF) }

/** The cover as the window's ground ([back]) and, softer still, as what is seen through a pane ([pane]), for a window of [room] px. */
@Immutable
class GlassGround(val back: ImageBitmap, val pane: ImageBitmap, val room: IntSize, val dark: Boolean)

internal val LocalGlass = compositionLocalOf<GlassGround?> { null }

internal object GlassMaking {
    /** The brightest a dark theme's ground gets, the darkest a light one's: the quieter letters keep 4.5 to 1 on it. */
    private const val DARK_MOST = 0.055
    private const val LIGHT_LEAST = 0.52
    private const val LONGEST = 1080

    fun of(cover: Bitmap, room: IntSize, dark: Boolean): GlassGround {
        val k = 4f.coerceAtLeast(max(room.width, room.height) / LONGEST.toFloat())
        val w = (room.width / k).roundToInt().coerceAtLeast(16)
        val h = (room.height / k).roundToInt().coerceAtLeast(16)
        val from = Image.makeFromBitmap(cover)
        fun one(soft: Float, colour: Float, veil: Float) = veiled(blurred(from, w, h, soft, colour), dark, veil).asComposeImageBitmap()
        return GlassGround(one(0.045f, if (dark) 1.2f else 1.35f, if (dark) 0.40f else 0.30f), one(0.10f, if (dark) 1.35f else 1.6f, if (dark) 0.32f else 0.36f), room, dark)
    }

    /** The cover over all of [w]×[h] and a little more, blurred by [soft] of the longer side. */
    private fun blurred(from: Image, w: Int, h: Int, soft: Float, colour: Float): Bitmap {
        val to = Surface.makeRasterN32Premul(w, h)
        val side = max(w, h) * 1.2f
        val sigma = max(w, h) * soft
        val paint = Paint().apply {
            colorFilter = ColorFilter.makeMatrix(saturation(colour))
            imageFilter = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
        }
        to.canvas.drawImageRect(from, Rect.makeWH(from.width.toFloat(), from.height.toFloat()), Rect.makeXYWH((w - side) / 2f, (h - side) / 2f, side, side), SamplingMode.LINEAR, paint, true)
        return Bitmap.makeFromImage(to.makeImageSnapshot())
    }

    private fun saturation(s: Float): ColorMatrix {
        val r = 0.2126f * (1 - s); val g = 0.7152f * (1 - s); val b = 0.0722f * (1 - s)
        return ColorMatrix(r + s, g, b, 0f, 0f, r, g + s, b, 0f, 0f, r, g, b + s, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
    }

    private fun lum(c: Int, veil: Float, dark: Boolean): Double {
        fun ch(v: Int): Double { val x = (v / 255.0) * (1 - veil) + if (dark) 0.0 else veil.toDouble(); return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }

    /** [b] under black (or white) as thick as its brightest (darkest) spot needs, and never thinner than [least]. */
    private fun veiled(b: Bitmap, dark: Boolean, least: Float): Bitmap {
        val spots = (0 until 32).flatMap { x -> (0 until 20).map { y -> b.getColor((x * (b.width - 1)) / 31, (y * (b.height - 1)) / 19) } }
        val worst = if (dark) spots.maxBy { lum(it, 0f, true) } else spots.minBy { lum(it, 0f, false) }
        var veil = least
        while (veil < 0.96f && if (dark) lum(worst, veil, true) > DARK_MOST else lum(worst, veil, false) < LIGHT_LEAST) veil += 0.01f
        val v = (veil * 255).roundToInt()
        org.jetbrains.skia.Canvas(b).drawRect(Rect.makeWH(b.width.toFloat(), b.height.toFloat()), Paint().apply { color = (v shl 24) or if (dark) 0 else 0xFFFFFF })
        return b
    }
}

/** The ground for [art] in a window of [room] px, made beside the window's own thread; null while there is none and with [Glass.way] off. */
@Composable
internal fun rememberGlass(art: Art?, room: IntSize, dark: Boolean): GlassGround? {
    var made by remember { mutableStateOf<GlassGround?>(null) }
    val way = Glass.way
    LaunchedEffect(art, room, dark, way == GlassWay.OFF) {
        made = if (way == GlassWay.OFF || art == null || room.width < 16) null else withContext(Dispatchers.Default) { GlassMaking.of(art.cover.asImageBitmap().asSkiaBitmap(), room, dark) }
    }
    return made
}

/** The window's own ground: one cover becomes the next one without the window going dark between them. */
@Composable
internal fun GlassBack(g: GlassGround?) = Crossfade(g, Modifier.fillMaxSize(), tween(450), label = "glass") { x ->
    if (x != null) Canvas(Modifier.fillMaxSize()) { drawImage(x.back, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.High) }
}

/** What lies on a pane so that it stands out of the ground, and the light along its rim. */
internal fun Look.paneTint(): Color = if (dark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.42f)
private fun Look.rim() = Brush.verticalGradient(if (dark) listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f)) else listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.45f)))

/** A pane of [shape] over the window's ground, with [tint] on it; it only draws its part of the picture that is there already. */
@Composable
internal fun Modifier.pane(shape: Shape, tint: Color, rim: Boolean = true): Modifier {
    val g = LocalGlass.current ?: return this
    val look = LocalLook.current
    var at by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { at = it.positionInRoot() }.clip(shape).drawBehind {
        drawImage(g.pane, dstOffset = IntOffset(-at.x.roundToInt(), -at.y.roundToInt()), dstSize = g.room, filterQuality = FilterQuality.High)
        drawRect(tint)
    }.then(if (rim) Modifier.border(1.dp, look.rim(), shape) else Modifier)
}

/** A field's or a small button's ground: [plain], and on glass a little light. */
@Composable
internal fun Look.onGlass(plain: Color): Color = if (LocalGlass.current == null) plain else if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.60f)

/** The accent over a cover's colours, which may be its own: lighter on a dark one, deeper on a light one, by [much]. */
internal fun glassAccent(accent: Color, dark: Boolean, much: Float) = lerp(accent, if (dark) Color.White else Color.Black, if (dark) much else much * 0.6f)

/** The quieter letters over a cover: nearer to the full ones than on a plain ground. */
internal fun glassSecond(dark: Boolean) = if (dark) Color(0xFFC6C6CC) else Color(0xFF47474C)
