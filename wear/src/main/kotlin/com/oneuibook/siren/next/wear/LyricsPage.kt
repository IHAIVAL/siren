package com.oneuibook.siren.next.wear

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.watch.WatchLyrics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The song's lyrics: the line sung now in the middle, its Korean line under it, the letters filling as they are sung. The
 * crown or a finger looks through them; [BACK_MS] later they follow the song again. A tap on a line plays from it.
 */
@Composable
fun LyricsPage(m: WatchModel, d: Dp, modifier: Modifier, active: Boolean) {
    val l = m.lyrics?.takeIf { it.key == m.now.key }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var at by remember { mutableIntStateOf(l?.lineAt(m.position()) ?: -1) }
    // (letters sung so far in the line sung now)
    var sung by remember { mutableIntStateOf(0) }
    var looking by remember { mutableIntStateOf(0) }
    var free by remember { mutableStateOf(false) }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(active) { if (active) runCatching { focus.requestFocus() } }
    LaunchedEffect(dragged) { if (dragged) looking++ }
    LaunchedEffect(looking, dragged) { if (looking > 0) { free = true; if (!dragged) { delay(BACK_MS); free = false } } }
    LaunchedEffect(l, m.now) {
        while (l != null && l.synced) {
            val p = m.position()
            at = l.lineAt(p)
            sung = l.lines.getOrNull(at)?.let { sungTo(it, p) } ?: 0
            if (!m.now.playing) break
            delay(STEP_MS)
        }
    }
    LaunchedEffect(at, free, l) {
        if (free || at < 0) return@LaunchedEffect
        val v = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == at }
        // (LazyColumn's own place 0 is under the top padding, half a screen down: an item's middle goes to the screen's)
        if (v != null) list.animateScrollBy(v.offset + v.size / 2f, androidx.compose.animation.core.spring(0.9f, 220f))
        else { list.scrollToItem(at); list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == at }?.let { list.scrollBy(it.offset + it.size / 2f) } }
    }
    Box(modifier.fillMaxSize().onRotaryScrollEvent { e -> looking++; scope.launch { list.scrollBy(e.verticalScrollPixels) }; true }.focusRequester(focus).focusable()) {
        Backdrop(m)
        if (l == null || l.lines.isEmpty()) {
            // (the phone tells of lyrics it has; none for this long: there are none, or none yet)
            var none by remember(m.now.key) { mutableStateOf(false) }
            LaunchedEffect(m.now.key) { delay(NONE_MS); none = true }
            if (none) BasicText(stringResource(R.string.no_lyrics), Modifier.align(Alignment.Center), style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp))
            return@Box
        }
        LazyColumn(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0.04f to Color.Transparent, 0.26f to Color.Black, 0.74f to Color.Black, 0.96f to Color.Transparent), blendMode = BlendMode.DstIn)
        }, list, contentPadding = PaddingValues(vertical = d / 2)) {
            itemsIndexed(l.lines) { i, x -> LineOf(x, i == at || !l.synced, if (i == at) sung else 0, l.synced, d) { if (l.synced && x.startMs >= 0) { free = false; m.seek(x.startMs) } } }
        }
    }
}

@Composable
private fun LineOf(x: WatchLyrics.Line, now: Boolean, sung: Int, synced: Boolean, d: Dp, onTap: () -> Unit) {
    val dim = Color.White.copy(alpha = 0.42f)
    Column(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, enabled = synced, onClick = onTap)
        .padding(horizontal = d * 0.1f, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val text = if (!synced || !now || x.spans.isEmpty()) buildAnnotatedString { append(x.text) } else buildAnnotatedString {
            append(x.text)
            addStyle(SpanStyle(color = Color.White), 0, sung.coerceIn(0, x.text.length))
        }
        // (the size stays when a line's turn comes, so no line breaks anew: only its colour)
        BasicText(text, style = TextStyle(color = if (!synced) Color.White else if (now && x.spans.isEmpty()) Color.White else dim, fontSize = 18.sp, lineHeight = 23.sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center))
        if (x.trans.isNotEmpty()) BasicText(x.trans, Modifier.padding(top = 2.dp), style = TextStyle(color = if (now) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.32f),
            fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.Center))
    }
}

/** The song's picture melted into its colours: a few pixels of it stretched over the screen, dark enough to read on. */
@Composable
internal fun Backdrop(m: WatchModel) {
    val p = m.picture?.takeIf { it.first == m.now.key }?.second
    val small = remember(p) { p?.let { android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createScaledBitmap(it, 48, 48, true), 6, 6, true).asImageBitmap() } }
    val base = Color(m.now.base or (0xFF shl 24))
    Canvas(Modifier.fillMaxSize()) {
        drawRect(base)
        if (small != null) drawImage(small, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.High)
        drawRect(Color.Black.copy(alpha = 0.5f))
    }
}

/** How many letters of [x] are sung at [ms]. */
internal fun sungTo(x: WatchLyrics.Line, ms: Long): Int {
    var from = 0
    for (s in x.spans) {
        if (ms < s.startMs) return from
        if (ms < s.endMs) return from + ((s.toChar - from) * (ms - s.startMs) / (s.endMs - s.startMs).coerceAtLeast(1)).toInt()
        from = s.toChar
    }
    return from
}

private const val STEP_MS = 60L
private const val BACK_MS = 3000L
private const val NONE_MS = 2000L
