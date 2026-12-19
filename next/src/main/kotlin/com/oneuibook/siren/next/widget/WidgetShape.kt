package com.oneuibook.siren.next.widget

import android.appwidget.AppWidgetManager
import android.content.Context

/**
 * One widget, its look by its size (user 12-14 "4×1 4×4가 따로가 아니라 걍 사이즈 변경으로"): the home screen lists ONE
 * Siren widget (listed at three sizes, below); made one row high it is the bar ([CardLook.bar]), made taller the card with its
 * lyrics and 이어서 재생 ([CardLook.views]). The look is the app's choice for each widget, from the size the launcher
 * gives ([AppWidgetManager.getAppWidgetOptions]), drawn again when the user resizes it ([NowPlayingWidget.resized]).
 *
 * (Not a size-mapped RemoteViews: the widget's played part and lyric lines are small updates of ONE layout, and the
 * launcher is handed each small update merged into the last whole drawing; one layout per widget keeps that plain.)
 *
 * The widget list has it at three sizes (user 12-14 "같은 위젯인데 걍 사이즈별로 호출할 수 있게 하자"): 4 x 1
 * ([NowPlayingWidget], listed again), 4 x 3 ([NowPlayingCard43]) and 4 x 4 ([NowPlayingCard]); all resizable both ways
 * and drawn by this rule, so any of them made taller or lower takes the other look.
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

        /**
         * The widest any Siren widget is drawn, px (0: none known): the largest width the launcher gives (on its side),
         * for how often the played part is moved on ([CardLook.playedTickMs]).
         */
        fun widestPx(c: Context, ids: IntArray): Int {
            val m = runCatching { AppWidgetManager.getInstance(c) }.getOrNull() ?: return 0
            val dp = ids.maxOfOrNull { id -> runCatching { m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) }.getOrDefault(0) } ?: 0
            return (dp * c.resources.displayMetrics.density).toInt()
        }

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
