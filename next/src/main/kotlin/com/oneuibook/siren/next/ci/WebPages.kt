package com.oneuibook.siren.next.ci

import java.util.concurrent.ConcurrentHashMap

/**
 * 2.0.1 b69 items 2 L4 (a) and 3 P1: the hidden web pages alive in the app beside the in-app player (Google's lyrics
 * search, the lyric video's YouTube page, open.spotify.com's web player, Apple Music), so a late frame or a player state
 * can be told apart by what else had a page then. The in-app player's own page is not counted. Any thread.
 */
object WebPages {
    const val GOOGLE = "google search"
    const val YOUTUBE = "youtube"
    const val OPEN_SPOTIFY = "open.spotify"
    const val APPLE = "apple music"

    private val alive = ConcurrentHashMap<String, Int>()

    fun opened(name: String) { alive.merge(name, 1, Int::plus) }

    fun closed(name: String) { alive.computeIfPresent(name) { _, n -> if (n <= 1) null else n - 1 } }

    /** True when any hidden page is alive now. */
    fun any(): Boolean = alive.isNotEmpty()

    /** The pages alive now, "google search, youtube"; empty with none. */
    fun names(): String = alive.keys.sorted().joinToString(", ")

    internal fun clearForTest() = alive.clear()
}
