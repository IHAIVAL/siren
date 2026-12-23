package com.oneuibook.siren.next.browse

import android.content.SharedPreferences
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * The covers on the search page's genre tiles (user 12-02 "장르 둘러보기 아트가 없네", 12-23 "여기 이미지 만들지 않았나"): records
 * of explore's genre shelves, remembered by genre for good. The search page only reads [shown]; it asks Spotify nothing
 * (search speed plan R7: a cover used to be a search each, 11 on an empty page, ahead of the user's own).
 *
 * They are learned where explore's shelves are loaded anyway ([learn]), and once from explore's answers still kept from
 * before. A genre that neither has shown is asked for by [fill].
 */
class GenreCovers(private val spotify: SpotifyBrowse, private val prefs: SharedPreferences) {
    companion object {
        const val PREF = "genre_covers"
        /** Records remembered per genre, so that two tiles need not show the same one. */
        const val KEEP = 6
        /** Between two genres asked for. */
        const val GAP_MS = 10_000L

        /** The genres' places in [ExploreRows.GENRE_QUERY]; the first there is no genre. */
        private val GENRES = 1 until ExploreRows.GENRE_QUERY.size

        private fun path(i: Int) = SpotifyBrowse.searchPath("track", ExploreRows.GENRE_QUERY[i])

        /** One cover a genre, none twice: neither the same picture nor the same record in another edition. */
        internal fun pick(known: Map<Int, List<Cover>>): Map<Int, String> {
            val urls = HashSet<String>()
            val names = HashSet<String>()
            val out = HashMap<Int, String>()
            for (i in GENRES) {
                val c = known[i]?.firstOrNull { it.url !in urls && it.name !in names } ?: continue
                urls += c.url; names += c.name
                out[i] = c.url
            }
            return out
        }
    }

    /** A record's picture, and its title and artists in lower case. */
    internal data class Cover(val url: String, val name: String)

    private val known = HashMap<Int, List<Cover>>()
    private val _shown = MutableStateFlow<Map<Int, String>>(emptyMap())
    /** The picture of each genre that has one, by its place in [ExploreRows.GENRE_QUERY]. */
    val shown: StateFlow<Map<Int, String>> = _shown

    init {
        runCatching {
            val o = JSONObject(prefs.getString(PREF, null) ?: return@runCatching)
            for (i in GENRES) o.optJSONArray(SearchState.QUERIES[i])?.let { a ->
                known[i] = (0 until a.length()).map { a.getJSONArray(it) }.map { Cover(it.getString(0), it.getString(1)) }
            }
        }
        _shown.value = pick(known)
    }

    /** Explore has [records] for its [i]-th genre. On any thread. */
    @Synchronized
    fun learn(i: Int, records: List<BrowseItem>) {
        val now = records.mapNotNull { r -> r.image?.let { Cover(it, r.title.lowercase() + "|" + r.subtitle.lowercase()) } }.take(KEEP)
        if (now.isEmpty() || now == known[i]) return
        known[i] = now
        val o = JSONObject()
        for ((k, l) in known) o.put(SearchState.QUERIES[k], JSONArray(l.map { JSONArray().put(it.url).put(it.name) }))
        prefs.edit().putString(PREF, o.toString()).apply()
        _shown.value = pick(known)
    }

    /** Signed out: what Spotify answered goes. */
    @Synchronized
    fun forget() {
        known.clear()
        prefs.edit().remove(PREF).apply()
        _shown.value = emptyMap()
    }

    @Synchronized
    private fun missing(): List<Int> = GENRES.filter { it !in known }

    private fun read(i: Int, answer: JSONObject) = learn(i, ExploreRows.records(answer.optJSONObject("tracks")?.optJSONArray("items")))

    /**
     * The genres without a cover, while the app is on the screen: first from what is kept, then a search each of Spotify,
     * the ones that explore's shelves send (they are shown from these answers then), [GAP_MS] apart and only when [may] and
     * nothing else is loading. So at most 11 requests, once; a genre that Spotify has no song for is asked again when its
     * answer is no longer kept (30 days). A search that fails ends it until the next time. Off the main thread.
     */
    suspend fun fill(pause: suspend (Long) -> Unit = { delay(it) }, may: () -> Boolean) {
        val ask = missing().filter { i -> spotify.saved(path(i))?.let { read(i, it) } == null }
        for (i in ask) {
            do pause(GAP_MS) while (!may() || spotify.browseWaitMs() > 0L || spotify.pageLoads.get() > 0)
            if (i !in missing()) continue
            read(i, runCatching { spotify.get(path(i)) }.getOrNull() ?: return)
            // (on the disk before its tile is first shown)
            shown.value[i]?.let(Images::bytes)
        }
    }
}
