package com.oneuibook.siren.next.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Mirror
import com.oneuibook.siren.next.look.MirrorCanvas
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * How a video's mirror comes on with the distance from its picture's edge: the cover's own sheet's rule ([MirrorCanvas.at]),
 * in covers, so the sheet it lies over and this are one mirror, the one standing still and the other moving. Where a side
 * has no room there is nothing of it.
 */
internal object MirrorFall {
    /** Blurred copies the mirror mixes between, spaced by the square of their place as the sheet's. */
    const val LEVELS = 5

    /** Which copies stand at [d] covers from the edge: 0 the sharp one … [LEVELS] − 1 the most blurred. */
    fun level(d: Float): Float = sqrt(Mirror.blurCurve(d / MirrorCanvas.LENGTH)) * (LEVELS - 1)
    /** The blur of copy [i], in covers. */
    fun blur(i: Int): Float { val q = i / (LEVELS - 1f); return MirrorCanvas.BLUR_MAX * q * q }
    /** How much of copy [i] lies over the more blurred ones at [d]. */
    fun over(i: Int, d: Float): Float = (i + 1 - level(d)).coerceIn(0f, 1f)
    fun dark(d: Float): Float = MirrorCanvas.DARK_END * Mirror.blurCurve(d / MirrorCanvas.LENGTH)

    private fun smooth(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
    /** What is left of the sheet [d] covers from the cover itself. */
    private fun rim(d: Float) = 1f - smooth((d - MirrorCanvas.MELT_FROM) / (MirrorCanvas.REACH - MirrorCanvas.MELT_FROM))

    /**
     * Over and under the picture, [d] covers from its edge with [room] covers there to the pane's: the sheet's rim and look/Stage's
     * alongMelt ([melt] of the way).
     */
    fun along(d: Float, room: Float, melt: Float): Float =
        rim(d) * (1f - smooth(d / max(0.001f, max(room * melt, min(room, 0.75f)))))

    /** Beside it: look/Stage's sideMelt where there is [open] room, and the sheet's rim, which counts from the cover ([beside] covers in). */
    fun aside(d: Float, room: Float, open: Boolean, beside: Float): Float =
        rim(d + beside) * (if (open) 1f - smooth((d / max(0.001f, room) - 0.5f) / 0.5f) else 1f)

    /** The places of a gradient's stops from an edge outwards, thicker near it (0..1 of the way). */
    val WAY = FloatArray(17) { i -> val t = i / 16f; t * t }
}

/**
 * One axis of the mirror: [a] and [b] the picture's edges on it, [size] the box's length (all in the same unit), [cover] the
 * unit [MirrorFall] counts in. [stops] gives a gradient along it: the value at the distance from the nearer edge.
 */
internal class MirrorAxis(val a: Float, val b: Float, val size: Float, val cover: Float) {
    val before: Float get() = max(0f, a) / cover
    val after: Float get() = max(0f, size - b) / cover

