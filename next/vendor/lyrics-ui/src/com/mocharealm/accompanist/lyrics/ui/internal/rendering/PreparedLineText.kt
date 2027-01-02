package com.mocharealm.accompanist.lyrics.ui.internal.rendering

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.ui.internal.effects.LyricsReveal
import com.mocharealm.accompanist.lyrics.ui.internal.effects.LyricsRevealProgress
import com.mocharealm.accompanist.lyrics.ui.internal.effects.LyricsRevealSpring
import com.mocharealm.accompanist.lyrics.ui.internal.effects.rememberLineVariantTransition
import com.mocharealm.accompanist.lyrics.ui.internal.diagnostics.traceLyrics
import com.mocharealm.accompanist.lyrics.ui.internal.diagnostics.lyricsTraceEnabled
import com.mocharealm.accompanist.lyrics.ui.internal.diagnostics.setLyricsTraceCounter
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.internal.playback.LyricsPlaybackState
import com.mocharealm.accompanist.lyrics.ui.preparation.LineVariantBinding
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedRow

/** (Siren, duet) How strong background vocals are beside their line. */
const val BackingAlpha = 0.7f

/** Everything a band needs that does not depend on which variant owns it. */
private class BandRenderEnv(
    val playback: LyricsPlaybackState,
    val resources: LyricsRenderResources,
    val currentTimeProvider: () -> Int,
    val debug: Boolean,
    val rightAligned: Boolean,
    val lineWidth: Float,
    val binding: LineVariantBinding?,
    /** 1 exposes the aligned geometry, 0 the compact one. */
    val alignedness: () -> Float,
)

@Composable
internal fun PreparedLineText(
    prepared: PreparedLine,
    playback: LyricsPlaybackState,
    resources: LyricsRenderResources,
    currentTimeProvider: () -> Int,
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 8.dp,
    showTranslation: Boolean = true,
    showPhonetic: Boolean = true,
    showDebugRectangles: Boolean = false,
) {
    val content: @Composable (Modifier) -> Unit = { lineModifier ->
        PreparedLineContent(
            prepared, playback, resources, currentTimeProvider, lineModifier, verticalPadding,
            showTranslation, showPhonetic, showDebugRectangles,
        )
    }
    if (prepared.source is KaraokeLine.AccompanimentKaraokeLine) {
        // (Siren, duet: always there, LyricsPlaybackState; at 0.6 as published it was hard to read before it is sung)
        content(modifier.graphicsLayer { alpha = BackingAlpha })
    } else {
        content(modifier)
    }
}

