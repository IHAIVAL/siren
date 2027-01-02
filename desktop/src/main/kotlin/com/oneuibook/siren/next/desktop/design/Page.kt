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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.DeskBar
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalSheetGround
import com.oneuibook.siren.next.browse.TopWash
import com.oneuibook.siren.next.browse.PAGE_CACHE
import com.oneuibook.siren.next.browse.gone
import com.oneuibook.siren.next.look.Through
import com.oneuibook.siren.next.look.softEdges

/** The sheet on the window's ground: the page; and the right panel where it lies over that. The playing song's cover comes through it a little ([com.oneuibook.siren.next.look.CoverGround]). [firm]: as a pane's. */
@Composable
internal fun PlainSheet(modifier: Modifier, firm: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    // (what stands over the page's rows has the same ground, so that they go under it)
    val again: (@Composable (Modifier) -> Modifier)? = if (LocalGround.current?.covered == true) ({ m -> m.pane(RectangleShape, Through.SHEET, rim = false) }) else null
    CompositionLocalProvider(LocalSheetGround provides again) { Box(modifier.pane(RoundedCornerShape(Sizes.SHEET.dp), Through.SHEET, firm = firm), content = content) }
}

/** What stands on the window's ground itself, with no sheet of its own: the left menu, the right panel beside the page. Nothing of it is seen past its place. */
@Composable
internal fun Bare(modifier: Modifier, content: @Composable BoxScope.() -> Unit) =
    CompositionLocalProvider(LocalSheetGround provides null) { Box(modifier.clipToBounds(), content = content) }

/** A page that goes up and down under the wheel, with its bar at the right. [wash]: the cover's colours at its top. */
@Composable
internal fun ScrollPage(list: LazyListState = rememberLazyListState(), wash: Int = 300, foot: Int = 28, modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) = Box(modifier.fillMaxSize().wheel(list)) {
    TopWash(wash) { list.gone() }
    LazyColumn(Modifier.fillMaxSize().softEdges(list), list, PaddingValues(bottom = foot.dp), cacheWindow = PAGE_CACHE, content = content)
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

/** A list that goes on fades out over its last [foot] dp, whatever is behind it; [soft]: with no corner at either end, as a cover's mirror does. */
internal fun Modifier.melt(foot: Float = 20f, soft: Boolean = false): Modifier = drawWithContent {
    val b = size.height - foot.dp.roundToPx()
    clipRect(bottom = b) { this@drawWithContent.drawContent() }
    // (only its foot is a layer of its own)
    drawContext.canvas.withSaveLayer(Rect(0f, b, size.width, size.height), Paint()) {
        clipRect(top = b) { this@drawWithContent.drawContent() }
        drawRect(Brush.verticalGradient(*if (soft) SOFT else STRAIGHT, startY = b, endY = size.height), Offset(0f, b), Size(size.width, size.height - b), blendMode = BlendMode.DstIn)
    }
}

private val STRAIGHT = arrayOf(0f to Color.Black, 1f to Color.Transparent)
private val SOFT = Array(9) { i -> val t = i / 8f; t to Color.Black.copy(alpha = 1f - t * t * (3f - 2f * t)) }

/** A few words where a page or a list has nothing to show. */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, lines: Int = 4) = Words(text, ink(13f, LocalLook.current.text2, line = 1.45f), modifier, lines)
