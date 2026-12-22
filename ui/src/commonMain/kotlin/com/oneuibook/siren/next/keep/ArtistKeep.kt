package com.oneuibook.siren.next.keep

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Artists kept as data for an instant page (docs/ARTIST_PAGE_PLAN.md §4 K1, K2, K4; user 12-07 "로딩 걸리는것들 캐시가
 * 아니라 데이터로 저장해서 즉시 불러오기"): one small record per artist (colours, picture sizes, a 24 px preview), read
 * once and held in memory, and the photo and logo as files, as they came.
 *
 * "Mine" (followed artists and the first artist of liked songs, newest first, [setMine]) live in `files/keep/` and are
 * never dropped by themselves; past [BUDGET] bytes the oldest of them go back to "seen". Any other artist opened lives
 * in `cache/keep_seen/`, the last [SEEN_MAX] opened.
 */
class ArtistKeep(
    private val files: File, private val cache: File, private val now: () -> Long = System::currentTimeMillis,
    /** "Mine" artists' files at most this many bytes. */
    val budget: Long = BUDGET,
) {
    /**
     * One artist. Apple: when asked ([appleAt], 0 never), whether found, its id and page, colours (0xAARRGGBB, 0 none),
     * photo and logo sizes (0: none), the photo's preview (24 px JPEG, base64), the moving photo's address. Spotify's
     * photo: its address, the colours taken from it and its preview (the same look when Apple has none, plan L6).
     * [shape]: which head Apple's page has ([SHAPE_WIDE] the photo across the page, [SHAPE_ROUND] the round photo over
     * the blurred backdrop, [SHAPE_UNKNOWN] a record kept before the two shapes were told apart — asked again at once).
     */
    data class Rec(
        val id: String, val name: String,
        val seen: Long = 0L,
        val appleAt: Long = 0L, val found: Boolean = false, val appleId: String = "", val page: String = "",
        val bg: Int = 0, val key: Int = 0, val text1: Int = 0,
        val heroW: Int = 0, val heroH: Int = 0, val logoW: Int = 0, val logoH: Int = 0,
        val thumb: String = "", val motion: String = "", val heroUrl: String = "", val logoUrl: String = "",
        val spotUrl: String = "", val spotBg: Int = 0, val spotKey: Int = 0, val spotThumb: String = "",
        val shape: Int = SHAPE_UNKNOWN,
        /** The moving photo's width over its height. [pageRead]: how the page was read ([PAGE_READ]; older: read again). */
        val motionAspect: Float = 1f, val pageRead: Int = 0,
        /** The artist's id on each source it was found on, this one's own among them (UNIFIED_MODE_PLAN U6). Empty: none was looked for. */
        val on: Map<String, String> = emptyMap(),
    ) {
        /** The photo goes across the page (every record but a round one, Spotify's photo included). */
        val wide get() = shape != SHAPE_ROUND

        fun json(): JSONObject = JSONObject().put("id", id).put("n", name).put("s", seen).put("sh", shape)
            .put("aa", appleAt).put("af", found).put("ai", appleId).put("ap", page)
            .put("bg", bg).put("k", key).put("t1", text1).put("hw", heroW).put("hh", heroH).put("lw", logoW).put("lh", logoH)
            .put("th", thumb).put("mv", motion).put("hu", heroUrl).put("lu", logoUrl).put("su", spotUrl).put("sb", spotBg).put("sk", spotKey).put("st", spotThumb)
            .put("ma", motionAspect.toDouble()).put("pr", pageRead)
            .apply { if (on.isNotEmpty()) put("on", JSONObject().also { o -> on.forEach { (s, id) -> o.put(s, id) } }) }

        companion object {
            fun of(o: JSONObject) = Rec(
                o.optString("id"), o.optString("n"), o.optLong("s"),
                o.optLong("aa"), o.optBoolean("af"), o.optString("ai"), o.optString("ap"),
                o.optInt("bg"), o.optInt("k"), o.optInt("t1"), o.optInt("hw"), o.optInt("hh"), o.optInt("lw"), o.optInt("lh"),
                o.optString("th"), o.optString("mv"), o.optString("hu"), o.optString("lu"), o.optString("su"), o.optInt("sb"), o.optInt("sk"), o.optString("st"),
                o.optInt("sh", SHAPE_UNKNOWN),
                o.optDouble("ma", 1.0).toFloat(), o.optInt("pr", 0),
                o.optJSONObject("on")?.let { l -> l.keys().asSequence().associateWith { l.optString(it) } }.orEmpty(),
            )
        }
    }

    companion object {
        const val DAY = 24L * 3600 * 1000
        /** Found on Apple: looked at again after this long. */
        const val FOUND_MS = 30 * DAY
        /** Not on Apple (or not this artist): asked again after this long. */
        const val NONE_MS = 14 * DAY
        /** "Mine" artists' files at most this many bytes. */
        const val BUDGET = 300L * 1024 * 1024
        /** Other artists kept, the last opened. */
        const val SEEN_MAX = 200
        /** The head's shape (G12 12-1): not in the record yet, the photo across the page, the round photo. */
        const val SHAPE_UNKNOWN = 0
        /**
         * 2 = b92: every video key of the head read for the moving photo; 3 = b97: the moving photo from Apple's catalog
         * with the web player's token too. A page read before is read again once.
         */
        const val PAGE_READ = 3
        const val SHAPE_WIDE = 1
        const val SHAPE_ROUND = 2
        const val HERO = "hero.jpg"
        const val LOGO = "logo.png"
        const val SPOT = "spot.jpg"

        @Volatile private var one: ArtistKeep? = null

        /** The app's own (files/keep and cache/keep_seen). */
        fun of(c: Context): ArtistKeep = one ?: synchronized(this) {
            one ?: ArtistKeep(File(c.applicationContext.filesDir, "keep"), File(c.applicationContext.cacheDir, "keep_seen")).also { one = it }
        }

        /** Tests: an instance of their own (null: the app's again). */
        fun use(k: ArtistKeep?) { one = k }
    }

    private val mine = LinkedHashMap<String, Rec>()
    private val seen = LinkedHashMap<String, Rec>()
    /** "Mine" ids, newest first. */
    private var order: List<String> = emptyList()
    private var loaded = false

    private fun mineFile() = File(files, "artists.json")
    private fun seenFile() = File(cache, "artists.json")
    private fun dirOf(id: String, isMine: Boolean) = File(if (isMine) files else cache, "artist/" + id.filter { it.isLetterOrDigit() })

    @Synchronized private fun load() {
        if (loaded) return
        loaded = true
        runCatching {
            val o = JSONObject(mineFile().readText())
            val a = o.optJSONArray("order") ?: JSONArray()
            order = (0 until a.length()).map { a.getString(it) }
            val r = o.optJSONObject("artists") ?: JSONObject()
            for (k in r.keys()) mine[k] = Rec.of(r.getJSONObject(k))
        }
        runCatching {
            val r = JSONObject(seenFile().readText()).optJSONObject("artists") ?: JSONObject()
            for (k in r.keys()) seen[k] = Rec.of(r.getJSONObject(k))
        }
    }

    private fun write(f: File, o: JSONObject) = runCatching {
        f.parentFile?.mkdirs()
        val t = File(f.path + ".tmp"); t.writeText(o.toString()); t.renameTo(f)
    }

    private fun saveMine() = write(mineFile(), JSONObject().put("order", JSONArray(order))
        .put("artists", JSONObject().apply { mine.forEach { (k, v) -> put(k, v.json()) } }))

    private fun saveSeen() = write(seenFile(), JSONObject().put("artists", JSONObject().apply { seen.forEach { (k, v) -> put(k, v.json()) } }))

    /** The artist's record (memory only after the first read). */
    @Synchronized fun get(id: String): Rec? { load(); return mine[id] ?: seen[id] }

    @Synchronized fun isMine(id: String): Boolean { load(); return id in order }

    /** The kept file [name] ([HERO], [LOGO], [SPOT]) of the artist, if there is one. */
    @Synchronized fun file(id: String, name: String): File? {
        load()
        val f = File(dirOf(id, id in mine), name)
        return f.takeIf { it.isFile && it.length() > 0 }
    }

    /**
     * When a record is to be asked again: Apple not asked yet, or [FOUND_MS] / [NONE_MS] after it was. A record found
     * before the head's two shapes were told apart has no shape in it, and is asked again at once rather than kept
     * drawn the wrong way for [FOUND_MS] (G12 12-1).
     */
    fun due(r: Rec?, t: Long = now()): Boolean = r == null || r.appleAt == 0L ||
        (r.found && (r.shape == SHAPE_UNKNOWN || r.pageRead < PAGE_READ)) || t - r.appleAt > (if (r.found) FOUND_MS else NONE_MS)

    /**
     * Keeps [r] and the files given (null: the kept one stays; an empty array: taken away), as "mine" when the artist is
     * one of [setMine]'s, else as seen.
     */
    @Synchronized fun put(r: Rec, hero: ByteArray? = null, logo: ByteArray? = null, spot: ByteArray? = null) {
        load()
        val m = r.id in order
        val d = dirOf(r.id, m)
        // (found on another source while this was being read)
        @Suppress("NAME_SHADOWING") val r = (mine[r.id] ?: seen[r.id])?.on?.let { r.copy(on = it + r.on) } ?: r
        for ((name, b) in listOf(HERO to hero, LOGO to logo, SPOT to spot)) {
            if (b == null) continue
            val f = File(d, name)
            if (b.isEmpty()) { f.delete(); continue }
            runCatching { d.mkdirs(); val t = File(d, "$name.tmp"); t.writeBytes(b); t.renameTo(f) }
        }
        if (m) { mine[r.id] = r; trimMine(); saveMine() }
        else { seen.remove(r.id); seen[r.id] = r; trimSeen(); saveSeen() }
    }

    /** The artist [id] by its id on every source known to have it; empty: on no other. */
    @Synchronized fun places(id: String): Map<String, String> {
        load()
        return get(id)?.on?.ifEmpty { null } ?: (mine.values.asSequence() + seen.values).map { it.on }.firstOrNull { id in it.values }.orEmpty()
    }

    /** [ids], by source, are one artist, [names] its name on each: kept with each of the services' records. */
    @Synchronized fun join(ids: Map<String, String>, names: Map<String, String>) {
        val all = ids.values.fold(emptyMap<String, String>()) { a, id -> a + places(id) } + ids
        // (a device's artist is no record here: its key is its name)
        for ((s, id) in all) if (s != com.oneuibook.siren.next.state.Source.LOCAL.prefix) put((get(id) ?: Rec(id, names[s].orEmpty(), seen = now())).copy(on = all))
    }

    /** The artist's page was opened (the last [SEEN_MAX] opened are kept). */
    @Synchronized fun opened(id: String) {
        load()
        val r = mine[id] ?: seen[id] ?: return
        val n = r.copy(seen = now())
        if (id in mine) { mine[id] = n; saveMine() } else { seen.remove(id); seen[id] = n; trimSeen(); saveSeen() }
    }

    /** The "mine" artists, newest first: records and files move between the two places; past [budget] the oldest go. */
    @Synchronized fun setMine(ids: List<String>) {
        load()
        val want = ids.distinct()
        val wantSet = want.toHashSet()
        for (id in mine.keys.filter { it !in wantSet }) move(id, toMine = false)
        order = want
        for (id in want) if (id !in mine && id in seen) move(id, toMine = true)
        trimMine()
        saveMine(); saveSeen()
    }

    @Synchronized fun mineIds(): List<String> { load(); return order }

    private fun move(id: String, toMine: Boolean) {
        val r = (if (toMine) seen.remove(id) else mine.remove(id)) ?: return
        val from = dirOf(id, !toMine); val to = dirOf(id, toMine)
        if (from.isDirectory) runCatching {
            to.parentFile?.mkdirs(); to.deleteRecursively()
            if (!from.renameTo(to)) { from.copyRecursively(to, true); from.deleteRecursively() }
        }
        if (toMine) mine[id] = r else { seen[id] = r; trimSeen() }
    }

    private fun dirBytes(d: File): Long = d.listFiles()?.sumOf { if (it.isDirectory) dirBytes(it) else it.length() } ?: 0L

    /** Bytes of the "mine" artists' files. */
    @Synchronized fun bytes(): Long { load(); return dirBytes(File(files, "artist")) }

    /** Bytes of the other artists' files. */
    @Synchronized fun seenBytes(): Long { load(); return dirBytes(File(cache, "artist")) }

    private fun trimMine() {
        var total = dirBytes(File(files, "artist"))
        if (total <= budget) return
        // the oldest liked / followed first: their files go, the record stays as a seen one, and they are not "mine"
        // until the next list ([setMine]) while the budget is full
        val gone = HashSet<String>()
        for (id in order.reversed()) {
            if (total <= budget) break
            val r = mine[id] ?: continue
            total -= dirBytes(dirOf(id, true))
            dirOf(id, true).deleteRecursively()
            mine.remove(id)
            seen[id] = r
            gone += id
        }
        order = order.filter { it !in gone }
        trimSeen()
    }

    private fun trimSeen() {
        if (seen.size <= SEEN_MAX) return
        val drop = seen.values.sortedBy { it.seen }.take(seen.size - SEEN_MAX)
        for (r in drop) { seen.remove(r.id); dirOf(r.id, false).deleteRecursively() }
    }

    /** Settings > Storage > clear: every record and file goes (made again as pages are opened and by the next run). */
    @Synchronized fun clear() {
        load()
        mine.clear(); seen.clear()
        File(files, "artist").deleteRecursively(); File(cache, "artist").deleteRecursively()
        saveMine(); saveSeen()
    }
}