@Composable
private fun PreparedLineContent(
    prepared: PreparedLine,
    playback: LyricsPlaybackState,
    resources: LyricsRenderResources,
    currentTimeProvider: () -> Int,
    modifier: Modifier,
    verticalPadding: Dp,
    showTranslation: Boolean,
    showPhonetic: Boolean,
    showDebugRectangles: Boolean,
) {
    val currentTime = rememberUpdatedState(currentTimeProvider)
    val density = LocalDensity.current
    val activeColor = resources.color
    val transition = rememberLineVariantTransition(prepared, showPhonetic)
    val compact = prepared.compact
    val currentAligned = transition?.currentAligned ?: true
    val targetAligned = transition?.targetAligned ?: true
    val blending = transition != null && currentAligned != targetAligned
    val alignedness = remember(transition) { { transition?.progress?.value ?: 1f } }
    val currentLine = if (currentAligned) prepared else compact ?: prepared
    val targetLine = if (targetAligned) prepared else compact ?: prepared
    val alignedRaster = resources.rasterState(prepared).value
    val compactRaster = compact?.let { resources.rasterState(it).value }
    val alignedColorReady = alignedRaster?.matches(activeColor) == true
    DisposableEffect(resources, prepared, compact) {
        resources.retain(prepared)
        compact?.let(resources::retain)
        onDispose {
            resources.release(prepared)
            compact?.let(resources::release)
        }
    }
    val currentRaster = if (currentAligned) alignedRaster else compactRaster
    val targetRaster = if (targetAligned) alignedRaster else compactRaster
    val colorIndependent =
        currentRaster != null && currentRaster.bakedColor == null &&
            targetRaster != null && targetRaster.bakedColor == null
    val rasterColor = if (colorIndependent && activeColor != Color.Unspecified) Color.White
        else activeColor
    LaunchedEffect(resources, currentLine, targetLine, rasterColor) {
        resources.prepareRaster(currentLine, rasterColor)
        if (targetLine !== currentLine) resources.prepareRaster(targetLine, rasterColor)
    }
    val env = remember(playback, resources, currentTime, showDebugRectangles, prepared, alignedness) {
        BandRenderEnv(
            playback = playback,
            resources = resources,
            currentTimeProvider = { currentTime.value() },
            debug = showDebugRectangles,
            rightAligned = prepared.rightAligned,
            lineWidth = prepared.width,
            binding = prepared.binding,
            alignedness = alignedness,
        )
    }
    // Prepared geometry already resolves reading direction into a physical edge.
    val alignment = if (prepared.rightAligned) AbsoluteAlignment.Right else AbsoluteAlignment.Left
    Column(
        modifier
            .fillMaxWidth()
            .padding(
                top = verticalPadding,
                // (Siren, duet: background vocals close their line, with no room of their own under them)
                bottom = if (prepared.source is KaraokeLine.AccompanimentKaraokeLine) 0.dp else verticalPadding,
            )
            .padding(
                horizontal =
                    if (prepared.source is KaraokeLine.AccompanimentKaraokeLine) 0.dp else 16.dp,
            ),
        horizontalAlignment = alignment,
    ) {
        for (line in prepared.before) PreparedLineText(
            line,
            playback = playback,
            resources = resources,
            currentTimeProvider = currentTimeProvider,
            showTranslation = showTranslation,
            showPhonetic = showPhonetic,
            showDebugRectangles = showDebugRectangles,
        )
        // Separate draw scopes mean a ticking band cannot invalidate its static neighbours.
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = alignment,
        ) {
            val alignedRows = prepared.rows
            val compactRows = compact?.rows.orEmpty()
            val bandCount = maxOf(alignedRows.size, compactRows.size)
            for (band in 0 until bandCount) {
                val alignedRow = alignedRows.getOrNull(band)
                val compactRow = compactRows.getOrNull(band)
                val alignedLayers = alignedRaster?.rows?.getOrNull(band)
                val compactLayers = compactRaster?.rows?.getOrNull(band)
                val followingRow = alignedRows.getOrNull(band + 1)
                val followingGap = followingRow?.phoneticSpacingBefore ?: 0f
                when {
                    // No compact geometry: captions own no width, so only they collapse.
                    compact == null && alignedRow != null -> {
                        BandText(
                            env,
                            alignedRow,
                            null,
                            alignedLayers,
                            null,
                            alignedRow.height - alignedRow.phoneticHeight,
                            showAligned = true,
                            showCompact = false,
                            blending = false,
                        )
                        BandCaption(
                            env,
                            alignedRow,
                            alignedLayers,
                            showPhonetic,
                            followingGap,
                            alignment,
                        )
                    }
                    // Both geometries keep this band: units that stay slide, units that move
                    // between bands are painted by both copies with complementary reveal.
                    alignedRow != null && compactRow != null -> {
                        val alignedHeight = alignedRow.height - alignedRow.phoneticHeight
                        val compactHeight = compactRow.height - compactRow.phoneticHeight
                        val binding = prepared.binding
                        val alignedEnd = followingRow?.unitStart ?: binding?.unitCount
                        val compactEnd = compactRows.getOrNull(band + 1)?.unitStart ?: binding?.unitCount
                        val sameTextGeometry =
                            alignedHeight == compactHeight && alignedRow.unitStart == compactRow.unitStart &&
                                alignedEnd == compactEnd && binding != null && alignedEnd != null &&
                                !binding.movesText(alignedRow.unitStart, alignedEnd)
                        val blendText = blending && !sameTextGeometry
                        val useAligned = if (sameTextGeometry) {
                            alignedLayers != null &&
                                (currentAligned || compactLayers == null || alignedColorReady)
                        } else currentAligned
                        BandText(
                            env,
                            alignedRow,
                            compactRow,
                            alignedLayers,
                            compactLayers,
                            if (blendText) maxOf(alignedHeight, compactHeight)
                            else if (useAligned) alignedHeight else compactHeight,
                            showAligned = useAligned || blendText,
                            showCompact = !useAligned || blendText,
                            blending = blendText,
                        )
                        BandCaption(
                            env,
                            alignedRow,
                            alignedLayers,
                            showPhonetic,
                            if (!blending && !currentAligned) 0f else followingGap,
                            alignment,
                        )
                    }
                    // A band only the aligned geometry has collapses with the caption spring.
                    alignedRow != null ->
                        LyricsRevealProgress(progress = alignedness) {
                            Column(horizontalAlignment = alignment) {
                                BandText(
                                    env,
                                    alignedRow,
                                    null,
                                    alignedLayers,
                                    null,
                                    alignedRow.height - alignedRow.phoneticHeight,
                                    showAligned = true,
                                    showCompact = false,
                                    blending = false,
                                )
                                BandCaption(
                                    env,
                                    alignedRow,
                                    alignedLayers,
                                    showPhonetic,
                                    followingGap,
                                    alignment,
                                )
                            }
                        }
                    // A band only the compact geometry has grows while alignment returns.
                    compactRow != null ->
                        LyricsRevealProgress(progress = { 1f - alignedness() }) {
                            Column(horizontalAlignment = alignment) {
                                BandText(
                                    env,
                                    null,
                                    compactRow,
                                    null,
                                    compactLayers,
                                    compactRow.height - compactRow.phoneticHeight,
                                    showAligned = false,
                                    showCompact = true,
                                    blending = false,
                                )
                            }
                        }
                }
            }
        }
        if (prepared.translation != null || prepared.phonetic != null) {
            val captionGap =
                animateFloatAsState(
                    if (
                        (showTranslation && prepared.translation != null) ||
                            (showPhonetic && prepared.phonetic != null)
                    )
                        8f
                    else 0f,
                    LyricsRevealSpring,
                    label = "captionGap",
                )
            Spacer(
                Modifier.layout { _, constraints ->
                    layout(
                        constraints.minWidth,
                        constraints.constrainHeight(captionGap.value.dp.roundToPx()),
                    ) {}
                }
            )
        }
        prepared.translation?.let { layout ->
            LyricsReveal(showTranslation, keepContent = true) {
                Canvas(
                    Modifier.size(
                        with(density) { layout.size.width.toDp() },
                        with(density) { layout.size.height.toDp() },
                    )
                ) {
                    // (Siren, 0.0.8 b49 feedback 1: while its line is sung the caption lights from the left with it, as
                    // the app's preview caption does; before and after, as published)
                    drawCaption(layout, activeColor, captionK(playback, prepared, currentTimeProvider), lit = false)
                }
            }
        }
        prepared.phonetic?.let { layout ->
            LyricsReveal(showPhonetic, keepContent = true) {
                Canvas(
                    Modifier.size(
                        with(density) { layout.size.width.toDp() },
                        with(density) { layout.size.height.toDp() },
                    )
                ) {
                    // (Siren, 0.0.12 feedback A: the app puts its translation caption in this row (LyricsView), so the
                    // sung-words lighting has to be here too; 0.0.10 lit only the translation row, which the app hides). Before its
                    // line it is as dim as that (user 12-29; it was fully lit, brighter than the line over it)
                    drawCaption(layout, activeColor, captionK(playback, prepared, currentTimeProvider), lit = captionDone(playback, prepared, currentTimeProvider))
                }
            }
        }
        for (line in prepared.after) PreparedLineText(
            line,
            playback = playback,
            resources = resources,
            currentTimeProvider = currentTimeProvider,
            showTranslation = showTranslation,
            showPhonetic = showPhonetic,
            showDebugRectangles = showDebugRectangles,
        )
    }
}

