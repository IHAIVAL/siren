package com.oneuibook.siren.next.browse

import android.content.SharedPreferences
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The bottom bar's places, chosen by the user (old NavTabs; user 12-02 "탭 추가하기 최대 네 개, 로컬-스트리밍 전환 옵션도"):
 * up to [MAX] in the bar's order (the first at its left end), plus Search, always there at the end the user picked. A
 * place is a page (home, explore, library, songs…) or the source switch, which flips between the device's music and the
 * last streaming source. The shell's bar draws [places]; a tap goes through [BrowseModel.go].
 */
class NavTabs(private val prefs: SharedPreferences) {
    companion object {
        const val PREF = "nav_tabs"
        /** The phone's bar folds while a page scrolls down (default on). */
        const val PREF_COLLAPSE = "nav_collapse"
        /** Search (and, on a tablet, the music bar) at the bar's left end instead of its right. */
        const val PREF_SEARCH_LEFT = "nav_search_left"
        /** The streaming source the switch goes back to from the device's music. */
        const val PREF_LAST_STREAM = "last_stream_source"
        /** The switch goes back to every source as one, not to [PREF_LAST_STREAM]. */
        const val PREF_LAST_UNIFIED = "last_stream_unified"
        const val MAX = 4

        const val HOME = "home"
        const val EXPLORE = "explore"
        const val LIBRARY = "library"
        const val SONGS = "songs"
        const val PLAYLISTS = "playlists"
        const val ALBUMS = "albums"
        const val ARTISTS = "artists"
        const val SHARED = "shared"
        const val RECAP = "recap"
        const val SETTINGS = "settings"
        const val SOURCE = "source"
        const val PREVIEW = "preview"

        val DEFAULT = listOf(HOME, EXPLORE, LIBRARY)
        /** Everything a place can be, in the order the add menu lists it. */
        val ALL = listOf(HOME, EXPLORE, LIBRARY, SONGS, PLAYLISTS, ALBUMS, ARTISTS, SHARED, PREVIEW, RECAP, SETTINGS, SOURCE)
        /** Not offered yet (the shared playlists came with P3). */
        val LATER = emptySet<String>()

        /** Known kinds only, each once, at most [MAX], never none. */
        fun parse(s: String?): List<String> {
            if (s == null) return DEFAULT
            val out = ArrayList<String>()
            for (k in s.split(',')) if (k in ALL && k !in out && out.size < MAX) out.add(k)
            return if (out.isEmpty()) DEFAULT else out
        }

        /** The page tab a place opens; null for the switch (and the kinds not there yet). */
        fun tabOf(kind: String): Tab? = when (kind) {
            HOME -> Tab.HOME; EXPLORE -> Tab.EXPLORE; LIBRARY -> Tab.LIBRARY; SONGS -> Tab.SONGS; PLAYLISTS -> Tab.PLAYLISTS
            ALBUMS -> Tab.ALBUMS; ARTISTS -> Tab.ARTISTS; SHARED -> Tab.SHARED; RECAP -> Tab.RECAP; SETTINGS -> Tab.SETTINGS
            PREVIEW -> Tab.PREVIEW
            else -> null
        }

        fun icon(kind: String, mode: BrowseMode): BIcon = when (kind) {
            HOME -> BIcon.HOME; EXPLORE -> BIcon.EXPLORE; LIBRARY -> BIcon.LIBRARY; SONGS -> BIcon.NOTE; PLAYLISTS -> BIcon.QUEUE
            ALBUMS -> BIcon.ALBUM; ARTISTS -> BIcon.ARTIST; SHARED -> BIcon.LIST; RECAP -> BIcon.RECAP; SETTINGS -> BIcon.SETTINGS
            PREVIEW -> BIcon.WAVE
            SOURCE -> when (mode) { BrowseMode.UNIFIED -> BIcon.UNIFIED; BrowseMode.LOCAL -> BIcon.PRISM; BrowseMode.YTM -> BIcon.PLAY_SMALL; BrowseMode.SPOTIFY -> BIcon.SPOTIFY }
            else -> BIcon.HOME
        }

        /** The short name under the place's icon. */
        fun label(kind: String, mode: BrowseMode): Int = when (kind) {
            HOME -> R.string.tab_home; EXPLORE -> R.string.tab_explore; LIBRARY -> R.string.tab_library; SONGS -> R.string.nav_songs
            PLAYLISTS -> R.string.lib_playlists; ALBUMS -> R.string.lib_albums; ARTISTS -> R.string.lib_artists
            SHARED -> R.string.nav_shared; RECAP -> R.string.recap_title; SETTINGS -> R.string.tab_settings
            PREVIEW -> R.string.preview_title
            SOURCE -> when (mode) {
                BrowseMode.UNIFIED -> R.string.nav_source_all; BrowseMode.LOCAL -> R.string.nav_source_local
                BrowseMode.YTM -> R.string.nav_source_ytm; BrowseMode.SPOTIFY -> R.string.nav_source_spotify
            }
            else -> R.string.tab_home
        }

        /** The longer name in the settings list and the add menu. */
        fun title(kind: String, mode: BrowseMode): Int = when (kind) {
            SHARED -> R.string.upl_title; SOURCE -> R.string.nav_source_switch
            else -> label(kind, mode)
        }
    }

