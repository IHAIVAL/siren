package com.oneuibook.siren.next.desktop.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.look.Through
import com.oneuibook.siren.next.look.WindowGround
import kotlin.math.max
import kotlin.math.roundToInt

/* The playing cover behind the PC's window ([com.oneuibook.siren.next.look.CoverGround]), and the panes that lie on it. */

internal val LocalGround = staticCompositionLocalOf<WindowGround?> { null }

/** The ground itself behind all of the window, [room] px large, but for where a pane lies on it. [bare]: the panes that are always there are not. */
@Composable
internal fun GroundBack(ground: WindowGround, room: IntSize, modifier: Modifier = Modifier, bare: Boolean = false) {
    val dark = LocalLook.current.dark
    SideEffect { ground.room = room }
    Canvas(modifier.fillMaxSize()) { if (ground.covered) beside(if (bare) emptyList() else ground.hidden.values) { with(ground) { fill(Offset.Zero, dark, Through.NOTHING) } } }
}

/** [draw] everywhere but in [holes], none of which lies over another. */
private fun DrawScope.beside(holes: Collection<IntRect>, draw: () -> Unit) {
    val right = size.width.toInt()
    fun part(left: Int, top: Int, to: Int, bottom: Int) { if (to > left) clipRect(left.toFloat(), top.toFloat(), to.toFloat(), bottom.toFloat()) { draw() } }
    val edges = (holes.flatMap { listOf(it.top, it.bottom) } + listOf(0, size.height.toInt())).distinct().sorted()
    for ((top, bottom) in edges.zipWithNext()) {
        var x = 0
        for (h in holes.filter { it.top <= top && it.bottom >= bottom }.sortedBy { it.left }) { part(x, top, h.left, bottom); x = max(x, h.right) }
        part(x, top, right, bottom)
    }
}

/** A pane of [shape] on the window's ground; nothing else that lies under it shows. [firm]: it is there as long as the window is. */
@Composable
internal fun Modifier.pane(shape: Shape, through: Through = Through.PANE, rim: Boolean = true, firm: Boolean = false): Modifier {
    val ground = LocalGround.current
    val look = LocalLook.current
    var at by remember { mutableStateOf(Offset.Zero) }
    val key = remember { Any() }
    // (what of it is whole even at its round corners, and a little less)
    val corner = with(LocalDensity.current) { (Sizes.SHEET * 0.4f).dp.toPx() }
    if (ground != null && firm) DisposableEffect(ground) { onDispose { ground.hidden -= key } }
    val edge = if (ground?.covered == true) look.shine() else SolidColor(look.cardRim)
    return (if (ground == null) this else onGloballyPositioned {
        at = it.positionInRoot()
        val whole = IntRect((at.x + corner).roundToInt(), (at.y + corner).roundToInt(), (at.x + it.size.width - corner).roundToInt(), (at.y + it.size.height - corner).roundToInt())
        if (firm && ground.hidden[key] != whole) ground.hidden[key] = whole
    }).clip(shape).drawBehind {
        if (ground == null) drawRect(WindowGround.plain(look.dark, through)) else with(ground) { fill(at, look.dark, through) }
    }.then(if (rim) Modifier.border(1.dp, edge, shape) else Modifier)
}

/** The light along a pane's rim. */
private fun Look.shine() = Brush.verticalGradient(if (dark) listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f)) else listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.45f)))

/** The ground of a field or of a small button, [plain] where no cover is behind it. */
@Composable
internal fun Look.small(plain: Color): Color = if (LocalGround.current?.covered != true) plain else Color.White.copy(alpha = if (dark) 0.08f else 0.60f)
