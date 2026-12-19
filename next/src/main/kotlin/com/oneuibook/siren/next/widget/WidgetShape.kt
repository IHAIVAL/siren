package com.oneuibook.siren.next.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/**
 * One widget, its look by its size (user 12-14 "4×1 4×4가 따로가 아니라 걍 사이즈 변경으로"): the home screen lists ONE
 * Siren widget (at several sizes, [PROVIDERS]). Since 12-20 (plan 10.4 가) the LAUNCHER picks the look, at the size it
 * really draws the widget: every drawing is a size-keyed RemoteViews, one look for each of [KEYS]
 * ([NowPlayingWidget.sized]), and the launcher shows the largest key that fits ([pick]), again whenever the widget is
 * resized, folded or turned. (Up to 3.1.0 the app picked from the sizes the launcher reports; One UI reports larger
 * than it draws: on the 폴드 울트라 two rows, drawn 173 dp high, were taken as three and drawn as the card.)
 *
 * - [MINI], [BAR]: one row ([CardLook.mini], [CardLook.bar]).
 * - [SQUARE]: up to three cells wide (user 12-20 "3×2까진 2×2처럼"), the cover filling it ([CardLook.square]).
 * - [SIDE]: two rows and four cells wide: the cover on the left, the song, the line sung now and the buttons on its
 *   right (user 12-20, plan 10.4 나; it took the place of 3.1.0's two-row bar, [CardLook.side]).
 * - [CARD]: three rows and more, the card with its lyrics and 이어서 재생 ([CardLook.views]).
 */
enum class WidgetShape {
    BAR, SIDE, SQUARE, MINI, CARD;

    /** A size, dp, the widget's drawing has a look for ([KEYS]). */
    data class Key(val widthDp: Int, val heightDp: Int, val shape: WidgetShape)

    companion object {
        /**
         * The sizes a widget's drawing has a look for (plan 10.4 가, the table filled in so the nearest key that fits is
         * always its row's and column's). Widths: two cells up to 229 dp (the 폴드 울트라's three cells are 194 dp), four
         * from 230 (its four 264, five 335; a phone on a 5 x 6 grid about 270); 300: a five-cell widget, its cover larger.
         * Heights: one row up to 109; two rows from 110 (the fold's 173; a 5 x 6 phone's about 225), in three bands for
         * the lyric line's room (110: the line alone; 150 and 200: its Korean line too); the card from 260 (the fold's
         * three rows 273; below, the card's cover came out 35 dp). From 200 high and under 250 wide the cover fills it,
         * a 3 x 2 on a phone included. One card key only: its lyrics list (up to 300 lines) is carried once.
         * The values from the fold's unfolded screen (12-20 screenshots) and estimates; the self test's widget line
         * ([report]) gives the real ones.
         */
        val KEYS: List<Key> = listOf(
            Key(60, 40, MINI), Key(230, 40, BAR),
            Key(60, 110, SQUARE), Key(230, 110, SIDE), Key(300, 110, SIDE),
            Key(230, 150, SIDE), Key(300, 150, SIDE),
            Key(230, 200, SQUARE), Key(250, 200, SIDE),
            Key(250, 260, CARD),
        )

        /**
         * The key the launcher draws a widget [widthDp] x [heightDp] large with, as Android's AppWidgetHostView picks
         * (AOSP findBestFitLayout): of the keys that fit (the size rounded up, plus one, larger than the key both ways)
         * the nearest (squared distance); none fits: the smallest. Pure, for tests.
         */
        fun pick(widthDp: Float, heightDp: Float): Key {
            fun fits(k: Key) = Math.ceil(widthDp.toDouble()) + 1 > k.widthDp && Math.ceil(heightDp.toDouble()) + 1 > k.heightDp
            fun far(k: Key) = (k.widthDp - widthDp).let { it * it } + (k.heightDp - heightDp).let { it * it }
            return KEYS.filter(::fits).minByOrNull(::far) ?: KEYS.minBy { it.widthDp * it.heightDp }
        }

        /**
         * The widget list's entries of the one widget, each with the look its picture in the list shows
         * ([NowPlayingCard.preview]): 4 x 1 ([NowPlayingWidget]), 4 x 4 and 4 x 3 ([NowPlayingCard], [NowPlayingCard43]),
         * and (12-19) 4 x 2 ([NowPlayingCard42]) and 2 x 2 ([NowPlayingCard22]). Put down, each is drawn as all the others.
         */
        internal val PROVIDERS: List<Pair<Class<*>, WidgetShape>> = listOf(
            NowPlayingWidget::class.java to BAR,
            NowPlayingCard::class.java to CARD,
            NowPlayingCard43::class.java to CARD,
            NowPlayingCard42::class.java to SIDE,
            NowPlayingCard22::class.java to SQUARE,
        )

        /** All Siren widgets on the home screens, whichever entry they were put down from. */
        fun ids(c: Context): IntArray {
            val m = runCatching { AppWidgetManager.getInstance(c) }.getOrNull() ?: return IntArray(0)
            return PROVIDERS.flatMap { (p, _) -> runCatching { m.getAppWidgetIds(ComponentName(c, p)).asList() }.getOrDefault(emptyList()) }.toIntArray()
        }

        private fun option(c: Context, id: Int, key: String): Int = runCatching {
            AppWidgetManager.getInstance(c).getAppWidgetOptions(id).getInt(key, 0)
        }.getOrDefault(0)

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
