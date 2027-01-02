package com.oneuibook.siren.next.browse

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.MenuEntry
import org.json.JSONArray
import org.json.JSONObject

/*
 * What the user keeps off home, how many cards a row has, and a card that two rows have (docs/FULL_SPEC_PLAN.md C3). All of
 * it is done as home is shown: no service hears of it, and what it puts forward stays as it is.
 */

/** Something kept off home: a card ([artist] false), or an artist with everything by them. */
data class HomeHidden(val source: Source, val uri: String, val title: String, val line: String, val image: String?, val artist: Boolean) {
    private fun named(s: String) = title.trim().equals(s.trim(), ignoreCase = true)

    fun takes(x: BrowseItem): Boolean {
        if (UnifiedLibrary.sourceOf(x) != source) return false
        if (!artist) return keyOf(x) == uri
        if (x.isArtist || x.type == LocalLibrary.TYPE_ARTIST) return if (uri.isNotEmpty()) keyOf(x) == uri else named(x.title)
        val by = artistsOf(x)
        // (by who they are where the list says it, else by name)
        return by.any { if (uri.isNotEmpty() && it.uri.isNotEmpty()) it.uri == uri else named(it.name) }
    }

    companion object {
        fun keyOf(x: BrowseItem): String = x.uri.ifEmpty { x.type + ":" + x.id }

        /** An artist's address as an artist's own card has it (a YouTube Music song names the bare id). */
        private fun pageOf(x: BrowseItem, uri: String) = if (uri.isEmpty() || UnifiedLibrary.sourceOf(x) != Source.YTM || uri.startsWith("ytm:")) uri else "ytm:$uri"

        /** Who a song or an album is by; empty for a playlist, or where its list does not say. */
        fun artistsOf(x: BrowseItem): List<ByArtist> {
            val song = x.isTrack || x.type == LocalLibrary.TYPE_TRACK || ItemMenu.isYtmSong(x)
            if (!song && x.type != "album" && x.type != LocalLibrary.TYPE_ALBUM && x.type != com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM) return emptyList()
            if (x.artists.isNotEmpty()) return x.artists
            val name = x.artistName.ifEmpty { if (UnifiedLibrary.sourceOf(x) == Source.YTM) "" else x.subtitle.substringBefore(", ") }
            return if (name.isBlank()) emptyList() else listOf(ByArtist(name, pageOf(x, x.artistUri)))
        }

        fun card(x: BrowseItem) = HomeHidden(UnifiedLibrary.sourceOf(x), keyOf(x), x.title, x.subtitle, x.image, false)

        /** The artist of [x], or the one it is; null: nobody is named. */
        fun artist(x: BrowseItem): HomeHidden? {
            val from = UnifiedLibrary.sourceOf(x)
            if (x.isArtist || x.type == LocalLibrary.TYPE_ARTIST) return HomeHidden(from, keyOf(x), x.title, "", x.image, true)
            return artistsOf(x).firstOrNull()?.let { HomeHidden(from, it.uri, it.name, "", null, true) }
        }
    }
}

/** The list of them, kept in the settings (in the backup; not among the looks that devices share). */
class HomeHides(private val prefs: SharedPreferences) {
    var all by mutableStateOf(read())
        private set

    fun add(h: HomeHidden) { if (all.none { same(it, h) }) keep(listOf(h) + all) }
    fun remove(h: HomeHidden) = keep(all.filterNot { same(it, h) })
    fun clear() = keep(emptyList())
    /** The settings were changed from outside (a backup read). */
    fun again() { all = read() }

    fun takes(x: BrowseItem) = all.any { it.takes(x) }

    private fun same(a: HomeHidden, b: HomeHidden) = a.source == b.source && a.artist == b.artist && a.uri == b.uri && (a.uri.isNotEmpty() || a.title == b.title)

    private fun keep(l: List<HomeHidden>) {
        all = l
        val a = JSONArray()
        for (h in l) a.put(JSONObject().put("s", h.source.prefix).put("u", h.uri).put("t", h.title).put("l", h.line).put("i", h.image.orEmpty()).put("a", h.artist))
        prefs.edit().putString(PREF, a.toString()).apply()
    }

    private fun read(): List<HomeHidden> = runCatching {
        val a = JSONArray(prefs.getString(PREF, null) ?: "[]")
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            HomeHidden(Source.ofPrefix(o.optString("s")) ?: return@mapNotNull null, o.optString("u"), o.optString("t"), o.optString("l"), o.optString("i").ifEmpty { null }, o.optBoolean("a"))
        }
    }.getOrDefault(emptyList())

    companion object { const val PREF = "home_hidden_list" }
}

