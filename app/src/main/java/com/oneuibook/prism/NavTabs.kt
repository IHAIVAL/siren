package com.oneuibook.prism

import android.content.Context

/**
 * The bottom bar's tabs, chosen by the user (2026-12-02, "탭 추가하기 최대 네 개, 로컬-스트리밍 전환 옵션도"): up to
 * [MAX] places in the order they sit in the bar (the first at its left end), plus Search, which is always there at the
 * end the user picked. A place is a page (home, explore, library, songs…) or the source switch, a button that flips
 * between the device's music and the last streaming source.
 */
object NavTabs {
    const val PREF = "nav_tabs"
    /** The phone's bar folds while a page scrolls down (default on). */
    const val PREF_COLLAPSE = "nav_collapse"
    /** Search (and, on a tablet, the music bar) at the bar's left end instead of its right. */
    const val PREF_SEARCH_LEFT = "nav_search_left"
    /** The streaming source the switch goes back to from the device's music. */
    const val PREF_LAST_STREAM = "last_stream_source"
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

    @JvmField val DEFAULT: List<String> = listOf(HOME, EXPLORE, LIBRARY)
    /** Everything a place can be, in the order the add menu lists it. */
    @JvmField val ALL: List<String> = listOf(HOME, EXPLORE, LIBRARY, SONGS, PLAYLISTS, ALBUMS, ARTISTS, SHARED, RECAP, SETTINGS, SOURCE)

    /** The places in the bar, left to right: known kinds only, each once, at most [MAX], never none. */
    @JvmStatic fun list(c: Context): List<String> = parse(MainActivity.prefs(c).getString(PREF, null))

    @JvmStatic fun parse(s: String?): List<String> {
        if (s == null) return DEFAULT
        val out = ArrayList<String>()
        for (k in s.split(',')) if (k in ALL && k !in out && out.size < MAX) out.add(k)
        return if (out.isEmpty()) DEFAULT else out
    }

    @JvmStatic fun save(c: Context, l: List<String>) {
        MainActivity.prefs(c).edit().putString(PREF, l.joinToString(",")).apply()
    }

    @JvmStatic fun reset(c: Context) { MainActivity.prefs(c).edit().remove(PREF).apply() }

    @JvmStatic fun collapses(c: Context): Boolean = MainActivity.prefs(c).getBoolean(PREF_COLLAPSE, true)

    @JvmStatic fun searchLeft(c: Context): Boolean = MainActivity.prefs(c).getBoolean(PREF_SEARCH_LEFT, false)

    /** The tab a kind always has in the activity (home 0, explore 1, library 2, settings 3), else -1. */
    @JvmStatic fun fixedTab(kind: String): Int = when (kind) {
        HOME -> 0
        EXPLORE -> 1
        LIBRARY -> 2
        SETTINGS -> 3
        else -> -1
    }

    @JvmStatic fun icon(c: Context, kind: String): Int = when (kind) {
        HOME -> Icons.HOME
        EXPLORE -> Icons.EXPLORE
        LIBRARY -> Icons.LIBRARY
        SONGS -> Icons.NOTE
        PLAYLISTS -> Icons.QUEUE
        ALBUMS -> Icons.ALBUM
        ARTISTS -> Icons.ARTIST
        SHARED -> Icons.LIST
        RECAP -> Icons.RECAP
        SETTINGS -> Icons.SETTINGS
        SOURCE -> when {
            MainActivity.isLocalSource(c) -> Icons.PRISM
            MainActivity.isAppleSource(c) -> Icons.SOURCE_APPLE
            else -> Icons.SPOTIFY
        }
        else -> Icons.HOME
    }

    /** The short name under the tab's icon. */
    @JvmStatic fun label(c: Context, kind: String): String = c.getString(when (kind) {
        HOME -> R.string.tab_home
        EXPLORE -> R.string.tab_explore
        LIBRARY -> R.string.tab_library
        SONGS -> R.string.nav_songs
        PLAYLISTS -> R.string.lib_playlists
        ALBUMS -> R.string.lib_albums
        ARTISTS -> R.string.lib_artists
        SHARED -> R.string.nav_shared
        RECAP -> R.string.recap_title
        SETTINGS -> R.string.tab_settings
        SOURCE -> when {
            MainActivity.isLocalSource(c) -> R.string.nav_source_local
            MainActivity.isAppleSource(c) -> R.string.nav_source_apple
            else -> R.string.nav_source_spotify
        }
        else -> R.string.tab_home
    })

    /** The longer name in the settings list and the add menu. */
    @JvmStatic fun title(c: Context, kind: String): String = when (kind) {
        SHARED -> c.getString(R.string.upl_title)
        SOURCE -> c.getString(R.string.nav_source_switch)
        SONGS -> c.getString(R.string.nav_songs)
        else -> label(c, kind)
    }

    /** The source the switch goes to from the one in use: the device's music, or back to the last streaming source. */
    @JvmStatic fun nextSource(c: Context): String {
        if (!MainActivity.isLocalSource(c)) return "local"
        val last = MainActivity.prefs(c).getString(PREF_LAST_STREAM, null)
        return if (last == "apple" || last == "spotify") last else "spotify"
    }

    /**
     * The page a tab of [kind] starts with, for the source in use (null: the kind has a fixed tab or is the switch).
     * Library kinds show the Spotify library, the device's music or Apple Music's library.
     */
    @JvmStatic fun rootPage(m: MainActivity, kind: String): android.widget.FrameLayout? {
        val local = MainActivity.isLocalSource(m)
        val apple = MainActivity.isAppleSource(m)
        val p: Page = when (kind) {
            SONGS -> when {
                local -> Pages.LocalListPage(m, Widgets.Item().also { it.title = m.getString(R.string.all_songs) })
                apple -> ApplePages.libraryPage(m, kind) as Page? ?: return null
                else -> Pages.ListPage(m, m.getString(R.string.lib_liked), "liked")
            }
            PLAYLISTS -> when {
                local -> Pages.UnifiedPlaylistsPage(m)
                apple -> ApplePages.libraryPage(m, kind) as Page? ?: return null
                else -> Pages.ListPage(m, m.getString(R.string.lib_playlists), "playlists")
            }
            ALBUMS -> when {
                local -> Pages.LocalGroupsPage(m, true)
                apple -> ApplePages.libraryPage(m, kind) as Page? ?: return null
                else -> Pages.ListPage(m, m.getString(R.string.lib_albums), "albums")
            }
            ARTISTS -> when {
                local -> Pages.LocalGroupsPage(m, false)
                apple -> Pages.LibraryPage(m)
                else -> Pages.ListPage(m, m.getString(R.string.lib_artists), "artists")
            }
            SHARED -> Pages.UnifiedPlaylistsPage(m)
            RECAP -> Pages.RecapPage(m, local)
            else -> return null
        }
        // a tab's first page: no back button, the header's usual buttons
        p.back = false
        p.headerIcons = intArrayOf(Icons.QUEUE, Icons.PROFILE)
        return p
    }
}
