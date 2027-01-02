package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import org.json.JSONObject

/**
 * How Siren looks ([LookKeys]) as the user's other devices are told of it and set it (Siren 링크, core/siren-link share/looks.rs):
 * of each setting, what was set last on any of them holds. Only while the user wants that ([on]; off at first, as who made
 * two devices look different would find one of them changed); when each was set is kept all the same, so that what was last
 * holds from the day it is switched on. [came]: this one came from another device, and is set.
 */
class LookShare(private val prefs: SharedPreferences, private val now: () -> Long = System::currentTimeMillis, private val came: (String) -> Unit) {
    /** Of these the others are to hear; `ask`: and to tell theirs. The link's, once it is there. */
    @Volatile var told: (keys: List<String>, ask: Boolean) -> Unit = { _, _ -> }

    private val times = HashMap<String, Long>()
    /** What each was when last looked at: what differs from it was set here since. */
    private val seen = HashMap<String, String?>()

    init {
        // (an older setting's new name is no change of the user's)
        Ground.fromOld(prefs)
        runCatching { JSONObject(prefs.getString(TIMES, null) ?: "{}") }.getOrNull()?.let { o -> for (k in o.keys()) if (k in LookKeys.ALL) times[k] = o.optLong(k) }
        for (k in LookKeys.ALL.keys) seen[k] = LookKeys.of(prefs, k)
    }

    // (held here: Android's settings keep no hold of who listens)
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, k -> set(k ?: return@OnSharedPreferenceChangeListener) }
        .also(prefs::registerOnSharedPreferenceChangeListener)

    val on: Boolean get() = prefs.getBoolean(PREF, false)

    fun setOn(v: Boolean) {
        if (v == on) return
        // (what was set before anyone wrote down when: later than nothing and before all that is known, and of two devices
        // the one switched on first gives its own to the other)
        if (v) synchronized(times) {
            for ((k, value) in seen) if (value != null && k !in times) times[k] = FIRST - now() / 1000
            keep()
        }
        prefs.edit().putBoolean(PREF, v).apply()
        if (v) told(keys(), true)
    }

    private fun set(key: String) {
        if (key !in LookKeys.ALL) return
        val value = LookKeys.of(prefs, key)
        synchronized(times) {
            if (seen[key] == value) return
            seen[key] = value
            // (after what was set last, also when that was on a device whose clock runs ahead)
            times[key] = maxOf(now(), (times[key] ?: 0L) + 1)
            keep()
        }
        if (on) told(listOf(key), false)
    }

    private fun keep() = prefs.edit().putString(TIMES, JSONObject(times as Map<*, *>).toString()).apply()

    /** Those that were ever set, while they are to be the same. */
    fun keys(): List<String> = if (!on) emptyList() else synchronized(times) { times.keys.sorted() }

    /** When [key] was set, and to what (null: to what it was at first). */
    fun of(key: String): Pair<Long, String?>? = if (!on) null else synchronized(times) { times[key]?.let { it to seen[key] } }

    /** [value] of another device's, set there [at]. */
    fun put(key: String, value: String?, at: Long): Boolean {
        if (!on) return false
        val e = prefs.edit()
        if (!LookKeys.set(e, key, value)) return false
        val new = synchronized(times) {
            times[key] = at
            keep()
            // (before it is written, so that it is not taken for the user's)
            (seen[key] != value).also { seen[key] = value }
        }
        if (new) { e.apply(); came(key) }
        return true
    }

    companion object {
        /** 설정 > 내 Siren 기기: "화면 꾸미기도 맞추기". */
        const val PREF = "link_looks"
        const val TIMES = "look_times"
        /** Later than 0 and before every time of day there is, less the seconds since 1970. */
        private const val FIRST = 100_000_000_000L
    }
}
