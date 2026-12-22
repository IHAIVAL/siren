package com.oneuibook.siren.next.ytm

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/*
 * YouTube Music's Home and Explore as shelves (user 12-12 "유튜브 뮤직 메인 소스"): the home feed (quick picks, mixes,
 * recommended albums and playlists, its mood chips), the explore page (new releases, music videos, its buttons), the
 * moods & genres buttons and the charts. Read with the app's one catalogue ([Ytm.catalog]) and its browse requests only;
 * no other endpoint. Signed out the pages are YouTube Music's public ones; signed in (the YouTube Music mode's sign-in,
 * which the catalogue carries) they are the account's.
 *
 * Approach only from the open YTM clients (shelf kinds, chips as home filters, moods as browse + params); no code taken.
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
) {
    val isEmpty: Boolean get() = shelves.isEmpty() && chips.isEmpty() && groups.isEmpty()

    /** This page with [next] after it (the next page's shelves, its own continuation). Shelves with one title merge. */
    fun plus(next: YtmFeed): YtmFeed {
        val out = shelves.toMutableList()
        for (s in next.shelves) {
            val i = out.indexOfFirst { it.title == s.title }
            if (i >= 0) out[i] = out[i].copy(items = (out[i].items + s.items).distinctBy { it.id })
            else out += s
        }
        return YtmFeed(out, chips.ifEmpty { next.chips }, groups + next.groups, next.continuation)
    }
}

/** InnerTube's browse answers as [YtmFeed]s (kept apart from the network: tests feed it fixtures). */
object YtmFeedParse {
    /** Shelves that are not music (podcasts, the "pick artists you like" card, a description): left out. */
    private val SKIPPED = setOf("musicTastebuilderShelfRenderer", "musicDescriptionShelfRenderer", "musicCardShelfRenderer",
        "musicMultiRowListItemRenderer", "itemSectionRenderer", "messageRenderer")

    /** Podcast pages and chips (the YouTube Music mode is music; podcasts are their own app section). */
    private val PODCAST_PAGES = setOf("FEmusic_non_music_audio", "FEmusic_top_non_music_audio_episodes", "FEmusic_podcasts")
    private val PODCAST_WORDS = listOf("팟캐스트", "podcast", "ポッドキャスト")

    fun isPodcast(link: YtmLink): Boolean = link.browseId in PODCAST_PAGES ||
        PODCAST_WORDS.any { link.title.lowercase(Locale.ROOT).contains(it) }

    fun feed(res: JSONObject): YtmFeed {
        val sec = find(res, "sectionListRenderer") ?: find(res, "sectionListContinuation") ?: return YtmFeed()
        val shelves = ArrayList<YtmShelf>()
        val groups = ArrayList<Pair<String, List<YtmLink>>>()
        var cont = sec.optJSONArray("continuations")?.optJSONObject(0)?.optJSONObject("nextContinuationData")?.optString("continuation", "").orEmpty()
        val contents = sec.optJSONArray("contents") ?: JSONArray()
        for (i in 0 until contents.length()) {
            val c = contents.optJSONObject(i) ?: continue
            val key = c.keys().asSequence().firstOrNull() ?: continue
            val v = c.optJSONObject(key) ?: continue
            when (key) {
                "musicCarouselShelfRenderer", "musicImmersiveCarouselShelfRenderer" -> shelf(v, v.optJSONArray("contents"))?.let { shelves += it }
                "musicShelfRenderer" -> shelf(v, v.optJSONArray("contents"), rowsAlways = true)?.let { shelves += it }
                "gridRenderer" -> {
                    val links = buttons(v.optJSONArray("items"))
                    if (links.isNotEmpty()) groups += headerTitle(v) to links
                    else shelf(v, v.optJSONArray("items"))?.let { shelves += it }
                }
                "continuationItemRenderer" -> if (cont.isEmpty()) cont = token(v)
                in SKIPPED -> {}
                else -> {}
            }
        }
        val chips = chips(sec.optJSONObject("header"))
        return YtmFeed(shelves, chips, groups, cont)
    }

    /** One shelf, or null when nothing in it is music. */
    private fun shelf(v: JSONObject, items: JSONArray?, rowsAlways: Boolean = false): YtmShelf? {
        val list = ArrayList<YtmItem>()
        YtmParse.items(items, list, 40)
        if (list.isEmpty()) return null
        val listRows = items != null && (0 until items.length()).any { items.optJSONObject(it)?.has("musicResponsiveListItemRenderer") == true }
        val rows = (rowsAlways || listRows || v.optString("numItemsPerColumn", "").let { it.isNotEmpty() && it != "1" }) &&
            list.count { it.playable } * 2 >= list.size
        val title = headerTitle(v).ifEmpty { "YouTube Music" }
        return YtmShelf(title, list, rows, more(v))
    }

