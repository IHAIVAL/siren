package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.look.Glass

/**
 * What the pages and the player beside them lie on as two cards: the glass of the bars over home's ground, as the tablet's column is
 * ([ColumnGround]), seen in the gap between the two and behind their round corners (user 12-28 "오른쪽 구분바도 꼭 검은색이어야 하아").
 * The player draws it, over what the panes show there ([com.oneuibook.siren.next.ui.paneBand]); black until the pages have said what it is.
 */
@Stable
internal class CardsGround {
    private var on by mutableStateOf<Of?>(null)
    private data class Of(val wash: Wash, val bg: Color, val dark: Boolean)

    /** It is a light one: what stands on it is dark. */
    val light: Boolean get() = on?.dark == false

    /** [wash]: home's, over [look]'s own colour. */
    @Composable
    fun Tell(wash: Wash, look: Look) {
        SideEffect { on = Of(wash, look.bg, look.dark) }
    }

    /** It at the end of pages [w] px wide and [h] high, from their top to their foot; asked as it is drawn. */
    fun at(w: Float, h: Float): Brush {
        val g = on ?: return Brush.verticalGradient(listOf(Color.Black, Color.Black))
        val cols = g.wash.colours
        return Brush.verticalGradient(List(STOPS + 1) { Glass.over(AlbumWash.at(cols, g.dark, g.bg, w, h * it / STOPS, w, h), g.dark) }, 0f, h)
    }

    private companion object { const val STOPS = 8 }
}
