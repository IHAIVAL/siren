package com.oneuibook.siren.next.share

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.ui.wrapped

/** The letters of the lines to choose from: their head's, a line's and its translation's, without a colour. */
internal class LineInk(val head: TextStyle, val line: TextStyle, val trans: TextStyle) {
    companion object {
        /** The phone's: the lyrics page's own, bold. */
        val PHONE = LineInk(TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em), TextStyle(fontSize = 12.5.sp))
    }
}

/** The list opens with the line chosen second from the top, the one before it still there. */
@Composable
internal fun rememberLines(c: ShareChoice): LazyListState = rememberLazyListState((c.lines.minOrNull() ?: 0).minus(1).coerceAtLeast(0))

/** "가사 줄 3 / 8", and what stands at its [end]. */
@Composable
internal fun LinesHead(c: ShareChoice, ink: LineInk, modifier: Modifier, end: @Composable RowScope.() -> Unit = {}) {
    val look = LocalLook.current
    Row(modifier.fillMaxWidth().height(42.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        BasicText(stringResource(R.string.share_lines_title), style = ink.head.copy(color = look.text), maxLines = 1)
        BasicText("${c.lines.size} / ${ShareJob.MOST}", Modifier.weight(1f), style = ink.head.copy(fontWeight = FontWeight.Medium, color = if (c.full) look.accent else look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        end()
    }
}

/**
 * The song's lines as the lyrics page has them (user 12-26 "가사 선택 Ui도 일신", docs/SHARE_POPUP_PLAN.md 5): those on the
 * picture bright, on one band where they follow each other, the others faint; fainter still once no more fit. [each]: what
 * a line answers to. [end]: kept free at the right, for a bar to scroll with.
 */
@Composable
internal fun LineRows(c: ShareChoice, list: LazyListState, ink: LineInk, modifier: Modifier, side: Int = 12, end: Int = 0, each: (Int) -> Modifier) {
    val look = LocalLook.current
    val lines = c.job.lines
    val ground = if (look.dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    BoxWithConstraints(modifier) {
        val room = with(LocalDensity.current) { (maxWidth - (2 * side + end + 2 * IN + CHECK + CHECK_GAP).dp).roundToPx() }
        LazyColumn(Modifier.fillMaxWidth().faded(list), list, contentPadding = PaddingValues(start = side.dp, end = (side + end).dp, bottom = 6.dp)) {
            itemsIndexed(lines) { i, l ->
                val on = i in c.lines
                val k by animateFloatAsState(if (on) 1f else if (c.full) 0.22f else 0.45f, tween(TURN), label = "line")
                val band by animateFloatAsState(if (on) 1f else 0f, tween(TURN), label = "band")
                val up by animateDpAsState(if (i - 1 in c.lines) 0.dp else ROUND.dp, tween(TURN), label = "up")
                val down by animateDpAsState(if (i + 1 in c.lines) 0.dp else ROUND.dp, tween(TURN), label = "down")
                Row(Modifier.fillMaxWidth().background(ground.copy(alpha = ground.alpha * band), RoundedCornerShape(up, up, down, down)).then(each(i)).semantics { selected = on }
                    .padding(horizontal = IN.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).alpha(k), horizontalAlignment = if (l.right) Alignment.End else Alignment.Start) {
                        val align = if (l.right) TextAlign.End else TextAlign.Start
                        BasicText(wrapped(l.text, ink.line, room), style = ink.line.copy(color = look.text, textAlign = align))
                        l.trans?.let { BasicText(wrapped(it, ink.trans, room), Modifier.padding(top = 1.dp), style = ink.trans.copy(color = look.text2, textAlign = align)) }
                    }
                    Icon(BIcon.CHECK, look.accent, Modifier.padding(start = CHECK_GAP.dp).size(CHECK.dp).graphicsLayer { alpha = band }, size = 16f)
                }
            }
        }
    }
}

/** The list goes out over [FADE] dp at an end it goes on past, less where hardly anything is left there. */
private fun Modifier.faded(list: LazyListState) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val f = FADE.dp.toPx()
    val top = if (list.firstVisibleItemIndex > 0) f else list.firstVisibleItemScrollOffset.toFloat().coerceAtMost(f)
    val foot = if (!list.canScrollForward) 0f else list.layoutInfo.let { i -> val l = i.visibleItemsInfo.lastOrNull(); if (l == null || l.index < i.totalItemsCount - 1) f else (l.offset + l.size - i.viewportEndOffset + i.afterContentPadding).toFloat().coerceIn(1f, f) }
    if (top > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, top), size = Size(size.width, top), blendMode = BlendMode.DstIn)
    if (foot > 0f) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - foot, size.height), Offset(0f, size.height - foot), Size(size.width, foot), blendMode = BlendMode.DstIn)
}

private const val IN = 12
private const val ROUND = 14
private const val CHECK = 20
private const val CHECK_GAP = 10
private const val FADE = 22
/** A line goes onto the picture or off it, ms. */
private const val TURN = 150
