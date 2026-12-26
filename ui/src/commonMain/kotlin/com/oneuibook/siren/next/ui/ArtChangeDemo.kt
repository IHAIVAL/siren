package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R

/**
 * The cover change styles played on two sample covers in Settings > 곡 전환 애니메이션, the phone's and the PC's (user 12-13 "애니메이션 데모
 * 추가"): the same rules as the player's change ([ArtChange]: its fades, scales, shifts, the iris' and the wipe's masks,
 * the blotch's noise mask where the runtime shader exists), on a square stage. [play] counts up each time a style is to
 * be shown again: the covers swap, the leaving one over the new one, for that style's own length. Random takes one of its
 * pool, as a song change does.
 */
object ArtChangeDemo {
    const val TAG = "art_change_demo"

    /** The two sample covers: a two-colour diagonal each, a soft ring on it (plain shapes, no picture of anyone's). */
    val COVERS = listOf(
        listOf(Color(0xFFFF6B6B), Color(0xFF6B48FF)),
        listOf(Color(0xFF12C2B0), Color(0xFFF6D365)),
    )

    /** What a demo of [style] shows: random's pick from [pool], the slide shown as the push it looks like. */
    fun shown(style: ArtChange.Style, pool: Set<ArtChange.Style>, last: ArtChange.Style?): ArtChange.Style = when (val s = ArtChange.resolve(style, pool, last)) {
        ArtChange.Style.SLIDE -> ArtChange.Style.PUSH
        else -> s
    }

    /** Its length: the style's own; none at once. */
    fun ms(style: ArtChange.Style): Int = if (style == ArtChange.Style.NONE) 0 else maxOf(style.ms, ArtChange.LOW_MS)
}

@Composable
fun ArtChangeDemoStage(style: ArtChange.Style, pool: Set<ArtChange.Style>, play: Int, side: Dp = 168.dp, modifier: Modifier = Modifier) {
    // (which sample is on show; the run's style, picked once per play)
    var showing by remember { mutableIntStateOf(0) }
    var run by remember { mutableStateOf(ArtChange.Style.NONE) }
    var lastPick by remember { mutableStateOf<ArtChange.Style?>(null) }
    val k = remember { Animatable(1f) }
    val mask = remember { LeavingMask() }
    val going = remember(play, run) { Dissolve(null, null, null, kotlin.random.Random.nextFloat() * 97f, run == ArtChange.Style.BLOTCH, run) }
    LaunchedEffect(play) {
        if (play == 0) return@LaunchedEffect
        val s = ArtChangeDemo.shown(style, pool, lastPick)
        if (style == ArtChange.Style.RANDOM) lastPick = s
        run = s
        showing = 1 - showing
        val ms = ArtChangeDemo.ms(s)
        k.snapTo(0f)
        if (ms > 0) k.animateTo(1f, tween(ms, easing = LinearEasing)) else k.snapTo(1f)
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Box(modifier.size(side).clip(shape).testTag(ArtChangeDemo.TAG)) {
        // the new cover, with the stage's move and zoom
        Canvas(Modifier.size(side).graphicsLayer {
            val t = k.value
            val z = ArtChange.stageScale(run, t)
            scaleX = z; scaleY = z
            translationX = ArtChange.stageDx(run, t, 1) * size.width
        }) { cover(ArtChangeDemo.COVERS[showing]) }
        // the leaving cover over it, faded, moved, grown or masked
        if (k.value < 1f) Canvas(Modifier.size(side).graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            val t = k.value
            alpha = mask.alpha(run, t)
            val sc = ArtChange.leavingScale(run, t)
            scaleX = sc; scaleY = sc
            translationX = ArtChange.leavingDx(run, t, 1) * size.width
        }.drawWithContent {
            drawContent()
            with(mask) { wipe(going, k.value, Rect(Offset.Zero, size), Offset(size.width / 2, size.height / 2), size.width) }
        }) { cover(ArtChangeDemo.COVERS[1 - showing]) }
    }
}

/** A sample cover: its two colours across, a soft light ring in the middle. */
private fun DrawScope.cover(c: List<Color>) {
    drawRect(Brush.linearGradient(c, start = Offset.Zero, end = Offset(size.width, size.height)))
    drawCircle(Color.White.copy(alpha = 0.28f), radius = size.minDimension * 0.26f, center = Offset(size.width / 2, size.height / 2),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.05f))
    drawCircle(Color.White.copy(alpha = 0.5f), radius = size.minDimension * 0.05f, center = Offset(size.width / 2, size.height / 2))
}

/** A cover change style's name in the settings (ui/ArtChange). */
fun artChangeName(style: ArtChange.Style): Int = when (style) {
    ArtChange.Style.SLIDE -> R.string.art_change_slide
    ArtChange.Style.BLOTCH -> R.string.art_change_blotch
    ArtChange.Style.FADE -> R.string.art_change_fade
    ArtChange.Style.PUSH -> R.string.art_change_push
    ArtChange.Style.ZOOM -> R.string.art_change_zoom
    ArtChange.Style.IRIS -> R.string.art_change_iris
    ArtChange.Style.WIPE -> R.string.art_change_wipe
    ArtChange.Style.NONE -> R.string.art_change_none
    ArtChange.Style.RANDOM -> R.string.art_change_random
}
