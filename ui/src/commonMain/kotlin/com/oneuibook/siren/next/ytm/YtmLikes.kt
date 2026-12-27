package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import org.json.JSONObject

/**
 * A YouTube Music song's like (user 12-12 "YTM 곡 ♡"): the app's like of a `ytm:` song is always kept in the app (the
 * shared "좋아요" list, any source); with a YouTube Music account signed in it is given to YouTube Music too, as its
 * own like (InnerTube `like/like`, `like/removelike`, through the app's one client [Ytm.catalog]). Signed out: the
 * app's like only, nothing is sent or kept.
 *
 * A like that could not be sent (no network, a refusal) waits in [prefs] and goes with the next one, or at [flush];
 * a later take-back of the same song replaces it. [io] runs the requests off the main thread.
 */
class YtmLikes(
    private val catalog: () -> YtmCatalog,
    private val prefs: SharedPreferences,
    private val io: (() -> Unit) -> Unit,
    /** Signed in to YouTube Music now. */
    private val signedIn: () -> Boolean,
) {
    companion object {
        const val PREF = "ytm_likes_pending"
    }

    private val lock = Any()

    /** The app's like of [videoId] was given ([on]) or taken back. */
    fun liked(videoId: String, on: Boolean) {
        if (!YtmStream.isVideoId(videoId) || !signedIn()) return
        synchronized(lock) { write(read().also { it.remove(videoId); it[videoId] = on }) }
        // (at once, not only when it is sent: the account's list of likes may be opened next)
        YtmAges.changed()
        flush()
    }

    /** Sends what waits, when signed in. */
    fun flush() {
        if (!signedIn() || synchronized(lock) { read().isEmpty() }) return
        io {
            val todo = synchronized(lock) { read() }
            for ((id, on) in todo) {
                if (!send(id, on)) break
                synchronized(lock) {
                    val now = read()
                    // (taken back or given again meanwhile: the newer one stays to be sent)
                    if (now[id] == on) { now.remove(id); write(now) }
                }
            }
        }
    }

    /** What waits, video id → like (true) or take-back (false). */
    fun pending(): Map<String, Boolean> = synchronized(lock) { read() }

    private fun send(videoId: String, on: Boolean): Boolean = try {
        catalog().like(videoId, on)
        true
    } catch (e: YtmError) {
        // (signed out meanwhile: what waits is dropped, the app's like stays)
        if (e.code == 401) synchronized(lock) { write(emptyMap()) }
        false
    } catch (e: Exception) {
        false
    }

    private fun read(): LinkedHashMap<String, Boolean> {
        val m = LinkedHashMap<String, Boolean>()
        val o = runCatching { JSONObject(prefs.getString(PREF, "{}") ?: "{}") }.getOrNull() ?: return m
        for (k in o.keys()) m[k] = o.optBoolean(k)
        return m
    }

    private fun write(m: Map<String, Boolean>) {
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v)
        prefs.edit().putString(PREF, o.toString()).apply()
    }
}
