package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.look.androidCanvas
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The pages beside the tablet's player while a panel widens its pane, or gives the width back ([PaneWiden]; 12-27, user
 * "자동전개할때 너무 팍팍 바뀌는데": they were made anew for another width on every frame of it, about 2,500 composables each, and
 * two thirds of the frames were late). They are laid out once, in the first frame, for the width they have at the end. What
 * they looked like until then stays as a picture: over the part both have it gives way to them as the pane goes, and beside
 * that part it is whole until the pane has covered it, the one softly going over into the other ([SEAM]). Turned round, the
 * way goes back to the picture, and they are laid out for it again under it once it is there. A finger on the handle has them
 * follow it, as ever.
 */
internal class PagesStep(private val layer: GraphicsLayer, private val density: Float) {
    /** [was]: the pages as they were, [wasW] dp wide; [toW]: the width they are laid out for. */
    private class Way(private val was: ImageBitmap, val wasW: Float, val toW: Float) {
        // (the picture lives with the graphics chip, and a canvas drawn without it takes only a copy)
        private val copy by lazy { was.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false).asImageBitmap() }
        fun picture(chip: Boolean) = if (chip) was else copy
    }
    private var way by mutableStateOf<Way?>(null)
    private var over by mutableStateOf(false)

    /** The width the pages are laid out for on the way, dp; null: there is none, they are as wide as they are seen. */
    val width: Float? get() = if (over) null else way?.toW

    /** They stood [from] dp wide and go to [to]. (The picture is made on the spot, by the graphics chip: Bitmap.createBitmap of a Picture) */
    suspend fun begin(from: Float, to: Float) {
        if (abs(from - to) < 1f || layer.size.width <= 0 || layer.size.height <= 0) return
        println("DBG begin from=$from to=$to layer=${layer.size}")
        way = runCatching { layer.toImageBitmap() }.getOrNull()?.let { i -> val c = i.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            println("DBG was ${i.width}x${i.height} after layer=${layer.size} cfg=${i.asAndroidBitmap().config} px=" + (0 until 10).joinToString { k -> Integer.toHexString(c.getPixel(c.width * k / 10 + 5, 200)) }); Way(i, from, to) }
    }

    /** The way is over, there or where it began, or a finger has the handle: the picture stays until they are as wide as they are seen, a frame later. */
    suspend fun end() {
        if (way == null) return
        over = true
        repeat(2) { withFrameNanos { } }
        way = null; over = false
    }

    /** The pages, seen as far as [edge] dp. */
    fun draw(scope: ContentDrawScope, edge: Float) = with(scope) {
        val o = way
        layer.record(size = IntSize(ceil((width ?: edge) * density).toInt().coerceAtLeast(1), ceil(size.height).toInt().coerceAtLeast(1))) { scope.drawContent() }
        if (o == null) { drawLayer(layer); return@with }
        val both = minOf(o.wasW, o.toW) * density; val seen = edge * density
        println("DBG draw both=$both seen=$seen size=$size hw=${drawContext.canvas.androidCanvas.isHardwareAccelerated}")
        val was = o.picture(drawContext.canvas.androidCanvas.isHardwareAccelerated)
        // (how much of the picture there is; at the seam it is whole where it goes on beside it, and soon gone where they do)
        val k = ((edge - o.toW) / (o.wasW - o.toW)).coerceIn(0f, 1f); val wider = o.wasW > o.toW
        val there = if (wider) 1f else (1f - (1f - k) / SEAM_GONE).coerceAtLeast(0f)
        val soft = minOf(SEAM * density, both, if (wider) seen - both else both).coerceAtLeast(0f)
        clipRect(right = seen) {
            drawLayer(layer)
            clipRect(right = both - soft) { drawImage(was, alpha = k) }
            if (soft >= 1f) {
                val part = Rect(both - soft, 0f, both, size.height)
                drawContext.canvas.saveLayer(part, Paint())
                clipRect(part.left, part.top, part.right, part.bottom) {
                    drawImage(was)
                    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = k), Color.Black.copy(alpha = there)), part.left, part.right), blendMode = BlendMode.DstIn)
                }
                drawContext.canvas.restore()
            }
            // (as far as it is seen: the pages themselves end at [both] already, and with them this scope's own size. Left to that,
            // it was black from there to the pane until the pane had come, 12-27)
            if (wider) clipRect(left = both, right = seen) { drawImage(was) }
        }
    }

    private companion object {
        /** How wide the seam is, dp. */
        const val SEAM = 160f
        /** The part of the way after which nothing of a narrower picture is left at its edge. */
        const val SEAM_GONE = 0.4f
    }
}

/** [PagesStep] of the pages now [edge] dp wide, with the pane at a share [widthAt] dp; null [widen]: a window whose pane no panel widens. */
@Composable
internal fun rememberPagesStep(widen: PaneWiden?, motion: PlayerMotion, density: Float, edge: () -> Float, widthAt: (Float) -> Float): PagesStep? {
    if (widen == null) return null
    val layer = rememberGraphicsLayer()
    val step = remember(widen, density) { PagesStep(layer, density) }
    // (the window is another one once its insets are known, or it is turned: never the first one's)
    val edgeNow by rememberUpdatedState(edge); val widthNow by rememberUpdatedState(widthAt)
    LaunchedEffect(step) {
        // (under the player over the whole window nobody sees them)
        snapshotFlow { widen.moves && motion.expand.value < 1f }.collect { moves ->
            if (moves) widen.next()?.let { step.begin(edgeNow(), widthNow(it)) } else step.end()
        }
    }
    return step
}

/** The pages as [step] has them; [edge]: how far to the right they are seen, dp. */
internal fun Modifier.asStepped(step: PagesStep?, edge: () -> Float): Modifier = if (step == null) this else drawWithContent { step.draw(this, edge()) }