/** How many cards a row of home has. */
enum class HomeCount(val label: Int) {
    FEW(R.string.home_count_few), NORMAL(R.string.home_count_normal), MANY(R.string.home_count_many);

    /** What a row reads where it stops at [n] by itself. */
    fun cap(n: Int) = if (this == MANY) n * 2 else n

    companion object {
        /** [row]: what says whether the row shows ([HomePrefs.key], [UnifiedHome.key]). */
        private fun key(row: String) = row + "_count"
        fun of(p: SharedPreferences, row: String): HomeCount = p.getString(key(row), null)?.let { k -> entries.firstOrNull { it.name.equals(k, true) } } ?: NORMAL
        fun set(p: SharedPreferences, row: String, c: HomeCount) = p.edit().apply { if (c == NORMAL) remove(key(row)) else putString(key(row), c.name.lowercase()) }.apply()

        /** How many cards each row has at most by itself; one that is not here has as many as there are. */
        private val USUAL: Map<String, Int> = mapOf(
            "recent" to RECENT_HOME, "today" to 12, "newforyou" to 24, "foryou" to HomeRows.HEARD_MAX, "artists" to 15, "liked" to 30, "savedalbums" to 50, "playlists" to 50, "artistrecords" to 20, "newalbums" to 20,
        ).mapKeys { HomePrefs.key(it.key) } + mapOf(
            UnifiedRow.RECENT to RECENT_HOME, UnifiedRow.HEARD to HomeRows.HEARD_MAX, UnifiedRow.PLAYLISTS to 50, UnifiedRow.LISTS to 20, UnifiedRow.NEW_MUSIC to 20, UnifiedRow.LIKELY to 20,
            UnifiedRow.LIKED to 30, UnifiedRow.TODAY to 12, UnifiedRow.NEW_FOR_YOU to 24, UnifiedRow.SAVED_ALBUMS to 50, UnifiedRow.ARTIST_RECORDS to 20, UnifiedRow.NEW_ALBUMS to 20,
            UnifiedRow.ARTISTS to 15, UnifiedRow.ADDED to UnifiedHome.ADDED_MAX, UnifiedRow.DEVICE_ALBUMS to 40,
        ).mapKeys { UnifiedHome.key(it.key) }

        /** The rows that stop before their lists do, so that more of them can be shown without asking a service for more. */
        private val MORE: Set<String> = setOf("recent", "today", "foryou", "liked").mapTo(HashSet()) { HomePrefs.key(it) } +
            setOf(UnifiedRow.RECENT, UnifiedRow.HEARD, UnifiedRow.LISTS, UnifiedRow.NEW_MUSIC, UnifiedRow.LIKELY, UnifiedRow.LIKED, UnifiedRow.TODAY, UnifiedRow.ADDED, UnifiedRow.DEVICE_ALBUMS).map { UnifiedHome.key(it) }

        /** What [row] can be set to; empty: its number of cards is not the user's (mixes, moods, charts, a service's own rows). */
        fun choices(row: String): List<HomeCount> = when (row) { in MORE -> entries; in USUAL -> listOf(FEW, NORMAL); else -> emptyList() }

        /** The most cards [row] draws as it is set; null: as many as it has. */
        fun most(p: SharedPreferences, row: String): Int? = if (of(p, row) == FEW) USUAL[row]?.let { (it + 1) / 2 } else null
    }
}

/** What the rows of one home show, so that a card two of them have stands in the first alone. */
internal class HomeSift {
    val shown = mutableStateMapOf<String, List<String>>()
}

/** The row being drawn: its item's [key], the ones [before] it, whether its cards are never dropped ([whole]), and the most it draws. */
internal data class HomeRowAt(val sift: HomeSift, val key: String, val before: List<String>, val whole: Boolean, val most: Int?)

/** null: no row of home's (explore draws the same rows). */
internal val LocalHomeRow = compositionLocalOf<HomeRowAt?> { null }

/** Opens what home offers on a card that is no song; null: not on home. */
val LocalHomeMenu = staticCompositionLocalOf<((BrowseItem) -> Unit)?> { null }

/** A long press on [it]'s card: a song's menu anywhere, any card's on home. */
@Composable
internal fun cardMenu(it: BrowseItem): (() -> Unit)? {
    val home = LocalHomeMenu.current
    val song = LocalItemMenu.current
    return if (home != null && it.type != "mix") ({ home(it) }) else if (it.isTrack && song != null) ({ song(it) }) else null
}

/** A row with so few cards left is not worth cutting: it keeps those it shares with the rows over it. */
private const val LEAST = 3

