package com.oneuibook.siren.next.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Slot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The one lyrics renderer (§3.3): the lyrics page and the preview over the plateau draw their lines with the same
 * [drawLyricLine], at the same size. Accompanist's look without the library (user 12-05): the sung line bright and
 * filling word by word (by letters without word timing), every other line dimmed whole; the lines follow the sung one
 * on springs at a damping ratio of 0.9 (the old page's 18 at stiffness 100), a little behind one another.
 */
data class LyricsStyle(val lineSp: Float = 26f, val captionSp: Float = 17f, val gapDp: Float = 22f, val captionGapDp: Float = 4f) {
    /** The same look [k] times larger (Settings > Lyrics > size, Aa). */
    fun scaled(k: Float) = LyricsStyle(lineSp * k, captionSp * k, gapDp * k, captionGapDp * k)

    companion object {
        val DEFAULT = LyricsStyle()
        const val DIM = 0.32f
        const val UNSUNG = 0.5f
        const val CAPTION = 0.9f
        const val DOTS_H = 40f
        const val CHAIN_MS = 28L
        const val SPRING_STIFFNESS = 100f
        const val SPRING_DAMPING = 0.9f
        const val FOCUS_MS = 300
        const val BACK_AFTER_DRAG_MS = 2500L
        val SHADOW = Shadow(Color(0x99000000), Offset(0f, 2f), 16f)
    }
}

/** A line laid out at a width. */
class Measured(val main: TextLayoutResult, val caption: TextLayoutResult?, val captionTop: Float, val height: Float)

private fun styles(s: LyricsStyle, shadow: Boolean, scale: Float = 1f): Pair<TextStyle, TextStyle> {
    val sh = if (shadow) LyricsStyle.SHADOW else null
    return TextStyle(fontSize = (s.lineSp * scale).sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated, shadow = sh, color = Color.White) to
        TextStyle(fontSize = (s.captionSp * scale).sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated, shadow = sh, color = Color.White)
}

fun measureLine(tm: TextMeasurer, l: Shown, widthPx: Int, main: TextStyle, cap: TextStyle, captionGapPx: Float): Measured {
    val c = Constraints(maxWidth = widthPx.coerceAtLeast(1))
    val m = tm.measure(l.text, main, constraints = c)
    val k = l.caption?.let { tm.measure(it, cap, constraints = c) }
    val top = m.size.height + if (k != null) captionGapPx else 0f
    return Measured(m, k, top, top + (k?.size?.height ?: 0))
}

/**
 * Draws one line: [focus] 0 dimmed whole … 1 the sung line, its first [filled] characters bright and the rest a little
 * dimmer; the caption (translation, then pronunciation) bright with it.
 */
fun DrawScope.drawLyricLine(m: Measured, filled: Float, focus: Float) {
    val dim = LyricsStyle.DIM
    val unsung = dim + (LyricsStyle.UNSUNG - dim) * focus
    val sung = dim + (1f - dim) * focus
    val t = m.main
    if (focus <= 0.001f || filled <= 0f) drawText(t, alpha = unsung)
    else if (filled >= t.layoutInput.text.length) drawText(t, alpha = sung)
    else {
        drawText(t, alpha = unsung)
        // the sung part over it, visual line by visual line, up to the fill point
        for (ln in 0 until t.lineCount) {
            val s = t.getLineStart(ln); val e = t.getLineEnd(ln)
            if (filled <= s) break
            val top = t.getLineTop(ln); val bottom = t.getLineBottom(ln)
            val right = if (filled >= e) t.getLineRight(ln) else {
                val a = floor(filled).toInt(); val b = ceil(filled).toInt().coerceAtMost(e)
                val xa = t.getHorizontalPosition(a, true); val xb = t.getHorizontalPosition(b, true)
                xa + (xb - xa) * (filled - a)
            }
            clipRect(left = 0f, top = top, right = right, bottom = bottom) { drawText(t, alpha = sung) }
        }
    }
    m.caption?.let { drawText(it, topLeft = Offset(0f, m.captionTop), alpha = dim + (LyricsStyle.CAPTION - dim) * focus) }
}

/** The breathing dots of a break: they fill one after another over it and breathe while waiting. */
fun DrawScope.drawBreakDots(progress: Float, timeMs: Long, sizePx: Float, bottom: Float) {
    val breathe = 1f + 0.12f * sin((timeMs % 1600L) / 1600f * 2f * PI.toFloat())
    for (k in 0 until 3) {
        val f = ((progress * 3f) - k).coerceIn(0f, 1f)
        val r = sizePx / 2f * breathe
        val cx = sizePx / 2f + k * sizePx * 1.9f
        drawCircle(Color.White, radius = r, center = Offset(cx, bottom - sizePx / 2f), alpha = LyricsStyle.DIM + (1f - LyricsStyle.DIM) * f)
    }
}

@Composable
private fun clock(position: () -> Long): () -> Long {
    val now = remember { mutableLongStateOf(position()) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { now.longValue = position() } }
    return { now.longValue }
}

/**
 * The lyrics page's lines. [anchor]: where the sung line sits from the top. A tap on a line seeks there; a drag scrolls
 * the lines and they come back to the sung one after a moment.
 */
@Composable
fun LyricsPage(
    lines: List<Shown>,
    position: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    anchor: Dp = 160.dp,
    style: LyricsStyle = LyricsStyle.DEFAULT,
) {
    val now = clock(position)
    val synced = lines.any { !it.credit && it.startMs >= 0 }
    val slot by remember(lines) { derivedStateOf { if (synced) LyricsTimeline.slot(lines, now()) else Slot.Quiet } }
    // the line the page follows: the sung one, the one after a break, else the last one started
    val follow by remember(lines) {
        derivedStateOf {
            when (val s = slot) {
                is Slot.Sung -> s.index
                is Slot.Break -> s.next
                Slot.Quiet -> lines.indices.lastOrNull { !lines[it].credit && lines[it].startMs in 0..now() } ?: 0
            }
        }
    }
    val tm = rememberTextMeasurer(cacheSize = 0)
    val d = LocalDensity.current
    val fade = with(d) { 48.dp.toPx() }
    BoxWithConstraints(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - fade, endY = size.height), blendMode = BlendMode.DstIn)
                // (and in at the top: a line scrolled up under the buttons melts away instead of being cut; diff item 25)
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = fade / 2f), blendMode = BlendMode.DstIn)
            },
    ) {
        val wPx = constraints.maxWidth
        val hPx = constraints.maxHeight
        val (main, cap) = remember(style) { styles(style, shadow = false) }
        val gap = with(d) { style.gapDp.dp.toPx() }
        val capGap = with(d) { style.captionGapDp.dp.toPx() }
        val dotsH = with(d) { LyricsStyle.DOTS_H.dp.toPx() }
        val anchorPx = with(d) { anchor.toPx() }
        val measured = remember(lines, wPx, style) { lines.map { measureLine(tm, it, wPx, main, cap, capGap) } }
        val breakAt = (slot as? Slot.Break)?.next ?: -1
        val ys = remember(measured, breakAt) {
            var y = 0f
            FloatArray(measured.size) { i -> if (i == breakAt) y += dotsH; val at = y; y += measured[i].height + gap; at }
        }
        val target = if (!synced || ys.isEmpty()) 0f else anchorPx - ys[follow] + if (breakAt >= 0) dotsH else 0f
        val offs = remember(lines) { List(lines.size) { Animatable(target) } }
        val drag = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(target, offs) {
            offs.forEachIndexed { i, a ->
                val k = i - follow
                launch {
                    // the lines below follow a little later each; lines far away move at once
                    if (k > 12 || k < -12) { a.snapTo(target); return@launch }
                    if (k > 0) delay(k * LyricsStyle.CHAIN_MS)
                    a.animateTo(target, spring(LyricsStyle.SPRING_DAMPING, LyricsStyle.SPRING_STIFFNESS))
                }
            }
        }
        val backJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
        Box(
            Modifier.fillMaxSize().pointerInput(lines) {
                detectVerticalDragGestures(
                    onDragStart = { backJob[0]?.cancel() },
                    onDragEnd = {
                        backJob[0] = scope.launch {
                            if (synced) { delay(LyricsStyle.BACK_AFTER_DRAG_MS); drag.animateTo(0f, spring(LyricsStyle.SPRING_DAMPING, LyricsStyle.SPRING_STIFFNESS)) }
                        }
                    },
                ) { _, dy ->
                    val total = (ys.lastOrNull() ?: 0f) + (measured.lastOrNull()?.height ?: 0f)
                    scope.launch { drag.snapTo((drag.value + dy).coerceIn(-total - target, hPx.toFloat() - target)) }
                }
            },
        ) {
            val h = hPx
            lines.forEachIndexed { i, l ->
                val m = measured[i]
                val sung = (slot as? Slot.Sung)?.index == i
                val focus by animateFloatAsState(if (sung || !synced) 1f else 0f, tween(LyricsStyle.FOCUS_MS), label = "focus")
                Box(
                    Modifier
                        .offset { IntOffset(0, (ys[i] + offs[i].value + drag.value).roundToInt()) }
                        .fillMaxWidth()
                        .requiredHeight(with(d) { m.height.toDp() })
                        .pointerInput(l) { if (!l.credit && l.startMs >= 0) detectTapGestures { scope.launch { drag.snapTo(0f) }; onSeek(l.startMs) } }
                        .drawBehind {
                            val y = ys[i] + offs[i].value + drag.value
                            if (y > h || y + m.height < 0) return@drawBehind
                            val f = if (sung) LyricsTimeline.filled(l, now()) else if (!synced) l.text.length.toFloat() else 0f
                            drawLyricLine(m, f, if (l.credit) 0f else focus)
                        },
                )
            }
            if (breakAt >= 0) {
                val b = slot as Slot.Break
                Box(
                    Modifier.offset { IntOffset(0, (ys[breakAt] - dotsH + offs[breakAt].value + drag.value).roundToInt()) }
                        .fillMaxWidth().requiredHeight(LyricsStyle.DOTS_H.dp)
                        .drawBehind {
                            val t = now()
                            drawBreakDots(((t - b.fromMs).toFloat() / (b.toMs - b.fromMs).coerceAtLeast(1)).coerceIn(0f, 1f), t, 10.dp.toPx(), size.height * 0.7f)
                        },
                )
            }
        }
    }
}