/** One band's text layer; blended bands paint both geometries inside the same box. */
@Composable
private fun BandText(
    env: BandRenderEnv,
    alignedRow: PreparedRow?,
    compactRow: PreparedRow?,
    alignedLayers: PreparedRowLayers?,
    compactLayers: PreparedRowLayers?,
    height: Float,
    showAligned: Boolean,
    showCompact: Boolean,
    blending: Boolean,
) {
    val density = LocalDensity.current
    // (Siren, 2.0.1 b69 L4 (a): the line layers on screen, for the frame report)
    DisposableEffect(Unit) { LyricsHooks.lineLayers++; onDispose { LyricsHooks.lineLayers-- } }
    // (Siren, 2.0.1 L4 b: a measurement may draw the bands without their layers, or without glow)
    val ownLayer = !LyricsHooks.out(LyricsHooks.PROBE_NO_LINE_LAYERS)
    Box(
        Modifier.fillMaxWidth()
            .height(with(density) { height.toDp() })
            .then(if (ownLayer) Modifier.graphicsLayer() else Modifier)
            .drawWithCache {
                val glow = !LyricsHooks.out(LyricsHooks.PROBE_NO_GLOW) && LyricsHooks.blurs
                val alignedGlows =
                    alignedLayers?.takeIf { glow && showAligned && it.hasGlow }?.let {
                        traceLyrics("Lyrics.layerCache") { RowGlowLayers(this, it) }
                    }
                val compactGlows =
                    compactLayers?.takeIf { glow && showCompact && it.hasGlow }?.let {
                        traceLyrics("Lyrics.layerCache") { RowGlowLayers(this, it) }
                    }
                onDrawBehind {
                    val paints = env.resources.paints
                    val reveal = if (blending) env.alignedness() else 0f
                    if (showAligned && alignedRow != null && alignedLayers != null) {
                        translate(top = -alignedRow.top) {
                            drawPreparedRow(
                                alignedRow,
                                rowTime(env, alignedRow),
                                env.resources.row(alignedRow),
                                paints.phoneticColor,
                                paints,
                                env.debug,
                                alignedLayers,
                                alignedGlows,
                                drawPhonetics = false,
                                blend = env.blend(blending, reveal, aligned = true),
                            )
                        }
                    }
                    if (showCompact && compactRow != null && compactLayers != null) {
                        translate(top = -compactRow.top) {
                            drawPreparedRow(
                                compactRow,
                                rowTime(env, compactRow),
                                env.resources.row(compactRow),
                                paints.phoneticColor,
                                paints,
                                env.debug,
                                compactLayers,
                                compactGlows,
                                drawPhonetics = false,
                                blend = env.blend(blending, reveal, aligned = false),
                            )
                        }
                    }
                }
            }
    )
}

