package com.oneuibook.siren.next.wear

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.watch.WatchLook
import com.oneuibook.siren.next.watch.WatchNow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The watch app's one screen (docs/WATCH_PLAN.md 2): the song over its cover and mirrors, its lyrics beside it. Every
 * place is a share of the round screen's width, so a 40 mm and a 47 mm watch show the same picture. [lyricsAt]: how
 * far the lyrics have come in from the right (0 the song, 1 the lyrics); a swipe right from the song leaves the app,
 * a swipe up brings the lists to play from.
 */
@Composable
fun WatchScreen(m: WatchModel, leave: () -> Unit, open: Beside? = null, dim: Boolean = rememberDim()) {
    LaunchedEffect(dim) { if (!dim) m.woke() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val d = maxWidth
        val px = with(LocalDensity.current) { d.toPx() }
        val at = remember { Animatable(if (open != null) 1f else 0f) }
        // (what comes in from the right: the lyrics by a swipe or their button, the output list by its button only)
        var beside by remember { mutableStateOf(open ?: Beside.LYRICS) }
        val scope = rememberCoroutineScope()
        fun go(to: Float) { scope.launch { at.animateTo(to, tween(260)) } }
        val listed = beside == Beside.OUTPUTS && at.targetValue > 0f
        LaunchedEffect(listed) { if (listed) m.openOutputs() else m.closeOutputs() }
        // (the lists come up from below, one opened from another goes away to the right: [slide])
        val slide = remember { Animatable(0f) }
        val browsing = beside == Beside.BROWSE && at.value > 0f
        LaunchedEffect(browsing) { if (browsing) m.browse() }
        val started = remember { m.started }
        LaunchedEffect(m.started) { if (m.started != started && beside == Beside.BROWSE) go(0f) }
        fun back() { if (beside != Beside.BROWSE || !m.back()) go(0f) }
        BackHandler(enabled = at.targetValue > 0f) { back() }
        // (the watch dimmed: none of what follows is drawn or run, and it is all there again when the wrist is up)
        if (dim) { DimScreen(m, d); return@BoxWithConstraints }
        // (the finger carries the lyrics in and out; what it pulls past the song to the right leaves the app)
        var out by remember { mutableFloatStateOf(0f) }
        val drag = rememberDraggableState { dx ->
            if (browsing) scope.launch { slide.snapTo((slide.value + dx / px).coerceIn(0f, 1f)) }
            else if (m.now.hasSong || dx > 0) scope.launch {
                val to = at.value - dx / px
                if (to < 0f) out -= to
                at.snapTo(to.coerceIn(0f, 1f))
            }
        }
        // (up from the song: the lists follow the finger; down again from their first row)
        fun lift(dy: Float) { scope.launch { at.snapTo((at.value - dy / px).coerceIn(0f, 1f)) } }
        suspend fun drop(v: Float) = at.animateTo(if (v < -px) 1f else if (v > px) 0f else if (at.value > 0.5f) 1f else 0f, tween(260))
        val pull = rememberDraggableState { dy -> if (m.link == WatchModel.Link.OK && (beside == Beside.BROWSE || at.value == 0f)) { beside = Beside.BROWSE; lift(dy) } }
        val pulled = remember(px) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                    if (at.value < 1f && source == NestedScrollSource.UserInput) { lift(available.y); available } else Offset.Zero
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    if (available.y > 0f && source == NestedScrollSource.UserInput) { lift(available.y); available } else Offset.Zero
                override suspend fun onPreFling(available: Velocity): Velocity = if (at.value < 1f) { drop(available.y); available } else Velocity.Zero
            }
        }
        Box(Modifier.fillMaxSize().draggable(pull, Orientation.Vertical, enabled = at.value == 0f || browsing, onDragStopped = { v -> if (beside == Beside.BROWSE) drop(v) }).draggable(drag, Orientation.Horizontal, onDragStarted = { out = 0f; if (at.value == 0f) { beside = Beside.LYRICS; scope.launch { slide.snapTo(0f) } } }, onDragStopped = { v ->
            if (browsing) {
                if (slide.value > LEAVE || (slide.value > 0.05f && v > px)) { slide.animateTo(1f, tween(160)); if (!m.back()) at.snapTo(0f); slide.snapTo(0f) } else slide.animateTo(0f, tween(160))
            } else if (out > LEAVE || (out > 0.05f && v > px * 2)) leave() else go(if (v < -px) 1f else if (v > px) 0f else if (at.value > 0.5f) 1f else 0f)
        })) {
            Song(m, d, { at.value }, up = browsing) { beside = it; go(1f) }
            if (at.value > 0f) {
                val side = if (browsing) Modifier.graphicsLayer { translationY = (1f - at.value) * size.height; translationX = slide.value * size.width; alpha = at.value * (1f - slide.value) }
                    else Modifier.graphicsLayer { translationX = (1f - at.value) * size.width; alpha = at.value }
                when (beside) {
                    Beside.LYRICS -> LyricsPage(m, d, side, active = at.targetValue == 1f)
                    Beside.OUTPUTS -> OutputsPage(m, d, side, active = at.targetValue == 1f)
                    Beside.BROWSE -> BrowsePage(m, d, side.nestedScroll(pulled), active = at.targetValue == 1f)
                }
            }
            Ring(m)
        }
    }
}

