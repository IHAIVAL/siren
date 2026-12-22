package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicInteger

/**
 * Spotify Web API calls (network: off the main thread). Security (CLAUDE.md): only `https://api.spotify.com/` is ever
 * called with the token ([isAllowedApiUrl]).
 *
 * Rate limits, as the old app learned them (12-02): Retry-After is honoured whole and kept across restarts, so asking
 * early never stretches Spotify's window; QUOTA_EXCEEDED (the developer app's daily quota) waits up to a day. Playback
 * commands (anything but GET under /me/player, and the device list) have their own short wait, so a browsing limit
 * never blocks ⏯ ⏭ or Connect.
 *
 * (0.0.8 b49 feedback 4–5, API diet A1/A6/A10/A11) As the old Spotify.call: at most two browsing requests at once, 260 ms
 * apart, 700 ms for two minutes after a 429; a browsing wait up to [WAIT_INLINE_MS] is waited out, a longer one fails
 * with its length ([ApiError.waitMs]) so pages can say so and ask again when it ends; the day's browsing GETs stop at
 * [BROWSE_BUDGET]; a path Spotify refused (403/404) is not asked again for a week; the self test shows the counts.
 */
class SpotifyApi(
    private val auth: SpotifyAuth,
    private val prefs: SharedPreferences,
    private val http: Http = UrlHttp,
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: (Long) -> Unit = Thread::sleep,
    private val today: () -> String = { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) },
) {
    companion object {
        const val API = "https://api.spotify.com/v1"
        fun isAllowedApiUrl(url: String?) = url != null && url.startsWith("https://api.spotify.com/")

        /** Playback commands and the device list: never held by a browsing wait. */
        fun isPlayCommand(method: String, path: String) =
            path.startsWith("/me/player") && (method != "GET" || path.startsWith("/me/player/devices"))

        /** Browsing: a GET that is not the player's own state, queue or devices (old Spotify.call "browsing"). */
        fun isBrowsing(method: String, path: String) =
            method == "GET" && (!path.startsWith("/me/player") || path.startsWith("/me/player/recently-played"))

        /** Browsing GETs a day (old BROWSE_BUDGET, user 12-02): past it screens use what is kept. */
        const val BROWSE_BUDGET = 1500
        /** A browsing wait up to this is waited out; a longer one fails at once and says how long. */
        const val WAIT_INLINE_MS = 30_000L
        const val PACE_MS = 260L
        const val PACE_SLOW_MS = 700L
        const val SLOW_AFTER_429_MS = 120_000L
        const val REFUSED_MS = 7 * 24 * 3_600_000L

        private val ID = Regex("^[0-9A-Za-z]{16,}$")

        /**
         * (API_MIN_PLAN C13) The group a request's daily quota is counted in, as far as the app can tell: Spotify groups
         * endpoints into quota buckets it does not publish; the first part of the path is the guess ("/albums",
         * "/search", "/me/tracks", "/me/top" …).
         */
        fun bucket(path: String): String {
            val parts = kind(path).split('/').filter { it.isNotEmpty() }
            if (parts.isEmpty()) return "/"
            return if (parts[0] == "me" && parts.size > 1) "/me/" + parts[1] else "/" + parts[0]
        }

        /** The path without its query, every id as "*": what kind of request it is (counts, refused kinds). */
        fun kind(path: String): String {
            val p = (if (path.startsWith("http")) path.removePrefix(API) else path).substringBefore('?')
            return p.split('/').joinToString("/") { if (ID.matches(it)) "*" else it }
        }

        /**
         * What a refusal of [path] is remembered under: null = not at all (the account's own reads, which a missing scope
         * or a not-yet-registered user refuses for a while); a playlist by its own path (someone else's is refused, ours
         * is not); a "contains" check by its kind (an endpoint gone for this app); anything else by its own path.
         */
        fun refusalKey(path: String): String? {
            val p = path.substringBefore('?')
            val k = kind(path)
            return when {
                k.endsWith("/contains") -> k
                p == "/me" || p.startsWith("/me/") -> null
                else -> p
            }
        }
    }

    private val slots = Semaphore(2, true)
    private val paceLock = Any()
    private var nextPace = 0L
    @Volatile private var slowUntil = 0L

    /** What the self test shows (A10): requests by kind, 429s, the last wait and its reason. */
    val byKind = ConcurrentHashMap<String, AtomicInteger>()
    val count429 = AtomicInteger()
    val budgetRefused = AtomicInteger()
    val refusedSkipped = AtomicInteger()
    @Volatile var lastWaitMs = 0L
        private set

    private val dayLock = Any()
    fun apiToday(): Int = synchronized(dayLock) { if (prefs.getString("api_day", "") == today()) prefs.getInt("api_day_all", 0) else 0 }
    fun browseToday(): Int = synchronized(dayLock) { if (prefs.getString("api_day", "") == today()) prefs.getInt("api_day_browse", 0) else 0 }
    private fun countToday(browse: Boolean, what: String) = synchronized(dayLock) {
        val d = today()
        val same = prefs.getString("api_day", "") == d
        val all = if (same) prefs.getInt("api_day_all", 0) else 0
        val br = if (same) prefs.getInt("api_day_browse", 0) else 0
        // (API_MIN_PLAN C14: the day's requests by kind, kept across restarts, so a self-test report measures a whole day)
        val kinds = if (same) runCatching { JSONObject(prefs.getString("api_day_kinds", "{}")!!) }.getOrDefault(JSONObject()) else JSONObject()
        kinds.put(what, kinds.optInt(what) + 1)
        val e = prefs.edit().putString("api_day", d).putInt("api_day_all", all + 1).putInt("api_day_browse", br + if (browse) 1 else 0)
            .putString("api_day_kinds", kinds.toString())
        if (!same) e.remove("api_day_quota")
        e.apply()
    }

    /** C14: the day's requests by kind ("GET /me/tracks" → n), most first. */
    fun kindsToday(): List<Pair<String, Int>> = synchronized(dayLock) {
        if (prefs.getString("api_day", "") != today()) return emptyList()
        val o = runCatching { JSONObject(prefs.getString("api_day_kinds", "{}")!!) }.getOrDefault(JSONObject())
        o.keys().asSequence().map { it to o.optInt(it) }.sortedByDescending { it.second }.toList()
    }

    /** C14: the kinds Spotify answered QUOTA_EXCEEDED for today. */
    fun quotaKindsToday(): List<String> = synchronized(dayLock) {
        if (prefs.getString("api_day", "") != today()) return emptyList()
        prefs.getString("api_day_quota", "").orEmpty().split('\n').filter { it.isNotEmpty() }
    }

    private fun noteQuota(what: String) = synchronized(dayLock) {
        val had = quotaKindsToday()
        if (what !in had) prefs.edit().putString("api_day_quota", (had + what).joinToString("\n")).apply()
    }

    /** Refused paths and kinds: key → until (kept across restarts). Kinds are learned from two different refused ids. */
    private val refused: MutableMap<String, Long> by lazy {
        val m = ConcurrentHashMap<String, Long>()
        runCatching { val o = JSONObject(prefs.getString("api_refused", "{}")!!); o.keys().forEach { k -> m[k] = o.getLong(k) } }
        m
    }

    private fun refusedNow(path: String): Boolean {
        val t = now()
        val p = path.substringBefore('?')
        return listOfNotNull(refusalKey(path), "kind:" + kind(path), p).any { k -> (refused[k] ?: 0L) > t }
    }

    private fun remember(path: String) {
        val key = refusalKey(path) ?: return
        val t = now()
        refused[key] = t + REFUSED_MS
        val k = kind(path)
        // a kind with no id in it, or two different ids of one kind refused (outside playlists, and never a kind that is
        // just an id, like /albums/*: two removed albums must not close every album): the kind itself
        if (!k.startsWith("/playlists/") && !k.endsWith("/*") && (k == path.substringBefore('?') ||
                refused.keys.count { it != key && !it.startsWith("kind:") && (refused[it] ?: 0L) > t && kind(it) == k } >= 1))
            refused["kind:$k"] = t + REFUSED_MS
        refused.entries.removeIf { it.value <= t }
        prefs.edit().putString("api_refused", JSONObject(refused as Map<*, *>).toString()).apply()
    }

    /** Waits so that browsing requests go out at least [PACE_MS] apart (old paceRequest). */
    private fun pace() {
        val wait: Long
        synchronized(paceLock) {
            val t = now()
            val gap = if (t < slowUntil) PACE_SLOW_MS else PACE_MS
            if (nextPace > t) {
                wait = nextPace - t
                nextPace = minOf(nextPace + gap, t + 8000)
            } else {
                wait = 0
                nextPace = t + gap
            }
        }
        if (wait > 0) sleep(minOf(wait, 6000))
    }

    @Volatile private var browseUntil = prefs.getLong("rate_cooldown_until", 0)
    @Volatile private var playUntil = 0L
    @Volatile var lastRateReason = ""
        private set

    /** How long browsing still waits (ms): every kind (a wait for one kind only shows on the pages that need it, C13). */
    fun browseWaitMs(): Long = (browseUntil - now()).coerceAtLeast(0)

    /** Spotify said "too many requests" of any kind and that wait is not over: nothing nobody is waiting for is asked. */
    fun backedOff(): Boolean = now().let { t -> t < browseUntil || t < playUntil || t < slowUntil || kindUntil.values.any { t < it } }

    /**
     * C13: QUOTA_EXCEEDED kept per [bucket] (before, one stopped every browsing request up to a day): bucket → until. A
     * second bucket out of quota while the first still waits means the quota is one for all after all: everything waits.
     */
    private val kindUntil: MutableMap<String, Long> by lazy {
        val m = ConcurrentHashMap<String, Long>()
        runCatching { val o = JSONObject(prefs.getString("rate_kind_until", "{}")!!); o.keys().forEach { k -> m[k] = o.getLong(k) } }
        m
    }

    private fun quotaFor(path: String, until: Long) {
        val t = now()
        kindUntil.entries.removeIf { it.value <= t }
        val b = bucket(path)
        if (kindUntil.keys.any { it != b }) {
            browseUntil = maxOf(browseUntil, until, kindUntil.values.maxOrNull() ?: 0L)
            prefs.edit().putLong("rate_cooldown_until", browseUntil).apply()
        }
        kindUntil[b] = maxOf(kindUntil[b] ?: 0L, until)
        prefs.edit().putString("rate_kind_until", JSONObject(kindUntil as Map<*, *>).toString()).apply()
    }

    /** When [path]'s browsing may go again (the wait for all, or for its own kind). */
    private fun browseUntilFor(path: String): Long = maxOf(browseUntil, kindUntil[bucket(path)] ?: 0L)

    /** Browsing [path] would go out now: no wait Spotify asked for, not refused lately, the day's budget not used up. */
    fun freeFor(path: String): Boolean = browseUntilFor(path) <= now() && !refusedNow(path) && browseToday() < BROWSE_BUDGET

    /** Sends one request. Empty answers (204) give an empty object; a top-level array comes back under "items". */
    fun call(method: String, path: String, json: String? = null): JSONObject {
        val play = isPlayCommand(method, path)
        val url = if (path.startsWith("http")) path else API + path
        if (!isAllowedApiUrl(url)) throw ApiError(403, "disallowed api host", "security")
        val browsing = isBrowsing(method, path)
        if (browsing && refusedNow(path)) { refusedSkipped.incrementAndGet(); throw ApiError(403, "refused before", "refused") }
        if (browsing && browseToday() >= BROWSE_BUDGET) { budgetRefused.incrementAndGet(); throw ApiError(429, "daily browsing budget", "budget") }
        for (attempt in 0 until 2) {
            val wait = (if (play) playUntil else browseUntilFor(path)) - now()
            if (wait > 0) {
                if (wait > (if (play) 2500 else WAIT_INLINE_MS)) throw ApiError(429, lastRateReason.ifEmpty { "rate limited" }, "rate", wait)
                sleep(wait)
            }
            if (!play) slots.acquire()
            try {
                if (!play) pace()
                return send(method, path, url, json, play, browsing, attempt == 0) ?: continue
            } finally {
                if (!play) slots.release()
            }
        }
        throw ApiError(401, "unauthorized")
    }

    /** One try; null = ask again (a refreshed sign-in, or a short wait Spotify gave). */
    private fun send(method: String, path: String, url: String, json: String?, play: Boolean, browsing: Boolean, first: Boolean): JSONObject? {
        run {
            val headers = mutableMapOf("Authorization" to "Bearer ${auth.token()}", "Accept" to "application/json")
            val body = json ?: if (method == "PUT" || method == "POST") "" else null
            if (body != null) headers["Content-Type"] = "application/json"
            val r = http.request(method, url, headers, body)
            byKind.getOrPut(method + " " + kind(path)) { AtomicInteger() }.incrementAndGet()
            countToday(browsing, method + " " + kind(path))
            if (r.code == 401 && first) { auth.expire(); return null }
            if (r.code == 429) {
                count429.incrementAndGet()
                val secs = r.header("Retry-After")?.trim()?.toLongOrNull()?.coerceAtLeast(1) ?: 5
                val reason = runCatching { JSONObject(r.body).optJSONObject("error")?.optString("reason", "") ?: "" }.getOrDefault("")
                val quota = reason.equals("QUOTA_EXCEEDED", ignoreCase = true)
                lastRateReason = if (quota) "QUOTA_EXCEEDED (${secs}s)" else "429 (${secs}s)"
                val t = now()
                lastWaitMs = secs * 1000
                slowUntil = maxOf(slowUntil, t + SLOW_AFTER_429_MS)
                if (play) {
                    playUntil = maxOf(playUntil, t + minOf(secs, 10) * 1000)
                } else if (quota) {
                    // (C13: the day's quota of this kind only; a short 429 is the app's rate, kept for all)
                    lastRateReason = "QUOTA_EXCEEDED ${bucket(path)} (${secs}s)"
                    noteQuota(method + " " + kind(path))
                    quotaFor(path, t + minOf(secs, 86_400) * 1000)
                } else {
                    browseUntil = maxOf(browseUntil, t + minOf(secs, 300) * 1000)
                    prefs.edit().putLong("rate_cooldown_until", browseUntil).apply()
                }
                // (A6: a short wait is waited out and asked again, as a pause, not a failure)
                if (first && secs * 1000 <= (if (play) 2000 else WAIT_INLINE_MS)) return null
                throw ApiError(429, lastRateReason, reason.ifEmpty { "rate" }, if (play) 0 else secs * 1000)
            }
            if (r.code >= 400) {
                if (browsing && (r.code == 403 || r.code == 404)) remember(path)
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
    }

    /** The self test's lines (A10). */
    fun report(): String {
        val sb = StringBuilder()
        sb.append("today: ").append(apiToday()).append(" requests, ").append(browseToday()).append(" browsing (budget ").append(BROWSE_BUDGET).append(")\n")
        sb.append("this run: 429 × ").append(count429.get()).append(", budget refusals ").append(budgetRefused.get())
            .append(", refused paths skipped ").append(refusedSkipped.get()).append('\n')
        sb.append("last wait: ").append(if (lastWaitMs > 0) "${lastWaitMs / 1000} s (" + lastRateReason + ")" else "none").append('\n')
        val t = now()
        val gone = refused.filterValues { it > t }.keys.sorted()
        if (gone.isNotEmpty()) sb.append("refused (not asked for 7 days): ").append(gone.joinToString(", ")).append('\n')
        val q = quotaKindsToday()
        if (q.isNotEmpty()) sb.append("QUOTA_EXCEEDED today for: ").append(q.joinToString(", ")).append('\n')
        val waits = kindUntil.filterValues { it > t }
        if (waits.isNotEmpty()) sb.append("waiting kinds: ").append(waits.entries.joinToString(", ") { "${it.key} ${(it.value - t) / 60_000} min" }).append('\n')
        sb.append("today by kind:\n")
        kindsToday().take(25).forEach { (k, v) -> sb.append("  ").append(v).append("  ").append(k).append('\n') }
        sb.append("this run by kind:\n")
        byKind.entries.sortedByDescending { it.value.get() }.take(20).forEach { (k, v) -> sb.append("  ").append(v.get()).append("  ").append(k).append('\n') }
        return sb.toString().trimEnd()
    }
}