    private val _places = MutableStateFlow(parse(prefs.getString(PREF, null)))
    /** The places in the bar, left to right. */
    val places: StateFlow<List<String>> = _places

    private val _collapses = MutableStateFlow(prefs.getBoolean(PREF_COLLAPSE, true))
    val collapses: StateFlow<Boolean> = _collapses
    private val _searchLeft = MutableStateFlow(prefs.getBoolean(PREF_SEARCH_LEFT, false))
    val searchLeft: StateFlow<Boolean> = _searchLeft

    /** The settings were put in from outside (a backup): read again. */
    fun again() {
        _places.value = parse(prefs.getString(PREF, null))
        _collapses.value = prefs.getBoolean(PREF_COLLAPSE, true)
        _searchLeft.value = prefs.getBoolean(PREF_SEARCH_LEFT, false)
    }

    fun save(l: List<String>) {
        val p = parse(l.joinToString(","))
        prefs.edit().putString(PREF, p.joinToString(",")).apply()
        _places.value = p
    }

    fun move(i: Int, d: Int) {
        val l = places.value.toMutableList()
        val j = i + d
        if (i !in l.indices || j !in l.indices) return
        l[i] = l[j].also { l[j] = l[i] }
        save(l)
    }

    /** Never the last one. */
    fun remove(i: Int) { val l = places.value; if (l.size > 1 && i in l.indices) save(l.filterIndexed { k, _ -> k != i }) }

    fun add(kind: String) { val l = places.value; if (l.size < MAX && kind !in l && kind in ALL) save(l + kind) }

    /** What the add menu offers: not in the bar yet and there now. */
    fun addable(): List<String> = ALL.filter { it !in places.value && it !in LATER }

    fun setCollapses(on: Boolean) { prefs.edit().putBoolean(PREF_COLLAPSE, on).apply(); _collapses.value = on }
    fun setSearchLeft(on: Boolean) { prefs.edit().putBoolean(PREF_SEARCH_LEFT, on).apply(); _searchLeft.value = on }

    /** Places, bar folding and Search's end back to the defaults. */
    fun reset() {
        prefs.edit().remove(PREF).remove(PREF_COLLAPSE).remove(PREF_SEARCH_LEFT).apply()
        _places.value = DEFAULT; _collapses.value = true; _searchLeft.value = false
    }

    /** What the switch goes to: the device's music, or back to what was shown before it. */
    fun nextMode(current: BrowseMode): BrowseMode = when {
        current != BrowseMode.LOCAL -> BrowseMode.LOCAL
        prefs.getBoolean(PREF_LAST_UNIFIED, false) -> BrowseMode.UNIFIED
        else -> BrowseMode.of(nextSource(Source.LOCAL))
    }

    /** The source of [nextMode]: the device's music, or back to the last streaming source. */
    fun nextSource(current: Source): Source {
        if (current != Source.LOCAL) return Source.LOCAL
        return Source.ofPrefix(prefs.getString(PREF_LAST_STREAM, "") ?: "")?.takeIf { it != Source.LOCAL } ?: Source.SPOTIFY
    }
}
