package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.Source
import java.text.Normalizer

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

    /** A name to look in: without case, spaces and marks, and where in it a word begins. */
    private class Name(s: String) {
        val text: String
        private val starts = java.util.BitSet()
        init {
            val out = StringBuilder()
            var inWord = false
            for (c in plain(s)) {
                if (!c.isLetterOrDigit()) { inWord = false; continue }
                // (한글, kana and ideographs are written on without a space: a name is found from any of them)
                val open = c.code >= 0x1100
                if (!inWord || open) starts.set(out.length)
                out.append(c)
                inWord = !open
            }
            text = out.toString()
        }

        /** Where [t] stands in it from the start of a word; -1: nowhere. */
        fun at(t: String): Int {
            var i = text.indexOf(t)
            while (i >= 0 && !starts[i]) i = text.indexOf(t, i + 1)
            return i
        }
    }

    private val ACCENTS = Regex("[\\u0300-\\u036f]")

    /** Full-width letters as plain ones, no case, no accents on Latin letters (a kana's own marks stay). */
    private fun plain(s: String): String {
        val t = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase()
        return if (t.all { it.code < 0x80 }) t else Normalizer.normalize(ACCENTS.replace(Normalizer.normalize(t, Normalizer.Form.NFD), ""), Normalizer.Form.NFC)
    }

    private class Song(val e: Entry) { val title = Name(e.title); val artist = Name(e.artist) }

    /** The last list looked in, read once: a letter typed looks in the same one. */
    @Volatile private var read: Pair<List<Entry>, List<Song>>? = null
    private fun songs(l: List<Entry>): List<Song> = read?.takeIf { it.first === l }?.second ?: l.map(::Song).also { read = l to it }

    /** How well a song fits: 0 its title is the term, 1 begins with it, 2 has it, 3 its artist has it, 4 title and artist have its words; null: not at all. */
    private fun rank(s: Song, whole: String, words: List<String>): Int? {
        val t = s.title.at(whole)
        return when {
            t == 0 -> if (s.title.text.length == whole.length) 0 else 1
            t > 0 -> 2
            s.artist.at(whole) >= 0 -> 3
            words.size > 1 && words.all { s.title.at(it) >= 0 || s.artist.at(it) >= 0 } -> 4
            else -> null
        }
    }

    /** The songs of [likes] that [q] names, the best fit first, then as they stand in the list (the newest like first). [here]: the row of a song that can be played now. */
    fun find(q: String, likes: List<Entry>, here: (Entry) -> BrowseItem?): List<BrowseItem> {
        if (!SearchPeek.asks(q)) return emptyList()
        val words = plain(q).split(Regex("\\s+")).map { w -> w.filter(Char::isLetterOrDigit) }.filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val whole = words.joinToString("")
        return songs(likes).mapNotNull { s -> rank(s, whole, words)?.let { it to s.e } }.sortedBy { it.first }.asSequence()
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
