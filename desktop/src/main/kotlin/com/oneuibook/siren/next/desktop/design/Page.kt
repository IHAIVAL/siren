package com.oneuibook.siren.next.desktop.design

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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.DeskBar
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalSheetGround
import com.oneuibook.siren.next.browse.TopWash
import com.oneuibook.siren.next.browse.PAGE_CACHE
import com.oneuibook.siren.next.browse.gone

/** A sheet on the window's ground: the page, the right panel. The playing song's cover comes through it a little ([CoverGround]). */
@Composable
internal fun PlainSheet(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val look = LocalLook.current
    // (what stands over the page's rows has the same ground, so that they go under it)
    val again: (@Composable (Modifier) -> Modifier)? = if (LocalGround.current?.covered == true) ({ m -> m.pane(RectangleShape, rim = false, look::sheetTint) }) else null
    CompositionLocalProvider(LocalSheetGround provides again) { Box(modifier.pane(RoundedCornerShape(Sizes.SHEET.dp), tint = look::sheetTint), content = content) }
}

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

/** A list that goes on fades out over its last [foot] dp, whatever is behind it. */
internal fun Modifier.melt(foot: Float = 20f): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val b = foot.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - b, size.height), Offset(0f, size.height - b), Size(size.width, b), blendMode = BlendMode.DstIn)
}

/** A few words where a page or a list has nothing to show. */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, lines: Int = 4) = Words(text, ink(13f, LocalLook.current.text2, line = 1.45f), modifier, lines)
