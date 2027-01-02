package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.ui.Dock

/**
 * What stands round the pages in a window: all that follows from what it is ([WindowKind.settled] decides that), in one table (docs/DESIGN.md §9 "창이 바뀔 때").
 * Nothing else asks a width for it again.
 *
 * | the window | [bar] | [menu] | [player] |
 * |---|---|---|---|
 * | on its side and low (a phone's) | [Bar.STAND], with room for it | none | over |
 * | a split | by its width | none | beside |
 * | on its side from 840dp | [Bar.PLAY_BAR] | a rail beside the panel | over |
 * | on its side from 1200dp | [Bar.PLAY_BAR] | with its names | over |
 * | any other | by its width | none | over |
 */
data class ShellForm(
    val bar: Bar,
    /** The bar the tabs have at the window's foot by its width alone: where [bar] is another, what gives way to it on the way there ([com.oneuibook.siren.next.ui.ShellWay]). */
    val foot: Bar,
    val menu: Menu,
    val player: Player,
) {
    enum class Bar {
        /** The phone's: the tabs over the whole width and the music bar over them, the one that folds. */
        PILL,
        /** The tabs in the left half, the music bar in the right ([Dock.ROW_MIN_W]). */
        ROW,
        /** As [ROW], the lower one of a tablet-sized window. */
        TABLET_ROW,
        /** Both one under the other at the window's right edge. */
        STAND,
        /** The row that plays along the foot of a window with the library's column, no tabs ([com.oneuibook.siren.next.ui.PlayBar]). */
        PLAY_BAR,
    }
    /** The library's column at the left ([LibraryColumn]). */
    enum class Menu { NONE, RAIL_BESIDE_PANEL, NAMED }
    enum class Player { OVER, BESIDE }

    /** Where there is the column there is a panel at the right for what plays ([com.oneuibook.siren.next.ui.SidePane]), and the pages are a card ([Cards]). */
    val panel: Boolean get() = menu != Menu.NONE

    companion object {
        fun of(win: WindowSpec): ShellForm = foot(win.w, win.h).let { foot ->
            val menu = menu(win)
            ShellForm(if (menu != Menu.NONE) Bar.PLAY_BAR else if (stands(win)) Bar.STAND else foot, foot, menu, if (WindowKind.of(win).split) Player.BESIDE else Player.OVER)
        }

        /** [ShellForm.foot] of a window [w] by [h] dp. */
        fun foot(w: Float, h: Float): Bar = if (w >= Classic.EXPANDED_MIN_W && h >= WindowKind.WIDE_MIN_H) Bar.TABLET_ROW else if (w >= Dock.ROW_MIN_W) Bar.ROW else Bar.PILL

        /** [ShellForm.menu] alone, for what asks in every frame. */
        fun menu(win: WindowSpec): Menu = if (!win.sideForms || !LibraryColumn.on(WindowKind.of(win))) Menu.NONE else if (LibraryColumn.leaves(win)) Menu.RAIL_BESIDE_PANEL else Menu.NAMED

        /**
         * Whether the bar stands at the right of the window [win] (user card 12-24 23:45 KST, "가로 ①+② 먼저"): the phone app's,
         * on its side and low, where a bar at the foot covers a quarter of the pages. A window too low even for the smallest
         * tabs over the cover keeps the bar at its foot.
         */
        private fun stands(win: WindowSpec): Boolean {
            if (!win.sideForms) return false
            val kind = WindowKind.of(win)
            return (kind == WindowKind.PHONE_SIDE || kind == WindowKind.SHORT_SIDE) && win.h - win.insets.top - Dock.STAND_TOP - maxOf(win.insets.bottom, Dock.STAND_TOP) >= Dock.STAND_LEAST
        }
    }
}
