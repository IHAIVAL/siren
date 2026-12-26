package com.oneuibook.siren.next.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.look.Without
import kotlin.math.ceil
import kotlin.math.floor

/**
 * [under] and [over] it with the lyric preview's letter shadow round the two of them ([previewShadow]), for an [under] that
 * moves by itself while [over] stands (docs/PLAYER_STUTTER_PLAN.md §11, L1: the plateau with its face off, whose bar's wave
 * is another one on every frame). In one layer with the shadow all of [over] was drawn and blurred anew for each step of the
 * wave: 724 of 724 frames of the player standing open, 5.3 ms each on the 폴드 울트라.
 *
 * What is seen is that one layer's picture to the pixel, put together from two: [over] with its shadow, a picture that
 * stays, and across it the band that [under] and its shadow reach, where both are drawn into a small layer of their own.
 * [reach]: the first and the last px, down from the top, that [under] draws on; null: it shows nothing now.
 */
@Composable
internal fun Shaded(reach: () -> ClosedFloatingPointRange<Float>?, under: @Composable () -> Unit, over: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    val low = rememberGraphicsLayer(); val top = rememberGraphicsLayer()
    val whole = rememberGraphicsLayer(); val band = rememberGraphicsLayer()
    val shadow = remember(density) { previewShadow(density) }
    Box(Modifier.fillMaxSize().graphicsLayer { }.drawWithContent {
        drawContent()
        val all = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())
        if (all.width <= 0 || all.height <= 0) return@drawWithContent
        val effect = shadow.takeIf { !letterShadowOff }
        whole.renderEffect = effect
        whole.record(size = all) { drawLayer(top) }
        // (what a shadow reaches: the band that changes, and round it what throws one into the band)
        val far = ceil(ShadedReach.of(density))
        val at = reach()
        val from = at?.let { floor(it.start) - far }; val to = at?.let { ceil(it.endInclusive) + far }
        if (from == null || to == null || to <= 0f || from >= all.height) { drawLayer(whole); return@drawWithContent }
        val y0 = (from - far).toInt().coerceAtLeast(0); val y1 = (to + far).toInt().coerceAtMost(all.height)
        band.renderEffect = effect
        band.topLeft = IntOffset(0, y0)
        band.record(size = IntSize(all.width, y1 - y0)) { translate(0f, -y0.toFloat()) { drawLayer(low); drawLayer(top) } }
        // (to either side as far as a shadow goes, and past the box's own top or foot where the band ends there)
        val l = -far; val r = all.width + far
        val t = if (y0 == 0) minOf(from, -far) else from; val b = if (y1 == all.height) maxOf(to, all.height + far) else to
        clipRect(l, t, r, b, ClipOp.Difference) { drawLayer(whole) }
        clipRect(l, t, r, b) { drawLayer(band) }
    }) {
        Box(Modifier.fillMaxSize().drawnInto(low)) { under() }
        // (one picture: the band has it as it is, not sign by sign)
        top.compositingStrategy = CompositingStrategy.Offscreen
        Box(Modifier.fillMaxSize().drawnInto(top)) { over() }
    }
}

/** A frame record is taken without the letters' shadow: by itself, or with everything blurred. */
internal val letterShadowOff: Boolean get() = Without.LETTER_SHADOW.now || Without.BLUR.now

/** What is in it goes to [layer] and is not drawn here. */
private fun Modifier.drawnInto(layer: GraphicsLayer): Modifier = drawWithContent { val all: ContentDrawScope = this; layer.record { all.drawContent() } }

/** How far the letters' shadow is seen from what throws it, px. */
internal object ShadedReach {
    /** Three times the blur's sigma, as Android makes it from the radius (0.57735 r + 0.5), and the drop. */
    fun of(density: Float): Float = 3f * (0.57735f * SHADOW_BLUR * density + 0.5f) + SHADOW_DROP * density
}
