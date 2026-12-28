package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.layout.Cards

/**
 * How far down a page a cover that fills its width starts, beside the tablet's column: where the page's card does, under the status
 * bar, and the player's cover beside it with it (user 12-28 "상단바 영역 들어가는것도 다르지"). Nowhere else: there it goes up to the
 * very top (12-25).
 */
@Composable
internal fun coverLead(): Dp {
    val head = LocalPageHead.current
    return if (head.startNow == null) 0.dp else maxOf(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + head.room, Cards.SIDE.dp)
}
