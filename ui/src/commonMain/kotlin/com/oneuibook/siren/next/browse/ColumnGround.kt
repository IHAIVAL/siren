package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.round

internal const val TAG_COLUMN_GROUND = "column_ground"

/**
 * What the tablet's column stands on: a ground of its own, home's ([wash], or the playing cover [picture]), that stays as it is
 * whatever page comes or goes beside it (user 12-28 "태블릿 설정여는거 이상한데"). It ends where the page begins, but
 * for the page's corners there, round by [corner] dp (12-28 "걍 여기에 코너 주면 되는거 아닌가"), behind which it is seen. It lies over the
 * pages, which go on under it, and the column's glass is over it, of the same shape ([ColumnShape]).
 */
@Composable
internal fun ColumnGround(corner: Float, look: Look, wash: Wash, picture: PagesGround?, pane: () -> LayoutCoordinates?) {
    val start = LocalPageHead.current.startNow ?: return
    val move = LocalSplitMove.current
    val d = LocalDensity.current.density
    val path = remember { Path() }
    // (on whole pixels, as the page beside it is placed)
    Box(Modifier.fillMaxSize().testTag(TAG_COLUMN_GROUND).drawWithContent {
        path.rewind(); path.column(round(start().toPx()), size.height, corner * density)
        clipPath(path) { this@drawWithContent.drawContent() }
    }) {
        // (a picture of its own: the column folding beside it draws none of it anew)
        Box(Modifier.matchParentSize().graphicsLayer { }.then(if (picture != null) Modifier.ground(picture, look.dark, pane)
            else Modifier.background(look.bg).albumWash(wash, look.dark, WashBreath.STILL_FN) { full -> move?.let { it.areaAt(full / d) * d } ?: full }))
    }
}

/** The column [w] px wide, and under the pages' two corners beside it, round by [round] px, the bit of it that is seen there. */
internal fun Path.column(w: Float, h: Float, round: Float) {
    // (none where the column is not there)
    val r = minOf(round, w)
    moveTo(0f, 0f)
    lineTo(w + r, 0f)
    arcTo(Rect(w, 0f, w + 2f * r, 2f * r), 270f, -90f, false)
    lineTo(w, h - r)
    arcTo(Rect(w, h - 2f * r, w + 2f * r, h), 180f, -90f, false)
    lineTo(0f, h)
    close()
}

/** That as the shape of a box as wide as the column and a corner of [r] dp. */
internal class ColumnShape(private val r: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        with(density) { r.dp.toPx() }.let { r -> Outline.Generic(Path().apply { column(size.width - r, size.height, r) }) }
}
