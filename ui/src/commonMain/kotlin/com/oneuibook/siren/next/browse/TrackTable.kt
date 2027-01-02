package com.oneuibook.siren.next.browse

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.MenuEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/*
 * The song table of a PC's pages (docs/PC_REBUILD_PLAN.md §3.4, stage R2): which songs it shows and in what order, which of
 * them are picked, and what the keyboard does with them. Its drawing is TableView.kt; the head over it DeskHead.kt. What is
 * picked and where songs are taken to is the same where a page's songs are the phone's rows (SongEdit.kt).
 */

/** From this page width on, dp, songs stand in a table where there is a [LocalDesk]; narrower they are the phone's rows. */
const val TABLE_FROM = 380f

/** The page's own width, dp. */
@Composable
internal fun pageW(): Float = LocalPageW.current.takeIf { it > 0f } ?: rememberWin().w

/** Whether the page has its songs in a table. */
@Composable
internal fun tabled(): Boolean = LocalDesk.current != null && pageW() >= TABLE_FROM

/** A song of a table: [number] in the first column of an album's page, [line] under its title, [plays] where a play takes another source's than the row's own. */
@Stable
internal class TableSong(
    /** Made as it is first asked for: a Spotify song's goes to the core ([sawSong]), too much for a long list at once. */
    private val made: Lazy<BrowseItem>, val number: String, val key: String, line: String? = null, val marks: List<Source> = emptyList(),
    plays: BrowseItem? = null,
    /** It can't be played now. */
    val gone: Boolean = false,
    /** Words over it: the disc it is the first of. */
    val over: String? = null,
) {
    constructor(item: BrowseItem, number: String, key: String, line: String? = null, marks: List<Source> = emptyList(), plays: BrowseItem? = null, gone: Boolean = false, over: String? = null) :
        this(lazyOf(item), number, key, line, marks, plays, gone, over)

    val item: BrowseItem get() = made.value
    private val ownLine = line
    private val ownPlays = plays
    val line: String get() = ownLine ?: item.subtitle
    val plays: BrowseItem get() = ownPlays ?: item

    /** What finding looks through. */
    val words: String by lazy(LazyThreadSafetyMode.NONE) { TrackTable.plain(listOf(item.title, this.line, item.albumName).joinToString("\n")) }

    companion object {
        /** [l] numbered from 1, or as [number] says; [over]: what stands over a song. */
        fun of(l: List<BrowseItem>, number: (Int, BrowseItem) -> Int = { i, _ -> i + 1 }, over: (Int, BrowseItem) -> String? = { _, _ -> null }): List<TableSong> =
            l.mapIndexed { i, it -> TableSong(it, number(i, it).toString(), "$i:${it.uri}", over = over(i, it)) }
    }
}

/** What a table can be in the order of; [OWN]: the list's own. [down]: its first press puts the largest first (the newest day). */
internal enum class TableSort(val down: Boolean = false) { OWN, TITLE, ARTIST, ALBUM, ADDED(true), LENGTH }

/** What the page does with its songs. They are named by their places in the list itself, whatever the table shows. */
internal class TableDoes(
    /** Plays from the [at]-th of [order] (null: of the list as it is); [at] null: from the start. */
    val play: (order: List<Int>?, at: Int?) -> Unit,
    val shuffle: (order: List<Int>?) -> Unit = {},
    /** The menu of one song, where the page has its own. */
    val menu: ((Int) -> Unit)? = null,
    /** More rows of a song's own menu. */
    val rows: ((Int) -> List<MenuEntry>)? = null,
    /** Songs out of the list, and into another place: before them stand [to] of the others. */
    val takeOut: ((List<Int>) -> Unit)? = null,
    /** What a menu calls the former. */
    val outName: Int = R.string.pl_remove_track,
    val move: ((songs: List<Int>, to: Int) -> Unit)? = null,
)

/** One page's table. */
@Stable
internal class TrackTable(sort: TableSort = TableSort.OWN, down: Boolean = false, find: String = "") {
    var sort by mutableStateOf(sort)
        private set
    /** Largest first. */
    var down by mutableStateOf(down)
        private set
    val field = TextFieldState(find)
    /** The page has a field to find songs with ([TableFind]). */
    var finds = true
    /** Hears of a sort the user picked. */
    var onSort: ((TableSort, Boolean) -> Unit)? = null

