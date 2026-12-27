package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.NetFailure
import com.oneuibook.siren.next.core.ffi.Setting
import com.oneuibook.siren.next.core.ffi.SpotifyFailure
import com.oneuibook.siren.next.core.ffi.SpotifyPhone
import com.oneuibook.siren.next.core.ffi.SpotifyRequests
import com.oneuibook.siren.next.core.ffi.spotifyIsAllowedUrl
import com.oneuibook.siren.next.core.ffi.spotifyIsBrowsing
import com.oneuibook.siren.next.core.ffi.spotifyIsPlayCommand
import com.oneuibook.siren.next.core.ffi.spotifyRefusalKey
import com.oneuibook.siren.next.core.ffi.spotifyRequestBucket
import com.oneuibook.siren.next.core.ffi.spotifyRequestKind
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.keep
import org.json.JSONException
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
 *
 * The rules and the requests are the core's (core/siren-sources, spotify/api); the account and the settings are here.
 */
class SpotifyApi(
    private val auth: SpotifyAuth,
    private val prefs: SharedPreferences,
    http: Http = UrlHttp,
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: (Long) -> Unit = Thread::sleep,
    private val today: () -> String = { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) },
) {
    companion object {
        const val API = "https://api.spotify.com/v1"
        fun isAllowedApiUrl(url: String?) = url != null && spotifyIsAllowedUrl(url.wire())

        /** Playback commands and the device list: never held by a browsing wait. */
        fun isPlayCommand(method: String, path: String) = spotifyIsPlayCommand(method.wire(), path.wire())

        /** Browsing: a GET that is not the player's own state, queue or devices (old Spotify.call "browsing"). */
        fun isBrowsing(method: String, path: String) = spotifyIsBrowsing(method.wire(), path.wire())

        /** Browsing GETs a day (old BROWSE_BUDGET, user 12-02): past it screens use what is kept. */
        const val BROWSE_BUDGET = 1500
        const val REFUSED_MS = 7 * 24 * 3_600_000L

        /** (API_MIN_PLAN C13) The group a request's daily quota is counted in, as far as the app can tell ("/me/tracks"). */
        fun bucket(path: String): String = spotifyRequestBucket(path.wire())

        /** The path without its query, every id as "*": what kind of request it is (counts, refused kinds). */
        fun kind(path: String): String = spotifyRequestKind(path.wire())

        /** What a refusal of [path] is remembered under: null = not at all. */
        fun refusalKey(path: String): String? = spotifyRefusalKey(path.wire())
    }

    internal val core = SpotifyRequests(http.net(), object : SpotifyPhone {
        override fun token(): String = try { auth.token().wire() } catch (e: Exception) { throw e.wire() }
        override fun expire() = auth.expire()
        override fun language(): String = SongNames.language().wire()
        override fun text(name: String): String? = prefs.getString(name, null)?.wire()
        override fun number(name: String): Int = prefs.getInt(name, 0)
        override fun long(name: String): Long = prefs.getLong(name, 0)
        override fun keep(settings: List<Setting>) = prefs.keep(settings)
        override fun now(): Long = this@SpotifyApi.now()
        override fun sleep(ms: Long) = this@SpotifyApi.sleep(ms)
        override fun today(): String = this@SpotifyApi.today()
    })

    /** How often Spotify asked to wait (429) since the app started. */
    val count429: Int get() = core.timesAskedToWait()
    val lastRateReason: String get() = core.lastReason()

    fun apiToday(): Int = core.apiToday()
    fun browseToday(): Int = core.browseToday()

    /** C14: the day's requests by kind ("GET /me/tracks" → n), most first. */
    fun kindsToday(): List<Pair<String, Int>> = core.kindsToday().map { it.kind to it.count }

    /** C14: the kinds Spotify answered QUOTA_EXCEEDED for today. */
    fun quotaKindsToday(): List<String> = core.quotaKindsToday()

    /** How long browsing still waits (ms): every kind (a wait for one kind only shows on the pages that need it, C13). */
    fun browseWaitMs(): Long = core.browseWaitMs()

    /** Spotify said "too many requests" of any kind and that wait is not over: nothing nobody is waiting for is asked. */
    fun backedOff(): Boolean = core.backedOff()

    /** Browsing [path] would go out now: no wait Spotify asked for, not refused lately, the day's budget not used up. */
    fun freeFor(path: String): Boolean = core.freeFor(path.wire())

    /** Sends one request. Empty answers (204) give an empty object; a top-level array comes back under "items". */
    fun call(method: String, path: String, json: String? = null): JSONObject =
        JSONObject(asked { core.call(method.wire(), path.wire(), json?.wire()) })

    /** The self test's lines (A10). */
    fun report(): String = core.report()
}

/** [ask]'s answer, its failure as the app knows it. */
internal fun <T> asked(ask: () -> T): T = try { ask() } catch (e: SpotifyFailure) {
    throw when (e) {
        is SpotifyFailure.Api -> ApiError(e.code, e.why, e.reason, e.waitMs)
        is SpotifyFailure.Net -> CoreNet.failed(e.why)
        is SpotifyFailure.NotJson -> JSONException("the answer is no JSON")
        is SpotifyFailure.NotSaved -> SpotifyBrowse.NotSaved(e.path)
    }
}

private fun Exception.wire(): SpotifyFailure = when (this) {
    is ApiError -> SpotifyFailure.Api(code, message.wire(), reason.wire(), waitMs)
    is SocketTimeoutException -> SpotifyFailure.Net(NetFailure.Timeout())
    is JSONException -> SpotifyFailure.NotJson()
    else -> SpotifyFailure.Net(NetFailure.Failed(message.wire()))
}
