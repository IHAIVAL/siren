package com.oneuibook.siren.next.desktop.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.DeskBar
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalWash
import com.oneuibook.siren.next.browse.PAGE_CACHE
import com.oneuibook.siren.next.browse.albumWash

/** A sheet on the window's ground: the page, the right panel. */
@Composable
internal fun PlainSheet(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(Sizes.SHEET.dp)
    Box(modifier.clip(shape).background(look.card).border(1.dp, look.cardRim, shape), content = content)
}

/**
 * The cover's colours ([LocalWash]) over the first [h] dp of a page, melting into its sheet: under them the rows' letters have the
 * sheet's own ground again. It goes away with what is scrolled: [gone] px of it already have.
 */
@Composable
internal fun TopWash(h: Int, gone: () -> Float = { 0f }) {
    val look = LocalLook.current
    val cols = LocalWash.current ?: return
    Box(Modifier.fillMaxWidth().height(h.dp).graphicsLayer { translationY = -gone(); alpha = if (gone() >= size.height) 0f else 1f }.albumWash(cols, look.dark).drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to look.card.copy(alpha = if (look.dark) 0.30f else 0.18f), 0.55f to look.card.copy(alpha = 0.72f), 1f to look.card))
    })
}

/** How far a list has been scrolled, px, as long as its first item is there; else more than any head is high. */
internal fun LazyListState.gone(): Float = if (firstVisibleItemIndex > 0) 100_000f else firstVisibleItemScrollOffset.toFloat()

/** A page that goes up and down under the wheel, with its bar at the right. [wash]: the cover's colours at its top. */
@Composable
internal fun ScrollPage(list: LazyListState = rememberLazyListState(), wash: Int = 300, foot: Int = 28, modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) = Box(modifier.fillMaxSize().wheel(list)) {
    TopWash(wash) { list.gone() }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = foot.dp), cacheWindow = PAGE_CACHE, content = content)
    PageBar(list)
}

@Composable
internal fun BoxScope.PageBar(list: LazyListState, top: Int = 6) = DeskBar(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = top.dp, bottom = 6.dp))

/** A page's name in large letters, what is said of it under them, its buttons at the right. */
@Composable
internal fun PageTitle(title: String, line: String = "", modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit = {}) {
    val look = LocalLook.current
    Row(modifier.fillMaxWidth().padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, top = 20.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(title, ink(Sizes.TITLE, look.text, STRONG, -0.02f, 1.2f))
            if (line.isNotEmpty()) Words(line, ink(12.5f, look.text2), Modifier.padding(top = 3.dp))
        }
        end()
    }
}

/** What melts into [ground] at the top and at the foot of a list that goes on there. */
internal fun Modifier.melt(ground: Color, top: Float = 0f, foot: Float = 20f): Modifier = drawWithContent {
    drawContent()
    val a = top.dp.toPx()
    val b = foot.dp.toPx()
    if (a > 0f) drawRect(Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), 0f, a), size = Size(size.width, a))
    if (b > 0f) drawRect(Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground), size.height - b, size.height), Offset(0f, size.height - b), Size(size.width, b))
}

/** A few words where a page or a list has nothing to show. */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, lines: Int = 4) = Words(text, ink(13f, LocalLook.current.text2, line = 1.45f), modifier, lines)
