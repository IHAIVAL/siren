package com.oneuibook.siren.next.preview

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A song of the preview feed (docs/PREVIEW_FEED_PLAN.md) and what brought it there. */
data class PreviewSong(val item: BrowseItem, val why: Why, val name: String = "") {
    /** [LIST]: a list a service made for the user, [name] its own; [RADIO]: the radio of the song [name]; [MINE]: the user's own, not heard for long. */
    enum class Why { LIST, RADIO, MINE }

    val key: String get() = item.uri
    val source: Source get() = UnifiedLibrary.sourceOf(item)

    fun toJson(): JSONObject = JSONObject().put("why", why.name).put("from", name)
        .put("type", item.type).put("id", item.id).put("uri", item.uri).put("title", item.title).put("subtitle", item.subtitle)
        .put("image", item.image).put("bigImage", item.bigImage).put("durationMs", item.durationMs)
        .put("albumUri", item.albumUri).put("albumName", item.albumName).put("artistUri", item.artistUri).put("artistName", item.artistName)

    companion object {
        fun of(o: JSONObject?): PreviewSong? {
            if (o == null) return null
            val why = Why.entries.firstOrNull { it.name == o.optString("why") } ?: return null
            fun text(k: String) = if (o.isNull(k)) "" else o.optString(k)
            val item = BrowseItem(text("type"), text("id"), text("uri"), text("title"), text("subtitle"), text("image").ifEmpty { null }, text("bigImage").ifEmpty { null },
                durationMs = o.optLong("durationMs"), albumUri = text("albumUri"), albumName = text("albumName"), artistUri = text("artistUri"), artistName = text("artistName"))
            return if (item.uri.isEmpty() || item.title.isEmpty()) null else PreviewSong(item, why, text("from"))
        }

        /** The same recording under two ids, or in two services, by its name and who sings it. */
        fun nameKey(title: String, artist: String): String = title.trim().lowercase() + "|" + artist.substringBefore(',').substringBefore(" & ").trim().lowercase()
        fun nameKey(it: BrowseItem): String = nameKey(it.title, it.artistName.ifEmpty { it.subtitle })
    }
}

/**
 * What the feed keeps in [dir]: the day's songs, so that it opens where it was left; the songs shown, which do not come
 * again for [SEEN_DAYS]; and those the user wants no more. Any thread.
 */
class PreviewKeep(private val dir: File) {
    companion object {
        const val DIR = "preview_feed"
        const val SEEN_DAYS = 14L
        /** The most songs shown that are remembered. */
        private const val SEEN_MOST = 4000
    }

    private val lock = Any()
    private val songsFile get() = File(dir, "songs.json")
    private val seenFile get() = File(dir, "seen.json")
    private var seen: LinkedHashMap<String, Long>? = null
    private var hidden: LinkedHashSet<String>? = null

    /** The songs kept for [place] (whose they are: mode and accounts) on [day]; none for another one. */
    fun songs(place: String, day: Long): List<PreviewSong> = synchronized(lock) {
        val a = read(songsFile)?.takeIf { it.optString("place") == place && it.optLong("day") == day }?.optJSONArray("songs")
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { PreviewSong.of(a.optJSONObject(it)) }
    }

    fun keep(place: String, day: Long, songs: List<PreviewSong>) = synchronized(lock) {
        write(songsFile, JSONObject().put("place", place).put("day", day).put("songs", JSONArray().also { a -> songs.forEach { a.put(it.toJson()) } }))
    }

    private fun load() {
        if (seen != null) return
        val o = read(seenFile)
        seen = LinkedHashMap<String, Long>().also { m -> o?.optJSONObject("seen")?.let { s -> s.keys().forEach { k -> m[k] = s.optLong(k) } } }
        hidden = LinkedHashSet<String>().also { h -> o?.optJSONArray("hidden")?.let { a -> for (i in 0 until a.length()) h += a.optString(i) } }
    }

    private fun saveSeen() {
        val s = JSONObject()
        seen!!.forEach { (k, v) -> s.put(k, v) }
        write(seenFile, JSONObject().put("seen", s).put("hidden", JSONArray(hidden!!.toList())))
    }

    /** [s] stood on the screen on [day]. */
    fun saw(s: PreviewSong, day: Long): Unit = synchronized(lock) {
        load()
        val m = seen!!
        if (m[s.key] != day) {
            m.remove(s.key)
            m[s.key] = day
            m.entries.removeAll { it.value < day - SEEN_DAYS }
            while (m.size > SEEN_MOST) m.remove(m.keys.first())
            saveSeen()
        }
    }

    /** [key] was shown in the last [SEEN_DAYS] days before [day], or on it. */
    fun wasSeen(key: String, day: Long): Boolean = synchronized(lock) { load(); (seen!![key] ?: Long.MIN_VALUE) > day - SEEN_DAYS }

    /** "이 곡 그만 보기": [s] never comes again, from no source. */
    fun hide(s: PreviewSong) = synchronized(lock) { load(); hidden!! += s.key; hidden!! += PreviewSong.nameKey(s.item); saveSeen() }

    fun isHidden(it: BrowseItem): Boolean = synchronized(lock) { load(); it.uri in hidden!! || PreviewSong.nameKey(it) in hidden!! }

    private fun read(f: File): JSONObject? = if (!f.isFile) null else runCatching { JSONObject(f.readText()) }.getOrNull()

    private fun write(f: File, o: JSONObject) {
        runCatching {
            dir.mkdirs()
            val part = File(dir, f.name + ".part")
            part.writeText(o.toString())
            if (!part.renameTo(f)) { f.delete(); part.renameTo(f) }
        }
    }
}
