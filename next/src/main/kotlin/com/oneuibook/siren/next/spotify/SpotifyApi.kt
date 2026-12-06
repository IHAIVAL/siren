package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Spotify Web API calls (network: off the main thread). Security (CLAUDE.md): only `https://api.spotify.com/` is ever
 * called with the token ([isAllowedApiUrl]).
 *
 * Rate limits, as the old app learned them (12-02): Retry-After is honoured whole and kept across restarts, so asking
 * early never stretches Spotify's window; QUOTA_EXCEEDED (the developer app's daily quota) waits up to a day. Playback
 * commands (anything but GET under /me/player, and the device list) have their own short wait, so a browsing limit
 * never blocks ⏯ ⏭ or Connect.
 */
class SpotifyApi(
    private val auth: SpotifyAuth,
    private val prefs: SharedPreferences,
    private val http: Http = UrlHttp,
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: (Long) -> Unit = Thread::sleep,
) {
    companion object {
        const val API = "https://api.spotify.com/v1"
        fun isAllowedApiUrl(url: String?) = url != null && url.startsWith("https://api.spotify.com/")

        /** Playback commands and the device list: never held by a browsing wait. */
        fun isPlayCommand(method: String, path: String) =
            path.startsWith("/me/player") && (method != "GET" || path.startsWith("/me/player/devices"))
    }

    @Volatile private var browseUntil = prefs.getLong("rate_cooldown_until", 0)
    @Volatile private var playUntil = 0L
    @Volatile var lastRateReason = ""
        private set

    /** How long browsing still waits (ms). */
    fun browseWaitMs(): Long = (browseUntil - now()).coerceAtLeast(0)

    /** Sends one request. Empty answers (204) give an empty object; a top-level array comes back under "items". */
    fun call(method: String, path: String, json: String? = null): JSONObject {
        val play = isPlayCommand(method, path)
        val url = if (path.startsWith("http")) path else API + path
        if (!isAllowedApiUrl(url)) throw ApiError(403, "disallowed api host", "security")
        for (attempt in 0 until 2) {
            val wait = (if (play) playUntil else browseUntil) - now()
            if (wait > 0) {
                if (wait > 2500) throw ApiError(429, lastRateReason.ifEmpty { "rate limited" }, "rate")
                sleep(wait)
            }
            val headers = mutableMapOf("Authorization" to "Bearer ${auth.token()}", "Accept" to "application/json")
            val body = json ?: if (method == "PUT" || method == "POST") "" else null
            if (body != null) headers["Content-Type"] = "application/json"
            val r = http.request(method, url, headers, body)
            if (r.code == 401 && attempt == 0) { auth.expire(); continue }
            if (r.code == 429) {
                val secs = r.header("Retry-After")?.trim()?.toLongOrNull()?.coerceAtLeast(1) ?: 5
                val reason = runCatching { JSONObject(r.body).optJSONObject("error")?.optString("reason", "") ?: "" }.getOrDefault("")
                val quota = reason.equals("QUOTA_EXCEEDED", ignoreCase = true)
                lastRateReason = if (quota) "QUOTA_EXCEEDED (${secs}s)" else "429 (${secs}s)"
                val t = now()
                if (play) {
                    playUntil = maxOf(playUntil, t + minOf(secs, 10) * 1000)
                } else {
                    browseUntil = maxOf(browseUntil, t + minOf(secs, if (quota) 86_400 else 300) * 1000)
                    prefs.edit().putLong("rate_cooldown_until", browseUntil).apply()
                }
                if (secs <= 2 && attempt == 0) continue
                throw ApiError(429, lastRateReason, reason.ifEmpty { "rate" })
            }
            if (r.code >= 400) {
                val e = runCatching { JSONObject(r.body).optJSONObject("error") }.getOrNull()
                throw ApiError(r.code, e?.optString("message")?.ifEmpty { null } ?: "HTTP ${r.code}", e?.optString("reason", "") ?: "")
            }
            val text = r.body.trim()
            if (text.isEmpty()) return JSONObject()
            // (b32, user "재생요청 실패 토스트 발생" with the song playing: Spotify answered a player command 2xx with a
            // body that is no JSON, and reading it failed the command; a command Spotify took is taken, whatever it says)
            if (method != "GET" && path.startsWith("/me/player"))
                return runCatching { if (text.startsWith("{")) JSONObject(text) else JSONObject() }.getOrDefault(JSONObject())
            return if (text.startsWith("[")) JSONObject().put("items", JSONArray(text)) else JSONObject(text)
        }
        throw ApiError(401, "unauthorized")
    }
}
