package com.oneuibook.prism

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * L1-B5: lyrics the user picked for a song, and "no lyrics for this song". Kept in the app's own files folder
 * (`files/lyrics_pin/`), not in the cache, so clearing the lyrics cache keeps them. A file has the disk cache format
 * (`Lyrics.toJson`) plus a `pin` object: provider, id, title, artist, length and when it was picked.
 */
object LyricsPin {
    const val NONE = "none"
    private const val DIR = "lyrics_pin"

    /** What was picked: [none] (no lyrics shown) or a [result] with the candidate it came from. */
    class Entry(
        val provider: String,
        val id: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val pickedAt: Long,
        /** Fresh copy on every read; null for "no lyrics". */
        val result: Lyrics.Result?,
    ) {
        val none: Boolean get() = provider == NONE || result == null
    }

    /**
     * The key a song's picked lyrics are kept under: its id, or for a file on the phone (user 2026-12-01: "로컬파일들도 이
     * 방식 하자") its artist, title and length in seconds, because the media library's id changes when it is scanned again.
     */
    @JvmStatic
    fun keyOf(t: Player.Track?): String? {
        val id = t?.id ?: return null
        if (!id.startsWith("local:")) return id
        val a = (t.artist ?: "").trim().lowercase()
        val n = (t.name ?: "").trim().lowercase()
        if (n.isEmpty()) return id
        return "localfile:" + a + "\u0001" + n + "\u0001" + (t.duration / 1000)
    }

    private fun dir(c: Context?): File? {
        val ctx = c ?: Img.appContext ?: return null
        return File(ctx.filesDir, DIR)
    }

    private fun file(c: Context?, trackId: String): File? = dir(c)?.let { File(it, Lyrics.fileName(trackId)) }

    @JvmStatic
    fun read(c: Context?, trackId: String?): Entry? {
        if (trackId == null) return null
        return try {
            val f = file(c, trackId) ?: return null
            if (!f.isFile) return null
            val o = JSONObject(String(f.readBytes(), Charsets.UTF_8))
            if (trackId != o.optString("id")) return null
            val p = o.optJSONObject("pin") ?: return null
            val provider = p.optString("provider", "")
            val r = if (provider == NONE) null else Lyrics.fromJson(o)?.takeIf { it.lines.isNotEmpty() }
            if (provider != NONE && r == null) return null
            Entry(provider, p.optString("id", ""), p.optString("title", ""), p.optString("artist", ""),
                p.optLong("durationMs", 0), p.optLong("at", 0), r)
        } catch (e: Exception) {
            null
        }
    }

    /** Saves [r] (lyrics loaded from [cand]) as this song's picked lyrics. */
    @JvmStatic
    fun write(c: Context?, trackId: String, cand: LyricsCandidate, r: Lyrics.Result): Boolean =
        save(c, trackId, cand.provider, cand.id, cand.title, cand.artist, cand.durationMs, r)

    /** "No lyrics for this song". */
    @JvmStatic
    fun writeNone(c: Context?, trackId: String): Boolean = save(c, trackId, NONE, "", "", "", 0, null)

    private fun save(c: Context?, trackId: String, provider: String, id: String, title: String, artist: String,
                     durationMs: Long, r: Lyrics.Result?): Boolean {
        return try {
            val d = dir(c) ?: return false
            d.mkdirs()
            val o = if (r != null) Lyrics.toJson(trackId, r) else
                JSONObject().put("id", trackId).put("synced", false).put("src", "").put("lines", org.json.JSONArray())
            o.remove("pn")   // "picked" is the file itself; the lookup marks the result
            o.put("pin", JSONObject().put("provider", provider).put("id", id).put("title", title).put("artist", artist)
                .put("durationMs", durationMs).put("at", System.currentTimeMillis()))
            File(d, Lyrics.fileName(trackId)).writeBytes(o.toString().toByteArray(Charsets.UTF_8))
            true
        } catch (e: Exception) {
            false
        }
    }

    @JvmStatic
    fun remove(c: Context?, trackId: String?): Boolean {
        if (trackId == null) return false
        val f = file(c, trackId) ?: return false
        return f.delete()
    }

    @JvmStatic
    fun has(c: Context?, trackId: String?): Boolean {
        if (trackId == null) return false
        return file(c, trackId)?.isFile == true
    }

    @JvmStatic
    fun count(c: Context?): Int = dir(c)?.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.size ?: 0

    /** Removes every picked lyrics file; returns how many. */
    @JvmStatic
    fun clearAll(c: Context?): Int {
        val fs = dir(c)?.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return 0
        var n = 0
        for (f in fs) if (f.delete()) n++
        return n
    }
}
