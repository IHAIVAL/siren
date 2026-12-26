package com.oneuibook.siren.next.browse

import android.content.SharedPreferences

/**
 * Where Siren opens (user 12-26 "소소한것도 추가"): home, the bottom bar's first tab, or the tab shown last. Only the tabs
 * themselves, no page opened on one, no search and not the song previews, which would sound by themselves as Siren opens; a tab
 * no longer on the bar gives way to home. What a notification, a widget
 * or a link opens is opened as ever.
 */
enum class StartPage(val key: String) {
    HOME("home"), FIRST("first"), LAST("last");

    companion object {
        const val PREF = "start_page"
        /** The tab shown last. */
        const val SEEN = "start_seen"

        fun of(p: SharedPreferences): StartPage = p.getString(PREF, null).let { v -> entries.firstOrNull { it.key == v } } ?: HOME
        fun set(p: SharedPreferences, v: StartPage) = p.edit().putString(PREF, v.key).apply()

        internal fun tab(p: SharedPreferences, places: List<String>): Tab {
            // (never the preview feed: Siren would sound by itself as it opens)
            val there = places.mapNotNull(NavTabs::tabOf) - Tab.PREVIEW
            return when (of(p)) {
                HOME -> null
                FIRST -> there.firstOrNull()
                LAST -> p.getString(SEEN, null).let { v -> there.firstOrNull { it.name == v } }
            } ?: Tab.HOME
        }

        /** (the preview feed leaves the tab before it) */
        internal fun seen(p: SharedPreferences, t: Tab) { if (t != Tab.SEARCH && t != Tab.PREVIEW) p.edit().putString(SEEN, t.name).apply() }
    }
}
