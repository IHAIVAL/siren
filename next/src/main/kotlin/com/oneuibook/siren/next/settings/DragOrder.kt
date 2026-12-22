package com.oneuibook.siren.next.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import kotlin.math.roundToInt

/**
 * [rows] in an order the user drags them into (old ProviderOrder), each [name]d and with its own [end]: 58dp high; a row is dragged by its handle (it lifts, 1.02×), the rows
 * it passes slide out of the way in 160ms, and the order is kept when it is let go.
 */
@Composable
internal fun DragOrder(rows: List<String>, name: @Composable (String) -> String, moved: (List<String>) -> Unit, end: @Composable (String) -> Unit = {}) {
    val look = LocalLook.current
    val rowH = 58.dp
    val rowPx = with(LocalDensity.current) { rowH.toPx() }
    val ids = remember { mutableStateListOf<String>().apply { addAll(rows) } }
    var dragging by remember { mutableStateOf<String?>(null) }
    var from by remember { mutableIntStateOf(0) }
    var dy by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxWidth().height(rowH * ids.size)) {
        ids.forEachIndexed { i, id ->
            key(id) {
                val held = dragging == id
                // (held: under the finger; let go or passed: slides to its place)
                val target = if (held) (from * rowPx + dy).coerceIn(0f, (ids.size - 1) * rowPx) else i * rowPx
                val top by animateFloatAsState(target, tween(if (held) 0 else 160), label = "row")
                val lift by animateFloatAsState(if (held) 1f else 0f, tween(180), label = "lift")
                val label = name(id)
                val drag = stringResource(R.string.lyrics_order_drag, label)
                Box(Modifier.fillMaxWidth().height(rowH).offset { IntOffset(0, top.roundToInt()) }
                    .graphicsLayer { scaleX = 1f + .02f * lift; scaleY = scaleX; shadowElevation = 6.dp.toPx() * lift }
                    .then(if (lift > 0f) Modifier.background(look.card) else Modifier)) {
                    if (i > 0 && !held) Box(Modifier.padding(start = 56.dp, end = 22.dp).fillMaxWidth().height(0.5.dp).background(look.separator))
                    Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp, rowH).semantics { contentDescription = drag }.pointerInput(id) {
                            detectDragGestures(
                                onDragStart = { from = ids.indexOf(id); dy = 0f; dragging = id },
                                onDrag = { c, d ->
                                    c.consume()
                                    dy += d.y
                                    val to = ((from * rowPx + dy) / rowPx).roundToInt().coerceIn(0, ids.size - 1)
                                    val at = ids.indexOf(id)
                                    if (to != at) { ids.removeAt(at); ids.add(to, id) }
                                },
                                onDragEnd = {
                                    val elsewhere = ids.indexOf(id) != from
                                    dragging = null
                                    if (elsewhere) moved(ids.toList())
                                },
                                onDragCancel = { dragging = null },
                            )
                        }, contentAlignment = Alignment.Center) { Icon(BIcon.DRAG, look.text3, Modifier.size(22.dp), size = 20f) }
                        BasicText(label, Modifier.weight(1f), style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        end(id)
                    }
                }
            }
        }
    }
}
