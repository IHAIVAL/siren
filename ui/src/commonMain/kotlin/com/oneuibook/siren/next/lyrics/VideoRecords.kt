package com.oneuibook.siren.next.lyrics

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One lyric video reading (0.0.15 OCR O3; user 12-07 "OCR 좆도 작동 안하네": the reading's log lived in memory only and
 * no step said where it failed). [code] is one of [VideoOcr]'s codes; [steps] what each step answered (the search's
 * hits, the player's answer per client, the picture's download, the watching on YouTube's page, what was read and
 * matched), in order. No address, token, cookie or account goes in: only counts, HTTP codes and YouTube's status words.
 */
class VideoRecord(
    val id: String, val song: String, val at: Long, val byHand: Boolean,
    @Volatile var code: Int = -1,
    /** The last video looked at (its YouTube id), or "". */
    @Volatile var video: String = "",
    @Volatile var searchHits: Int = -1,
    @Volatile var frames: Int = -1,
    @Volatile var korean: Int = -1,
    @Volatile var matched: Int = -1,
    @Volatile var lines: Int = -1,
    /** The reading's last note (why it waits, what it came to). */
    @Volatile var note: String = "",
    val steps: MutableList<String> = java.util.Collections.synchronizedList(ArrayList()),
) {
    fun step(s: String) { if (steps.size < 40) steps.add(s.take(160)) }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("song", song).put("at", at).put("byHand", byHand).put("code", code)
        .put("video", video).put("searchHits", searchHits).put("frames", frames).put("korean", korean).put("matched", matched)
        .put("lines", lines).put("note", note).put("steps", JSONArray(ArrayList(steps)))

    /** One line: "12-07 17:35 · by hand · song · no match · 180 frames, 24 Korean lines, 2 of 40 matched". */
    fun line(): String {
        val sb = StringBuilder(stamp(at)).append(" · ").append(if (byHand) "by hand" else "auto").append(" · ").append(song)
            .append(" · ").append(VideoOcr.codeName(code))
        val counts = listOfNotNull(
            searchHits.takeIf { it >= 0 }?.let { "$it search hits" },
            frames.takeIf { it >= 0 }?.let { "$it frames" },
            korean.takeIf { it >= 0 }?.let { "$it Korean lines" },
            matched.takeIf { it >= 0 }?.let { m -> "$m" + (if (lines > 0) " of $lines" else "") + " matched" })
        if (counts.isNotEmpty()) sb.append(" · ").append(counts.joinToString(", "))
        return sb.toString()
    }

    /** [line] and then each step, for the self test's detail. */
    fun detail(): String = line() + (if (note.isNotEmpty()) "\n  note: $note" else "") + steps.joinToString("") { "\n  $it" }

    companion object {
        fun stamp(t: Long): String = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(t))

        fun from(o: JSONObject): VideoRecord? {
            val id = o.optString("id").ifEmpty { return null }
            val r = VideoRecord(id, o.optString("song"), o.optLong("at"), o.optBoolean("byHand"), o.optInt("code", -1), o.optString("video"),
                o.optInt("searchHits", -1), o.optInt("frames", -1), o.optInt("korean", -1), o.optInt("matched", -1), o.optInt("lines", -1),
                o.optString("note"))
            o.optJSONArray("steps")?.let { a -> for (i in 0 until a.length()) r.steps.add(a.optString(i)) }
            return r
        }
    }
}

/**
 * 0.0.15 OCR O3: the last [keep] readings in [file] (files/lyrics_ocr_log.json, kept when the lyrics cache is cleared),
 * newest first; past [keep] the oldest go. A reading that only waited (Wi-Fi, charging, a song remembered as having no
 * video) takes the place of the same song's earlier wait, so plays while unplugged don't push the readings out.
 */
class VideoRecords(private val file: File, private val keep: Int = KEEP) {
    fun all(): List<VideoRecord> = synchronized(LOCK) {
        if (!file.isFile) return emptyList()
        runCatching {
            val a = JSONArray(file.readText())
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let { o -> VideoRecord.from(o) } }
        }.getOrDefault(emptyList())
    }

    fun add(r: VideoRecord): Unit = synchronized(LOCK) {
        val waits = r.code in VideoOcr.WAITS
        val rest = all().filterNot { waits && it.id == r.id && it.code in VideoOcr.WAITS }
        val out = (listOf(r) + rest).take(keep)
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(JSONArray().also { a -> out.forEach { a.put(it.toJson()) } }.toString())
        }
    }

    /** The song's last reading, or null. */
    fun last(id: String): VideoRecord? = all().firstOrNull { it.id == id }

    companion object {
        const val KEEP = 10
        const val FILE = "lyrics_ocr_log.json"
        private val LOCK = Any()
    }
}