/** Pronunciation captions of one aligned row, anchored below the text it belongs to. */
@Composable
private fun BandCaption(
    env: BandRenderEnv,
    row: PreparedRow,
    layers: PreparedRowLayers?,
    showPhonetic: Boolean,
    followingGap: Float,
    alignment: androidx.compose.ui.Alignment.Horizontal,
) {
    if (row.phoneticHeight <= 0f) return
    val density = LocalDensity.current
    val textHeight = row.height - row.phoneticHeight
    val rowWidth = row.width
    LyricsReveal(showPhonetic, keepContent = true) {
        Column(horizontalAlignment = alignment) {
            Box(
                Modifier.size(
                    with(density) { rowWidth.toDp() },
                    with(density) { row.phoneticHeight.toDp() },
                ).drawWithCache {
                    // Layout rounds caption width to pixels; compensate here
                    // so end-aligned pronunciation keeps the original x origin.
                    val rowLeft = if (env.rightAligned) env.lineWidth - size.width else 0f
                    onDrawBehind {
                        if (layers == null) return@onDrawBehind
                        val paints = env.resources.paints
                        translate(left = -rowLeft, top = -row.top - textHeight) {
                            drawPreparedRow(
                                row,
                                rowTime(env, row),
                                env.resources.row(row),
                                paints.phoneticColor,
                                paints,
                                env.debug,
                                layers,
                                null,
                                drawOriginal = false,
                            )
                        }
                    }
                }
            )
            if (followingGap > 0f) Spacer(Modifier.height(with(density) { followingGap.toDp() }))
        }
    }
}