    var songs by mutableStateOf<List<TableSong>>(emptyList())
        private set
    private val index by computedStateOf { HashMap<String, Int>(songs.size * 2).also { m -> songs.forEachIndexed { i, s -> m[s.key] = i } } }

    /** The page's songs as they are now; what was picked stays so as long as it is there. */
    fun take(l: List<TableSong>) {
        if (l === songs) return
        songs = l
        if (picked.isEmpty() && cursor == null) return
        val there = l.mapTo(HashSet(l.size * 2)) { it.key }
        if (picked.any { it !in there }) picked = picked.filterTo(LinkedHashSet()) { it in there }
        if (cursor !in there) cursor = null
        if (anchor !in there) anchor = null
    }

    private val sought by computedStateOf { plain(field.text.toString().trim()).split(' ').filter { it.isNotEmpty() } }
    val finding: Boolean get() = sought.isNotEmpty()

    /** The places in [songs] of what the table shows, in its order. */
    val shown: List<Int> by computedStateOf {
        val l = songs
        val words = sought
        val of = l.indices.filter { i -> words.all { it in l[i].words } }
        ordered(of, l, this.sort, this.down)
    }
    private val places by computedStateOf { HashMap<String, Int>(shown.size * 2).also { m -> shown.forEachIndexed { p, i -> m[songs[i].key] = p } } }
    /** The table is the list as it is. */
    val own: Boolean get() = sort == TableSort.OWN && !finding

    /** Where the song [key] stands in the table; -1: not there. */
    fun place(key: String?): Int = places[key ?: return -1] ?: -1

    // ---- order and finding

    /**
     * A press on a column's name: its order, then the other way round, then the list's own again. The title's column has the
     * artists under the titles, and [artistToo] goes through theirs as well.
     */
    fun press(column: TableSort, artistToo: Boolean) {
        val round = buildList {
            add(column to column.down); add(column to !column.down)
            if (artistToo) { add(TableSort.ARTIST to false); add(TableSort.ARTIST to true) }
            add(TableSort.OWN to false)
        }
        val next = if (column == TableSort.OWN) TableSort.OWN to false else round[(round.indexOf(sort to down) + 1) % round.size]
        sort = next.first; down = next.second
        onSort?.invoke(sort, down)
        toTop()
    }

    /** Asked with Ctrl+F: counts up, and the field on the screen takes the keyboard. */
    var asked by mutableStateOf(0)
        private set

    fun seek() { asked++ }
    fun clear() { field.clearText() }

    // ---- picking

    var picked by mutableStateOf<Set<String>>(emptySet())
        private set
    /** The song the keyboard is at. */
    var cursor by mutableStateOf<String?>(null)
        private set
    /** Where a row of them began. */
    private var anchor: String? = null
    /** The rows' focus goes along with the keyboard: one of them has it. */
    var focused = false
    /** The row to take the focus once it is there. */
    var focusAt by mutableStateOf<String?>(null)

    /** The mouse's press on [key]: that one alone; with Ctrl one more or less; with Shift all from the last one to it. */
    fun press(key: String, ctrl: Boolean = false, shift: Boolean = false) {
        when {
            shift -> range(key, ctrl)
            ctrl -> { picked = if (key in picked) picked - key else picked + key; anchor = key }
            else -> { picked = setOf(key); anchor = key }
        }
        cursor = key
    }

    /** The keyboard's focus came to [key]; what is picked stays. */
    fun at(key: String) { cursor = key; if (anchor == null) anchor = key }

    private fun range(to: String, more: Boolean) {
        val b = place(to)
        val a = place(anchor).let { if (it < 0) { anchor = to; b } else it }
        if (b < 0) return
        val l = (minOf(a, b)..maxOf(a, b)).map { songs[shown[it]].key }
        picked = if (more) picked + l else l.toSet()
    }

    /** The table's first song, from the find field. */
    fun pickFirst() { shown.firstOrNull()?.let { press(songs[it].key) } }

    fun all() { picked = shown.mapTo(LinkedHashSet()) { songs[it].key }; if (cursor == null) cursor = picked.firstOrNull() }
    fun none() { picked = emptySet(); anchor = cursor }

    /** The places in [songs] of what is picked, in the table's order. */
    fun pickedPlaces(): List<Int> = picked.let { p -> shown.filter { songs[it].key in p } }

