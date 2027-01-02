package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.Look

/**
 * The PC's sizes (docs/PC_FOUNDATION_PLAN.md 4.5), dp and sp at 100 %: made for a mouse, and nothing to press is under 32 but in a
 * text's own row. Every part of the PC's screens takes them from here.
 */
/** MOCK (design renewal 01-02): which look is drawn. Never commit. */
internal object Zn {
    val kind: String = System.getenv("ZN") ?: ""
    val a get() = kind == "a"
    val b get() = kind == "b"
    val on get() = kind.isNotEmpty(); val q get() = System.getenv("ZN_Q") == "1"
}

internal object Sizes {
    /** Text: what is read, what stands beside it, a section's name, a page's name. */
    const val BODY = 14f
    const val SMALL = 12f
    val SECTION get() = if (Zn.on) 20f else 18f
    val TITLE get() = if (Zn.on) 32f else 28f

    const val CONTROL = 32
    const val ICON = 17
    /** The window's upper row, the left menu open and folded, the play bar and the room it has with the ground around it, the right panel. */
    const val TOP = 44
    const val SIDE = 264
    const val SIDE_FOLDED = 64
    /** The left menu is drawn this narrow and wide; narrower than [SIDE_FOLDS] it is folded. */
    const val SIDE_MIN = 220
    const val SIDE_MAX = 360
    const val SIDE_FOLDS = 180
    val BAR get() = if (Zn.on) 104 else 76
    val FOOT get() = BAR + 2 * GAP
    const val PANEL_MIN = 320
    const val PANEL_MAX = 640
    const val PAGE_MIN = 420
    /** A song's row and its cover; a menu's item. */
    const val ROW = 40
    const val ROW_COVER = 32
    const val ITEM = 36
    /** One of the user's lists in the left menu, its cover and a second line in it. */
    const val KEEP = 46
    const val KEEP_COVER = 36
    /** The window's ground between its sheets, and their corners. */
    val GAP get() = if (Zn.b) 0 else 8
    val SHEET get() = if (Zn.b) 0 else if (Zn.a) 18 else 14
    /** A page's sides. */
    const val EDGE = 28

    /** Cards are this wide at most and at least, [CARD_GAP] apart. */
    const val CARD_MIN = 144f
    const val CARD_MAX = 184f
    const val CARD_GAP = 16f
    /** How many of them stand beside each other in [room] dp: as many as leave none wider than the most. */
    fun cards(room: Float): Int = kotlin.math.ceil((room + CARD_GAP) / (CARD_MAX + CARD_GAP)).toInt().coerceAtLeast(3)
    fun card(room: Float, n: Int = cards(room)): Float = ((room - (n - 1) * CARD_GAP) / n).coerceIn(96f, CARD_MAX)
}

/**
 * How long things take, ms: nothing on a PC slides for a third of a second. These and [Curves] are the only place that says so
 * (docs/DESIGN.md 14): nothing that moves has a number of its own.
 */
internal object Times {
    /** One page into another; the pages' old look into the new one when a pane beside them comes or goes. */
    const val PAGE = 110
    const val PANEL = 160
    /** The right panel, by its whole width. */
    const val PANEL_IN = 200
    const val PANEL_OUT = 160
    /** The left menu, between its icons and its names. */
    const val MENU = 200
    /** The raised place of a picked tab glides, and what the tab holds: the old goes, the new waits for it a little and comes. */
    const val TAB = 160
    const val TAB_GOES = 60
    const val TAB_WAITS = 40
    const val TAB_COMES = 120
    /** The light over a thing as the mouse comes to it and goes; and as it is pressed and let go. */
    const val LIGHT_IN = 60
    const val LIGHT_OUT = 140
    const val PRESS_IN = 50
    const val PRESS_OUT = 150
    /** What comes with the mouse (▶ over a cover, a line's knob), the keyboard's ring, a switched button's colour. */
    const val HOVER = 80
    /** ♡ fills, and empties. */
    const val LIKE = 150
    /** One song's cover behind the window into the next one's. */
    const val GROUND = 450
}

/** How things that move spend their time. None goes past its end or springs back. */
internal object Curves {
    /** Something comes: quick at first, and settles. */
    val ARRIVE = CubicBezierEasing(0f, 0f, 0.2f, 1f)
    /** Something goes away. */
    val LEAVE = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    /** From one place to another, both of them seen. */
    val MOVE = CubicBezierEasing(0.3f, 0f, 0f, 1f)
}

/** The two weights every one of Windows' fonts has: Malgun Gothic and Yu Gothic UI have nothing between them that Segoe has too. */
internal val PLAIN = FontWeight.Normal
internal val STRONG = FontWeight.Bold

/** What lies under the mouse; what is picked; a field to type in; what stands over the page (a menu, the picked tab). */
internal val Look.under: Color get() = text.copy(alpha = if (dark) 0.08f else 0.05f)
internal val Look.pick: Color get() = accent.copy(alpha = if (dark) 0.20f else 0.10f)
internal val Look.field: Color get() = if (dark) Color(0xFF1C1C1F) else Color.White
internal val Look.raised: Color get() = if (dark) Color(0xFF222226) else Color.White
/** The ground of a button that is not the main one. */
internal val Look.soft: Color get() = text.copy(alpha = if (dark) 0.10f else 0.065f)

/** Letters [size] sp high in lines of [line] of that, in the middle of them. */
internal fun ink(size: Float, color: Color, weight: FontWeight = PLAIN, spacing: Float = 0f, line: Float = 1.3f) = TextStyle(
    fontSize = size.sp, fontWeight = weight, color = color, letterSpacing = if (spacing == 0f) androidx.compose.ui.unit.TextUnit.Unspecified else spacing.em,
    lineHeight = (size * line).sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

@Composable
internal fun Words(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = 1) =
    BasicText(text, modifier, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis)

/** "3:07". */
internal fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 500) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
