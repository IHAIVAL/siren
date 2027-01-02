package com.mocharealm.accompanist.lyrics.ui.internal.effects

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.clipRect
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsFade

internal fun Modifier.lyricsViewportEffects(
    top: LyricsFade,
    bottom: LyricsFade,
    anchor: Dp,
    blendMode: BlendMode,
    footEdge: (() -> Dp)? = null,
    footFade: Dp = 0.dp,
    // (Siren, docs/STUTTER_ROUND5_PLAN.md §10-4: the view's strength, on this layer: the app had a second one as large round it for that)
    strength: (() -> Float)? = null,
): Modifier = if (LyricsHooks.out(LyricsHooks.OFF_LINES)) viewportLayer(top, bottom, anchor, blendMode, footEdge, footFade, strength).drawWithContent { }
    else viewportLayer(top, bottom, anchor, blendMode, footEdge, footFade, strength)

private fun Modifier.viewportLayer(
    top: LyricsFade, bottom: LyricsFade, anchor: Dp, blendMode: BlendMode, footEdge: (() -> Dp)?, footFade: Dp, strength: (() -> Float)?,
): Modifier {
    fun faint() = if (strength == null) this else graphicsLayer { alpha = strength() }
    // (Siren, b68 K2: a device measures the lines without this layer)
    if (LyricsHooks.out(LyricsHooks.PROBE_NO_FADE)) return if (footEdge == null) faint() else faint().lyricsFoot(footEdge, 0.dp)
    val hasFade = top.hasLength(anchor) || bottom.hasLength(anchor) || footEdge != null
    if (!hasFade && blendMode == BlendMode.SrcOver) return faint()

    val layer = graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        this.blendMode = blendMode
        if (strength != null) alpha = strength()
    }
    val faded = if (hasFade) layer.lyricsEdgeFade(top, bottom, anchor) else layer
    return if (footEdge == null) faded else faded.lyricsFoot(footEdge, footFade)
}

/**
 * (Siren, b68 item 13 K3) The lines end at [edge] (from the view's top; the app's floating controls are under it),
 * fading out over [fade] above it, inside the viewport's own layer: the app drew this with a second whole-view layer
 * of its own on every frame. Nothing is drawn under the edge.
 */
internal fun Modifier.lyricsFoot(edge: () -> Dp, fade: Dp) = drawWithContent {
    val e = edge().toPx().coerceIn(0f, size.height)
    if (e >= size.height) { drawContent(); return@drawWithContent }
    clipRect(bottom = e) { this@drawWithContent.drawContent() }
    val f = fade.toPx()
    if (f > 0f) drawRect(
        Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = e - f, endY = e),
        topLeft = androidx.compose.ui.geometry.Offset(0f, e - f), size = androidx.compose.ui.geometry.Size(size.width, f),
        blendMode = BlendMode.DstIn,
    )
}

private fun LyricsFade.hasLength(anchor: Dp) = when (this) {
    is LyricsFade.Fixed -> length > 0.dp
    is LyricsFade.Fraction -> fraction > 0f
    is LyricsFade.ToAnchor -> anchor > inset
}

/** Apply inside an offscreen layer so the masks affect only the lyrics. */
internal fun Modifier.lyricsEdgeFade(top: LyricsFade, bottom: LyricsFade, anchor: Dp) =
    drawWithCache {
        fun LyricsFade.length(): Float = when (this) {
            is LyricsFade.Fixed -> length.toPx()
            is LyricsFade.Fraction -> size.height * fraction
            is LyricsFade.ToAnchor -> (anchor - inset).toPx()
        }.coerceIn(0f, size.height)

        val topLength = top.length()
        val bottomLength = bottom.length()
        val height = size.height
        if (topLength > 0f && bottomLength > 0f && topLength + bottomLength <= height) {
            val mask = Brush.verticalGradient(
                0f to Color.Transparent,
                topLength / height to Color.Black,
                (height - bottomLength) / height to Color.Black,
                1f to Color.Transparent,
                endY = height,
            )
            return@drawWithCache onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
        // Overlapping ramps multiply their alpha in the shared area.
        val topBrush = if (topLength > 0f) Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black), startY = 0f, endY = topLength,
        ) else null
        val bottomBrush = if (bottomLength > 0f) Brush.verticalGradient(
            listOf(Color.Black, Color.Transparent),
            startY = size.height - bottomLength, endY = size.height,
        ) else null
        onDrawWithContent {
            drawContent()
            topBrush?.let { drawRect(it, blendMode = BlendMode.DstIn) }
            bottomBrush?.let { drawRect(it, blendMode = BlendMode.DstIn) }
        }
    }
