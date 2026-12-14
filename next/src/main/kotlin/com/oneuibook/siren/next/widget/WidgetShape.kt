package com.oneuibook.siren.next.widget

import android.appwidget.AppWidgetManager
import android.content.Context

/**
 * One widget, its look by its size (user 12-14 "4×1 4×4가 따로가 아니라 걍 사이즈 변경으로"): the home screen lists ONE
 * Siren widget ([NowPlayingCard]); made one row high it is the bar ([CardLook.bar]), made taller the card with its
 * lyrics and 이어서 재생 ([CardLook.views]). The look is the app's choice for each widget, from the size the launcher
 * gives ([AppWidgetManager.getAppWidgetOptions]), drawn again when the user resizes it ([NowPlayingWidget.resized]).
 *
 * (Not a size-mapped RemoteViews: the widget's played part and lyric lines are small updates of ONE layout, and the
 * launcher is handed each small update merged into the last whole drawing; one layout per widget keeps that plain.)
 *
 * The old bar provider ([NowPlayingWidget]) stays for the bars already on home screens: hidden from the widget list,
 * resizable both ways, drawn by the same rule, so an old bar made taller becomes the card too.
 */
enum class WidgetShape {
    BAR, CARD;

    companion object {
        /**
         * From this height, dp, a widget is the card (the card's own smallest size before 12-14: below it its cover,
         * words and buttons do not fit; a widget one or two rows high is the bar).
         */
        const val CARD_MIN_DP = 200

        /**
         * The look for a widget [heightDp] high ([unknown] when the launcher does not say: a card provider's widget
         * is the card, a bar's the bar, as before 12-14). Pure, for tests.
         */
        fun of(heightDp: Int, unknown: WidgetShape): WidgetShape = when {
            heightDp <= 0 -> unknown
            heightDp >= CARD_MIN_DP -> CARD
            else -> BAR
        }

        /**
         * A widget's height for its look, dp (0: not known): the height it has upright, the largest the launcher gives,
         * so the look does not change when the phone is turned on its side (no redraw is asked for then).
         */
        fun heightDp(c: Context, id: Int): Int = runCatching {
            AppWidgetManager.getInstance(c).getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        }.getOrDefault(0)

        /** All Siren widgets on the home screens, split by their look now: the bars, then the cards. */
        fun split(c: Context): Pair<IntArray, IntArray> {
            val bars = ArrayList<Int>(); val cards = ArrayList<Int>()
            fun put(ids: IntArray, unknown: WidgetShape) {
                for (id in ids) if (of(heightDp(c, id), unknown) == CARD) cards += id else bars += id
            }
            put(NowPlayingWidget.ids(c), BAR)
            put(NowPlayingCard.ids(c), CARD)
            return bars.toIntArray() to cards.toIntArray()
        }

        /** [id]'s look now; [unknown]: its provider's own. */
        fun of(c: Context, id: Int, unknown: WidgetShape): WidgetShape = of(heightDp(c, id), unknown)
    }
}
