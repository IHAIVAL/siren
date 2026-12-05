package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Tab
import kotlin.math.abs

/**
 * The bottom chrome (§3.4, old Dock): the tab pill with the places and search, and the music bar.
 *  - Phone-wide pages: the music bar above the tab pill; scrolled down it folds to one row — the first place's button,
 *    the music bar as a thin pill, search — all [BarSize.FOLD_H] tall (pending bug 8: pill height = button height).
 *  - Wide pages ([BarSize.ROW_MIN_W] dp and up): one row, the tab pill then the music bar.
 *  - Nothing playing: the tabs alone, never folded.
 * The music bar: art, title (never cut for the time: the time goes to the second line, on the artist's baseline),
 * play/pause only; a tap or a drag up opens the player, a swipe left / right is next / previous.
 */
object BarSize {
    const val ROW_MIN_W = 700f
    const val SIDE = 10f
    const val MAX_W = 460f
    const val TABS_H = 71f
    const val MINI_H = 71f
    const val GAP = 7f
    const val BOTTOM = 12f
    const val FOLD_H = 48f
    const val ROW_H = 66f
    const val ROW_M = 16f
    const val MINI_MAX = 560f

    /** The height the bar takes above the bottom inset (the pages pad by this). */
    fun height(wide: Boolean, playing: Boolean, folded: Boolean): Float = when {
        wide -> ROW_H + ROW_M
        !playing -> TABS_H + BOTTOM
        folded -> FOLD_H + BOTTOM
        else -> MINI_H + GAP + TABS_H + BOTTOM
    }
}

private val RIM = Color(0x5CFFFFFF)
private val GLASS = Color(0xE61C1C20)

