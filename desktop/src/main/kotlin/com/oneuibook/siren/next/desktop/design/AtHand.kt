package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The way out of what fills the window or the screen, in its corner [at], [near] being what counts as near it (user 12-25: "전체화면
 * 나가기버튼은 항상 띄우지 말고 주변 호버할때만"). It is seen while the mouse is near and while the keyboard is at it; for [SEEN_MS]
 * when it has come, so that it is known to be there; and as long after a finger's touch anywhere, for a finger is near nothing. A finger
 * on its place while it is not seen only calls it. [zone] goes onto the whole of what is near. [gone]: not even then, a video is watched.
 */
@Composable
internal fun BoxScope.AtHand(at: Alignment, near: PaddingValues, zone: Modifier = Modifier, gone: Boolean = false, button: @Composable () -> Unit) {
    var over by remember { mutableStateOf(false) }
    var on by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var called by remember { mutableStateOf(true) }
    var calls by remember { mutableIntStateOf(0) }
    LaunchedEffect(calls) { called = true; delay(SEEN_MS); called = false }
    val seen = (over || on || focused || called) && !gone
    val a by animateFloatAsState(if (seen) 1f else 0f, tween(if (seen) Times.PAGE else Times.PANEL), label = "at hand")
    val touch = { e: PointerEvent -> e.type == PointerEventType.Press && e.changes.any { it.type == PointerType.Touch } }
    val call = { e: PointerEvent, pass: PointerEventPass -> if (pass == PointerEventPass.Final && touch(e)) calls++ }
    Box(Modifier.matchParentSize().hears(what = call))
    val mouse = { e: PointerEvent, pass: PointerEventPass, was: Boolean -> when {
        pass != PointerEventPass.Main -> was
        e.type == PointerEventType.Enter || e.type == PointerEventType.Move -> e.changes.any { it.type == PointerType.Mouse }
        else -> was && e.type != PointerEventType.Exit
    } }
    // (what is near it, and the button on that by itself: what hears along with what lies under it is pressed after that, and here a page,
    // a video or the player's own ground lies under it)
    var size by remember { mutableStateOf(DpSize.Zero) }
    val d = LocalDensity.current
    Box(zone.align(at).hears { e, pass -> over = mouse(e, pass, over) }.padding(near).size(size))
    Box(Modifier.align(at).padding(near)) {
        Box(Modifier.onSizeChanged { size = with(d) { DpSize(it.width.toDp(), it.height.toDp()) } }.hears(through = false) { e, pass ->
            on = mouse(e, pass, on)
            call(e, pass)
            if (pass == PointerEventPass.Initial && !seen && touch(e)) e.changes.forEach { it.consume() }
        }.onFocusChanged { focused = it.hasFocus }.graphicsLayer { alpha = a }) { button() }
    }
}

/** How long it is seen without the mouse. */
internal const val SEEN_MS = 3000L

/** What the pointer does here, which what lies under this hears as if this were not there ([through]), or not at all. */
internal fun Modifier.hears(through: Boolean = true, what: (PointerEvent, PointerEventPass) -> Unit): Modifier = this then HearsElement(through, what)

private data class HearsElement(val through: Boolean, val what: (PointerEvent, PointerEventPass) -> Unit) : ModifierNodeElement<Hears>() {
    override fun create() = Hears(through, what)
    override fun update(node: Hears) { node.through = through; node.what = what }
    override fun InspectorInfo.inspectableProperties() { name = "hears" }
}

private class Hears(var through: Boolean, var what: (PointerEvent, PointerEventPass) -> Unit) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = what(pointerEvent, pass)
    override fun onCancelPointerInput() {}
    override fun sharePointerInputWithSiblings() = through
}
