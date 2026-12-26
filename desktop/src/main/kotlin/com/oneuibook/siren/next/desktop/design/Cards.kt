package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.MouseOver
import com.oneuibook.siren.next.browse.SourceMarks
import com.oneuibook.siren.next.browse.isOver
import com.oneuibook.siren.next.browse.mouseRail
import com.oneuibook.siren.next.browse.overWith
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Glyph
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal const val TAG_CARD = "pc_card"
internal const val TAG_CARD_PLAY = "pc_card_play"
internal const val TAG_TILE = "pc_tile"
/** ▶ over a tile, and over a small row's cover. */
internal const val TAG_OVER_PLAY = "pc_over_play"

/** A cover [size] wide with its name and [line] under it. [play]: the round ▶ that comes on it with the mouse; [round]: someone's face. */
@Composable
internal fun CoverCard(name: String, line: String, image: String?, size: Float, modifier: Modifier = Modifier, round: Boolean = false, marks: List<Source> = emptyList(), menu: (() -> Unit)? = null,
                       play: (() -> Unit)? = null, cover: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val look = LocalLook.current
    val mouse = remember { MouseOver() }
    val over = isOver(mouse)
    Column(modifier.width(size.dp).testTag(TAG_CARD).overWith(mouse).hit(onClick, mark = Mark.BUTTON, menu = menu), horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
        Box(Modifier.size(size.dp)) {
            val shape = if (round) CircleShape else RoundedCornerShape(10.dp)
            if (cover != null) Box(Modifier.fillMaxSize().clip(shape)) { cover() }
            else Art(image, Modifier.fillMaxSize(), shape, px = 640, glyph = if (round) BIcon.ARTIST else BIcon.NOTE, rim = true)
            val seen by animateFloatAsState(if (over) 1f else 0f, tween(Times.HOVER), label = "card")
            if (marks.isNotEmpty()) SourceMarks(marks, 20.dp, Modifier.align(Alignment.BottomStart).padding(7.dp))
            if (play != null && seen > 0f) GlyphButton(Glyph.PLAY, stringResource(R.string.play), Modifier.align(Alignment.BottomEnd).padding(8.dp).testTag(TAG_CARD_PLAY).graphicsLayer { alpha = seen; translationY = (1f - seen) * 4.dp.toPx() }
                .shadow(8.dp, CircleShape), Color.White, 20, 40, look.accent, mark = Mark.ROUND, onClick = play)
        }
        Words(name, ink(Sizes.BODY, look.text), Modifier.padding(top = 8.dp))
        if (line.isNotEmpty()) Words(line, ink(Sizes.SMALL, look.text2), Modifier.padding(top = 1.dp))
    }
}

/** A place gone to often: its cover and name in a flat tile, 48 high. */
@Composable
internal fun Tile(name: String, modifier: Modifier, menu: (() -> Unit)? = null, play: (() -> Unit)? = null, cover: @Composable () -> Unit, onClick: () -> Unit) {
    val look = LocalLook.current
    val mouse = remember { MouseOver() }
    val over = isOver(mouse)
    val shape = RoundedCornerShape(8.dp)
    Row(modifier.height(48.dp).testTag(TAG_TILE).overWith(mouse).hit(onClick, mark = Mark.TABLE, menu = menu).clip(shape).background(look.text.copy(alpha = if (look.dark) 0.09f else 0.055f)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp)) { cover() }
        Words(name, ink(13.5f, look.text, STRONG), Modifier.padding(horizontal = 12.dp).weight(1f))
        if (play != null && over) GlyphButton(Glyph.PLAY, stringResource(R.string.play), Modifier.padding(end = 8.dp).testTag(TAG_OVER_PLAY), Color.White, 16, ground = look.accent, mark = Mark.ROUND, onClick = play)
    }
}

