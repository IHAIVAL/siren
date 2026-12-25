package com.oneuibook.siren.next.desktop.design

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap as Pixels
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
 * The playing song's cover as the window's ground (docs/PC_FOUNDATION_PLAN.md 4.3): blurred behind everything, and softer still through
 * the panes that lie on it: the menu, the play bar, the page's sheet and the right panel's. Nothing is blurred while the window is drawn:
 * a cover's pictures are made once ([CoverGround.of]), small, whatever the window's size and theme, and everything else only draws them.
 */

/** One cover as the ground itself ([back]) and as what is seen through a pane ([pane]), for either theme; squares of [CoverGround.SIDE] px. */
internal class CoverGround private constructor(private val pictures: List<ImageBitmap>, private val spots: List<Int>) {
    fun back(dark: Boolean) = pictures[if (dark) 0 else 1]
    fun pane(dark: Boolean) = pictures[if (dark) 2 else 3]
    /** Of the same picture, though each song has its own copy of its album's. */
    fun same(other: CoverGround?) = other != null && other.spots == spots

    companion object {
        const val SIDE = 240
        /** How much larger than the window's longer side the cover is drawn: its own edges stay outside. */
        const val OVER = 1.2f
        /** The brightest a spot of the dark theme's ground and of what its panes show gets, the darkest one of the light theme's: the quieter letters keep 4.5 to 1. */
        private const val BACK_MOST = 0.055
        private const val PANE_MOST = 0.040
        private const val LIGHT_LEAST = 0.52
        private const val BACK_SOFT = 0.0375f
        private const val PANE_SOFT = 0.083f

        fun of(cover: Bitmap): CoverGround = Image.makeFromBitmap(cover.asImageBitmap().asSkiaBitmap()).use { from ->
            fun one(soft: Float, colour: Float, veil: Float, dark: Boolean, edge: Double) = veiled(blurred(from, soft, colour), dark, veil, edge)
            val all = listOf(one(BACK_SOFT, 1.2f, 0.40f, true, BACK_MOST), one(BACK_SOFT, 1.35f, 0.30f, false, LIGHT_LEAST),
                one(PANE_SOFT, 1.35f, 0.32f, true, PANE_MOST), one(PANE_SOFT, 1.6f, 0.36f, false, LIGHT_LEAST))
            CoverGround(all.map { it.asComposeImageBitmap() }, spots(all[0]))
        }

        private fun blurred(from: Image, soft: Float, colour: Float): Pixels {
            val all = Rect.makeWH(SIDE.toFloat(), SIDE.toFloat())
            val paint = Paint().apply {
                colorFilter = ColorFilter.makeMatrix(saturation(colour))
                imageFilter = ImageFilter.makeBlur(SIDE * soft, SIDE * soft, FilterTileMode.CLAMP)
            }
            return Surface.makeRasterN32Premul(SIDE, SIDE).use { to ->
                to.canvas.drawImageRect(from, Rect.makeWH(from.width.toFloat(), from.height.toFloat()), all, SamplingMode.LINEAR, paint, true)
                to.makeImageSnapshot().use { Pixels.makeFromImage(it) }
            }
        }

        private fun saturation(s: Float): ColorMatrix {
            val r = 0.2126f * (1 - s); val g = 0.7152f * (1 - s); val b = 0.0722f * (1 - s)
            return ColorMatrix(r + s, g, b, 0f, 0f, r, g + s, b, 0f, 0f, r, g, b + s, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        }

        private fun spots(b: Pixels) = (0 until SIDE step 8).flatMap { x -> (0 until SIDE step 8).map { y -> b.getColor(x, y) } }

        private fun light(c: Int, veil: Float, dark: Boolean): Double {
            fun ch(v: Int): Double { val x = v / 255.0 * (1 - veil) + if (dark) 0.0 else veil.toDouble(); return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
            return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
        }

        /** [b] under black (white in the light theme) as thick as its brightest (darkest) spot needs for [edge], and never thinner than [least]. */
        private fun veiled(b: Pixels, dark: Boolean, least: Float, edge: Double): Pixels {
            val worst = if (dark) spots(b).maxBy { light(it, 0f, true) } else spots(b).minBy { light(it, 0f, false) }
            var veil = least
            while (veil < 0.98f && if (dark) light(worst, veil, true) > edge else light(worst, veil, false) < edge) veil += 0.01f
            org.jetbrains.skia.Canvas(b).drawRect(Rect.makeWH(SIDE.toFloat(), SIDE.toFloat()), Paint().apply { color = ((veil * 255).roundToInt() shl 24) or if (dark) 0 else 0xFFFFFF })
            // (one that may still change is copied each time it is drawn)
            return b.setImmutable()
        }
    }
}

/**
 * What lies behind the whole window: a cover, or the theme's own colour where there is none. One goes over into the next; one that comes
 * while another is still coming waits for it, and of several that wait only the last is ever shown, so quick skipping neither jumps nor piles up.
 */
@Stable
internal class WindowGround {
    /** The window, px. */
    var room by mutableStateOf(IntSize.Zero)
    /** What is to be there. */
    var next by mutableStateOf<CoverGround?>(null)
    private var from by mutableStateOf<CoverGround?>(null)
    private var to by mutableStateOf<CoverGround?>(null)
    private val step = Animatable(1f)

    /** A cover is there, or still going. */
    val covered: Boolean get() = from != null || to != null
    /** What it has come to rest on; null too while one goes over into another. */
    val shown: CoverGround? get() = to.takeIf { from === to }
    /** How much of a cover there is, 0 to 1. Read where it is drawn. */
    val much: Float get() { val a = if (from != null) 1f else 0f; return a + ((if (to != null) 1f else 0f) - a) * step.value }

    private var last: Pair<Bitmap, CoverGround>? = null

    /** The ground of [cover], made beside the window's thread; the one there is where it is the same picture. */
    suspend fun of(cover: Bitmap): CoverGround {
        last?.let { (of, made) -> if (of === cover) return made }
        val made = withContext(Dispatchers.Default) { CoverGround.of(cover) }
        return (next?.takeIf { made.same(it) } ?: made).also { last = cover to it }
    }

    /** Brings [next] in, one after another, for as long as the window is there. */
    suspend fun follow() {
        // (a window that went away in the middle of one)
        step.snapTo(1f)
        from = to
        snapshotFlow { next }.collect(::bring)
    }

    private suspend fun bring(n: CoverGround?) {
        if (n === to) return
        step.snapTo(0f)
        to = n
        step.animateTo(1f, tween(Times.GROUND))
        from = n
    }

    /** The window's part from [at] on. [pane]: as it is seen through one. */
    fun DrawScope.fill(at: Offset, look: Look, pane: Boolean) {
        val a = from
        val b = to
        val t = step.value
        if (a == null || b == null) drawRect(look.plain)
        fun one(g: CoverGround, alpha: Float) {
            val side = max(room.width, room.height) * CoverGround.OVER
            drawImage(if (pane) g.pane(look.dark) else g.back(look.dark), dstOffset = IntOffset(((room.width - side) / 2f - at.x).roundToInt(), ((room.height - side) / 2f - at.y).roundToInt()),
                dstSize = IntSize(side.roundToInt(), side.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Low)
        }
        if (a != null && t < 1f) one(a, if (b == null) 1f - t else 1f)
        if (b != null) one(b, t)
    }

    companion object {
        /** How long the last song's cover waits for the next one's, ms. */
        const val LATE = 1500L
    }
}

/** The theme's own ground, on a page with a colour of its own too. */
private val Look.plain get() = if (page == null) bg else Look(dark).bg

internal val LocalGround = staticCompositionLocalOf<WindowGround?> { null }

/** Keeps [ground] at the playing song's [cover]. [coming]: there will be one, but it is not read yet. */
@Composable
internal fun GroundFollows(ground: WindowGround, cover: Bitmap?, coming: Boolean) {
    LaunchedEffect(ground, cover, coming) {
        if (cover == null && coming) delay(WindowGround.LATE)
        ground.next = cover?.let { ground.of(it) }
    }
    LaunchedEffect(ground) { ground.follow() }
}

/** The ground itself over all of the window, [room] px large. */
@Composable
internal fun GroundBack(ground: WindowGround, room: IntSize, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    SideEffect { ground.room = room }
    Canvas(modifier.fillMaxSize()) { with(ground) { if (covered) fill(Offset.Zero, look, pane = false) } }
}

/** A pane of [shape] on the window's ground with [tint] on it (told how much of a cover there is); nothing of what else lies under it shows. */
@Composable
internal fun Modifier.pane(shape: Shape, rim: Boolean = true, tint: (Float) -> Color): Modifier {
    val ground = LocalGround.current
    val look = LocalLook.current
    var at by remember { mutableStateOf(Offset.Zero) }
    val edge = if (ground?.covered == true) look.shine() else SolidColor(look.cardRim)
    return (if (ground == null) this else onGloballyPositioned { at = it.positionInRoot() }).clip(shape).drawBehind {
        if (ground == null) drawRect(look.plain) else with(ground) { fill(at, look, pane = true) }
        drawRect(tint(ground?.much ?: 0f))
    }.then(if (rim) Modifier.border(1.dp, edge, shape) else Modifier)
}

/** The light along a pane's rim. */
private fun Look.shine() = Brush.verticalGradient(if (dark) listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f)) else listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.45f)))

/** What lies on the menu's pane and the play bar's, so that they stand out of the ground. */
internal val Look.paneTint: Color get() = Color.White.copy(alpha = if (dark) 0.055f else 0.42f)

/** What lies on a sheet's: solid without a cover, and with one still most of it. */
internal fun Look.sheetTint(much: Float): Color = card.copy(alpha = 1f - 0.28f * much)

/** This look over a cover: its quieter letters nearer to the full ones, its accent, which may be one of the cover's own colours, away from it by [much]. */
internal fun Look.overCover(much: Float): Look = copy(second = if (dark) Color(0xFFC6C6CC) else Color(0xFF47474C), accent = if (dark) lerp(accent, Color.White, much) else lerp(accent, Color.Black, much * 0.6f))

/** The ground of a field or of a small button, [plain] where no cover is behind it. */
@Composable
internal fun Look.small(plain: Color): Color = if (LocalGround.current?.covered != true) plain else Color.White.copy(alpha = if (dark) 0.08f else 0.60f)
