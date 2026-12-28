package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.ui.paneBand
import kotlin.math.round

internal const val TAG_COLUMN_GROUND = "column_ground"

/**
 * What the tablet's column stands on, and the band between it and the pages (user 12-28 "우측 구분은 자연스러운데 좌측은": a page's
 * cover ended beside the column in a straight line). The column has a pane of its own, as the player has at the other side: the
 * same black band, the same round corners ([corner] dp), and a ground that is home's ([wash], or the playing cover [picture]) and
 * stays as it is whatever page comes or goes beside it. It lies over the pages, which go on under it, and the column's glass
 * blurs it as it did them.
 */
@Composable
internal fun ColumnGround(corner: Float, look: Look, wash: Wash, picture: PagesGround?, pane: () -> LayoutCoordinates?) {
    val start = LocalPageHead.current.startNow ?: return
    val move = LocalSplitMove.current
    val path = remember { Path() }
    val d = LocalDensity.current.density
    Box(Modifier.fillMaxSize().testTag(TAG_COLUMN_GROUND).drawWithContent {
        // (on whole pixels, as the page beside it is placed)
        val r = round(start().toPx()); val l = r - round(SplitShare.BAND * density)
        clipRect(right = l) { this@drawWithContent.drawContent() }
        val c = corner * density
        paneBand(path, l, r, 0f, size.height, c, left = minOf(c, l / 2f))
    }) {
        // (a picture of its own: the column folding beside it draws none of it anew)
        Box(Modifier.matchParentSize().graphicsLayer { }.then(if (picture != null) Modifier.ground(picture, look.dark, pane)
            else Modifier.background(look.bg).albumWash(wash, look.dark, WashBreath.STILL_FN) { full -> move?.let { it.areaAt(full / d) * d } ?: full }))
    }
}