    private var lastPress: String? = null
    private var lastAt = 0L

    /** This press on [key] at [ms] is a double click's second. */
    fun twice(key: String, ms: Long, within: Long): Boolean {
        val again = lastPress == key && ms - lastAt <= within
        lastPress = if (again) null else key
        lastAt = ms
        return again
    }

    // ---- playing

    /** Plays from [key] on: the list as it is, or as the table has it. */
    fun play(key: String?, does: TableDoes) {
        if (own) { does.play(null, index[key ?: return] ?: return); return }
        val p = place(key)
        if (p >= 0) does.play(shown, p)
    }

    /** ▶ of the page: what the table shows, from its first song. */
    fun playAll(does: TableDoes) { if (own) does.play(null, null) else if (shown.isNotEmpty()) does.play(shown, null) }
    fun shuffle(does: TableDoes) { if (own) does.shuffle(null) else if (shown.isNotEmpty()) does.shuffle(shown) }

    // ---- where it stands on the page

    lateinit var list: LazyListState
    /** Px to a dp. */
    var px = 1f
    /** A row's height, dp. */
    var rowDp = ROW_DP
    /** Which item of the list the columns' names are; the rows follow it. -1: they are not there. */
    var head = -1
    /** Px from the page's top to the foot of what stands over the list there once the names are pinned ([TableTop]). */
    var over = 0f
    /** The page's top, px in the window, and its left. */
    var pageTop = 0f
    var pageLeft = 0f

    /** Px from the page's top to the columns' names; far away where they are not on the screen. */
    fun headY(): Float {
        val info = list.layoutInfo
        info.visibleItemsInfo.firstOrNull { it.key == HEAD }?.let { return (it.offset + info.beforeContentPadding).toFloat() }
        return if (head >= 0 && (info.visibleItemsInfo.firstOrNull()?.index ?: 0) > head) -FAR else FAR
    }

    /** Whether the names are pinned (their own place is above). */
    var pinned: () -> Boolean = { false }
    /** Whether the page's head is scrolled away and the thin row with its find field is there instead. */
    var folded: () -> Boolean = { false }

    /** Another order, or other songs: from the first of them on, the names where they are. */
    fun toTop() {
        if (!::list.isInitialized) return
        if (pinned()) list.requestScrollToItem(head, -(over - HEAD_DP * px - list.layoutInfo.beforeContentPadding).toInt())
        else list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
    }

    /** The [p]-th row into view. */
    suspend fun show(p: Int) {
        val info = list.layoutInfo
        val i = head + 1 + p
        val top = over - info.beforeContentPadding
        val foot = (info.viewportEndOffset - info.afterContentPadding).toFloat()
        val row = info.visibleItemsInfo.firstOrNull { it.index == i }
        when {
            row == null && i < list.firstVisibleItemIndex -> list.scrollToItem(i, -top.toInt())
            row == null -> list.scrollToItem(i, -(foot - rowDp * px).toInt())
            row.offset < top -> list.scrollBy(row.offset - top)
            row.offset + row.size > foot -> list.scrollBy(row.offset + row.size - foot)
        }
    }

    /** Px from the page's top to the row [key]; null: it is not on the screen. */
    fun topOf(key: String): Float? = list.layoutInfo.let { l -> rowKey(key).let { k -> l.visibleItemsInfo.firstOrNull { it.key == k } }?.let { (it.offset + l.beforeContentPadding).toFloat() } }

    /** The song put at [to] into view, once the list has it there. */
    suspend fun seeStep(to: Int) { repeat(2) { withFrameNanos {} }; show(to) }

    /** The first row that is whole under the names. */
    private fun firstSeen(): Int {
        val info = list.layoutInfo
        return info.visibleItemsInfo.firstOrNull { place(keyOf(it.key)) >= 0 && it.offset + info.beforeContentPadding >= over - 1f }?.let { place(keyOf(it.key)) } ?: 0
    }

    // ---- the keyboard

