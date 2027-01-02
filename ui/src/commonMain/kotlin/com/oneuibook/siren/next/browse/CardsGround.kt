package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.oneuibook.siren.next.look.Glass
import com.oneuibook.siren.next.look.Through
import kotlin.math.max

/**
 * What the pages and the player beside them lie on as two cards ([com.oneuibook.siren.next.layout.Cards]): the bars' glass over home's
 * ground, which stays as it is whatever page comes or goes (user 12-28 "태블릿 설정여는거 이상한데", "바탕색"). The library's column and the
 * row that plays stand on it ([CardsFrame]), and it is seen in the gap between the two cards and behind their round corners
 * ([com.oneuibook.siren.next.ui.SplitBand]).
 *
 * Both draw it with the one [fill], laid out for the window, so there is no seam between them. Nothing is blurred for it: home's
 * ground is as soft as the glass would make it, and the glass's colours over it are worked out ([Glass.over]).
 */
@Stable
internal class CardsGround {
    companion object {
        val PLAIN_LIGHT = Color(0xFFE4E4E7)
        val PLAIN_DARK = Color(0xFF0E0E10)
    }
    private var on by mutableStateOf<Of?>(null)
    private data class Of(val wash: Wash, val bg: Color, val dark: Boolean, val picture: PagesGround?)

    /** The playing cover's colours in the glass, from two corners; null: nothing plays. */
    var glow by mutableStateOf<List<Int>?>(null)

    /** It is a light one: what stands on it is dark. */
    val light: Boolean get() = on?.dark == false

    /** [wash]: home's, over [look]'s own colour; [picture]: the playing cover, where that is the ground. */
    @Composable
    fun Tell(wash: Wash, look: Look, picture: PagesGround?) {
        SideEffect { on = Of(wash, look.bg, look.dark, picture) }
    }

    /**
     * The gap's own colour in a split without the library's column, one for each theme and no song's (user 2027-01-02 10:24 KST "걍 저 선이 색이
     * 바뀌는게 정신없다니까 pc모드면 몰라도"; the ground's from 12-28 on); black until the pages have said which theme it is.
     */
    val plain: Color get() = if (light) PLAIN_LIGHT else if (on == null) Color.Black else PLAIN_DARK

    /** All of this in it, as in a window [w] by [h] px from this one's top left; black until the pages have said what it is. */
    fun DrawScope.fill(w: Float, h: Float) {
        val g = on ?: return drawRect(Color.Black)
        if (g.picture != null) {
            with(g.picture.window) { fill(Offset.Zero, g.dark, Through.NOTHING) }
            drawRect(Glass.overBlur(Glass.barTint(g.dark), g.dark))
        } else {
            // (the glass over a mix of colours is the mix of what it is over each)
            drawRect(Glass.over(g.bg, g.dark))
            albumWash(g.wash.colours.map { Glass.over(it.copy(alpha = 1f), g.dark).copy(alpha = it.alpha) }, g.dark, w, h)
        }
        val c = glow?.takeIf { it.size >= 2 } ?: return
        val a = if (g.dark) Glass.WASH_DARK else Glass.WASH_LIGHT
        fun one(col: Int, x: Float, y: Float, r: Float, k: Float) = Color(Glass.washColour(col)).let { drawRect(Brush.radialGradient(listOf(it, it.copy(alpha = 0f)), Offset(w * x, h * y), max(w, h) * r), alpha = k) }
        one(c[0], 0.12f, 1f, 0.95f, a)
        one(c[1], 0.9f, 0f, 0.8f, a * 0.75f)
    }
}
