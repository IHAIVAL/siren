package com.oneuibook.siren.next.desktop.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * What lies behind the parts that are of glass, kept as it was drawn: over a moving picture white words are read on it blurred and
 * dark (docs/PC_FEATURES_PLAN.md 6.4), whatever of it is a clip, a cover or a mirror.
 */
@Stable
internal class Behind(internal val layer: GraphicsLayer) {
    /** Something moves behind them: only then are they of glass, and is anything kept. */
    var on by mutableStateOf(false)
    internal var at by mutableStateOf(Offset.Zero)
}

@Composable
internal fun rememberBehind(): Behind { val l = rememberGraphicsLayer(); return remember(l) { Behind(l) } }

/** All of this is what [b]'s glass lies over. */
internal fun Modifier.behind(b: Behind): Modifier = onGloballyPositioned { b.at = it.positionInRoot() }.drawWithContent {
    if (!b.on) { drawContent(); return@drawWithContent }
    b.layer.record { this@drawWithContent.drawContent() }
    drawLayer(b.layer)
}

/** Of glass over [b], as much as [much] says; [moves] reads what moves there, for the two to be drawn anew together. */
@Composable
internal fun Modifier.glass(b: Behind, shape: Shape, much: () -> Float, moves: () -> Unit): Modifier {
    val pane = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { at = it.positionInRoot() }.drawWithContent {
        val k = if (b.on) much() else 0f
        if (k > 0f) {
            moves()
            val r = BLUR.dp.toPx()
            // (so that nothing from outside the kept part is missed at its edge)
            val more = r * 2f
            // (never `clip` it: a clipped layer is drawn without its effect on the PC. What is not seen is cut by the clip below)
            pane.renderEffect = BlurEffect(r, r, TileMode.Clamp)
            pane.alpha = k
            pane.record(size = IntSize((size.width + 2 * more).roundToInt(), (size.height + 2 * more).roundToInt())) {
                translate(more + b.at.x - at.x, more + b.at.y - at.y) { drawLayer(b.layer) }
            }
            clipPath(Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithContent)) }) {
                translate(-more, -more) { drawLayer(pane) }
                drawRect(Color.Black, alpha = DARK * k)
            }
        }
        drawContent()
    }
}

private const val BLUR = 22
/** A white picture is dark enough under white words. */
private const val DARK = 0.34f
