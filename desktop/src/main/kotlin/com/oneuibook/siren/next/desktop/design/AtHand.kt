package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The way out of what fills the window or the screen, in its corner [at], [near] being what counts as near it (user 12-25: "전체화면
 * 나가기버튼은 항상 띄우지 말고 주변 호버할때만"). It is seen while the mouse is near and while the keyboard is at it; for [SEEN_MS]
 * when it has come, so that it is known to be there; and as long after a finger's touch anywhere, for a finger is near nothing. A finger
 * on its place while it is not seen only calls it. [zone] goes onto the whole of what is near.
 */
@Composable
internal fun BoxScope.AtHand(at: Alignment, near: PaddingValues, zone: Modifier = Modifier, button: @Composable () -> Unit) {
    var over by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var called by remember { mutableStateOf(true) }
    var calls by remember { mutableIntStateOf(0) }
    LaunchedEffect(calls) { called = true; delay(SEEN_MS); called = false }
    val seen = over || focused || called
    val a by animateFloatAsState(if (seen) 1f else 0f, tween(if (seen) Times.PAGE else Times.PANEL), label = "at hand")
    val touch = { e: PointerEvent -> e.type == PointerEventType.Press && e.changes.any { it.type == PointerType.Touch } }
    Box(Modifier.matchParentSize().hears { e, pass -> if (pass == PointerEventPass.Final && touch(e)) calls++ })
    Box(zone.align(at).hears { e, pass ->
        if (pass == PointerEventPass.Main) when (e.type) {
            PointerEventType.Enter, PointerEventType.Move -> over = e.changes.any { it.type == PointerType.Mouse }
            PointerEventType.Exit -> over = false
        }
    }.padding(near)) {
        Box(Modifier.hears { e, pass -> if (pass == PointerEventPass.Initial && !seen && touch(e)) e.changes.forEach { it.consume() } }
            .onFocusChanged { focused = it.hasFocus }.graphicsLayer { alpha = a }) { button() }
    }
}

/** How long it is seen without the mouse. */
internal const val SEEN_MS = 3000L

/** What the pointer does here, which what lies under this hears as if this were not there. */
private fun Modifier.hears(what: (PointerEvent, PointerEventPass) -> Unit): Modifier = this then HearsElement(what)

private data class HearsElement(val what: (PointerEvent, PointerEventPass) -> Unit) : ModifierNodeElement<Hears>() {
    override fun create() = Hears(what)
    override fun update(node: Hears) { node.what = what }
    override fun InspectorInfo.inspectableProperties() { name = "hears" }
}

private class Hears(var what: (PointerEvent, PointerEventPass) -> Unit) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = what(pointerEvent, pass)
    override fun onCancelPointerInput() {}
    override fun sharePointerInputWithSiblings() = true
}