    fun stops(color: (d: Float, room: Float) -> Color): Array<Pair<Float, Color>> {
        val out = ArrayList<Pair<Float, Color>>(36)
        fun at(x: Float) = (x / size).coerceIn(0f, 1f)
        if (a > 0f) for (i in MirrorFall.WAY.indices.reversed()) { val w = MirrorFall.WAY[i]; out += at(a - a * w) to color(before * w, before) }
        else out += 0f to color(0f, 0f)
        if (b < size) for (w in MirrorFall.WAY) out += at(b + (size - b) * w) to color(after * w, after)
        else out += 1f to color(0f, 0f)
        return out.toTypedArray()
    }
}

/**
 * A song's own video going on past its edges: the picture as it is now, turned over at each edge, blurring, darkening and
 * melting away with the distance as the cover's sheet does ([MirrorFall]). It lies on that sheet, under the picture, and is
 * drawn again with each picture of the video ([beat]) at a [SMALL]th of its size, on the graphics chip alone.
 *
 * [fit]: the picture's box; [cover] its middle square; [stage] what is drawn of the mirror, [pane] what it melts towards
 * (dp, this box). [picture] draws the picture, its corner at the canvas's.
 */
@Composable
internal fun VideoMirror(fit: LBox, cover: LBox, stage: LBox, pane: LBox, phone: Boolean,
                         /** How far it stands over its resting place, dp: it is made as it rests and only moved, one piece with the cover's sheet under it ([CoverStage]); [fit] and [cover] are where it rests. */
                         lift: () -> Float = { 0f }, k: () -> Float, beat: () -> Unit, picture: DrawScope.() -> Unit) {
    if (cover.h < 2f || fit.w < 2f || stage.w < 2f || stage.h < 2f) return
    val v = remember(fit, cover, stage) { MirrorAxis(fit.t - stage.t, fit.b - stage.t, stage.h, cover.h) }
    val h = remember(fit, cover, stage) { MirrorAxis(fit.l - stage.l, fit.r - stage.l, stage.w, cover.h) }
    val far = maxOf(v.before, v.after, h.before, h.after)
    if (far * cover.h < 1f) return
    val upDown = v.before > 0f || v.after > 0f
    val sides = h.before > 0f || h.after > 0f
    // (no copy more blurred than what the farthest place needs)
    val top = min(MirrorFall.LEVELS - 1, ceil(MirrorFall.level(far)).toInt())
    val masks = remember(v, h, top) { List(top) { i ->
        listOfNotNull(
            if (upDown) Brush.verticalGradient(*v.stops { d, _ -> Color.Black.copy(alpha = MirrorFall.over(i, d)) }) else null,
            if (sides) Brush.horizontalGradient(*h.stops { d, _ -> Color.Black.copy(alpha = MirrorFall.over(i, d)) }) else null)
    } }
    val darks = remember(v, h) { listOfNotNull(
        if (upDown) Brush.verticalGradient(*v.stops { d, _ -> Color.Black.copy(alpha = MirrorFall.dark(d)) }) else null,
        if (sides) Brush.horizontalGradient(*h.stops { d, _ -> Color.Black.copy(alpha = MirrorFall.dark(d)) }) else null) }
    val melts = remember(v, h, fit, pane, phone) {
        val up = (fit.t - pane.t) / cover.h; val down = (pane.b - fit.b) / cover.h
        val left = (fit.l - pane.l) / cover.h; val right = (pane.r - fit.r) / cover.h
        val gap = Mirror.SIDE_MIN_GAP_DP / cover.h
        val beside = (fit.w / cover.h - 1f) / 2f
        fun two(a: (Float) -> Float, b: (Float) -> Float, axis: MirrorAxis): Array<Pair<Float, Color>> {
            // (each side has its own way out: the stops before the picture take the first, those after it the second)
            val mid = (axis.a + axis.b) / 2f / axis.size
            val first = axis.stops { d, _ -> Color.Black.copy(alpha = a(d).coerceIn(0f, 1f)) }
            val second = axis.stops { d, _ -> Color.Black.copy(alpha = b(d).coerceIn(0f, 1f)) }
            return Array(first.size) { i -> if (first[i].first <= mid) first[i] else second[i] }
        }
        listOfNotNull(
            if (upDown) Brush.verticalGradient(*two({ MirrorFall.along(it, up, Mirror.MELT_TOP) }, { MirrorFall.along(it, down, if (phone) Mirror.MELT_PHONE else Mirror.MELT) }, v)) else null,
            if (sides) Brush.horizontalGradient(*two({ MirrorFall.aside(it, left, left >= gap, beside) }, { MirrorFall.aside(it, right, right >= gap, beside) }, h)) else null)
    }
    Box(Modifier.placeTop(LBox(stage.l, stage.t, stage.l + stage.w / SMALL, stage.t + stage.h / SMALL)).graphicsLayer {
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = SMALL; scaleY = SMALL
        translationY = -lift() * density
        alpha = k().coerceIn(0f, 1f)
        compositingStrategy = CompositingStrategy.Offscreen
        clip = true
    }.drawWithContent {
        drawContent()
        for (b in darks) drawRect(b, blendMode = BlendMode.SrcAtop)
        for (b in melts) drawRect(b, blendMode = BlendMode.DstIn)
    }) {
        for (i in top downTo 0) {
            // (each copy is masked away where a more blurred one takes over; that one lies under it)
            val mask = masks.getOrNull(i)
            Box(Modifier.fillMaxSize().then(if (mask == null) Modifier else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                for (b in mask) drawRect(b, blendMode = BlendMode.DstIn)
            })) {
                Canvas(Modifier.fillMaxSize().then(if (i == 0) Modifier else Modifier.graphicsLayer {
                    // (a box blur run three times by r, as the sheet's, is a gaussian of about r; the effect's radius is 1.73 of that)
                    val r = MirrorFall.blur(i) * cover.h * density / SMALL * SIGMA
                    clip = true
                    renderEffect = BlurEffect(r, r, TileMode.Mirror)
                })) {
                    beat()
                    val ft = com.oneuibook.siren.next.ci.FrameStats.begin("video.mirror")
                    turned(fit, stage, picture)
                    com.oneuibook.siren.next.ci.FrameStats.end("video.mirror", ft)
                }
            }
        }
    }
}

/** [picture] in its place in [stage] and turned over at each of its edges, as far as the stage goes; the canvas a [SMALL]th of the stage. */
private fun DrawScope.turned(fit: LBox, stage: LBox, picture: DrawScope.() -> Unit) {
    val u = density / SMALL
    val x0 = (fit.l - stage.l) * u; val y0 = (fit.t - stage.t) * u
    val w = fit.w * u; val h = fit.h * u
    val cols = -min(MOST, max(0, ceil((x0 - 0.5f) / w).toInt()))..min(MOST, max(0, ceil((size.width - x0 - w - 0.5f) / w).toInt()))
    val rows = -min(MOST, max(0, ceil((y0 - 0.5f) / h).toInt()))..min(MOST, max(0, ceil((size.height - y0 - h - 0.5f) / h).toInt()))
    for (j in rows) for (i in cols) withTransform({
        translate(x0 + i * w, y0 + j * h)
        scale(if (abs(i) % 2 == 1) -1f else 1f, if (abs(j) % 2 == 1) -1f else 1f, Offset(w / 2f, h / 2f))
        clipRect(0f, 0f, w, h)
        scale(1f / SMALL, 1f / SMALL, Offset.Zero)
    }) { picture() }
}

/** The mirror is drawn at this fraction of its size: it is soft all over but for a hair at the picture's edge. */
private const val SMALL = 3f
private const val SIGMA = 1.73f
/** The turned pictures on each side at most: past the second the mirror has melted ([MirrorCanvas.REACH]). */
private const val MOST = 2
