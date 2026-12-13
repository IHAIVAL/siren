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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The cover change styles played on two sample covers in Settings > 곡 전환 애니메이션 (user 12-13 "애니메이션 데모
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
    val shader = remember { if (android.os.Build.VERSION.SDK_INT >= 33) runCatching { android.graphics.RuntimeShader(Dissolve.AGSL) }.getOrNull() else null }
    val noise = remember(play) { Dissolve(null, null, null, kotlin.random.Random.nextFloat() * 97f, true) }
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
            alpha = if (run == ArtChange.Style.BLOTCH && shader == null) 1f - Dissolve.curve(t) else ArtChange.leavingAlpha(run, t)
            val sc = ArtChange.leavingScale(run, t)
            scaleX = sc; scaleY = sc
            translationX = ArtChange.leavingDx(run, t, 1) * size.width
        }.drawWithContent {
            drawContent()
            val t = k.value
            when (run) {
                ArtChange.Style.IRIS -> {
                    val c = Offset(size.width / 2, size.height / 2)
                    val far = kotlin.math.hypot(c.x, c.y)
                    val edge = ArtChange.irisEdge(t, far)
                    val outer = edge + ArtChange.IRIS_SOFT * far
                    if (outer > 0.5f) {
                        val stops = if (edge >= 0f) arrayOf(0f to Color.Transparent, edge / outer to Color.Transparent, 1f to Color.Black)
                            else arrayOf(0f to Color.Black.copy(alpha = (-edge / (outer - edge)).coerceIn(0f, 1f)), 1f to Color.Black)
                        drawRect(Brush.radialGradient(*stops, center = c, radius = outer), blendMode = BlendMode.DstIn)
                    }
                }
                ArtChange.Style.WIPE -> {
                    val e = ArtChange.wipeEdge(t)
                    drawRect(Brush.linearGradient(0f to Color.Black, 1f to Color.Transparent,
                        start = Offset(e * size.width, 0f), end = Offset((e + ArtChange.WIPE_SOFT) * size.width, 0f)), blendMode = BlendMode.DstIn)
                }
                ArtChange.Style.BLOTCH -> if (shader != null && android.os.Build.VERSION.SDK_INT >= 33) {
                    val cw = size.width.coerceAtLeast(1f)
                    shader.setFloatUniform("size", cw, size.height)
                    shader.setFloatUniform("th", Dissolve.threshold(Dissolve.curve(t)))
                    shader.setFloatUniform("seed", noise.seed)
                    val q = noise.knots(Dissolve.CELLS, size.height / cw * Dissolve.CELLS)
                    shader.setFloatUniform("qa", q[0], q[1], q[2], q[3])
                    shader.setFloatUniform("qb", q[4], q[5], q[6], q[7])
                    shader.setFloatUniform("q8", q[8])
                    shader.setFloatUniform("cells", Dissolve.CELLS)
                    shader.setFloatUniform("soft", Dissolve.SOFT)
                    drawRect(ShaderBrush(shader), blendMode = BlendMode.DstIn)
                }
                else -> {}
            }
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