/** What stands beside the song. */
enum class Beside { LYRICS, OUTPUTS, BROWSE }

private const val LEAVE = 0.3f
/** How long the volume stands in the title's place after the last turn. */
private const val VOLUME_SHOWN_MS = 1400L
/** The crown's scroll (px) for one step of volume, and the step. */
private const val TURN_PX = 24f
private const val TURN_STEP = 4

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Song(m: WatchModel, d: Dp, away: () -> Float, up: Boolean, show: (Beside) -> Unit) {
    val n = m.now
    val focus = remember { FocusRequester() }
    val haptic = LocalHapticFeedback.current
    var spun by remember { mutableFloatStateOf(0f) }
    var turning by remember { mutableStateOf(false) }
    LaunchedEffect(m.turns) { if (m.turns > 0) { turning = true; delay(VOLUME_SHOWN_MS); turning = false } }
    val onSong = away() < 0.5f
    LaunchedEffect(onSong) { if (onSong) runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize().graphicsLayer { if (up) translationY = -away() * size.height * 0.3f else translationX = -away() * size.width * 0.3f }
        .onRotaryScrollEvent { e ->
            spun += e.verticalScrollPixels
            val steps = (spun / TURN_PX).toInt()
            if (steps != 0) { spun -= steps * TURN_PX; if (m.turn(steps * TURN_STEP)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) }
            true
        }.focusRequester(focus).focusable()) {
        Picture(m)
        if (m.link != WatchModel.Link.OK || !n.hasSong) { Note(m, d) { show(Beside.BROWSE) }; return@Box }
        if (turning) Words(d, if (m.volume >= 0) stringResource(R.string.volume, m.volume) else stringResource(R.string.volume_none), n.output)
        else Words(d, n.title, n.artist)
        val row = 0.842f
        Button(Glyph.PREV, stringResource(R.string.previous), d, 0.28f, row, 0.115f, onClick = m::previous)
        Button(if (n.playing) Glyph.PAUSE else Glyph.PLAY, stringResource(if (n.playing) R.string.pause else R.string.play), d, 0.5f, row, 0.155f, onClick = m::toggle)
        Button(Glyph.NEXT, stringResource(R.string.next), d, 0.72f, row, 0.115f, onClick = m::next)
        // (at the two sides, where the round screen is widest)
        val side = 0.14f
        val mid = 0.404f
        Button(if (n.liked) Glyph.HEART_FILL else Glyph.HEART, stringResource(if (n.liked) R.string.unlike else R.string.like), d, side, mid, 0.1f, onCover = true, onClick = m::like)
        Button(Glyph.LYRICS, stringResource(R.string.lyrics), d, 1f - side, mid, 0.1f, onCover = true) { show(Beside.LYRICS) }
        // (where the sound is, at the head; a tap opens the list)
        val icon = runCatching { Glyph.valueOf(n.outputGlyph) }.getOrDefault(Glyph.SPEAKER)
        Button(icon, stringResource(R.string.output) + ", " + n.output, d, 0.5f, 0.118f, 0.092f, onCover = true) { show(Beside.OUTPUTS) }
    }
}

