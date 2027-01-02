package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.SpotifyApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/*
 * An album's, a playlist's, a show's songs, which Spotify gives 50 or 100 at a time (audit BROWSE1-2: the page took the
 * first of them for all there are).
 */

/**
 * The songs from the list's start as far as they were read. [next]: where those after them are, null: there are none;
 * [total]: how many Spotify says there are, -1: it doesn't say.
 */
class SongPart(val songs: List<BrowseItem>, val next: String? = null, val total: Int = -1, private val pages: Int = 1,
               /** Who the album says it is by; empty: no album, or it doesn't say. */
               val by: List<ByArtist> = emptyList(), private val read: (String) -> SongPart = { SongPart(emptyList()) }) {
    val whole: Boolean get() = next == null
    /** When it was read, [System.nanoTime]. */
    val readAt: Long = System.nanoTime()
    /** Of a playlist on Spotify that is the user's, or one they edit with others. */
    var mine = false

    /** With the next page. Off the main thread; throws when it can't be read. */
    fun more(): SongPart {
        val p = next ?: return this
        // (a list that leads round and round is never read for good)
        check(pages < MAX_PAGES) { "a list without an end" }
        val r = read(p)
        check(r.next != p) { "a page that leads to itself" }
        return SongPart(songs + r.songs, r.next, total, pages + 1, by, read)
    }

    /** With all the pages after it, or throws. */
    fun all(): SongPart {
        var l = this
        while (!l.whole) l = l.more()
        return l
    }

    /** It is [first], or [first] and pages after it. */
    fun goesOn(first: SongPart): Boolean = this === first || (songs.size > first.songs.size && !first.whole && total == first.total &&
        first.songs.indices.all { songs[it].uri == first.songs[it].uri })

    companion object {
        /** The most a Spotify playlist holds is 10,000 songs, 50 a page. */
        const val MAX_PAGES = 200
        /** Of a long list shuffled, as many go to Spotify at once: it takes the songs named one by one up to some number that it doesn't tell. */
        const val SHUFFLED = 500

        /** [songs] in any order, for one play. */
        fun shuffled(songs: List<BrowseItem>): List<String> = songs.map { it.uri }.shuffled().take(SHUFFLED)

        /**
         * The page [o] of the list whose songs are at [at], and the way to the next ones through [ask]. [dress]: what the
         * page leaves to the list; [by]: an album's artists. (An album's from the web player says only that it goes on, not where.)
         */
        fun of(o: JSONObject?, at: String, ask: (String) -> JSONObject, by: List<ByArtist> = emptyList(), dress: (BrowseItem) -> BrowseItem = { it }): SongPart {
            val a = o?.optJSONArray("items")
            val next = o?.optString("next")?.takeIf { it.isNotEmpty() && it != "null" }?.let { n ->
                if (n.startsWith(SpotifyApi.API)) n.removePrefix(SpotifyApi.API) else "$at?offset=${o.optInt("offset", 0) + (a?.length() ?: 0)}&limit=50"
            }
            return SongPart(Items.of(a).map(dress), next, o?.optInt("total", -1) ?: -1, by = by) { p -> of(ask(p), at, ask, by, dress) }
        }
    }
}

/** What a [DetailPage] has of its songs after the first page of them: read as its end comes near, or all at once where all are needed. */
@Stable
internal class SongList(private val m: BrowseModel) {
    private var grown by mutableStateOf<SongPart?>(null)
    /** Why the next page can't be read; [more] and [all] ask again. */
    var failed by mutableStateOf<Loaded.Failed?>(null)
        private set
    /** The first page as it is now. */
    var first: SongPart? = null
        set(v) {
            if (field === v) return
            field = v
            // (Spotify answered anew, with other songs: they are read from there)
            if (v != null && grown?.goesOn(v) == false) { grown = null; failed = null }
        }
    private var job: Job? = null
    private val wait = ArrayList<(List<BrowseItem>) -> Unit>()

    /** [first] with what was read after it. */
    fun from(first: SongPart): SongPart = grown?.takeIf { it.goesOn(first) } ?: first

    fun more() {
        if (job?.isActive == true) return
        failed = null
        job = m.ui.launch {
            do {
                val had = first?.let(::from) ?: break
                val r = if (had.whole) Result.success(had) else withContext(Dispatchers.IO) { runCatching { had.more() } }
                if (first?.let(::from) !== had) continue
                r.onSuccess { grown = it; if (it.whole) wait.toList().also { wait.clear() }.forEach { f -> f(it.songs) } }
                    .onFailure { failed = failedOf(it, m.spotify); if (wait.isNotEmpty()) { wait.clear(); m.menu.say(R.string.load_failed) } }
            } while (wait.isNotEmpty())
        }
    }

    /** Gives [use] all the songs, once they are read; said when they can't be: a part of the list never passes for the whole of it. */
    fun all(use: (List<BrowseItem>) -> Unit) {
        val l = from(first ?: return)
        if (l.whole) { use(l.songs); return }
        m.menu.say(R.string.loading)
        wait += use
        more()
    }
}

/** Asks for the page after [part], where the end of what is read comes near; not again after one that failed. */
@Composable
internal fun SongsNear(list: SongList, part: SongPart) { if (list.failed == null) PageEffect(list, part) { list.more() } }

/** Under the songs of [part], which go on: [stand] while the next ones are read, or why they can't be. */
@Composable
internal fun SongsGoOn(list: SongList, part: SongPart, stand: @Composable () -> Unit) {
    SongsNear(list, part)
    val f = list.failed ?: return stand()
    LoadFailed(f) { list.more() }
    // (Spotify asked to wait: asked again by itself once the wait is over, as every list is)
    if (f.waiting) PageEffect(f) { delay(maxOf(f.waitMs, 5_000L) + 500); list.more() }
}
