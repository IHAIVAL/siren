package com.example.foldable.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/** Source rectangle (offset, size) that fills a [dstW]×[dstH] box with the bitmap, like ContentScale.Crop. */
fun cropSource(srcW: Int, srcH: Int, dstW: Float, dstH: Float, focusX: Float = 0.5f, focusY: Float = 0.5f): Pair<IntOffset, IntSize> {
    if (dstW <= 0f || dstH <= 0f || srcW <= 0 || srcH <= 0) return IntOffset.Zero to IntSize(srcW.coerceAtLeast(1), srcH.coerceAtLeast(1))
    val dstRatio = dstW / dstH
    val srcRatio = srcW.toFloat() / srcH
    val w: Int
    val h: Int
    if (srcRatio > dstRatio) {
        h = srcH
        w = (srcH * dstRatio).roundToInt().coerceIn(1, srcW)
    } else {
        w = srcW
        h = (srcW / dstRatio).roundToInt().coerceIn(1, srcH)
    }
    val x = ((srcW - w) * focusX.coerceIn(0f, 1f)).roundToInt()
    val y = ((srcH - h) * focusY.coerceIn(0f, 1f)).roundToInt()
    return IntOffset(x, y) to IntSize(w, h)
}

private fun DrawScope.drawCropped(image: ImageBitmap, focusX: Float = 0.5f, focusY: Float = 0.5f, alpha: Float = 1f) {
    val (off, sz) = cropSource(image.width, image.height, size.width, size.height, focusX, focusY)
    drawImage(
        image, srcOffset = off, srcSize = sz,
        dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        alpha = alpha, filterQuality = FilterQuality.Medium,
    )
}

/** The cover. Always drawn from the same bitmap; its size only changes how it is scaled. */
@Composable
fun ArtworkView(image: ImageBitmap, shape: Shape, modifier: Modifier = Modifier, alpha: () -> Float = { 1f }) {
    Canvas(modifier.clip(shape)) { drawCropped(image, alpha = alpha()) }
}

/**
 * Reflection under the cover: the cover's lower part, flipped, fading out.
 *
 * @param artworkHeight current cover height, so the reflection is cut from the cover at the same scale.
 */
@Composable
fun MirrorView(image: ImageBitmap, artworkHeight: () -> Float, modifier: Modifier = Modifier, alpha: () -> Float = { 1f }) {
    Canvas(
        modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            this.alpha = alpha()
        },
    ) {
        val ah = artworkHeight()
        if (ah <= 0f || size.height <= 0f) return@Canvas
        clipRect {
            // Draw the cover just above this view, then flip around y = 0: its bottom row lands on our top edge.
            withTransform({ scale(1f, -1f, pivot = Offset.Zero) }) {
                val (off, sz) = cropSource(image.width, image.height, size.width, ah)
                drawImage(
                    image, srcOffset = off, srcSize = sz,
                    dstOffset = IntOffset(0, -ah.roundToInt()), dstSize = IntSize(size.width.roundToInt(), ah.roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
        drawRect(
            Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }
}

/**
 * Full-window background from the blurred copy of the cover. Its crop follows the cover's centre a little, so the
 * background moves with the cover during a morph instead of jumping.
 *
 * @param focus cover centre as a fraction of the window (0..1, 0..1).
 */
@Composable
fun BlurredBackdrop(blurred: ImageBitmap, dominant: Int, lowEnd: Boolean, focus: () -> Offset, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (lowEnd) {
            drawRect(Color(dominant))
        } else {
            val f = focus()
            drawCropped(blurred, 0.5f + (f.x - 0.5f) * 0.6f, 0.5f + (f.y - 0.5f) * 0.6f)
        }
        drawRect(Color.Black.copy(alpha = 0.45f))
    }
}
