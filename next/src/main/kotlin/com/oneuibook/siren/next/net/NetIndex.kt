package com.oneuibook.siren.next.net

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One music file of a server as the scan found it (plan 5.1). [key] is the song's lasting id on that server (16 hex
 * digits; it stays when the file is moved, [NetScanner]); [path] where it is now. The tag fields are "" / 0 until the
 * tags were read ([tagged]); the shown values fall back to what the file and folder names say ([NetSongs]).
 * [added]: when the scan first saw it (s since 1970, as MediaStore's DATE_ADDED).
 */
data class NetFile(
    val key: String,
    val path: String,
    val size: Long,
    val modified: Long,
    val added: Long,
    val tagged: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val track: Int = 0,
    val disc: Int = 0,
    val durationMs: Long = 0,
    /** The path of the words beside it ("01 - Song.lrc" for "01 - Song.flac"), "" none. */
    val lrc: String = "",
    /** How many times the phone's reader failed on it so far ([NetScanner.READ_MAX]). */
    val failed: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().put("k", key).put("p", path).put("s", size).put("m", modified).put("a", added)
        .put("tg", tagged).put("t", title).put("ar", artist).put("al", album).put("aa", albumArtist).put("tr", track)
        .put("dc", disc).put("d", durationMs)
        .also { if (lrc.isNotEmpty()) it.put("l", lrc); if (failed > 0) it.put("x", failed) }

    fun withTags(t: NetTags?): NetFile = if (t == null) copy(tagged = true, failed = 0) else copy(tagged = true, failed = 0, title = t.title.trim(),
        artist = t.artist.trim(), album = t.album.trim(), albumArtist = t.albumArtist.trim(), track = t.track, disc = t.disc,
        durationMs = t.durationMs)

    companion object {
        fun of(o: JSONObject): NetFile? {
            val k = o.optString("k", ""); val p = o.optString("p", "")
            if (k.isEmpty() || p.isEmpty()) return null
            return NetFile(k, p, o.optLong("s"), o.optLong("m"), o.optLong("a"), o.optBoolean("tg"), o.optString("t", ""),
                o.optString("ar", ""), o.optString("al", ""), o.optString("aa", ""), o.optInt("tr"), o.optInt("dc"), o.optLong("d"), o.optString("l", ""), o.optInt("x"))
        }
    }
}

/** A file's tags as read from its first bytes (plan 5.1 step 2). Blank / 0: not in the tags. */
data class NetTags(
    val title: String = "", val artist: String = "", val album: String = "", val albumArtist: String = "",
    val track: Int = 0, val disc: Int = 0, val durationMs: Long = 0,
)

/**
 * What one scan of a server found (plan 5.1): its music files, and each folder's cover picture (folder path → the
 * picture's path). [scanned]: when the listing ended (ms), 0 never.
 */
data class NetIndex(val files: List<NetFile> = emptyList(), val covers: Map<String, String> = emptyMap(), val scanned: Long = 0) {
    /** [files] by their keys. */
    val byKey: Map<String, NetFile> by lazy { files.associateBy { it.key } }

    fun toJson(): JSONObject {
        val c = JSONObject()
        for ((k, v) in covers) c.put(k, v)
        return JSONObject().put("v", 1).put("scanned", scanned).put("covers", c).put("files", JSONArray(files.map { it.toJson() }))
    }

    companion object {
        fun of(o: JSONObject): NetIndex {
            val fa = o.optJSONArray("files") ?: JSONArray()
            val files = (0 until fa.length()).mapNotNull { fa.optJSONObject(it)?.let(NetFile::of) }
            val co = o.optJSONObject("covers")
            val covers = HashMap<String, String>()
            if (co != null) for (k in co.keys()) covers[k] = co.optString(k, "")
            return NetIndex(files, covers, o.optLong("scanned"))
        }

        /** The index kept in [f]; empty when there is none or it cannot be read. */
        fun load(f: File): NetIndex = runCatching { if (f.exists()) of(JSONObject(f.readText())) else NetIndex() }.getOrDefault(NetIndex())

        /** Writes [i] to [f] whole or not at all (a temporary file renamed over it). */
        fun save(f: File, i: NetIndex) {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(i.toJson().toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }
}