/** [l], a row's cards, as home shows them: without what the user hid, what a row over it has, and more than the row is to have. */
@Composable
internal fun <T> homeCards(m: BrowseModel, l: List<T>?, item: (T) -> BrowseItem): List<T>? {
    val at = LocalHomeRow.current ?: return l
    if (l == null) return null
    val hidden = m.homeHides.all
    val mine = remember(l, hidden) { if (hidden.isEmpty()) l else l.filterNot { x -> hidden.any { h -> h.takes(item(x)) } } }
    val cut by remember(mine, at) {
        computedStateOf {
            val over = if (at.whole) emptySet() else at.before.flatMapTo(HashSet()) { at.sift.shown[it].orEmpty() }
            val left = if (over.isEmpty()) mine else mine.filter { HomeHidden.keyOf(item(it)) !in over }.let { k -> if (k.size < minOf(LEAST, mine.size)) mine else k }
            left to mine.size - left.size
        }
    }
    val (left, dropped) = cut
    val out = remember(left, at.most) { if (at.most != null && left.size > at.most) left.take(at.most) else left }
    val uris = remember(out) { out.map { HomeHidden.keyOf(item(it)) } }
    SideEffect {
        if (at.sift.shown[at.key] != uris) at.sift.shown[at.key] = uris
        HomeMeter.row(at.key, mine.size, dropped)
    }
    return out
}

/** One row of home, [draw]n with home's menus on its cards. */
@Composable
internal fun InHomeRow(m: BrowseModel, at: HomeRowAt, draw: @Composable () -> Unit) {
    val open = rememberHomeMenu(m)
    CompositionLocalProvider(LocalHomeRow provides at, LocalHomeMenu provides open, LocalItemMenu provides open, content = draw)
}

@Composable
private fun rememberHomeMenu(m: BrowseModel): (BrowseItem) -> Unit {
    val hide = stringResource(R.string.home_hide)
    val hideArtist = stringResource(R.string.home_hide_artist)
    val find = stringResource(R.string.search_this_artist)
    return remember(m, hide, hideArtist, find) {
        { x ->
            fun off(h: HomeHidden) {
                m.homeHides.add(h)
                m.menu.say(R.string.home_hidden_said, R.string.home_undo) { m.homeHides.remove(h) }
            }
            val rows = listOfNotNull(MenuEntry(hide, BIcon.EYE_OFF, run = { off(HomeHidden.card(x)) }),
                HomeHidden.artist(x)?.let { h -> MenuEntry(hideArtist, BIcon.ARTIST, run = { off(h) }) })
            if (x.isTrack || x.type == LocalLibrary.TYPE_TRACK || ItemMenu.isYtmSong(x)) m.menu.open(x, rows)
            else m.menu.choosing = ItemMenu.Choice(x.title, x.subtitle, x.image, listOfNotNull(CardLine.search(m, x, find)) + rows)
        }
    }
}

/**
 * Numbers about home for the self test, on this device alone: no name, no address. How long home took to stand anew after a
 * row was moved and after it was pulled, how many cards two rows had, how many pictures did not come.
 */
object HomeMeter {
    private val rows = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>()
    @Volatile private var moved = 0L
    @Volatile private var pulled = 0L
    @Volatile private var moveMs = -1L
    @Volatile private var pullMs = -1L
    private val pictures = java.util.concurrent.atomic.AtomicInteger()
    private val lost = java.util.concurrent.atomic.AtomicInteger()

    /** Home was not in sight when the row was moved: this says nothing of how long it took. */
    private const val AWAY_MS = 3_000L

    private fun now() = android.os.SystemClock.elapsedRealtime()

    fun row(key: String, cards: Int, twice: Int) { rows[key] = cards to twice }
    /** A row was let go in a new place; [stands]: home has its rows in the new order. */
    fun move() { moved = now() }
    fun stands() { val at = moved; if (at > 0) { moved = 0; (now() - at).let { if (it < AWAY_MS) moveMs = it } } }
    /** Home was pulled; [answered]: its first row has an answer of now. */
    fun pull() { pulled = now() }
    fun answered() { if (pulled > 0) { pullMs = now() - pulled; pulled = 0 } }
    fun picture(came: Boolean) { pictures.incrementAndGet(); if (!came) lost.incrementAndGet() }

    internal fun clear() { rows.clear(); moved = 0; pulled = 0; moveMs = -1; pullMs = -1; pictures.set(0); lost.set(0) }

    private fun ms(v: Long) = if (v < 0) "-" else "$v ms"
    /** "홈 중복 n/총" and the others, for the self test. */
    fun line(): String = "home twice ${rows.values.sumOf { it.second }}/${rows.values.sumOf { it.first }}, row moved ${ms(moveMs)}, pulled ${ms(pullMs)}, pictures lost ${lost.get()}/${pictures.get()}"
}
