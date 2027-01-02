package com.oneuibook.siren.next.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.layout.Box as LBox

/**
 * The player's picture shrinking into the album side's small cover, and growing back out of it (user card 12-23 11:24 KST,
 * docs/COVER_TURN_PLAN.md). [picture] is what goes, laid out as it stands in the player; [m] how far it is
 * ([FlipFrame.shrink]); [lift] the held cover's rise, which it carries as the stage it stands for did the frame before, and
 * puts down on its way. It takes no touch. [cut]: the art alone is cut to its frame's corners; a look's has them itself.
 */
@Composable
fun CoverFlight(f: Flight, m: Float, pane: LBox, alpha: Float, lift: () -> Float, cut: Boolean = true, picture: @Composable () -> Unit) {
    val path = remember { Path() }
    fun DrawScope.shape(b: LBox, r: Float): Path = path.apply {
        rewind()
        addRoundRect(RoundRect(b.l.dp.toPx(), b.t.dp.toPx(), b.r.dp.toPx(), b.b.dp.toPx(), CornerRadius(r.dp.toPx())))
    }
    Box(Modifier.fillMaxSize().graphicsLayer {
        this.alpha = alpha
        transformOrigin = TransformOrigin(0f, 0f)
        val s = f.scale(m)
        scaleX = s; scaleY = s
        translationX = f.dx(m).dp.toPx(); translationY = f.dy(m).dp.toPx()
    }.drawWithContent {
        if (!f.whole) { drawContent(); return@drawWithContent }
        val s = f.scale(m)
        shape(f.frameInside(m), f.radius(m) / s)
        clipPath(path) { this@drawWithContent.drawContent() }
        if (f.rim(m) > 0.004f) drawPath(path, Color.White.copy(alpha = f.rim(m)), style = Stroke(1.dp.toPx() / s))
    }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val lk = 1f + CoverMoves.LIFT_GROW * lift()
            scaleX = lk; scaleY = lk
            transformOrigin = TransformOrigin((f.cover.cx / pane.w).coerceIn(0f, 1f), (f.cover.cy / pane.h).coerceIn(0f, 1f))
        }.drawWithContent {
            if (f.whole || !cut) { drawContent(); return@drawWithContent }
            // (the art's own frame, inside the rise: clipped outside it, the risen cover lost its edges on the first frame. A whole
            // picture in the cover's place, a video's or a wide cover's, draws in to the cover on its way)
            shape(f.frameInside(m), f.radius(m) / f.scale(m))
            clipPath(path) { this@drawWithContent.drawContent() }
        }) { picture() }
    }
}

/** The same [picture] at rest in the album side's small cover (this box): the cover's place on it fills the box. */
@Composable
fun LandedCover(cover: LBox, pane: LBox, picture: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(Flight.THUMB_RADIUS.dp))) {
        Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(pane.w.dp, pane.h.dp).graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0f)
            val s = Flight.THUMB / cover.w.coerceAtLeast(1f)
            scaleX = s; scaleY = s
            translationX = -s * cover.l.dp.toPx(); translationY = -s * cover.t.dp.toPx()
        }) { picture() }
    }
}

/** Takes out of this layer (offscreen, its corner the pane's) what the picture under way still covers. */
fun DrawScope.cutFlight(f: Flight, m: Float, lift: Float) {
    val r = f.radius(m).dp.toPx()
    val b = f.frame(m)
    // (the art goes with the rise on it; a whole picture's frame is the pane's own, the rise inside it)
    val g = if (f.whole) 0f else CoverMoves.LIFT_GROW * lift / 2f
    val at = LBox(b.l - b.w * g, b.t - b.h * g, b.r + b.w * g, b.b + b.h * g)
    drawRoundRect(Color.Black, Offset(at.l.dp.toPx(), at.t.dp.toPx()), Size(at.w.dp.toPx(), at.h.dp.toPx()), CornerRadius(r), blendMode = BlendMode.DstOut)
}
