package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos

/**
 * What is drawn here is a picture of a page or of a row (설정 > 홈·탐색 화면), not the page itself: it shows what is kept and
 * asks no service for anything ([PageEffect], [rememberLoaded]).
 */
internal val LocalPicture = staticCompositionLocalOf { false }

/** Home's wash for a picture of home on another page; null: none is known. */
val LocalHomeWash = staticCompositionLocalOf<Wash?> { null }

/** One item of a home's list, given its number; [draw] null: it has nothing to show now, but its number stays its own. [counts] false: a card without a title has none. */
internal class HomePart(val key: String, val counts: Boolean, val draw: (@Composable (number: Int) -> Unit)?) {
    constructor(key: String, draw: (@Composable (number: Int) -> Unit)?) : this(key, true, draw)
}

/** [part] of the row [row], with its number on home. */
internal class HomeItem<T>(val row: T, val part: HomePart, val number: Int)

/** The items of a home that shows [rows], in that order, each with its number: home's list and its picture in the settings alike. */
internal fun <T> homeItems(rows: List<T>, parts: (T) -> List<HomePart>): List<HomeItem<T>> {
    var n = 0
    return rows.flatMap { r -> parts(r).map { HomeItem(r, it, if (it.counts) ++n else 0) } }
}

/** [kept], an order the user set, with every one of [first] once: what it doesn't know (from a later version) comes after the one it follows at first. */
internal fun <T> wholeOrder(kept: List<T>, first: List<T>): List<T> {
    val l = kept.filter { it in first }.distinct().toMutableList()
    first.forEachIndexed { i, r -> if (r !in l) l.add(if (i == 0) 0 else l.indexOf(first[i - 1]) + 1, r) }
    return l
}

/** A home's list, and which row each of its items is of ([show]). */
internal class HomeList(val state: LazyListState) {
    /** The rows of the last items of the list. */
    private var rows: List<String> = emptyList()
    private val sift = HomeSift()

    /** Puts [items] at the list's end; [key]: what says whether a row shows, which the number of its cards goes by ([HomeCount]). */
    fun <T> show(list: LazyListScope, m: BrowseModel, items: List<HomeItem<T>>, key: (T) -> String, id: (T) -> String) {
        val drawn = items.filter { it.part.draw != null }
        rows = drawn.map { id(it.row) }.also { if (it != rows) HomeMeter.stands() }
        val keys = drawn.map { it.part.key }
        drawn.forEachIndexed { i, it ->
            val at = HomeRowAt(sift, keys[i], keys.take(i), whole = id(it.row) == "recent", most = HomeCount.most(m.prefs, key(it.row)))
            list.item(key = keys[i]) { InHomeRow(m, at) { it.part.draw!!(it.number) } }
        }
    }

    fun has(id: String) = id in rows

    /** Scrolls until the row [id] stands [room] px under the list's top, or as near as the list goes, in [ms] and without a bounce; false: it isn't there. */
    suspend fun bring(id: String, room: Float, ms: Int = 300): Boolean {
        val at = rows.indexOf(id)
        if (at < 0) return false
        val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        state.scroll {
            // (how far it still is: known once it is laid out, until then by the height of those that are)
            fun left(): Float {
                val info = state.layoutInfo
                val index = info.totalItemsCount - rows.size + at
                val seen = info.visibleItemsInfo
                seen.firstOrNull { it.index == index }?.let { return it.offset - room }
                val first = seen.firstOrNull() ?: return 0f
                val each = seen.sumOf { it.size }.toFloat() / seen.size
                return first.offset + (index - first.index) * each - room
            }
            val t0 = withFrameNanos { it }
            var done = 0f
            while (done < 1f) {
                val t = withFrameNanos { it }
                val p = ease.transform(((t - t0) / 1e6f / ms).coerceIn(0f, 1f))
                scrollBy(left() * ((p - done) / (1f - done)))
                done = p
            }
            // (one that came into the list only with the last step)
            for (i in 0 until 3) { val d = left(); if (kotlin.math.abs(d) < 1f || kotlin.math.abs(scrollBy(d)) < 1f) break }
        }
        return true
    }
}

@Composable
internal fun rememberHomeList(state: LazyListState = androidx.compose.foundation.lazy.rememberLazyListState()): HomeList = remember(state) { HomeList(state) }