    /** A shelf's own title (the account name over it and "더보기" dropped, as [YtmParse.shelfTitle]); the strapline when it has none. */
    fun headerTitle(v: JSONObject): String {
        YtmParse.shelfTitle(v).let { if (it.isNotEmpty()) return it }
        val h = v.optJSONObject("header")?.let { hh -> hh.keys().asSequence().firstOrNull()?.let { hh.optJSONObject(it) } }
        return YtmParse.text(h?.optJSONObject("title")).ifEmpty { YtmParse.text(h?.optJSONObject("strapline")) }.trim()
    }

    /** A shelf's "more" button (carousels) or its bottom link (list shelves), when it opens a page. */
    private fun more(v: JSONObject): YtmLink? {
        val h = v.optJSONObject("header")?.let { hh -> hh.keys().asSequence().firstOrNull()?.let { hh.optJSONObject(it) } }
        val btn = h?.optJSONObject("moreContentButton")?.optJSONObject("buttonRenderer")
        val be = btn?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            ?: v.optJSONObject("bottomEndpoint")?.optJSONObject("browseEndpoint") ?: return null
        val id = be.optString("browseId", "")
        if (id.isEmpty() || YtmCatalog.needsAccount(id)) return null
        return YtmLink(YtmParse.text(btn?.optJSONObject("text")), id, be.optString("params", ""))
    }

    /** Home's chips (mood filters of home: browse FEmusic_home with the chip's params); podcasts left out. */
    fun chips(header: JSONObject?): List<YtmLink> {
        val chips = header?.optJSONObject("chipCloudRenderer")?.optJSONArray("chips") ?: return emptyList()
        return (0 until chips.length()).mapNotNull { i ->
            val ch = chips.optJSONObject(i)?.optJSONObject("chipCloudChipRenderer") ?: return@mapNotNull null
            val be = ch.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: return@mapNotNull null
            val l = YtmLink(YtmParse.text(ch.optJSONObject("text")), be.optString("browseId", ""), be.optString("params", ""))
            l.takeIf { it.title.isNotEmpty() && it.browseId.isNotEmpty() && !isPodcast(it) }
        }
    }

