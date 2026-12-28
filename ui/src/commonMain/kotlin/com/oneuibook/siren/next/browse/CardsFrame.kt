package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import kotlin.math.min
import kotlin.math.round

internal const val TAG_CARDS_FRAME = "cards_frame"

/**
 * How a tablet's page stands as a card on the ground ([CardsGround]), dp: beside the library's column, [top] under the window's top,
 * [side] from its right, and [foot] over its foot, which is another on every frame the row that plays comes or goes. [corner]: how
 * round it is; [all]: at the window's edges too. [w], [h]: the window's size.
 */
internal class PageCard(val w: Float, val h: Float, val corner: Float, val top: Float, val side: Float, val all: Boolean, val foot: () -> Float) {
    /** It in pages [size] px large beside a column [column] px wide, on whole pixels, as what is on it. */
    fun Density.at(size: Size, column: Float): RoundRect {
        // (beside the player the pages end where the gap does, which has their corners there: SplitBand)
        val whole = size.width >= (w - 0.5f) * density
        fun px(v: Float) = round(v * density)
        val foot = px(foot())
        val r = corner * density
        fun corner(v: Float) = CornerRadius(min(r, v))
        val low = if (all) r else min(r, foot)
        return RoundRect(Rect(round(column), px(top), size.width - if (whole) px(side) else 0f, size.height - foot),
            topLeft = corner(column), bottomLeft = corner(column), topRight = corner(if (whole && all) r else 0f), bottomRight = corner(if (whole) low else 0f))
    }
}

/**
 * The ground round the page's [card], over the pages, which go on under it: under the library's column, the row that plays and the
 * status bar. Only drawn: neither the player's way nor the handle's lays out or composes anything for it.
 */
@Composable
internal fun CardsFrame(ground: CardsGround, card: PageCard, look: Look) {
    val start = LocalPageHead.current.startNow ?: return
    val path = remember { Path().apply { fillType = PathFillType.EvenOdd } }
    val line = remember { Path() }
    Box(Modifier.fillMaxSize().testTag(TAG_CARDS_FRAME).drawBehind {
        val page = with(card) { at(size, start().toPx()) }
        path.rewind(); path.fillType = PathFillType.EvenOdd
        path.addRect(Rect(Offset.Zero, size)); path.addRoundRect(page)
        clipPath(path) { with(ground) { fill(card.w * density, card.h * density) } }
        // MOCK 12-28 (the third picture): a faint line round the page
        if (com.oneuibook.siren.next.layout.Cards.edge > 0f) {
            val t = density
            line.rewind(); line.addRoundRect(RoundRect(Rect(page.left + t / 2, page.top + t / 2, page.right - t / 2, page.bottom - t / 2),
                page.topLeftCornerRadius, page.topRightCornerRadius, page.bottomRightCornerRadius, page.bottomLeftCornerRadius))
            drawPath(line, edgeOf(look.dark), style = Stroke(t))
        }
    })
}

internal fun edgeOf(dark: Boolean) = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
