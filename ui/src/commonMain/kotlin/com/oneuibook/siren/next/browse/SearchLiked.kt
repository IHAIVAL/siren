package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.Source

/**
 * The liked songs a search finds (user 12-27 "1번만 ㅇㅇ": liked songs first in the search), from the app's own list of
 * likes, which holds Spotify's and YouTube Music's too: nothing is asked of a service. [lists]: one a source, the way
 * [SearchMerge] tells one song from another; they stand in [order] (row keys).
 */
internal class LikedFound(val q: String, val from: List<Source>, val lists: List<List<Hit>> = emptyList(), private val order: Map<String, Int> = emptyMap()) {
    /** The songs of [merged] ([lists] as [SearchMerge.of] gave them back), each once. */
    fun rows(merged: List<List<Hit>>): List<Hit> = merged.flatten().sortedBy { order[it.key] ?: Int.MAX_VALUE }.distinctBy { it.song }

    companion object {
        fun of(q: String, from: List<Source>, found: List<BrowseItem>): LikedFound {
            val by = found.groupBy(UnifiedLibrary::sourceOf)
            val lists = SearchMerge.SHOWN.mapNotNull { s ->
                by[s]?.let { l -> if (s == Source.YTM) Found.ytm(l.map(com.oneuibook.siren.next.ytm.Ytm::ytmItem), SearchKind.SONGS) else Found.songs(s, l) }
            }
            val place = found.withIndex().associate { (i, x) -> x.uri to i }
            return LikedFound(q, from, lists, lists.flatten().associate { it.key to (place[it.item.uri] ?: Int.MAX_VALUE) })
        }
    }
}

/** Finds a term among the likes. No drawing; not on the main thread. */
internal object SearchLiked {
    /** So many of them at most: the page shows the first few, "노래" all of these before the sources' other songs. */
    const val MAX = 20

    private class Song(val e: Entry) { val name = SongName(e.title, e.artist) }

    /** The last list looked in, read once: a letter typed looks in the same one. */
    @Volatile private var read: Pair<List<Entry>, List<Song>>? = null
    private fun songs(l: List<Entry>): List<Song> = read?.takeIf { it.first === l }?.second ?: l.map(::Song).also { read = l to it }

    /** The songs of [likes] that [q] names, the best fit first, then as they stand in the list (the newest like first). [here]: the row of a song that can be played now. */
    fun find(q: String, likes: List<Entry>, here: (Entry) -> BrowseItem?): List<BrowseItem> {
        if (!SearchPeek.asks(q)) return emptyList()
        val term = SongTerm.of(q) ?: return emptyList()
        return songs(likes).mapNotNull { s -> s.name.rank(term)?.let { it to s.e } }.sortedBy { it.first }.asSequence()
            .mapNotNull { here(it.second) }.distinctBy { it.uri }.take(MAX).toList()
    }

    /** What the likes have for [q], of the sources searched ([from]); a file only while it is on this device. */
    fun of(m: BrowseModel, q: String, from: List<Source>): LikedFound {
        val likes = m.playlists?.get(UnifiedPlaylists.LIKED_ID)?.tracks.orEmpty()
        val files by lazy { m.local?.state?.value?.takeIf { it.permitted }?.songs.orEmpty().let { l -> l.associateBy { it.trackId.value } to l.associateBy { it.uri } } }
        return LikedFound.of(q, from, find(q, likes) { e ->
            when {
                e.local -> if (Source.LOCAL !in from) null else (files.first["local:" + e.id] ?: files.second[e.uri])?.let(LocalLibrary::item)
                e.ytm -> e.toItem().takeIf { Source.YTM in from }
                else -> e.toItem().takeIf { Source.SPOTIFY in from }
            }
        })
    }
}
