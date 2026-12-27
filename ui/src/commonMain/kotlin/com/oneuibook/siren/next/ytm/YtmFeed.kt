package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.ytmFeedPlus
import com.oneuibook.siren.next.core.ffi.ytmFeedSaved
import com.oneuibook.siren.next.core.ffi.ytmFeedWritten
import com.oneuibook.siren.next.core.ffi.ytmReadFeed
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/*
 * YouTube Music's Home and Explore as shelves (user 12-12 "유튜브 뮤직 메인 소스"): the home feed (quick picks, mixes,
 * recommended albums and playlists, its mood chips), the explore page (new releases, music videos, its buttons), the
 * moods & genres buttons and the charts. Asked and read by the core (core/siren-sources, ytm/feed) through the app's one
 * catalogue ([Ytm.catalog]). Signed out the pages are YouTube Music's public ones; signed in they are the account's.
 */

/** A link to another YouTube Music page: a home chip (a mood filter of home), a mood or genre button, a shelf's "more". */
data class YtmLink(
    val title: String,
    val browseId: String,
    val params: String = "",
    /** A mood or genre button's stripe colour (ARGB), 0 when it has none. */
    val color: Long = 0L,
)

/**
 * One shelf: its title and items. [rows]: songs listed as rows (quick picks, a chart's songs, YouTube Music draws them in
 * columns of four) and not as covers. [more]: the shelf's "more" page, when it has one.
 */
data class YtmShelf(val title: String, val items: List<YtmItem>, val rows: Boolean = false, val more: YtmLink? = null) {
    /** The songs and videos of the shelf, in order (what plays when one is tapped). */
    val playable: List<YtmItem> get() = items.filter { it.playable }
}

/** A page of shelves: the shelves, home's mood chips, button groups (explore's buttons, moods & genres) and the next page. */
data class YtmFeed(
    val shelves: List<YtmShelf> = emptyList(),
    val chips: List<YtmLink> = emptyList(),
    val groups: List<Pair<String, List<YtmLink>>> = emptyList(),
    val continuation: String = "",
    /** How many shelves YouTube Music sent, read or not: 0 in an empty feed, no music came; more, it could not be read. */
    val came: Int = 0,
) {
    val isEmpty: Boolean get() = shelves.isEmpty() && chips.isEmpty() && groups.isEmpty()

    /** This page with [next] after it (the next page's shelves, its own continuation). Shelves with one title merge. */
    fun plus(next: YtmFeed): YtmFeed = ytmFeedPlus(wire(), next.wire()).app()
}

/** The core's reading of a browse answer as a feed, and a feed as it is kept for the next visit. */
object YtmFeedParse {
    fun feed(res: JSONObject): YtmFeed = ytmReadFeed(res.toString().wire()).app()
    fun written(f: YtmFeed): String = ytmFeedWritten(f.wire())
    fun saved(s: String): YtmFeed? = ytmFeedSaved(s.wire())?.app()
}

/**
 * The pages Home and Explore read, on a [YtmCatalog] (blocking: call off the main thread; each throws [YtmError] when
 * YouTube Music did not answer).
 */
object YtmFeeds {
    const val HOME = "FEmusic_home"
    const val EXPLORE = "FEmusic_explore"
    const val MOODS = "FEmusic_moods_and_genres"
    const val CHARTS = "FEmusic_charts"
    const val NEW_RELEASES = "FEmusic_new_releases"
    /** The charts' "country" for the whole world. */
    const val WORLD = "ZZ"

    /** The charts' country: the phone's (the web app's own country menu; KR when the phone names none). */
    fun country(): String = java.util.Locale.getDefault().country.ifEmpty { "KR" }

    /** Home's first page ([chip]: one of its mood chips, null for all). A thin home is filled from the new releases and the charts. */
    fun home(cat: YtmCatalog, chip: YtmLink? = null): YtmFeed = cat.feedHome(chip?.params, country())

    /** The page after [token] (home scrolled to its end). */
    fun more(cat: YtmCatalog, token: String): YtmFeed = cat.feedMore(token)

    /** Explore: the moods & genres buttons (or home's mood chips), explore's shelves and the charts' shelves in this country. */
    fun explore(cat: YtmCatalog): YtmFeed = cat.feedExplore(country())

    /** Explore's first page alone: new albums, popular songs, new music videos. */
    fun fresh(cat: YtmCatalog): YtmFeed = cat.feedPage(EXPLORE, "", country())

    /** The moods & genres buttons alone. */
    fun moods(cat: YtmCatalog): YtmFeed = cat.feedPage(MOODS, "", country())

    /** The charts of [country] ([WORLD]: everywhere). */
    fun charts(cat: YtmCatalog, country: String): YtmFeed = cat.feedPage(CHARTS, "", country)

    /** A mood, genre or chip's page, or a shelf's "more" page. */
    fun page(cat: YtmCatalog, link: YtmLink): YtmFeed = cat.feedPage(link.browseId, link.params, country())
}

/** The feeds kept between visits (memory, and the app's cache folder off the main thread), keyed by page and account. */
object YtmKeep {
    private val mem = ConcurrentHashMap<String, YtmFeed>()
    @Volatile private var dir: File? = null

    fun use(cacheDir: File) {
        if (dir == null) dir = File(cacheDir, "ytm_keep")
    }

    private fun file(key: String): File? = dir?.let {
        File(it, MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { b -> "%02x".format(b) }.take(24) + ".json")
    }

    fun memory(key: String): YtmFeed? = mem[key]

    fun saved(key: String): YtmFeed? = mem[key] ?: file(key)?.takeIf { it.isFile }
        ?.let { f -> runCatching { YtmFeedParse.saved(f.readText()) }.getOrNull() }?.also { mem[key] = it }

    /** When it was kept last; 0: never. */
    fun at(key: String): Long = file(key)?.lastModified() ?: 0L

    fun put(key: String, f: YtmFeed) {
        mem[key] = f
        val file = file(key) ?: return
        runCatching { file.parentFile?.mkdirs(); file.writeText(YtmFeedParse.written(f)) }
    }

    /** [key]'s feed is no longer so: asked for again when it is wanted next. */
    fun forget(key: String) {
        mem.remove(key)
        file(key)?.delete()
    }

    /** Signed out of YouTube Music: the account's feeds go. */
    fun clear() {
        mem.clear()
        dir?.listFiles()?.forEach { it.delete() }
    }
}