/** Reads the clock only for rows the timeline marked as animating. */
private fun rowTime(env: BandRenderEnv, row: PreparedRow): Int {
    val state = env.playback.row(row)
    if (!state.isAnimating.value) return state.time.intValue
    val now = env.currentTimeProvider()
    if (lyricsTraceEnabled()) {
        setLyricsTraceCounter("Lyrics.drawPositionMs", now.toLong())
        setLyricsTraceCounter("Lyrics.timelineLagMs", now.toLong() - state.time.intValue)
    }
    return now
}

private fun BandRenderEnv.blend(blending: Boolean, reveal: Float, aligned: Boolean): UnitBlend? =
    if (!blending || binding == null) null else UnitBlend(binding, reveal, aligned)

/**
 * (Siren, 2.0.1 b69 item 2 L1) The caption's lit share for this frame. The clock is read only while [line] is sung
 * ([LinePlaybackState.captionSung], set by the timeline at the line's start and end), so the other captions on screen
 * are not drawn again every frame; they stay dim (0) as [captionProgress] says outside the line's time.
 */
internal fun captionK(playback: LyricsPlaybackState, line: PreparedLine, now: () -> Int): Float {
    LyricsHooks.captionDraws++
    if (!playback.line(line).captionSung.value || LyricsHooks.out(LyricsHooks.PROBE_CAPTION_FROZEN)) return 0f
    LyricsHooks.captionClockReads++
    return captionProgress(line.source, now())
}

/** (Siren) [line] has been sung: its caption is all lit, as its letters are. Read as [captionK] is: the clock only while it is sung. */
internal fun captionDone(playback: LyricsPlaybackState, line: PreparedLine, now: () -> Int): Boolean {
    val state = playback.line(line)
    if (state.captionDue.value) return false
    return !state.captionSung.value || now() > (line.source.syllables.lastOrNull()?.end ?: return true)
}

/** (Siren) When [line]'s caption begins to be lit: with its first letter. */
internal fun captionStart(line: KaraokeLine): Int = line.syllables.firstOrNull()?.start ?: line.start

/** (Siren) How much of [line] is sung at [t], by its letters (0 outside the line's time): the app's LyricsAcc.progress. */
internal fun captionProgress(line: KaraokeLine, t: Int): Float {
    val ys = line.syllables
    if (ys.isEmpty() || t < ys.first().start || t > ys.last().end) return 0f
    var lit = 0.0
    var all = 0
    for (y in ys) {
        val n = y.content.count { !it.isWhitespace() }.coerceAtLeast(1)
        all += n
        lit += n * ((t - y.start).toDouble() / maxOf(1, y.end - y.start)).coerceIn(0.0, 1.0)
    }
    return if (all == 0) 0f else (lit / all).toFloat()
}

/**
 * (Siren) One caption row (translation or phonetic): while its line is sung ([k] > 0) the sung part lit and the rest dim;
 * otherwise the whole caption dim, or fully lit when [lit] (the phonetic row once its line is over).
 */
