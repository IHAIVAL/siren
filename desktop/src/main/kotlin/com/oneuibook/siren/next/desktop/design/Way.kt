package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.oneuibook.siren.next.ci.FrameStats
import kotlin.math.roundToInt

/**
 * How far a pane at the window's side is out: 0 it is away, 1 it stands. One number, read where things are placed, for the pane and
 * for what makes room for it, so that the two are never apart. Turned round in the middle it goes back from where it is. It comes and
 * goes as [comes] and [goes] say.
 */
@Stable
internal class Way(out: Boolean, private val comes: AnimationSpec<Float> = tween(Times.PANEL_IN, easing = Curves.ARRIVE), private val goes: AnimationSpec<Float> = tween(Times.PANEL_OUT, easing = Curves.LEAVE)) {
    private val at = Animatable(if (out) 1f else 0f)
    private var to by mutableStateOf(out)

    val k: Float get() = if (Motion.on) at.value else if (to) 1f else 0f
    /** There is something of it in the window. */
    val seen by computedStateOf { to || k > 0f }

    /** It is all there, and nothing of it moves. */
    val stands by computedStateOf { to && k >= 1f }

    /** As many of [px] as are out. */
    fun of(px: Int): Int = (px * k).roundToInt()

    /** Keeps it going to where it is to be. [name]: what the frames are counted under ([com.oneuibook.siren.next.desktop.meter.FrameMeter]). */
    @Composable
    fun Goes(out: Boolean, name: String) {
        to = out
        LaunchedEffect(out, Motion.on) {
            val end = if (out) 1f else 0f
            if (!Motion.on) at.snapTo(end)
            if (at.value == end) return@LaunchedEffect
            val move = FrameStats.moveBegan(name)
            try { at.animateTo(end, if (out) comes else goes) } finally { FrameStats.moveEnded(move) }
        }
    }
}

/**
 * Something that covers the window, of which the part at [part] comes out of [from] and goes back into it, everything else around it
 * (both px in the window): only drawn so, and laid out as it stands. As it leaves [from] it comes to be seen; where there is no such
 * place yet it does only that.
 */
internal fun Modifier.growsFrom(way: Way, from: () -> Rect, part: () -> Rect): Modifier = graphicsLayer {
    val k = way.k
    if (k >= 1f) return@graphicsLayer
    val a = from()
    val b = part()
    if (a.isEmpty || b.isEmpty) { alpha = k; return@graphicsLayer }
    val small = a.width / b.width
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = lerp(small, 1f, k)
    scaleY = scaleX
    translationX = lerp(a.left - b.left * small, 0f, k)
    translationY = lerp(a.top - b.top * small, 0f, k)
    alpha = (k / SEEN).coerceAtMost(1f)
    shape = RoundedCornerShape(Sizes.SHEET.dp * (1f - k) / scaleX)
    clip = true
}
/** This much of its way it takes until it is no longer seen through. */
private const val SEEN = 0.25f

/** What shows for [now], and how it takes the place of what showed before ([way]); at once where nothing is to move. */
@Composable
internal fun <T> Changes(now: T, modifier: Modifier, way: AnimatedContentTransitionScope<T>.() -> ContentTransform, content: @Composable (T) -> Unit) {
    if (Motion.on) AnimatedContent(now, modifier, transitionSpec = way, label = "changes") { content(it) }
    else Box(modifier) { key(now) { content(now) } }
}

/** [to], and between two of them what [spec] says; read it where it is drawn. Where nothing is to move it is there at once, not a frame later. */
@Composable
internal fun rememberGoing(to: Float, spec: AnimationSpec<Float>, name: String): () -> Float {
    val at = animateFloatAsState(to, spec, label = name)
    val end by rememberUpdatedState(to)
    return remember { { if (Motion.on) at.value else end } }
}
