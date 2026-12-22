package com.oneuibook.siren.next.wear

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchList
import kotlinx.coroutines.launch

/**
 * Something to play from the phone: where the music comes from, the liked songs, the playlists and what was played lately,
 * then the songs of the one tapped. The phone fetches and plays; the watch only shows its rows.
 */
@Composable
fun BrowsePage(m: WatchModel, d: Dp, modifier: Modifier, active: Boolean) {
    val l = m.lists.lastOrNull() ?: return
    Box(modifier.fillMaxSize()) {
        Backdrop(m)
        // (each list keeps its own place: coming back finds the row that was tapped)
        for ((i, x) in m.lists.withIndex()) key(i, x.key) { if (x === l) Rows(m, x, d, active) }
    }
}

@Composable
private fun Rows(m: WatchModel, l: WatchList, d: Dp, active: Boolean) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(active) { if (active) runCatching { focus.requestFocus() } }
    val near by remember(l) { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= l.rows.size - 5 } }
    LaunchedEffect(near, l) { if (near) m.more(l) }
    LazyColumn(Modifier.fillMaxSize().onRotaryScrollEvent { e -> scope.launch { list.scrollBy(e.verticalScrollPixels) }; true }.focusRequester(focus).focusable()
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0.02f to Color.Transparent, 0.1f to Color.Black, 0.86f to Color.Black, 0.99f to Color.Transparent), blendMode = BlendMode.DstIn)
        }, list, contentPadding = PaddingValues(start = d * 0.1f, end = d * 0.1f, top = d * 0.1f, bottom = d * 0.3f), horizontalAlignment = Alignment.CenterHorizontally) {
        if (l.sources.isNotEmpty()) item(key = "sources") { Sources(m, l.sources, d) }
        else item(key = "title") { BasicText(l.title, Modifier.padding(horizontal = d * 0.05f).padding(bottom = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                lineBreak = LineBreak(LineBreak.Strategy.Balanced, LineBreak.Strictness.Default, LineBreak.WordBreak.Phrase))) }
        if (l.playable && l.rows.isNotEmpty()) item(key = "all") { Whole(m, l, d) }
        if (m.failed) item(key = "failed") { Under(stringResource(R.string.play_failed)) }
        if (m.waits(l)) item(key = "waits") { Box(Modifier.height(d * 0.3f), contentAlignment = Alignment.Center) { Turning(Modifier.size(d * 0.1f)) } }
        // (the places with an icon side by side at the head, so what was played lately is on the first screen already)
        val places = l.rows.takeWhile { it.icon.isNotEmpty() }
        if (places.isNotEmpty()) item(key = "places") { Row(Modifier.fitRound(list, "places", d), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (r in places) Place(r, d, places.size) { m.into(r) } } }
        for (i in places.size until l.rows.size) {
            val r = l.rows[i]
            if (r.head.isNotEmpty()) item { BasicText(r.head, Modifier.fillMaxWidth().padding(top = 8.dp), style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)) }
            item(key = i) { RowOf(m, l, i, r, d, Modifier.fitRound(list, i, d)) }
        }
        if (l.note.isNotEmpty()) item(key = "note") { Under(l.note) }
    }
}

/** The phone's sources, the chosen one ringed and named. */
@Composable
private fun Sources(m: WatchModel, all: List<WatchList.Source>, d: Dp) {
    Column(Modifier.padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(d * 0.02f)) {
            for (s in all) Box(Modifier.size(d * 0.205f).semantics { contentDescription = s.name; selected = s.on }
                .clickable(remember { MutableInteractionSource() }, null) { m.source(s) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(d * 0.175f).border(2.dp, if (s.on) Color.White else Color.Transparent, CircleShape).padding(4.dp)
                    .graphicsLayer { alpha = if (s.on) 1f else 0.5f }.background(Color(s.back), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon(s.icon), Color(s.ink), Modifier.fillMaxSize(0.66f))
                }
            }
        }
        BasicText(all.firstOrNull { it.on }?.name.orEmpty(), Modifier.padding(top = 2.dp), style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
    }
}

/** The whole list: in order, or shuffled. */
@Composable
private fun Whole(m: WatchModel, l: WatchList, d: Dp) {
    Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((g, name, i) in listOf(Triple(BIcon.PLAY, R.string.play, WatchAsk.ALL), Triple(BIcon.SHUFFLE, R.string.shuffle, WatchAsk.SHUFFLED))) {
            val going = m.starting == l.key to i
            val s = stringResource(name)
            Box(Modifier.size(d * 0.3f, 48.dp).semantics { contentDescription = s }.clickable(remember { MutableInteractionSource() }, null) { m.play(l, i) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(d * 0.3f, 40.dp).background(Color.White.copy(alpha = if (i == WatchAsk.ALL) 0.92f else 0.18f), RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                    val ink = if (i == WatchAsk.ALL) Color.Black else Color.White
                    if (going) Turning(Modifier.size(20.dp), ink) else Icon(g, ink, Modifier.size(20.dp))
                }
            }
        }
    }
}

/** One of the first list's fixed places. */
@Composable
private fun Place(r: WatchList.Row, d: Dp, of: Int, onClick: () -> Unit) {
    Column(Modifier.size((d * 0.8f - 8.dp * (of - 1)) / of, 52.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp)).clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon(r.icon), Color.White, Modifier.size(20.dp))
        BasicText(r.title, Modifier.padding(horizontal = 4.dp).padding(top = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Color.White, fontSize = fixed(d * 0.05f), fontWeight = FontWeight.Medium))
    }
}

/** A row as narrow as the round screen is where it stands: drawn smaller near the head and the foot, never cut. */
private fun Modifier.fitRound(list: LazyListState, key: Any, d: Dp) = graphicsLayer {
    val v = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return@graphicsLayer
    val r = d.toPx() / 2
    val top = v.offset - list.layoutInfo.viewportStartOffset - r
    // (its corners: the farther of its two edges from the middle, the touching one while it is still shown)
    val far = (maxOf(-top, top + v.size) - 7.dp.toPx()).coerceIn(0f, r * 0.93f)
    val half = kotlin.math.sqrt(r * r - far * far) - r * 0.06f
    val k = (half / (r * 0.8f)).coerceIn(0.55f, 1f)
    scaleX = k; scaleY = k
}

@Composable
private fun RowOf(m: WatchModel, l: WatchList, i: Int, r: WatchList.Row, d: Dp, modifier: Modifier) {
    val going = m.starting == l.key to i.toLong()
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(remember { MutableInteractionSource() }, null) { if (r.open.isNotEmpty()) m.into(r) else m.play(l, i.toLong()) },
        verticalAlignment = Alignment.CenterVertically) {
        val side = 40.dp
        val p = m.thumbs[r.thumb]
        if (r.thumb.isNotEmpty()) Box(Modifier.size(side).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.12f))) {
            if (p != null) Image(remember(p) { p.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f).padding(start = if (r.thumb.isEmpty()) 6.dp else 10.dp, end = 4.dp)) {
            BasicText(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium))
            if (r.sub.isNotEmpty()) BasicText(r.sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, lineHeight = 15.sp))
        }
        if (going) Turning(Modifier.size(18.dp))
    }
}

@Composable
private fun Under(s: String) = BasicText(s, Modifier.padding(vertical = 6.dp), style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center))

private fun icon(n: String) = runCatching { BIcon.valueOf(n) }.getOrDefault(BIcon.NOTE)
