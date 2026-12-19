package com.oneuibook.siren.next.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/**
 * One widget, its look by its size (user 12-14 "4×1 4×4가 따로가 아니라 걍 사이즈 변경으로"): the home screen lists ONE
 * Siren widget (at several sizes, [PROVIDERS]); the look is the app's choice for each widget, from the size the launcher
 * gives ([AppWidgetManager.getAppWidgetOptions]), drawn again when the user resizes it ([NowPlayingWidget.resized]).
 *
 * - [BAR]: one row ([CardLook.bar]).
 * - [SIDE]: two rows and four cells wide: the cover on the left, the song, the line sung now and the buttons on its
 *   right (user 12-20, plan 10.4 나; it took the place of 3.1.0's two-row bar).
 * - [CARD]: three rows and more, the card with its lyrics and 이어서 재생 ([CardLook.views]).
 * - [SQUARE], [MINI]: two cells wide (plan B, 12-19): the cover filling the widget, or one row of the cover and two
 *   buttons.
 *
 * (Not a size-mapped RemoteViews: the widget's played part and lyric lines are small updates of ONE layout, and the
 * launcher is handed each small update merged into the last whole drawing; one layout per widget keeps that plain.)
 */
enum class WidgetShape {
    BAR, SIDE, SQUARE, MINI, CARD;

