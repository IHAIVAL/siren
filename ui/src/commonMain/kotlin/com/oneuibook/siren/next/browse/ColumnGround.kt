package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import kotlin.math.round

internal const val TAG_COLUMN_GROUND = "column_ground"

/**
 * What the tablet's column stands on: a ground of its own, home's ([wash], or the playing cover [picture]), that stays as it is
 * whatever page comes or goes beside it (user 12-28 "태블릿 설정여는거 이상한데"). It ends where the page begins, lies over the pages,
 * which go on under it, and the column's glass is over it.
 */
@Composable
internal fun ColumnGround(look: Look, wash: Wash, picture: PagesGround?, pane: () -> LayoutCoordinates?) {
    val start = LocalPageHead.current.startNow ?: return
    val move = LocalSplitMove.current
    val d = LocalDensity.current.density
    // (on whole pixels, as the page beside it is placed)
    Box(Modifier.fillMaxSize().testTag(TAG_COLUMN_GROUND).drawWithContent {
        clipRect(right = round(start().toPx())) { this@drawWithContent.drawContent() }
    }) {
        // (a picture of its own: the column folding beside it draws none of it anew)
        Box(Modifier.matchParentSize().graphicsLayer { }.then(if (picture != null) Modifier.ground(picture, look.dark, pane)
            else Modifier.background(look.bg).albumWash(wash, look.dark, WashBreath.STILL_FN) { full -> move?.let { it.areaAt(full / d) * d } ?: full }))
    }
}
