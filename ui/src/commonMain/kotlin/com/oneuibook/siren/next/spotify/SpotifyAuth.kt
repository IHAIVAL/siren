package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import com.oneuibook.siren.next.SecureVault
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Spotify sign-in: Authorization Code + PKCE with the user's own Client ID (each friend uses their own developer app,
 * user 12-02). Tokens and the PKCE verifier live in [SecureVault]; the state is checked in constant time and both are
 * used once.
 *
 * The redirect stays `sirenmusic://callback`, the one already registered in the users' developer apps: while the old
 * Siren is installed beside Siren Next, Android asks which app opens the sign-in's return (pick Siren Next).
 */
class SpotifyAuth(private val prefs: SharedPreferences, private val http: Http = UrlHttp, private val now: () -> Long = System::currentTimeMillis) {
    companion object {
        const val REDIRECT = "sirenmusic://callback"
        const val SCOPES = "user-read-private user-read-email user-read-playback-state user-modify-playback-state " +
            "user-read-currently-playing user-read-recently-played user-top-read user-library-read user-library-modify " +
            "playlist-read-private playlist-read-collaborative playlist-modify-public playlist-modify-private " +
            "ugc-image-upload user-follow-read user-follow-modify streaming user-read-playback-position"
        private const val TOKEN_URL = "https://accounts.spotify.com/api/token"
        private const val VERIFIER_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

        fun challenge(verifier: String): String = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )

        private fun random(n: Int): String {
            val r = SecureRandom()
            return String(CharArray(n) { VERIFIER_CHARS[r.nextInt(VERIFIER_CHARS.length)] })
        }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        fun constantTimeEquals(a: String?, b: String?): Boolean =
            a != null && b != null && MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    val clientId: String get() = prefs.getString("client_id", "")!!.trim()
    val configured: Boolean get() = clientId.isNotEmpty()
    /** A Client ID was entered on this phone at some time (emptied later or not); false on one never set up. */
    val everConfigured: Boolean get() = prefs.contains("client_id")
    val loggedIn: Boolean get() = SecureVault.has(prefs, "refresh_token")

    fun hasScope(s: String) = " ${prefs.getString("granted_scope", "")} ".contains(" $s ")

    /**
     * A different Client ID: the old sign-in belongs to the old developer app (its refresh token is refused for another),
     * so it is dropped. Returns true when it was signed in.
     */
    fun switchClient(newId: String): Boolean {
        val v = newId.trim()
        if (v == clientId) return false
        val was = loggedIn
        SecureVault.remove(prefs, "access_token")
        SecureVault.remove(prefs, "refresh_token")
        SecureVault.remove(prefs, "pkce_verifier")
        prefs.edit().putString("client_id", v).remove("expires_at").remove("granted_scope").remove("pkce_state").apply()
        return was
    }

    /** The page to open in the browser; remembers a fresh verifier and state for [handleRedirect]. */
    fun authorizeUrl(): String {
        check(configured) { "no Client ID" }
        val verifier = random(64)
        val state = random(16)
        check(SecureVault.put(prefs, "pkce_verifier", verifier)) { "secure storage unavailable" }
        prefs.edit().putString("pkce_state", state).apply()
        return "https://accounts.spotify.com/authorize?response_type=code" +
            "&client_id=" + enc(clientId) +
            "&scope=" + enc(SCOPES) +
            "&redirect_uri=" + enc(REDIRECT) +
            "&state=" + enc(state) +
            "&code_challenge_method=S256" +
            "&code_challenge=" + enc(challenge(verifier))
    }

    fun isRedirect(uri: Uri): Boolean = uri.scheme == "sirenmusic" && uri.host == "callback"

    /** Finishes sign-in from the redirect (network: call off the main thread). Throws [ApiError] on any failure. */
    fun handleRedirect(uri: Uri) {
        val expected = prefs.getString("pkce_state", null)
        val verifier = SecureVault.get(prefs, "pkce_verifier")
        // one use only: a replayed redirect finds nothing
        SecureVault.remove(prefs, "pkce_verifier")
        prefs.edit().remove("pkce_state").apply()
        uri.getQueryParameter("error")?.let { throw ApiError(400, it, "login") }
        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        if (code == null || verifier.isNullOrEmpty() || !constantTimeEquals(state, expected)) throw ApiError(400, "state mismatch", "login")
        store(tokenRequest("grant_type=authorization_code&code=${enc(code)}&redirect_uri=${enc(REDIRECT)}&client_id=${enc(clientId)}&code_verifier=${enc(verifier)}"))
    }

    /** A valid access token, refreshed when it has expired (network). */
    @Synchronized
    fun token(): String {
        val at = SecureVault.get(prefs, "access_token")
        if (at != null && now() < prefs.getLong("expires_at", 0)) return at
        val rt = SecureVault.get(prefs, "refresh_token") ?: throw ApiError(401, "not logged in", "login")
        val t = tokenRequest("grant_type=refresh_token&refresh_token=${enc(rt)}&client_id=${enc(clientId)}")
        store(t)
        return t.getString("access_token")
    }

    /** The next [token] call refreshes (after a 401). */
    fun expire() = prefs.edit().putLong("expires_at", 0).apply()

    fun logout() {
        for (k in listOf("access_token", "refresh_token", "pkce_verifier")) SecureVault.remove(prefs, k)
        prefs.edit().remove("expires_at").remove("granted_scope").remove("pkce_state").apply()
    }

    private fun tokenRequest(form: String): JSONObject {
        val r = http.request("POST", TOKEN_URL, mapOf("Content-Type" to "application/x-www-form-urlencoded"), form)
        if (r.code >= 400) {
            val reason = runCatching { JSONObject(r.body).let { it.optString("error_description", it.optString("error")) } }.getOrDefault("")
            throw ApiError(r.code, "token ${r.code} $reason", reason)
        }
        return JSONObject(r.body)
    }

    private fun store(t: JSONObject) {
        SecureVault.put(prefs, "access_token", t.optString("access_token"))
        if (t.has("refresh_token")) SecureVault.put(prefs, "refresh_token", t.optString("refresh_token"))
        val e = prefs.edit()
        if (t.has("scope")) e.putString("granted_scope", t.optString("scope"))
        e.putLong("expires_at", now() + t.optLong("expires_in", 3600) * 1000L - 60_000L).apply()
    }
}