@Composable
fun BottomBar(app: SirenApp, m: BrowseModel, widthDp: Float, folded: Boolean, bottomInset: Float, onOpenPlayer: () -> Unit, modifier: Modifier = Modifier, showMusic: Boolean = true) {
    val s by app.store.state.collectAsState()
    val places by m.nav.places.collectAsState()
    val wide = widthDp >= BarSize.ROW_MIN_W
    val playing = s.track != null && showMusic
    val fold by animateFloatAsState(if (folded && playing && !wide) 1f else 0f, tween(280), label = "fold")
    Box(modifier.fillMaxWidth().padding(bottom = bottomInset.dp)) {
        if (wide) {
            Row(Modifier.fillMaxWidth().padding(horizontal = BarSize.ROW_M.dp).padding(bottom = BarSize.ROW_M.dp).height(BarSize.ROW_H.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Tabs(m, places, Modifier.width((72f * (places.size + 1)).dp).fillMaxHeight())
                if (playing) MusicBar(app, BarSize.ROW_H, onOpenPlayer, Modifier.weight(1f, fill = false).width(BarSize.MINI_MAX.dp).fillMaxHeight())
            }
        } else {
            val w = minOf(widthDp - 2 * BarSize.SIDE, BarSize.MAX_W)
            Column(Modifier.align(Alignment.BottomCenter).width(w.dp).padding(bottom = BarSize.BOTTOM.dp)) {
                if (fold < 1f) {
                    if (playing) {
                        MusicBar(app, BarSize.MINI_H, onOpenPlayer, Modifier.fillMaxWidth().height((BarSize.MINI_H * (1f - fold)).dp).alphaOf(1f - fold))
                        Spacer(Modifier.height((BarSize.GAP * (1f - fold)).dp))
                    }
                    Tabs(m, places, Modifier.fillMaxWidth().height((BarSize.TABS_H - (BarSize.TABS_H - BarSize.FOLD_H) * fold).dp).alphaOf(1f - fold))
                } else Row(Modifier.fillMaxWidth().height(BarSize.FOLD_H.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val first = places.firstOrNull() ?: NavTabs.HOME
                    RoundButton(NavTabs.icon(first, m.source)) { m.go(first) }
                    MusicBar(app, BarSize.FOLD_H, onOpenPlayer, Modifier.weight(1f).fillMaxHeight())
                    RoundButton(BIcon.SEARCH) { m.select(Tab.SEARCH) }
                }
            }
        }
    }
}

private fun Modifier.alphaOf(a: Float) = this.graphicsLayer { alpha = a }

@Composable
private fun RoundButton(icon: BIcon, onClick: () -> Unit) {
    Box(Modifier.size(BarSize.FOLD_H.dp).clip(RoundedCornerShape(50)).background(GLASS).border(0.8.dp, RIM, RoundedCornerShape(50)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Icon(icon, Color.White, Modifier.size(22.dp)) }
}

/** The places and search in one glass pill; the chosen one sits in a lighter capsule. */
@Composable
private fun Tabs(m: BrowseModel, places: List<String>, modifier: Modifier) {
    val h = 71f
    val shape = RoundedCornerShape(squircleRadius(400f, h).dp)
    Row(modifier.clip(shape).background(GLASS).border(0.8.dp, RIM, shape).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
        val searchLeft by m.nav.searchLeft.collectAsState()
        val slots = if (searchLeft) listOf("search") + places else places + "search"
        for (k in slots) {
            val tab = if (k == "search") Tab.SEARCH else NavTabs.tabOf(k)
            val on = tab != null && tab == m.tab
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(if (on) Color(0x33FFFFFF) else Color.Transparent)
                .clickable { if (k == "search") m.select(Tab.SEARCH) else m.go(k) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(if (k == "search") BIcon.SEARCH else NavTabs.icon(k, m.source), if (on) Color.White else Color(0xB3FFFFFF), Modifier.size(22.dp))
                BasicText(if (k == "search") stringResource(com.oneuibook.siren.next.R.string.search) else stringResource(NavTabs.label(k, m.source)),
                    style = TextStyle(color = if (on) Color.White else Color(0xB3FFFFFF), fontSize = 10.5.sp), maxLines = 1)
            }
        }
    }
}

/** The music bar (collapsed playback bar). */
@Composable
fun MusicBar(app: SirenApp, hDp: Float, onOpen: () -> Unit, modifier: Modifier) {
    val s by app.store.state.collectAsState()
    val ready by app.art.ready.collectAsState()
    val t = s.track ?: return
    val shape = RoundedCornerShape(squircleRadius(300f, hDp).dp)
    val now = remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(s.playback.playing) { while (s.playback.playing) { withFrameMillis { }; now.longValue = android.os.SystemClock.elapsedRealtime(); kotlinx.coroutines.delay(500) } }
    val pos = s.playback.positionAt(now.longValue)
    val dur = s.playback.durationMs.coerceAtLeast(1)
    val thin = hDp < 60f
    Box(modifier.clip(shape).background(GLASS).border(0.8.dp, RIM, shape)
        .pointerInput(Unit) {
            var total = Offset.Zero
            detectDragGestures(onDragStart = { total = Offset.Zero }, onDragEnd = {
                val dx = total.x / density; val dy = total.y / density
                when {
                    abs(dx) > 60f && abs(dx) > abs(dy) -> if (dx < 0) app.spotify.next() else app.spotify.previous()
                    dy < -30f -> onOpen()
                }
            }) { ch, d -> ch.consume(); total += d }
        }
        .clickable(onClick = onOpen)) {
        Row(Modifier.fillMaxSize().padding(horizontal = if (thin) 6.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val art = ready[t.id]?.cover
            val a = (hDp - if (thin) 12f else 16f)
            Box(Modifier.size(a.dp).clip(RoundedCornerShape(squircleRadius(a, a).coerceAtMost(a * 0.22f).dp)).background(Color(0x22FFFFFF))) {
                if (art != null) Image(remember(art) { art.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                BasicText(t.title, style = TextStyle(color = Color.White, fontSize = if (thin) 13.sp else 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                // the artist and the time left share one baseline (pending bug 8)
                Row(Modifier.fillMaxWidth()) {
                    BasicText(t.artist, Modifier.weight(1f).alignByBaseline(), style = TextStyle(color = Color(0xB3FFFFFF), fontSize = if (thin) 11.sp else 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText("-" + clock(dur - pos), Modifier.alignByBaseline().padding(start = 8.dp), style = TextStyle(color = Color(0x99FFFFFF), fontSize = if (thin) 11.sp else 12.sp))
                }
            }
            Box(Modifier.size((if (thin) 40 else 48).dp).clickable { app.spotify.toggle() }, contentAlignment = Alignment.Center) {
                GlyphIcon(if (s.playback.playing) Glyph.PAUSE else Glyph.PLAY, Color.White, Modifier.size((if (thin) 22 else 26).dp))
            }
        }
        // the thin progress line along the bottom
        Canvas(Modifier.fillMaxWidth().height(2.dp).align(Alignment.BottomCenter).padding(horizontal = 14.dp)) {
            drawRect(Color(0x33FFFFFF))
            drawRect(Color(0xCCFFFFFF), size = size.copy(width = size.width * (pos.toFloat() / dur).coerceIn(0f, 1f)))
        }
    }
}

private fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}
