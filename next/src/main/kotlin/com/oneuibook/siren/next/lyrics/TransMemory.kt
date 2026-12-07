package com.oneuibook.siren.next.lyrics

import org.json.JSONObject
import java.io.File

/**
 * Machine translations already made, kept so they are not asked for again (old LyricsTransMemory, user 2026-12-01: "전부
 * 캐시해서 다음에는 잘되게"). Keyed by engine, target language and the line's text, so a settings change that empties the
 * lyrics cache brings the lines back from here instead of from the engine. Only the "clear lyrics cache" button empties it.
 *
 * In the app's files folder (`files/lyrics_trans_mem.json`, the settings backup takes it along), not the cache, so the
 * system does not drop it. Holds at most [MAX] lines; the oldest go first. Read once, written after each song's
 * translation (the lookup's thread).
 */
object TransMemory {
    const val MAX = 6000
    const val FILE = "lyrics_trans_mem.json"
    private val lock = Any()
    /** Insertion order = age (a hit moves the line to the end). */
    private var map: LinkedHashMap<String, String>? = null
    /** Set by the app (files/[FILE]); null: nothing is kept (tests that don't set it). */
    @Volatile var file: File? = null

    private fun key(engine: String, target: String, text: String) = engine + "\u0001" + target + "\u0001" + text

    private fun loaded(): LinkedHashMap<String, String> {
        map?.let { return it }
        val m = LinkedHashMap<String, String>()
        try {
            val f = file
            if (f != null && f.exists()) {
                val o = JSONObject(f.readText(Charsets.UTF_8))
                val it = o.keys()
                while (it.hasNext()) { val k = it.next(); m[k] = o.optString(k) }
            }
        } catch (_: Exception) { m.clear() }
        map = m
        return m
    }

    /** The translation kept for [text], or null. */
    fun get(engine: String, target: String, text: String): String? = synchronized(lock) {
        val m = loaded()
        val k = key(engine, target, text)
        val v = m.remove(k) ?: return null
        m[k] = v
        v
    }

    /** Keeps [pairs] (text → translation) and writes the file once. */
    fun putAll(engine: String, target: String, pairs: Map<String, String>) {
        if (pairs.isEmpty()) return
        synchronized(lock) {
            val m = loaded()
            for ((t, tr) in pairs) {
                if (tr.isBlank()) continue
                val k = key(engine, target, t)
                m.remove(k)
                m[k] = tr
            }
            while (m.size > MAX) m.remove(m.keys.first())
            save(m)
        }
    }

    fun clear() = synchronized(lock) {
        map = LinkedHashMap()
        try { file?.delete() } catch (_: Exception) {}
    }

    /** Forget what was read, so the next call reads the file again (a settings backup put in, tests). */
    fun reload() = synchronized(lock) { map = null }

    fun size(): Int = synchronized(lock) { loaded().size }

    private fun save(m: Map<String, String>) {
        try {
            val f = file ?: return
            val o = JSONObject()
            for ((k, v) in m) o.put(k, v)
            val tmp = File(f.parentFile, "$FILE.tmp")
            tmp.writeText(o.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        } catch (_: Exception) {}
    }
}