    companion object {
        /**
         * From this height, dp, a widget is the card (the card's own smallest size before 12-14: below it its cover,
         * words and buttons do not fit).
         */
        const val CARD_MIN_DP = 200

        /**
         * From this height, dp, a wide widget is two rows: the cover on the left ([SIDE]); a narrow one the cover
         * filling it ([SQUARE]). (Android's own cell sizes: one row 57 dp, two 130; [실기기] One UI's are to be read.)
         */
        const val LINE_MIN_DP = 110

        /**
         * Below this width, dp, a widget is two cells wide: [SQUARE] or [MINI] (the bar and the card want three cells
         * and more; Android's two cells are 130 dp, three 203; on One UI phones two cells are up to about 190).
         */
        const val NARROW_DP = 200

        /**
         * The look for a widget [widthDp] wide and [heightDp] high ([unknown] when the launcher does not say its
         * height: the look of the entry it was put down from; a width not known is taken as wide). Pure, for tests.
         */
        fun of(widthDp: Int, heightDp: Int, unknown: WidgetShape): WidgetShape = when {
            heightDp <= 0 -> unknown
            widthDp in 1 until NARROW_DP -> if (heightDp >= LINE_MIN_DP) SQUARE else MINI
            heightDp >= CARD_MIN_DP -> CARD
            heightDp >= LINE_MIN_DP -> SIDE
            else -> BAR
        }

        /** The look by height alone (a widget as wide as the bar). */
        fun of(heightDp: Int, unknown: WidgetShape): WidgetShape = of(0, heightDp, unknown)

        /**
         * A widget's height for its look, dp (0: not known): the height it has upright, the largest the launcher gives,
         * so the look does not change when the phone is turned on its side (no redraw is asked for then).
         */
        fun heightDp(c: Context, id: Int): Int = option(c, id, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)

        /** A widget's width for its look, dp (0: not known): the width it has upright, the smallest the launcher gives. */
        fun widthDp(c: Context, id: Int): Int = option(c, id, AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)

        private fun option(c: Context, id: Int, key: String): Int = runCatching {
            AppWidgetManager.getInstance(c).getAppWidgetOptions(id).getInt(key, 0)
        }.getOrDefault(0)

        /** [id]'s look now; [unknown]: its entry's own. */
        fun of(c: Context, id: Int, unknown: WidgetShape): WidgetShape = of(widthDp(c, id), heightDp(c, id), unknown)

        /**
         * The widget list's entries of the one widget, each with the look it is put down as (and has while the launcher
         * gives no size): 4 x 1 ([NowPlayingWidget]), 4 x 4 and 4 x 3 ([NowPlayingCard], [NowPlayingCard43]), and
         * (12-19) 4 x 2 ([NowPlayingCard42]) and 2 x 2 ([NowPlayingCard22]).
         */
        internal val PROVIDERS: List<Pair<Class<*>, WidgetShape>> = listOf(
            NowPlayingWidget::class.java to BAR,
            NowPlayingCard::class.java to CARD,
            NowPlayingCard43::class.java to CARD,
            NowPlayingCard42::class.java to SIDE,
            NowPlayingCard22::class.java to SQUARE,
        )

        /** All Siren widgets on the home screens, by their look now. */
        fun placed(c: Context): Placed {
            val by = HashMap<WidgetShape, ArrayList<Int>>()
            val m = runCatching { AppWidgetManager.getInstance(c) }.getOrNull() ?: return Placed(emptyMap())
            for ((p, unknown) in PROVIDERS) {
                val ids = runCatching { m.getAppWidgetIds(ComponentName(c, p)) }.getOrNull() ?: continue
                for (id in ids) by.getOrPut(of(c, id, unknown)) { ArrayList() } += id
            }
            return Placed(by.mapValues { it.value.toIntArray() })
        }

        /**
         * The self test's widget line (plan 10.4 마, 12-20): what the launcher says of each Siren widget on the home
         * screens, every size it gives (min / max width and height, and the list of sizes it may draw it at), with the
         * screen's density, so the sizes the looks are keyed by can be set from a real phone's values. Pure but for
         * reading them.
         */
        fun report(c: Context): String {
            val m = runCatching { AppWidgetManager.getInstance(c) }.getOrNull() ?: return "no widget manager"
            val sb = StringBuilder()
            val dm = c.resources.displayMetrics
            sb.append("density ").append(dm.density).append(", screen ").append(Math.round(dm.widthPixels / dm.density)).append('x')
                .append(Math.round(dm.heightPixels / dm.density)).append("dp\n")
            var n = 0
            for ((p, _) in PROVIDERS) {
                val ids = runCatching { m.getAppWidgetIds(ComponentName(c, p)) }.getOrNull() ?: continue
                for (id in ids) {
                    n++
                    val o = runCatching { m.getAppWidgetOptions(id) }.getOrNull() ?: android.os.Bundle()
                    sb.append(optionsLine(p.simpleName, id, o)).append('\n')
                }
            }
            if (n == 0) sb.append("no Siren widget on the home screens\n")
            return sb.toString().trimEnd()
        }

        /** One widget's line of [report]: its entry, id, the four sizes, the sizes list, and any other option. */
        internal fun optionsLine(entry: String, id: Int, o: android.os.Bundle): String {
            fun i(k: String) = o.getInt(k, 0)
            val sb = StringBuilder()
            sb.append(entry).append(" #").append(id).append(": min ").append(i(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)).append('x')
                .append(i(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)).append(", max ").append(i(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH))
                .append('x').append(i(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)).append(" dp")
            @Suppress("DEPRECATION")
            val sizes = runCatching { o.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES) }.getOrNull()
            if (!sizes.isNullOrEmpty()) sb.append(", sizes ").append(sizes.joinToString(" ") { String.format(java.util.Locale.US, "%.0fx%.0f", it.width, it.height) })
            val known = setOf(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
                AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_SIZES)
            @Suppress("DEPRECATION")
            for (k in o.keySet().sorted()) if (k !in known) sb.append(", ").append(k).append('=').append(o.get(k))
            return sb.toString()
        }

        /**
         * The widest any of [ids] is drawn, px (0: none known): the largest width the launcher gives (on its side),
         * for how often the played part is moved on ([CardLook.playedTickMs]).
         */
        fun widestPx(c: Context, ids: IntArray): Int {
            val dp = ids.maxOfOrNull { option(c, it, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) } ?: 0
            return (dp * c.resources.displayMetrics.density).toInt()
        }
    }
}

/** The Siren widgets on the home screens by their look ([WidgetShape.placed]). */
class Placed(private val by: Map<WidgetShape, IntArray>) {
    operator fun get(s: WidgetShape): IntArray = by[s] ?: IntArray(0)
    val all: IntArray get() = WidgetShape.entries.flatMap { get(it).asList() }.toIntArray()
    fun isEmpty(): Boolean = by.values.all { it.isEmpty() }
}
