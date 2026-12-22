package com.oneuibook.siren.next.wear

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.watch.WatchOutputs
import kotlinx.coroutines.launch

/** Where the sound can go, the phone's own list. A tap moves it there; nothing else on the watch ever does. */
@Composable
fun OutputsPage(m: WatchModel, d: Dp, modifier: Modifier, active: Boolean) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(active) { if (active) runCatching { focus.requestFocus() } }
    Box(modifier.fillMaxSize().onRotaryScrollEvent { e -> scope.launch { list.scrollBy(e.verticalScrollPixels) }; true }.focusRequester(focus).focusable()) {
        Backdrop(m)
        val o = m.outputs
        LazyColumn(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0.03f to Color.Transparent, 0.14f to Color.Black, 0.84f to Color.Black, 0.98f to Color.Transparent), blendMode = BlendMode.DstIn)
        }, list, contentPadding = PaddingValues(start = d * 0.12f, end = d * 0.12f, top = d * 0.13f, bottom = d * 0.28f), horizontalAlignment = Alignment.CenterHorizontally) {
            item { BasicText(stringResource(R.string.output), Modifier.padding(bottom = 6.dp), style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)) }
            if (o == null) item { Small(stringResource(R.string.output_loading)) }
            else {
                items(o.rows, key = { it.key }) { r -> Device(m, r, d) }
                if (o.note.isNotEmpty()) item { Small(o.note) }
            }
        }
    }
}

@Composable
private fun Device(m: WatchModel, r: WatchOutputs.Row, d: Dp) {
    val going = m.going == r.key
    val ink = Color.White.copy(alpha = if (!r.enabled) 0.35f else if (r.current || going) 1f else 0.72f)
    Column(Modifier.fillMaxWidth().semantics { selected = r.current }
        .clickable(remember { MutableInteractionSource() }, null, enabled = r.enabled) { m.pick(r.key) }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(runCatching { Glyph.valueOf(r.glyph) }.getOrDefault(Glyph.SPEAKER), ink, Modifier.size(d * 0.1f))
            BasicText(r.name, Modifier.weight(1f).padding(horizontal = 9.dp, vertical = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = if (r.current) FontWeight.SemiBold else FontWeight.Normal))
            if (r.current) GlyphIcon(Glyph.CHECK, Color(ink(m.now.accent)), Modifier.size(d * 0.085f)) else if (going) Turning(Modifier.size(d * 0.075f))
        }
        if (m.stuck == r.key) BasicText(stringResource(R.string.output_stuck), Modifier.padding(start = d * 0.1f + 9.dp, bottom = 6.dp),
            style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 15.sp))
    }
}

/** The sound is on its way there. */
@Composable
internal fun Turning(modifier: Modifier, ink: Color = Color.White) {
    val a by rememberInfiniteTransition(label = "going").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn")
    Canvas(modifier) {
        val w = size.width * 0.13f
        drawArc(ink, a, 250f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
    }
}

@Composable
private fun Small(s: String) = BasicText(s, Modifier.padding(top = 8.dp), style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center))
