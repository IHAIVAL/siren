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
 * [side] from its right, or as far as what stands there takes ([beside], [com.oneuibook.siren.next.ui.SidePane]), and [foot] over its foot, which is another on every frame the row that plays comes or goes. [corner]: how
 * round it is. [w], [h]: the window's size. [grown]: how far it is one, 0 (the page has all of the window) .. 1 ([com.oneuibook.siren.next.ui.ShellWay]).
 */
internal class PageCard(val w: Float, val h: Float, val corner: Float, val top: Float, val side: Float, val beside: () -> Float, val grown: () -> Float = { 1f }, val foot: () -> Float) {
    /** How far over the pages' foot it ends now, dp. */
    val ends: () -> Float = { foot() * grown() }
    /** It in pages [size] px large beside a column [column] px wide, on whole pixels, as what is on it. */
    fun Density.at(size: Size, column: Float): RoundRect {
        // (beside the player the pages end where the gap does)
        val whole = size.width >= (w - 0.5f) * density
        fun px(v: Float) = round(v * density)
        val k = grown()
        val r = CornerRadius(corner * density * k)
        val l = CornerRadius(if (side > 0f) corner * density * k else min(corner * density * k, column))
        return RoundRect(Rect(round(column), px(top * k), size.width - if (whole) px(maxOf(side * k, beside())) else 0f, size.height - px(foot() * k)), topLeft = l, bottomLeft = l, topRight = r, bottomRight = r)
    }
}

/**
 * The ground round the page's [card], and the faint line round that, over the pages, which go on under it: under the library's column,
 * the row that plays and the status bar. Only drawn: neither the player's way nor the handle's lays out or composes anything for it.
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
        line.rewind(); line.addRoundRect(page.inside(density / 2f))
        drawPath(line, pageLine(look.dark), alpha = card.grown(), style = Stroke(density))
    })
}

private fun RoundRect.inside(d: Float) = RoundRect(Rect(left + d, top + d, right - d, bottom - d), topLeftCornerRadius, topRightCornerRadius, bottomRightCornerRadius, bottomLeftCornerRadius)

/** The faint line round the page's card, 1dp: it is seen on home and in the settings, whose ground is all but the cards' own. */
internal fun pageLine(dark: Boolean) = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
