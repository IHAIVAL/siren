package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.keep.swapIn
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * The liked songs' list (Spotify's /me/tracks, newest first), read in ONE place (2.0.0 b68 item 9, F3: "스포티파이 연동하고
 * 처음에 좋아요 한곡과 플리를 받아오는데 api 다 태우고 어마무시하게 버벅이잖아"). The ✓ in song lists
 * ([com.oneuibook.siren.next.browse.LikedSongs]) and the songs made ready ahead ([com.oneuibook.siren.next.pregen.Pregen])
 * both read it here; before, each walked the whole list with its own code, the ✓ side 50 a page with no pause.
 *
 * - The first page from the web player (or a fresh kept answer), else the developer API.
 * - The list kept from the last whole read ([file]) is used while the first page shows the same count and newest song
 *   (and it is younger than [KEEP_MS]); then only that one page is asked.
 * - Otherwise the pages are asked [WEB_GAP_MS] apart from the web player; a page only the developer API can give waits
 *   until [DEV_GAP_MS] after the last such page (a 1000-song list: 20 pages over ten minutes, not 20 requests at once).
 * - While Spotify asks to wait (429) nothing is asked; a read cut short gives the pages read and the rest of the last
 *   whole list ([Read.whole] false: no song may be taken as unliked from it).
 *
 * One read at a time: a second caller waits for the first and then gets the kept list.
 */
class LikedList(
    private val file: File?,
    /** Page at an offset from the web player (or a fresh kept answer) only; null when it cannot answer now. */
    private val web: (Int) -> JSONObject?,
    /** Page at an offset from the developer API (or whatever the app has); null when it could not be read. */
    private val dev: (Int) -> JSONObject?,
    private val waitMs: () -> Long = { 0L },
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
    private val now: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val PAGE = 50
        /** At most this many liked songs are read (newest first). */
        const val MAX = 5000
        /** Between two pages the web player answers. */
        const val WEB_GAP_MS = 1500L
        /** Between two pages only the developer API answers (my default, 2.0.0 fix list item 9). */
        const val DEV_GAP_MS = 30_000L
        /** A kept list whose first page still matches is used this long; then it is read whole once more. */
        const val KEEP_MS = 7L * 24 * 3600 * 1000
        const val FIRST = "/me/tracks?limit=50"

        fun path(offset: Int) = if (offset == 0) FIRST else "/me/tracks?limit=$PAGE&offset=$offset"

        /** The track objects of a /me/tracks page (items[].track). */
        fun tracksOf(page: JSONObject): List<JSONObject> {
            val a = page.optJSONArray("items") ?: return emptyList()
            return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { it.optJSONObject("track") ?: it.takeIf { o -> o.has("id") } } }
        }

        private val OFFSET = Regex("[?&]offset=(\\d+)")

        /**
         * Where the page after [page], itself from [offset], begins; null: it was the last one. Not told from how many songs
         * it has: the web player's has fewer where Spotify keeps back a song, the first one, kept here, has fewer once a
         * like was taken back (the rest have moved up by as many: they are asked from there, a song that comes twice is
         * taken once; only after the first page, so that a list with many songs kept back is not asked for bit by bit).
         */
        internal fun after(page: JSONObject, offset: Int): Int? {
            if (page.isNull("next")) return null
            val songs = page.optJSONArray("items")?.length() ?: 0
            val said = OFFSET.find(page.optString("next"))?.groupValues?.get(1)?.toIntOrNull() ?: (offset + PAGE)
            return (if (offset > 0 || songs == 0) said else minOf(said, songs)).takeIf { it > offset } ?: (offset + PAGE)
        }

        private fun headOf(page: JSONObject): String = tracksOf(page).firstOrNull()?.optString("id").orEmpty()
    }

    /**
     * A read: the tracks (newest first), the list's count and newest song, [whole] when every page was read (or the kept
     * whole list was taken), [unchanged] when the kept list was taken as it is.
     */
    class Read(val tracks: List<JSONObject>, val total: Int, val head: String, val whole: Boolean, val unchanged: Boolean) {
        fun ids(): List<String> = tracks.map { it.optString("id") }.filter { it.isNotEmpty() }
    }

    // ---- for the self test (F6): pages since the app started, by where they came from

    val webPages = AtomicInteger()
    val devPages = AtomicInteger()
    /** Reads cut short by a wait or a page that could not be read. */
    val shortReads = AtomicInteger()
    /** Whole reads done, and when the last one ended (0: none). */
    val wholeReads = AtomicInteger()
    @Volatile var lastWholeAt = 0L
        private set

    private class Kept(val at: Long, val total: Int, val head: String, val whole: Boolean, val tracks: List<JSONObject>)

    @Volatile private var mem: Kept? = null

    private fun kept(): Kept? {
        mem?.let { return it }
        val f = file ?: return null
        return runCatching {
            val o = JSONObject(f.readText())
            val a = o.getJSONArray("tracks")
            // (a list Pregen kept before F3 has no "whole": it wrote only whole lists)
            // (until the audit of 12-25 a read could end at a page short of a song and be kept as whole: such a one is read again)
            val sure = o.optBoolean("ended") || a.length() >= minOf(o.getInt("total"), MAX)
            Kept(o.getLong("at"), o.getInt("total"), o.getString("head"), o.optBoolean("whole", true) && sure, (0 until a.length()).map { a.getJSONObject(it) })
        }.getOrNull()?.also { mem = it }
    }

    private fun write(k: Kept) {
        mem = k
        val f = file ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.path + ".tmp")
            tmp.writeText(JSONObject().put("at", k.at).put("total", k.total).put("head", k.head).put("whole", k.whole).put("ended", true)
                .put("tracks", JSONArray().apply { k.tracks.forEach { put(it) } }).toString())
            tmp.swapIn(f)
        }
    }

    /** Signing out: the kept list goes. */
    fun forget() = synchronized(this) { mem = null; file?.delete() }

    /**
     * The list (blocking, off the main thread); null when not even its first page could be read. [onPage] gets each page's
     * tracks as they come (the ✓ fill in as the list is read). [restAfterMs]: when no list is kept yet, the first page is
     * given at once and the rest asked only after this long (F4, the first connect).
     */
    @Synchronized
    fun read(cancel: () -> Boolean = { false }, onPage: (List<JSONObject>) -> Unit = {}, restAfterMs: Long = 0L): Read? {
        if (waitMs() > 0L) return null
        var lastDev = Long.MIN_VALUE / 2
        val first = web(0)?.also { webPages.incrementAndGet() }
            ?: dev(0)?.also { devPages.incrementAndGet(); lastDev = now() } ?: return null
        val total = first.optInt("total", -1)
        val head = headOf(first)
        val k = kept()
        if (k != null && k.whole && k.total == total && k.head == head && now() - k.at < KEEP_MS) return Read(k.tracks, total, head, whole = true, unchanged = true)
        val out = ArrayList<JSONObject>()
        val seen = HashSet<String>()
        fun add(page: JSONObject) {
            val got = tracksOf(page).filter { t -> t.optString("id").let { it.isEmpty() || seen.add(it) } }
            out += got
            runCatching { onPage(got) }
        }
        add(first)
        var page = first
        var offset = 0
        while (!cancel()) {
            val next = after(page, offset)
            if (next == null || next >= MAX || total in 0..next) {
                write(Kept(now(), total, head, true, out))
                wholeReads.incrementAndGet(); lastWholeAt = now()
                return Read(out, total, head, whole = true, unchanged = false)
            }
            if (offset == 0 && k == null && restAfterMs > 0L) sleep(restAfterMs)
            offset = next
            sleep(WEB_GAP_MS)
            if (cancel() || waitMs() > 0L) break
            val o = offset
            page = web(o)?.also { webPages.incrementAndGet() } ?: run {
                val left = lastDev + DEV_GAP_MS - now()
                if (left > 0L) sleep(left)
                if (cancel() || waitMs() > 0L) null
                else dev(o)?.also { devPages.incrementAndGet(); lastDev = now() }
            } ?: break
            add(page)
        }
        shortReads.incrementAndGet()
        // stopped short: the songs read, then the rest of the last list; none of them counted as unliked
        k?.tracks?.forEach { t -> if (t.optString("id").let { it.isNotEmpty() && seen.add(it) }) out += t }
        return Read(out, total, head, whole = false, unchanged = false)
    }

    /** One line for the self test. */
    fun line(): String {
        val k = synchronized(this) { kept() }
        return "liked list: " + (if (k == null) "none kept" else "${k.tracks.size} kept" + (if (k.whole) "" else " (not whole)")) +
            ", pages web ${webPages.get()} / developer API ${devPages.get()}, whole reads ${wholeReads.get()}, cut short ${shortReads.get()}"
    }
}