/** The phone's picture of the song over the whole screen; a new song's melts in. */
@Composable
private fun Picture(m: WatchModel) {
    val p = m.picture?.takeIf { it.first == m.now.key }
    val base = Color(m.now.base or (0xFF shl 24))
    androidx.compose.animation.Crossfade(p, animationSpec = tween(350), label = "cover") { v ->
        Canvas(Modifier.fillMaxSize()) {
            drawRect(base)
            if (v != null) drawImage(v.second.asImageBitmap(), dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()))
            // (the cover's foot and the mirror under the words darker, only as far up as the words need)
            drawRect(Brush.verticalGradient(0.5f to Color.Transparent, 0.7f to Color.Black.copy(alpha = 0.56f), 1f to Color.Black.copy(alpha = 0.64f)))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Words(d: Dp, title: String, under: String, ink: Color = Color.White, still: Boolean = false) {
    Line(title, d, 0.652f, 0.72f, 0.074f, FontWeight.SemiBold, ink, still)
    if (under.isNotEmpty()) Line(under, d, 0.728f, 0.64f, 0.057f, FontWeight.Normal, ink.copy(alpha = ink.alpha * 0.72f), still)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Line(text: String, d: Dp, y: Float, w: Float, size: Float, weight: FontWeight, color: Color, still: Boolean = false) {
    Box(Modifier.offset(d * (1f - w) / 2, d * y - d * size).width(d * w).size(d * w, d * size * 2), contentAlignment = Alignment.Center) {
        BasicText(text, if (still) Modifier else Modifier.basicMarquee(iterations = 1), overflow = if (still) TextOverflow.Ellipsis else TextOverflow.Clip, style = TextStyle(color = color, fontSize = fixed(d * size), fontWeight = weight, textAlign = TextAlign.Center), maxLines = 1)
    }
}

/** A share of the screen as a text size: the places are fixed, so the letters are too (the lyrics follow the watch's font size). */
@Composable
internal fun fixed(size: Dp) = with(LocalDensity.current) { size.toSp() }

@Composable
private fun Button(g: Glyph, name: String, d: Dp, x: Float, y: Float, size: Float, onCover: Boolean = false, onClick: () -> Unit) {
    val touch = d * TOUCH
    Box(Modifier.offset(d * x - touch / 2, d * y - touch / 2).size(touch).semantics { contentDescription = name }
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick), contentAlignment = Alignment.Center) {
        // (over the bare cover, which may be white: the glyph's own soft shadow, no plate behind it)
        if (onCover) GlyphIcon(g, Color.Black.copy(alpha = 0.75f), Modifier.blur(d * 0.014f, BlurredEdgeTreatment.Unbounded).size(d * size * 1.06f))
        GlyphIcon(g, Color.White, Modifier.size(d * size))
    }
}
/** 48 dp on a 225 dp screen. */
private const val TOUCH = 0.215f

/** Why there is no song to show, for the app and the tile. */
internal fun noteOf(l: WatchModel.Link): Int = when (l) {
    WatchModel.Link.CONNECTING -> R.string.connecting
    WatchModel.Link.NO_PHONE -> R.string.no_phone
    WatchModel.Link.NO_SIREN -> R.string.no_siren
    WatchModel.Link.NO_ANSWER -> R.string.no_answer
    WatchModel.Link.OK -> R.string.nothing
}

/** No song to show, and why. A tap asks the phone again; with nothing playing it opens the lists to pick from. */
@Composable
private fun Note(m: WatchModel, d: Dp, pick: () -> Unit) {
    val idle = m.link == WatchModel.Link.OK
    val s = stringResource(noteOf(m.link)) + if (idle) "\n" + stringResource(R.string.nothing_pick) else ""
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(remember { MutableInteractionSource() }, null, onClick = if (idle) pick else m::retry), contentAlignment = Alignment.Center) {
        BasicText(s, Modifier.width(d * 0.7f), style = TextStyle(color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center,
            lineBreak = LineBreak(LineBreak.Strategy.Balanced, LineBreak.Strictness.Default, LineBreak.WordBreak.Phrase)))
    }
}

/** The song's progress round the edge; the volume while the crown turns. */
@Composable
private fun Ring(m: WatchModel) {
    val n = m.now
    if (m.link != WatchModel.Link.OK || !n.hasSong) return
    var pos by remember { mutableLongStateOf(m.position()) }
    // (as often as the ring moves on by a pixel or so: a watch must not draw every frame for it)
    LaunchedEffect(n) { while (true) { pos = m.position(); if (!n.playing) break; delay((n.durationMs / 1400).coerceIn(100, 1000)) } }
    var turning by remember { mutableStateOf(false) }
    LaunchedEffect(m.turns) { if (m.turns > 0 && m.volume >= 0) { turning = true; delay(VOLUME_SHOWN_MS); turning = false } }
    val accent by androidx.compose.animation.animateColorAsState(Color(ink(n.accent)), tween(350), label = "ring")
    val vol by animateFloatAsState(m.volume.coerceAtLeast(0) / 100f, tween(120), label = "volume")
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width * 0.016f
        val r = Offset(w * 1.1f, w * 1.1f)
        val s = Size(size.width - r.x * 2, size.height - r.y * 2)
        val k = if (turning) vol else if (n.durationMs > 0) pos.toFloat() / n.durationMs else 0f
        drawArc(Color.White.copy(alpha = 0.16f), -90f, 360f, false, r, s, style = Stroke(w))
        if (k > 0f) drawArc(if (turning) Color.White else accent, -90f, 360f * k.coerceAtMost(1f), false, r, s, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** The cover's glow light enough to be seen on black. */
internal fun ink(c: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c, hsv)
    hsv[1] = hsv[1].coerceAtMost(0.62f)
    hsv[2] = hsv[2].coerceAtLeast(0.92f)
    return android.graphics.Color.HSVToColor(hsv)
}
