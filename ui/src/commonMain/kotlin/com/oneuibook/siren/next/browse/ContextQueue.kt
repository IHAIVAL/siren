package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.SpotifyBrowse

/**
 * "이어서 재생" when Spotify's queue cannot be asked (daily quota used up, old Player.contextQueue; user 12-03 "이거
 * 안뜨는거"): the songs after the playing one in the playlist or album it plays from, from what is kept or Spotify.
 * For the player's queue panel; off the main thread.
 */
object ContextQueue {
    const val MAX = 35

    /** The songs after [trackId] (or [title], when the ids differ) in [contextUri]; null when there is no such place. */
    fun after(s: SpotifyBrowse, contextUri: String?, trackId: String, title: String = "", max: Int = MAX): List<BrowseItem>? {
        val p = contextUri?.split(":") ?: return null
        if (p.size != 3 || p[1] !in setOf("playlist", "album")) return null
        val place = BrowseItem(p[1], p[2], contextUri, "")
        val all = runCatching { DetailLoad.tracks(s, place) }.getOrNull() ?: return null
        val at = all.indexOfFirst { it.id == trackId }.takeIf { it >= 0 }
            ?: all.indexOfFirst { title.isNotEmpty() && it.title == title }.takeIf { it >= 0 } ?: return null
        return all.drop(at + 1).take(max).ifEmpty { null }
    }
}
