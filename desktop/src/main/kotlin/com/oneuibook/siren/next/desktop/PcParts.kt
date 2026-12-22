package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Stand-ins for the phone's own parts, which come with the shared ui/ module (docs/RUST_PC_PLAN.md SU0–SU3).

internal val Ground = Brush.verticalGradient(listOf(Color(0xFF1B2230), Color(0xFF0D1017)))
internal val Card = Color(0x14FFFFFF)
internal val Line = Color(0x1FFFFFFF)
internal val White = Color(0xFFF3F5F9)
internal val Soft = Color(0xFFA9B2C3)
internal val Bad = Color(0xFFFF9D8F)
internal val Accent = Color(0xFFDDE6FF)
internal val Dark = Color(0xFF141821)

@Composable
internal fun Label(text: String, color: Color = White, size: Int = 15, weight: FontWeight = FontWeight.Normal, lines: Int = Int.MAX_VALUE, modifier: Modifier = Modifier) =
    BasicText(text, modifier, TextStyle(color, size.sp, weight, lineHeight = (size * 1.4f).sp), overflow = TextOverflow.Ellipsis, maxLines = lines)

@Composable
internal fun Button(text: String, onClick: () -> Unit, main: Boolean = false, modifier: Modifier = Modifier) {
    val i = remember { MutableInteractionSource() }
    val over by i.collectIsHoveredAsState()
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(if (main) Accent else if (over) Color(0x33FFFFFF) else Color(0x1FFFFFFF))
            .hoverable(i).clickable(i, null, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        Alignment.Center,
    ) { Label(text, if (main) Dark else White, 15, FontWeight.SemiBold, 1) }
}

/** The mark of a round button: drawn, so that it looks the same with every font. */
internal enum class Mark(val says: String) { PLAY("재생"), PAUSE("일시정지"), NEXT("다음 곡"), PREVIOUS("이전 곡") }

@Composable
internal fun MarkButton(mark: Mark, size: Dp, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val over by i.collectIsHoveredAsState()
    Box(
        Modifier.size(size).clip(CircleShape).background(if (over) Color(0x1FFFFFFF) else Color.Transparent)
            .hoverable(i).clickable(i, null, role = Role.Button, onClick = onClick).semantics { contentDescription = mark.says },
        Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.46f)) {
            val (w, h) = this.size
            fun triangle(from: Float, to: Float) = drawPath(Path().apply { moveTo(from, 0f); lineTo(to, h / 2); lineTo(from, h); close() }, White)
            fun bar(x: Float, thick: Float) = drawRect(White, Offset(x, 0f), Size(thick, h))
            when (mark) {
                Mark.PLAY -> triangle(w * .12f, w)
                Mark.PAUSE -> { bar(w * .12f, w * .26f); bar(w * .62f, w * .26f) }
                Mark.NEXT -> { triangle(0f, w * .8f); bar(w * .82f, w * .15f) }
                Mark.PREVIOUS -> { triangle(w, w * .2f); bar(w * .03f, w * .15f) }
            }
        }
    }
}

/** A square picture, or the note on a plain ground. */
@Composable
internal fun Cover(covers: Covers, art: String, px: Int, corner: Dp, modifier: Modifier) {
    val image = covers.of(art, px)
    Box(modifier.clip(RoundedCornerShape(corner)).background(Card).border(1.dp, Line, RoundedCornerShape(corner)), Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Label("♪", Soft, 22)
    }
}

/**
 * Compose on the desktop scrolls by the wheel only, and hands a finger on over as a mouse; so a drag scrolls here, and
 * goes on a little when let go.
 */
@Composable
internal fun Modifier.dragScroll(state: ScrollableState): Modifier = draggable(
    rememberDraggableState { state.dispatchRawDelta(-it) }, Orientation.Vertical,
    onDragStopped = { v -> if (kotlin.math.abs(v) > 200) state.animateScrollBy(-v * 0.35f, androidx.compose.animation.core.tween(500, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) },
)

internal fun clock(ms: Long): String = (ms / 1000).let { "${it / 60}:${"%02d".format(it % 60)}" }