    /** What the page's keys do here (docs/PC_REBUILD_PLAN.md §3.2). True: it was one of them. */
    fun key(e: KeyEvent, does: TableDoes, scope: CoroutineScope): Boolean {
        if (e.type != KeyEventType.KeyDown || e.isAltPressed || e.isMetaPressed) return false
        val ctrl = e.isCtrlPressed
        val shift = e.isShiftPressed
        if (ctrl) return when (e.key) {
            Key.F -> { if (finds) seek(); finds }
            Key.A -> { all(); true }
            else -> false
        }
        val last = shown.lastIndex
        if (last < 0) return false
        val now = place(cursor)
        fun go(p: Int): Boolean {
            val to = p.coerceIn(0, last)
            val k = songs[shown[to]].key
            if (shift) range(k, false) else { picked = setOf(k); anchor = k }
            cursor = k
            scope.launch { show(to); if (focused) focusAt = k }
            return true
        }
        val page = ((list.layoutInfo.viewportSize.height - list.layoutInfo.afterContentPadding - over) / (rowDp * px)).toInt().coerceAtLeast(2) - 1
        return when (e.key) {
            Key.DirectionDown -> go(if (now < 0) firstSeen() else now + 1)
            Key.DirectionUp -> go(if (now < 0) firstSeen() else now - 1)
            Key.PageDown -> go(if (now < 0) firstSeen() else now + page)
            Key.PageUp -> go(if (now < 0) 0 else now - page)
            Key.MoveHome -> go(0)
            Key.MoveEnd -> go(last)
            Key.Enter, Key.NumPadEnter -> if (now < 0) false else { play(cursor, does); true }
            Key.Delete -> does.takeOut?.let { out -> pickedPlaces().takeIf { it.isNotEmpty() }?.let { out(it.sorted()); true } } ?: false
            else -> false
        }
    }

    // ---- taking songs to another place

    /**
     * The songs [keys] in the mouse's hand; [gap]: the boundary they would go to, counted in rows from the first; -1: none.
     * [by]: the row they are held by, where the others make room for it ([aside]); null: a line shows the boundary.
     */
    @Stable
    class Drag(val keys: Set<String>, val by: String? = null) {
        var gap by mutableStateOf(-1)
        /** The list goes on under the mouse at its edge: up, down, or not. */
        var edge by mutableStateOf(0)
        /** The mouse, px from the page's top. */
        var y = 0f
    }

    var drag by mutableStateOf<Drag?>(null)
        private set

    /** What goes along with [key]: all that is picked when it is one of them, else it alone. */
    fun along(key: String): Set<String> = if (key in picked) picked else setOf(key)

    /** [room]: the other rows make room for it. */
    fun lift(key: String, room: Boolean = false) { drag = Drag(along(key), key.takeIf { room }) }

    /** Whether the row at [place] stands aside for the one in the hand: a row up (-1), a row down (1), or not (0). */
    fun aside(place: Int): Int {
        val d = drag ?: return 0
        return aside(place, place(d.by ?: return 0), d.gap)
    }

    /** The mouse is at [y], px from the page's top. */
    fun over(y: Float) {
        val d = drag ?: return
        d.y = y
        val info = list.layoutInfo
        val at = y - info.beforeContentPadding
        val rows = info.visibleItemsInfo.filter { place(keyOf(it.key)) >= 0 }
        val r = rows.firstOrNull { at < it.offset + it.size } ?: rows.lastOrNull() ?: return
        val p = place(keyOf(r.key))
        val own = if (d.by == null) -1 else place(d.by)
        d.gap = if (own >= 0) instead(own, p) else p + if (at > r.offset + r.size / 2f) 1 else 0
        val near = rowDp * px * 0.8f
        val foot = info.viewportSize.height - info.afterContentPadding
        d.edge = if (y < over + near && list.canScrollBackward) -1 else if (y > foot - near && list.canScrollForward) 1 else 0
    }

    /** Let go: what was held goes to the boundary it is at, unless it stands there already. */
    fun drop(does: TableDoes) {
        val d = drag ?: return
        drag = null
        if (d.gap < 0) return
        val held = places(d.keys)
        put(held, d.gap - held.count { it < d.gap }, does)
    }

    fun putBack() { drag = null }

    /** The songs [keys] one place up or down ([by] -1, 1) or all the way ([far]), together; where the first of them stands then, null: nowhere else to go. */
    fun step(keys: Set<String>, by: Int, far: Boolean, does: TableDoes): Int? {
        val held = places(keys)
        val to = stepped(held, songs.size, by, far) ?: return null
        return if (put(held, to, does)) to else null
    }

