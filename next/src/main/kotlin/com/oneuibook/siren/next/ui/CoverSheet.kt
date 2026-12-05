package com.oneuibook.siren.next.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.art.MirrorSheet
import com.oneuibook.siren.next.layout.Box

/**
 * Cover + mirror as one unit (§3.2): the track's sheet drawn into [sheet], the cover into [cover] (both from the layout,
 * dp), and the first [MirrorSheet.EDGE_DP] of each mirror drawn from the full-resolution cover, fading into the sheet, so
 * the mirror starts as sharp as the cover. Nothing here is rebuilt when the boxes move or resize.
 */
@Composable
fun CoverSheet(art: Art?, cover: Box, sheet: Box, modifier: Modifier = Modifier.fillMaxSize(), coverOnly: Boolean = false, mirror: Float = 1f) {
    val images = remember(art) { art?.let { it.cover.asImageBitmap() to it.sheet.asImageBitmap() } }
    Canvas(modifier) {
        val (c, s) = images ?: return@Canvas
        val cr = px(cover)
        if (coverOnly || mirror <= 0f) { drawImageInto(c, cr); return@Canvas }
        // [mirror] fades the mirror alone (the lyrics page keeps only the cover as its thumbnail)
        drawIntoCanvas { cv -> cv.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = mirror }) }
        val sr = px(sheet)
        drawImageInto(s, sr)
        // the sheet's outer edge melts into the cover-colour background under it (no seam where a wide pane goes past it)
        val f = SEAM
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent, startX = sr.left, endX = sr.right),
            sr.topLeft, sr.size, blendMode = BlendMode.DstIn)
        drawRect(Brush.verticalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent, startY = sr.top, endY = sr.bottom),
            sr.topLeft, sr.size, blendMode = BlendMode.DstIn)
        val e = MirrorSheet.EDGE_DP * density
        edge(c, cr, e, Side.BOTTOM); edge(c, cr, e, Side.TOP); edge(c, cr, e, Side.LEFT); edge(c, cr, e, Side.RIGHT)
        drawIntoCanvas { cv -> cv.restore() }
        drawImageInto(c, cr)
    }
}

private enum class Side { TOP, BOTTOM, LEFT, RIGHT }

/** The share of the sheet, at each side, over which it fades into the background. */
private const val SEAM = 0.1f

private fun DrawScope.px(b: Box) = Rect(b.l * density, b.t * density, b.r * density, b.b * density)

private fun DrawScope.drawImageInto(img: ImageBitmap, r: Rect) {
    if (r.width < 1f || r.height < 1f) return
    drawImage(img, IntOffset.Zero, IntSize(img.width, img.height),
        IntOffset(r.left.toInt(), r.top.toInt()), IntSize(r.width.toInt().coerceAtLeast(1), r.height.toInt().coerceAtLeast(1)),
        filterQuality = FilterQuality.Medium)
}

/** The cover mirrored across one edge into a band [e] px deep, fading out away from the edge. */
private fun DrawScope.edge(img: ImageBitmap, c: Rect, e: Float, side: Side) {
    val band = when (side) {
        Side.BOTTOM -> Rect(c.left, c.bottom, c.right, c.bottom + e)
        Side.TOP -> Rect(c.left, c.top - e, c.right, c.top)
        Side.LEFT -> Rect(c.left - e, c.top, c.left, c.bottom)
        Side.RIGHT -> Rect(c.right, c.top, c.right + e, c.bottom)
    }
    val (from, to) = when (side) {
        Side.BOTTOM -> Offset(0f, band.top) to Offset(0f, band.bottom)
        Side.TOP -> Offset(0f, band.bottom) to Offset(0f, band.top)
        Side.LEFT -> Offset(band.right, 0f) to Offset(band.left, 0f)
        Side.RIGHT -> Offset(band.left, 0f) to Offset(band.right, 0f)
    }
    drawIntoCanvas { cv ->
        cv.saveLayer(band, Paint())
        clipRect(band.left, band.top, band.right, band.bottom) {
            val pivot = when (side) { Side.BOTTOM -> Offset(0f, c.bottom); Side.TOP -> Offset(0f, c.top); Side.LEFT -> Offset(c.left, 0f); Side.RIGHT -> Offset(c.right, 0f) }
            val sx = if (side == Side.LEFT || side == Side.RIGHT) -1f else 1f
            val sy = if (side == Side.TOP || side == Side.BOTTOM) -1f else 1f
            scale(sx, sy, pivot) { drawImageInto(img, c) }
        }
        drawRect(Brush.linearGradient(listOf(Color.Black, Color.Transparent), from, to), band.topLeft, band.size, blendMode = BlendMode.DstIn)
        cv.restore()
    }
}