/** A shelf's name; [all] opens the whole of it, and ‹ › turn its cards ([rail]) where there are more than stand there. */
@Composable
internal fun ShelfHead(title: String, modifier: Modifier = Modifier, rail: LazyListState? = null, all: (() -> Unit)? = null) {
    val look = LocalLook.current
    Row(modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp).height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(title, ink(Sizes.SECTION, look.text, STRONG, -0.01f), Modifier.weight(1f))
        if (all != null) WordLink(stringResource(R.string.show_all), onClick = all)
        if (rail != null && (rail.canScrollBackward || rail.canScrollForward)) {
            val scope = rememberCoroutineScope()
            fun turn(way: Int) = scope.launch { rail.animateScrollBy(rail.turn(way), tween(260)) }
            IconButton(BIcon.BACK, stringResource(R.string.a11y_back), Modifier.padding(start = 6.dp), size = 13, box = 28, ground = look.under, enabled = rail.canScrollBackward) { turn(-1) }
            IconButton(BIcon.CHEVRON, stringResource(R.string.pc_forward), Modifier.padding(start = 6.dp), size = 13, box = 28, ground = look.under, enabled = rail.canScrollForward) { turn(1) }
        }
    }
}

/** How far ‹ › goes: as many whole cards as stand there, to where one begins; where they are of many widths, most of what is seen. */
private fun LazyListState.turn(way: Int): Float {
    val at = layoutInfo
    val room = at.viewportSize.width - at.beforeContentPadding - at.afterContentPadding
    val first = at.visibleItemsInfo.firstOrNull() ?: return 0f
    if (at.visibleItemsInfo.any { it.size != first.size }) return way * room * 0.9f
    val step = first.size + at.mainAxisItemSpacing
    val here = firstVisibleItemIndex + firstVisibleItemScrollOffset / step.toFloat()
    val to = here.roundToInt() + way * ((room + at.mainAxisItemSpacing) / step).coerceAtLeast(1)
    return (to - here) * step
}

/** A shelf: its head and its cards in one row, as wide as fill the page ([room] dp of it). [edge]: the page's sides, where the row ends too: no part of a card looks in there. */
@Composable
internal fun <T> Shelf(title: String, l: List<T>, room: Float, edge: Int = Sizes.EDGE, all: (() -> Unit)? = null, card: @Composable (T, Float) -> Unit) {
    val rail = rememberLazyListState()
    val size = Sizes.card(room)
    Column {
        ShelfHead(title, Modifier.padding(horizontal = edge.dp), rail, all)
        // (a little over them, for the ring at the keyboard)
        LazyRow(Modifier.padding(horizontal = (edge - RING).dp).fillMaxWidth().mouseRail(rail), rail, PaddingValues(horizontal = RING.dp), horizontalArrangement = Arrangement.spacedBy(Sizes.CARD_GAP.dp)) {
            itemsIndexed(l) { _, x -> card(x, size) }
        }
    }
}

private const val RING = 6

/** Cards in rows down a page; within its list. */
internal fun <T> LazyListScope.grid(name: String, l: List<T>, room: Float, edge: Int = Sizes.EDGE, key: (T) -> Any, card: @Composable (T, Float) -> Unit) {
    val n = Sizes.cards(room)
    val size = Sizes.card(room, n)
    val rows = l.chunked(n)
    items(rows.size, key = { i -> "$name:$i:" + key(rows[i][0]) }, contentType = { "$name:cards" }) { i ->
        Row(Modifier.padding(start = edge.dp, end = edge.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(Sizes.CARD_GAP.dp)) { for (x in rows[i]) card(x, size) }
    }
}

/** dp to px here. */
@Composable
internal fun px(dp: Float): Float = with(LocalDensity.current) { dp.dp.toPx() }

/** Where covers will stand, while they are read; two rows, still (nothing moves on a page that waits). */
@Composable
internal fun CardBones(room: Float, round: Boolean = false, rows: Int = 2) {
    val c = LocalLook.current.under
    val n = Sizes.cards(room)
    val size = Sizes.card(room, n)
    Column(Modifier.padding(horizontal = Sizes.EDGE.dp)) {
        repeat(rows) { Row(Modifier.padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(Sizes.CARD_GAP.dp)) {
            repeat(n) { Column(Modifier.width(size.dp)) {
                Box(Modifier.size(size.dp).background(c, if (round) CircleShape else RoundedCornerShape(10.dp)))
                Box(Modifier.padding(top = 12.dp).size((size * 0.7f).dp, 11.dp).background(c, RoundedCornerShape(4.dp)))
                Box(Modifier.padding(top = 8.dp).size((size * 0.45f).dp, 9.dp).background(c, RoundedCornerShape(4.dp)))
            } }
        } }
    }
}
