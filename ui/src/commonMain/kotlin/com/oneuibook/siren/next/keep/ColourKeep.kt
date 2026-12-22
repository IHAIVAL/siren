package com.oneuibook.siren.next.keep

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * The page wash's colours kept per picture (ARTIST_PAGE_PLAN K3): picture address → the corner colours the wash uses,
 * the last [MAX] used, in `files/keep/colours.json`. An album's, a playlist's or an artist's page lays its wash with
 * them on its first frame, before the picture is read; the picture read changes them quietly if it differs.
 */
class ColourKeep(private val file: File, private val max: Int = MAX) {
    companion object {
        const val MAX = 2000
        @Volatile private var one: ColourKeep? = null

        fun of(c: Context): ColourKeep = one ?: synchronized(this) {
            one ?: ColourKeep(File(File(c.applicationContext.filesDir, "keep"), "colours.json")).also { one = it }
        }

        /** Tests: one of their own (null: the app's again). */
        fun use(k: ColourKeep?) { one = k }

        private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-colour-keep").apply { isDaemon = true } }
    }

    private val map = object : LinkedHashMap<String, IntArray>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, IntArray>?) = size > max
    }
    private var loaded = false
    @Volatile private var queued = false

    @Synchronized private fun load() {
        if (loaded) return
        loaded = true
        runCatching {
            val o = JSONObject(file.readText())
            val a = o.getJSONArray("order")
            val c = o.getJSONObject("cols")
            for (i in 0 until a.length()) {
                val k = a.getString(i)
                val v = c.optJSONArray(k) ?: continue
                map[k] = IntArray(v.length()) { v.getInt(it) }
            }
        }
    }

    /** The colours kept for [url] (null: none). */
    @Synchronized fun get(url: String): IntArray? { load(); return map[url]?.copyOf() }

    /** Keeps [cols] for [url], written away shortly after (once for many). */
    @Synchronized fun put(url: String, cols: IntArray) {
        load()
        val had = map[url]
        map[url] = cols.copyOf()
        if (had != null && had.contentEquals(cols)) return
        if (queued) return
        queued = true
        writer.execute { Thread.sleep(500); flush() }
    }

    /** Writes now (tests; the delayed write does the same). */
    fun flush() {
        val text = synchronized(this) {
            queued = false
            val order = JSONArray(); val cols = JSONObject()
            for ((k, v) in map) { order.put(k); cols.put(k, JSONArray(v.toList())) }
            JSONObject().put("order", order).put("cols", cols).toString()
        }
        runCatching { file.parentFile?.mkdirs(); val t = File(file.path + ".tmp"); t.writeText(text); t.renameTo(file) }
    }

    @Synchronized fun size(): Int { load(); return map.size }
}