    /** The places in [songs] of [keys]. */
    private fun places(keys: Set<String>): List<Int> = songs.indices.filter { songs[it].key in keys }

    private fun put(held: List<Int>, to: Int, does: TableDoes): Boolean {
        val move = does.move ?: return false
        if (!own || stays(held, to)) return false
        still = true
        move(held, to)
        return true
    }

    /** The list's songs are about to stand in the order the user gave them. */
    private var still = false

    /**
     * What is on the screen stays where it is as songs are put elsewhere: the list would go along with its first row, were that
     * one of them. To be called once the list has the new order, before it is laid out.
     */
    fun hold() {
        if (!still) return
        still = false
        if (::list.isInitialized) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
    }

    companion object {
        /** The rows' height and the names', dp. */
        const val ROW_DP = 40f
        const val HEAD_DP = 31f
        const val HEAD = "table_head"
        private const val KEY = "song:"
        private const val FAR = 1e6f

        /** A row's key in the page's list, and the song's back from it. */
        fun rowKey(key: String) = KEY + key
        fun keyOf(key: Any): String? = (key as? String)?.takeIf { it.startsWith(KEY) }?.substring(KEY.length)

        /** Letters as they are compared: no case, and 全角 and 半角 the same. */
        fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

        /** [of], places in [l], in the order of [sort]; those that are alike stay in the list's own. */
        fun ordered(of: List<Int>, l: List<TableSong>, sort: TableSort, down: Boolean): List<Int> {
            if (sort == TableSort.OWN) return of
            val by: Comparator<Int> = when (sort) {
                TableSort.ADDED -> compareBy { l[it].item.added }
                TableSort.LENGTH -> compareBy { l[it].item.durationMs }
                else -> {
                    val col = Collator.getInstance()
                    val keys = of.associateWith { i ->
                        col.getCollationKey(when (sort) { TableSort.TITLE -> l[i].item.title; TableSort.ALBUM -> l[i].item.albumName; else -> l[i].item.subtitle })
                    }
                    Comparator { a, b -> keys.getValue(a).compareTo(keys.getValue(b)) }
                }
            }
            return of.sortedWith(if (down) by.reversed() else by)
        }

        /** Whether [held] (places, ascending) put after [to] of the others changes nothing. */
        fun stays(held: List<Int>, to: Int): Boolean = held.isEmpty() || (held.last() - held.first() == held.size - 1 && held.first() == to)

        /** The boundary that puts the row at [own] where the one at [to] is; -1: its own place. */
        fun instead(own: Int, to: Int): Int = if (to == own) -1 else if (to > own) to + 1 else to

        /** How the row at [place] stands aside as the one at [own] would go to the boundary [gap]: the rows between close up over its old place. */
        fun aside(place: Int, own: Int, gap: Int): Int = if (own < 0 || gap < 0) 0 else if (place in own + 1 until gap) -1 else if (place in gap until own) 1 else 0

        /**
         * How many of the others stand before [held] (places among [size], ascending) once they went together one place up or
         * down ([by]) from the first or the last of them, or all the way ([far]). Null: they are there already.
         */
        fun stepped(held: List<Int>, size: Int, by: Int, far: Boolean): Int? {
            if (held.isEmpty()) return null
            val last = size - held.size
            val to = when { by < 0 -> if (far) 0 else held.first() - 1; far -> last; else -> held.last() - held.size + 2 }.coerceIn(0, last)
            return to.takeIf { !stays(held, it) }
        }

        val SAVER = Saver<TrackTable, List<Any>>({ listOf(it.sort.name, it.down, it.field.text.toString()) },
            { TrackTable(TableSort.valueOf(it[0] as String), it[1] as Boolean, it[2] as String) })
    }
}

/** The page's table over [songs]; its order and what is looked for stay with the page. [first]: the order it starts in. */
@Composable
internal fun rememberTrackTable(songs: List<TableSong>, first: TableSort = TableSort.OWN): TrackTable {
    val t = rememberSaveable(saver = TrackTable.SAVER) { TrackTable(first) }
    t.Takes(songs)
    return t
}

/** [songs] are what it has now. */
@Composable
internal fun TrackTable.Takes(songs: List<TableSong>) {
    // (before anything on the page reads them, and without the page hearing of every pick)
    remember(this, songs) { Snapshot.withoutReadObservation { take(songs) } }
    SideEffect { hold() }
}