internal fun DrawScope.drawCaption(
    layout: androidx.compose.ui.text.TextLayoutResult,
    activeColor: Color,
    k: Float,
    lit: Boolean,
) {
    if (k <= 0f && lit) {
        drawText(layout, activeColor)
        return
    }
    val dim = activeColor.copy(alpha = activeColor.alpha * activeColor.unlit)
    // (Siren, b68 K2: a device measures the lines without the caption's lit part)
    if (k <= 0f || LyricsHooks.out(LyricsHooks.PROBE_NO_CAPTION_FILL)) drawText(layout, dim)
    else drawCaptionLit(layout, activeColor, dim, k)
}

/**
 * (Siren) The caption with [k] of its letters lit in [color] and the rest [dim], a 14dp soft edge between them. 2.0.1 b69
 * item 2 L2: each text line is drawn once with a horizontal gradient from lit to dim at its edge (clipped to the line);
 * the dim caption, a layer of the caption's size and the lit text masked in it are gone.
 */
private fun DrawScope.drawCaptionLit(layout: androidx.compose.ui.text.TextLayoutResult, color: Color, dim: Color, k: Float) {
    val text = layout.layoutInput.text.text
    if (text.isEmpty()) return
    val edge = 14.dp.toPx()
    for (i in 0 until layout.lineCount) {
        val from = layout.getLineStart(i)
        val to = layout.getLineEnd(i, visibleEnd = true)
        val x = captionEdgeX(layout, i, from, to, captionLitAt(text, from, k), edge)
        clipRect(top = layout.getLineTop(i), bottom = layout.getLineBottom(i), left = -size.width, right = size.width * 2f) {
            // (the alpha said: without one a brush takes what the last colour left on the text's paint, and a caption that had
            // waited dim stayed dim in its sung part)
            drawText(layout, Brush.horizontalGradient(0f to color, 1f to dim, startX = x - edge / 2f, endX = x + edge / 2f), alpha = 1f)
        }
    }
}

/**
 * (Siren) Where a caption's second part (the pronunciation with Sing on) begins: the app puts this zero-width mark right
 * after the line break that joins it to the translation (LyricsAcc.line). Only this mark splits a caption; the line breaks
 * the library adds to balance a long caption's rows ([wrapTextWithBalancedLineBreaks]) do not.
 */
const val CAPTION_PART = '\u200B'

/**
 * (Siren) How many letters of [text] are lit up to, for the text line starting at [from]: each part of the caption (the
 * translation, then the pronunciation from [CAPTION_PART]) follows the sung line on its own, both lit by the same share [k]
 * at once (2.10.5, user "번역이랑 발음줄을 하나로 봐서 추종함"), and a part on two rows fills as one text, its first row
 * left to right and then its second. 2.11.3, user "번역이 두줄인걸 왜 동시에 싱크 따라가고": 2.10.5 split the caption at
 * every line break, so a translation the library had balanced onto two rows lit both rows at once.
 */
internal fun captionLitAt(text: CharSequence, from: Int, k: Float): Float {
    val at = from.coerceIn(0, text.length)
    val start = text.lastIndexOf(CAPTION_PART, at).coerceAtLeast(0)
    val end = text.indexOf(CAPTION_PART, at + 1).let { if (it < 0) text.length else it }
    return start + k.coerceIn(0f, 1f) * (end - start)
}

/** (Siren) Where the lit part of text line [i] ends ([lit] letters of the caption lit): past its right edge when all of it is. */
internal fun captionEdgeX(layout: androidx.compose.ui.text.TextLayoutResult, i: Int, from: Int, to: Int, lit: Float, edge: Float): Float = when {
    lit >= to -> layout.getLineRight(i) + edge
    lit <= from -> layout.getLineLeft(i) - edge
    else -> {
        val ch = lit.toInt().coerceIn(from, to - 1)
        val a = layout.getHorizontalPosition(ch, true)
        val b = if (ch + 1 < to) layout.getHorizontalPosition(ch + 1, true) else layout.getLineRight(i)
        a + (b - a) * (lit - ch)
    }
}
