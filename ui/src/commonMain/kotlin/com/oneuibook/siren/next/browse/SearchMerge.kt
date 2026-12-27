package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind

/**
 * The same song from several sources as one result (search redesign S3, unified mode's answer 3: "같은 곡은 한 줄"). Which
 * songs are the same is the core's to say, by the rule that finds a Spotify song on YouTube Music for 폴백 모드
 * ([YtmFallback.pick], core/siren-match fallback.rs): it leaves out covers, live takes and remixes, reads a name written
 * in another script, and takes none that is not surely the song. Nothing is asked of a source here: only the rows it
 * answered with are compared.
 */
internal object SearchMerge {
    /** A source's songs that are one of an earlier source's: by their place, the place there; -1: none of them. */
    private fun pair(a: List<Hit>, b: List<Hit>): IntArray {
        val to = IntArray(b.size) { -1 }
        val left = b.indices.toMutableList()
        // (only as many as a page ever lists: a letter or two can fit thousands of files)
        val rows = b.take(SearchUi.LOCAL_ROWS).map(::row).toMutableList()
        for ((i, h) in a.take(SearchUi.LOCAL_ROWS).withIndex()) {
            val w = h.item.let { YtmFallback.Want(it.uri, it.title, artist(it), it.durationMs, album = it.albumName) }
            // (every row of the song: a source may have it on a single and on its album)
            while (rows.isNotEmpty()) {
                val y = YtmFallback.pick(w, rows) ?: break
                val at = rows.indexOfFirst { it === y }
                to[left.removeAt(at)] = i
                rows.removeAt(at)
            }
            if (rows.isEmpty()) break
        }
        return to
    }

    private fun artist(it: BrowseItem) = it.artistName.ifEmpty { it.subtitle }

    private fun row(h: Hit): YtmItem = h.ytm ?: h.item.let { YtmItem(YtmKind.SONG, it.uri, it.title, it.subtitle, it.artistName, it.albumName, durationMs = it.durationMs) }

    /** The last answers kept, told by the very lists they are of. */
    private class Kept<T>(private val max: Int) {
        private val l = ArrayDeque<Pair<List<List<Hit>>, T>>()
        fun get(k: List<List<Hit>>, make: () -> T): T {
            synchronized(l) { l.firstOrNull { (o, _) -> o.size == k.size && o.indices.all { i -> o[i] === k[i] } } }?.let { return it.second }
            return make().also { synchronized(l) { l.addLast(k to it); while (l.size > max) l.removeFirst() } }
        }
    }
    private val pairs = Kept<IntArray>(40)
    private val merged = Kept<List<List<Hit>>>(8)

    /**
     * [lists], one a source, with each song told apart from the others by its [Hit.song] and holding its other sources'
     * rows ([Hit.also]). A row joins the first earlier source's song it is, and never brings two of them together, so
     * a source that answers late takes no row off the page. Kept for the same lists: [SearchAnswers.put] works it out off
     * the main thread before an answer is shown.
     */
    fun of(lists: List<List<Hit>>): List<List<Hit>> {
        val full = lists.filter { it.isNotEmpty() }
        if (full.size < 2) return lists
        val out = together(full).iterator()
        return lists.map { if (it.isEmpty()) it else out.next() }
    }

    private fun together(lists: List<List<Hit>>): List<List<Hit>> = merged.get(lists) {
        val songs = ArrayList<List<MutableList<Hit>>>()
        for ((k, l) in lists.withIndex()) {
            val to = lists.take(k).map { e -> pairs.get(listOf(e, l)) { pair(e, l) } }
            songs += l.mapIndexed { i, h ->
                val j = to.indexOfFirst { it[i] >= 0 }
                if (j < 0) mutableListOf(h) else songs[j][to[j][i]].also { it += h }
            }
        }
        lists.mapIndexed { k, l ->
            l.mapIndexed { i, h ->
                val s = songs[k][i]
                if (s.size == 1) h else Hit(h.src, h.item, h.kind, h.queue, h.at, s.filter { it.src != h.src }.distinctBy { it.src }, s)
            }
        }
    }

    /**
     * What plays a song that several sources have (unified mode's answer 2, user 12-13 "스포티-유튭뮤-내기기"): the first of
     * them in 재생 우선순위 that can play now, which the app says ([com.oneuibook.siren.next.playback.PlayOrder]).
     */
    @Volatile var first: (List<Source>) -> Source? = { null }
    /** Before the app has said, and when none of them can play. */
    private val PLAYS = listOf(Source.SPOTIFY, Source.YTM, Source.LOCAL)
    fun plays(has: List<Source>): Source = first(has) ?: PLAYS.first { it in has }
    /** The order the sources stand in, in the menu and as marks. */
    val SHOWN = listOf(Source.LOCAL, Source.SPOTIFY, Source.YTM)
}