    /** A grid's buttons (explore's new releases / charts / moods, a moods & genres group), podcasts left out. */
    fun buttons(items: JSONArray?): List<YtmLink> {
        if (items == null) return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val b = items.optJSONObject(i)?.optJSONObject("musicNavigationButtonRenderer") ?: return@mapNotNull null
            val be = b.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint") ?: return@mapNotNull null
            val color = b.optJSONObject("solid")?.optLong("leftStripeColor", 0L) ?: 0L
            val l = YtmLink(YtmParse.text(b.optJSONObject("buttonText")), be.optString("browseId", ""), be.optString("params", ""), color)
            l.takeIf { it.title.isNotEmpty() && it.browseId.isNotEmpty() && !isPodcast(it) }
        }
    }

    private fun token(v: JSONObject): String =
        v.optJSONObject("continuationEndpoint")?.optJSONObject("continuationCommand")?.optString("token", "").orEmpty()

    /** The first object under [key] anywhere in [node]. */
    private fun find(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { return it }
                for (k in node.keys()) find(node.opt(k), key)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) find(node.opt(i), key)?.let { return it }
        }
        return null
    }

    // ---- kept answers (a feed drawn at once on the next visit, then asked again)

    fun toJson(f: YtmFeed): JSONObject = JSONObject()
        .put("shelves", JSONArray().apply { f.shelves.forEach { s ->
            put(JSONObject().put("t", s.title).put("r", s.rows).put("m", s.more?.let(::link) ?: JSONObject.NULL)
                .put("i", JSONArray().apply { s.items.forEach { put(item(it)) } }))
        } })
        .put("chips", JSONArray().apply { f.chips.forEach { put(link(it)) } })
        .put("groups", JSONArray().apply { f.groups.forEach { (t, l) -> put(JSONObject().put("t", t).put("l", JSONArray().apply { l.forEach { put(link(it)) } })) } })
        .put("c", f.continuation)

    fun fromJson(o: JSONObject): YtmFeed {
        fun links(a: JSONArray?) = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it)?.let(::link) }
        val sh = o.optJSONArray("shelves")
        val shelves = (0 until (sh?.length() ?: 0)).mapNotNull { i ->
            val s = sh!!.optJSONObject(i) ?: return@mapNotNull null
            val it = s.optJSONArray("i")
            YtmShelf(s.optString("t"), (0 until (it?.length() ?: 0)).mapNotNull { k -> it!!.optJSONObject(k)?.let(::item) },
                s.optBoolean("r"), s.optJSONObject("m")?.let(::link))
        }
        val gr = o.optJSONArray("groups")
        val groups = (0 until (gr?.length() ?: 0)).mapNotNull { i -> gr!!.optJSONObject(i)?.let { it.optString("t") to links(it.optJSONArray("l")) } }
        return YtmFeed(shelves, links(o.optJSONArray("chips")), groups, o.optString("c"))
    }

    private fun link(l: YtmLink) = JSONObject().put("t", l.title).put("b", l.browseId).put("p", l.params).put("c", l.color)
    private fun link(o: JSONObject) = YtmLink(o.optString("t"), o.optString("b"), o.optString("p"), o.optLong("c"))

    private fun item(x: YtmItem) = JSONObject().put("k", x.kind.name).put("id", x.id).put("t", x.title).put("s", x.subtitle)
        .put("a", x.artist).put("al", x.album).put("ai", x.albumId).put("ar", x.artistId).put("th", x.thumb).put("d", x.durationMs)

    private fun item(o: JSONObject): YtmItem? {
        val k = runCatching { YtmKind.valueOf(o.optString("k")) }.getOrNull() ?: return null
        return YtmItem(k, o.optString("id"), o.optString("t"), o.optString("s"), o.optString("a"), o.optString("al"), o.optString("ai"),
            o.optString("ar"), o.optString("th"), o.optLong("d"))
    }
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

    /** Fewer music shelves than this on home: it is filled from new releases and the charts (a new or signed-out visitor). */
    const val THIN = 3

    /** The charts' country: the phone's (the web app's own country menu; KR when the phone names none). */
    fun country(): String = java.util.Locale.getDefault().country.ifEmpty { "KR" }

    /** One browse page ([params]: a chip's or a mood's filter; [country]: the charts' country menu). */
    fun browse(cat: YtmCatalog, browseId: String, params: String = "", country: String = ""): JSONObject {
        val body = JSONObject().put("browseId", browseId)
        if (params.isNotEmpty()) body.put("params", params)
        if (country.isNotEmpty()) body.put("formData", JSONObject().put("selectedValues", JSONArray().put(country)))
        return cat.call("browse", body)
    }

    /**
     * Home's first page ([chip]: one of its mood chips, null for all), with its next page read too when the first is short.
     * A thin home (signed out, nothing heard yet: YouTube Music then offers podcasts and a "pick artists" card) gets the
     * new releases' and the charts' shelves after its own, so the page is music.
     */
    fun home(cat: YtmCatalog, chip: YtmLink? = null): YtmFeed {
        var f = YtmFeedParse.feed(browse(cat, HOME, chip?.params.orEmpty()))
        if (f.shelves.size < 4 && f.continuation.isNotEmpty()) f = runCatching { f.plus(more(cat, f.continuation)) }.getOrDefault(f)
        if (chip == null && f.shelves.size < THIN) {
            val fill = listOf(NEW_RELEASES, CHARTS).mapNotNull { id ->
                runCatching { YtmFeedParse.feed(browse(cat, id, country = if (id == CHARTS) country() else "")) }.getOrNull()
            }
            for (x in fill) f = YtmFeed(f.shelves + x.shelves.filter { s -> f.shelves.none { it.title == s.title } }, f.chips, f.groups, f.continuation)
        }
        return f
    }

    /** The page after [token] (home scrolled to its end). */
    fun more(cat: YtmCatalog, token: String): YtmFeed = YtmFeedParse.feed(cat.more("browse", token))

    /**
     * Explore: the moods & genres buttons (their own page; when YouTube Music does not answer it, home's mood chips
     * stand in), explore's shelves (new releases, music videos…) and the charts' shelves in this country.
     */
    fun explore(cat: YtmCatalog): YtmFeed {
        val ex = YtmFeedParse.feed(browse(cat, EXPLORE))
        val moods = runCatching { YtmFeedParse.feed(browse(cat, MOODS)).groups }.getOrDefault(emptyList())
        val chips = if (moods.isEmpty()) runCatching { YtmFeedParse.feed(browse(cat, HOME)).chips }.getOrDefault(emptyList()) else emptyList()
        val charts = runCatching { YtmFeedParse.feed(browse(cat, CHARTS, country = country())).shelves }.getOrDefault(emptyList())
        // explore's own buttons (new releases, charts) open pages shown here already: they are not repeated
        val groups = moods.filter { it.second.isNotEmpty() }
        val shelves = ex.shelves + charts.filter { c -> ex.shelves.none { it.title == c.title } }
        return YtmFeed(shelves, chips, groups, "")
    }

    /** A mood, genre or chip's page, or a shelf's "more" page. */
    fun page(cat: YtmCatalog, link: YtmLink): YtmFeed {
        val f = YtmFeedParse.feed(browse(cat, link.browseId, link.params, if (link.browseId == CHARTS) country() else ""))
        return if (f.shelves.size < 4 && f.continuation.isNotEmpty()) runCatching { f.plus(more(cat, f.continuation)) }.getOrDefault(f) else f
    }

    /** A home chip, a mood button or a "more" link: whether its page is shown by [page] (a playlist or album opens its own page). */
    fun isFeed(link: YtmLink): Boolean = link.browseId.startsWith("FE")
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
        ?.let { f -> runCatching { YtmFeedParse.fromJson(JSONObject(f.readText())) }.getOrNull() }?.also { mem[key] = it }

    fun put(key: String, f: YtmFeed) {
        mem[key] = f
        val file = file(key) ?: return
        runCatching { file.parentFile?.mkdirs(); file.writeText(YtmFeedParse.toJson(f).toString()) }
    }

    /** Signed out of YouTube Music: the account's feeds go. */
    fun clear() {
        mem.clear()
        dir?.listFiles()?.forEach { it.delete() }
    }
}