/**
 * The preview over the plateau: only the sung line (no next line), bottom-aligned, the same drawing and size as the
 * page, never the pronunciation (lines from [LyricsTimeline.shown] with preview = true). A line too tall for the room is
 * drawn smaller so it is never cut (pending bug "3-line bottom clipped"). A break shows the dots.
 */
@Composable
fun LyricsPreview(lines: List<Shown>, position: () -> Long, modifier: Modifier = Modifier, style: LyricsStyle = LyricsStyle.DEFAULT) {
    val now = clock(position)
    val slot by remember(lines) { derivedStateOf { LyricsTimeline.slot(lines, now()) } }
    val tm = rememberTextMeasurer(cacheSize = 0)
    val d = LocalDensity.current
    Crossfade(slot.key(), animationSpec = tween(320), label = "preview", modifier = modifier) { key ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
            val w = constraints.maxWidth
            val room = constraints.maxHeight.toFloat()
            when {
                key >= 0 && key < lines.size -> {
                    val l = lines[key]
                    val m = remember(l, w, room, style) { fitLine(tm, l, w, room, style, with(d) { style.captionGapDp.dp.toPx() }) }
                    Box(Modifier.fillMaxSize().drawBehind {
                        translate(0f, size.height - m.height) { drawLyricLine(m, LyricsTimeline.filled(l, now()), 1f) }
                    })
                }
                key <= -2 -> Box(Modifier.fillMaxSize().drawBehind {
                    val b = slot as? Slot.Break ?: return@drawBehind
                    val t = now()
                    drawBreakDots(((t - b.fromMs).toFloat() / (b.toMs - b.fromMs).coerceAtLeast(1)).coerceIn(0f, 1f), t, 10.dp.toPx(), size.height - 6.dp.toPx())
                })
            }
        }
    }
}

/** The crossfade key of a slot: the line index, −2 − k for the break before line k, −1 quiet. */
private fun Slot.key(): Int = when (this) { is Slot.Sung -> index; is Slot.Break -> -2 - next; Slot.Quiet -> -1 }

/** The line at the page's size, or smaller (down to 70 %) when it does not fit [room]. */
fun fitLine(tm: TextMeasurer, l: Shown, w: Int, room: Float, style: LyricsStyle, capGap: Float): Measured {
    var scale = 1f
    while (true) {
        val (main, cap) = styles(style, shadow = true, scale = scale)
        val m = measureLine(tm, l, w, main, cap, capGap * scale)
        if (m.height <= room || scale <= 0.7f) return m
        scale = (scale - 0.06f).coerceAtLeast(0.7f)
    }
}
