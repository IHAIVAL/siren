package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.CubicBezierEasing
import com.oneuibook.siren.next.look.CoverGround
import kotlin.math.abs
import kotlin.math.min

/**
 * The browse pages' look, the old app's values (Ui.java, Widgets.java): One UI grouped background, white/near-black cards,
 * three text greys, the accent (Prism red by default; Settings > Display picks another in N10).
 */
@Immutable
data class Look(
    val dark: Boolean,
    val accent: Color = Color(0xFFE92D44),
    /** A page's own background (the artist page's colour, ARTIST_PAGE_PLAN C1); null: the theme's. */
    val page: Color? = null,
    /** The quieter letters' colour where they stand on a cover's own ground; null: the theme's. */
    val second: Color? = null,
    /** The playing cover lies behind the page ([com.oneuibook.siren.next.look.CoverGround]): the cards on it let it through. */
    val sheer: Boolean = false,
) {
    val bg = page ?: if (dark) Color(0xFF010102) else Color(0xFFF2F2F5)
    val card = if (dark) Color(0xFF17171A) else Color.White
    /** A card that lies on a page, with rows in it: as a sheet of the PC's over a cover, on the cover's own ground and so without a blur of its own. */
    val block = if (sheer) card.copy(alpha = CoverGround.SHEET) else card
    val text = if (dark) Color(0xFFFCFCFF) else Color(0xFF010102)
    val text2 = second ?: if (dark) Color(0xFF99999E) else Color(0xFF77777A)
    val text3 = if (dark) Color(0x66EBEBF5) else Color(0x4D3C3C43)
    val chip = if (dark) Color(0xFF252528) else Color(0xFFE8E8ED)
    val separator = if (dark) Color(0x1EFFFFFF) else Color(0x10000000)
    val placeholder = if (dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EE)
    val pressed = if (dark) Color(0x33FFFFFF) else Color(0x1A000000)
    /** Thin frame around covers (Widgets.coverCard). */
    val coverRim = if (dark) Color(0x1EFFFFFF) else Color(0x12000000)
    val cardRim = if (dark) Color(0x1AFFFFFF) else Color(0x10000000)
}

val LocalLook = staticCompositionLocalOf { Look(dark = false) }

/**
 * The page lies on the playing cover (its [Look.page] is then transparent), at a PC on a sheet that lets it through: what draws that
 * ground once more, for what stands over a page's rows and hides them. Null: a page has a colour of its own.
 */
val LocalSheetGround = compositionLocalOf<(@Composable (Modifier) -> Modifier)?> { null }

/** The page's own ground under what its rows go under. */
@Composable
internal fun Modifier.pageGround(look: Look): Modifier = if (look.bg.alpha > 0f) background(look.bg) else LocalSheetGround.current?.invoke(this) ?: this

/** On a sheet that lets the cover through the sheet's plain colour: under a picture that melts into its page. */
internal fun Look.solid(): Look = if (bg.alpha > 0f) this else copy(page = card)

/** Old Ui text styles: sans-serif at 400/500/600/700, letter spacing as each element had it. */
object Type {
    val bigTitle = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em)
    val section = TextStyle(fontSize = 20.5.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.022).em)
    val barTitle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)
    val rowTitle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.01).em)
    val rowSub = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal)
    val caption = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal)
    // (one size for one job on every page: the user's pick of 2027-01-02, docs/SIZES.md)
    /** How long a song is, at its row's end. */
    val LENGTH = 13.5.sp
    /** The words of a big button, of a small one (a chip, a pill). */
    val BUTTON = 16.sp
    val CHIP = 13.5.sp
    /** A line of a menu and of a settings card, and what is said under it. */
    val LINE = 16.5.sp
    val NOTE = 13.sp
    /** A line of the library's column. */
    const val SIDE = 15f
    /** The small grey title over a card of settings or of the song's info. */
    val PART = 13.5.sp
    val cardTitle = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.012).em)
    val cardSub = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal)
}

/** Page side margin of lists and grids (Widgets.PAGE_MARGIN_DP). */
const val PAGE_MARGIN = 20

/**
 * The squircle rule (user 12-01 "모든 디자인요소 스퀘어클로 통일"): a near-square element is round; any other gets corners of
 * about a third of its short side, at most 20dp (old Ui.shapeR).
 */
object SquircleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val m = min(size.width, size.height)
        val r = when {
            m <= 0f -> 0f
            abs(size.width - size.height) < m * 0.2f -> m / 2f
            else -> min(with(density) { 20.dp.toPx() }, m * 0.34f)
        }
        return RoundedCornerShape(r).createOutline(size, layoutDirection, density)
    }
}

/** One UI recoil press (100ms linear in, 350ms 0.22,0.25,0,1 out). Scales: icons .90, buttons/tiles .96, rows .98. */
object Press {
    const val ICON = 0.90f
    const val BUTTON = 0.96f
    const val ROW = 0.98f
    private val release = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)

    /**
     * [onLong]: a long press (a song's menu on cards, old setOnLongClickListener → trackMenu); at a PC the mouse's right button
     * too. [tip]: what a button without words says there while the mouse rests on it; [mark]: how it shows the mouse.
     */
    @OptIn(ExperimentalFoundationApi::class)
    fun Modifier.pressable(scale: Float, onClick: (() -> Unit)?, label: String? = null, onLong: (() -> Unit)? = null, tip: String? = label.takeIf { scale == ICON },
                           mark: Mark = Mark.of(scale)): Modifier = if (onClick == null) this else composed {
        val src = remember { MutableInteractionSource() }
        val down by src.collectIsPressedAsState()
        val s by animateFloatAsState(if (down) scale else 1f, if (down) tween(100) else tween(350, easing = release), label = "press")
        val desk = LocalDesk.current
        graphicsLayer { scaleX = s; scaleY = s }.then(if (desk == null && !Keys.here) Modifier else Modifier.mark(mark, tip, onLong))
            .combinedClickable(src, indication = null, onClickLabel = label, onLongClick = onLong, onClick = onClick)
            // (a button of a picture alone: its words are its name for a screen reader too)
            .then(if (tip == null) Modifier else Modifier.semantics { contentDescription = tip })
    }
}
