package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import com.oneuibook.siren.next.SecureVault
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Spotify sign-in: Authorization Code + PKCE with the user's own Client ID (each friend uses their own developer app,
 * user 12-02). Tokens and the PKCE verifier live in [SecureVault]; the state is checked in constant time and both are
 * used once.
 *
 * A refresh token lasts 180 days from the sign-in, and Spotify may give a new one for it any time, after which the old one is
 * refused (developer.spotify.com, "Refresh Tokens"). Refused as `invalid_grant` the sign-in is over ([lapsed]); any other
 * failure keeps it for another try.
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
        /** The state of a sign-in for another device begins with this and is longer than one of this device's own. */
        private const val FOR_ANOTHER = "give."
        private const val GIVE_STATE = "give_pkce_state"
        private const val GIVE_VERIFIER = "give_pkce_verifier"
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
    val loggedIn: Boolean get() = unsaved != null || SecureVault.has(prefs, "refresh_token")
    /** Signed out, but not by the user: Spotify took the sign-in no more. (Its scopes stay behind; [logout] takes them along.) */
    val lapsed: Boolean get() = !loggedIn && prefs.contains("granted_scope")

    /** Told when Spotify ends the sign-in, on the thread that asked for a token. */
    @Volatile var onLapse: () -> Unit = {}

    /** An access token and when it is to be renewed. In memory only: the vault has it for the app's next start. */
    private class Access(val token: String, val until: Long)
    @Volatile private var access: Access? = null
    /** The refresh token while the vault has not taken it; null: it has. */
    @Volatile private var unsaved: String? = null
    /** Counts sign-ins and sign-outs: the answer to a refresh asked for before one is not for what came after it. */
    private var era = 0
    /** Held where the tokens change, never while the network is asked: signing out is a tap. */
    private val lock = Any()

    fun hasScope(s: String) = " ${prefs.getString("granted_scope", "")} ".contains(" $s ")

    /**
     * A different Client ID: the old sign-in belongs to the old developer app (its refresh token is refused for another),
     * so it is dropped. Returns true when it was signed in.
     */
    fun switchClient(newId: String): Boolean {
        val v = newId.trim()
        if (v == clientId) return false
        synchronized(lock) {
            val was = loggedIn
            logout()
            prefs.edit().putString("client_id", v).apply()
            return was
        }
    }

    /** The page to open in the browser; remembers a fresh verifier and state for [handleRedirect]. */
    fun authorizeUrl(): String {
        check(configured) { "no Client ID" }
        val verifier = random(64)
        val state = random(16)
        check(SecureVault.put(prefs, "pkce_verifier", verifier)) { "secure storage unavailable" }
        prefs.edit().putString("pkce_state", state).apply()
        return page(state, verifier)
    }

    private fun page(state: String, verifier: String) = "https://accounts.spotify.com/authorize?response_type=code" +
        "&client_id=" + enc(clientId) +
        "&scope=" + enc(SCOPES) +
        "&redirect_uri=" + enc(REDIRECT) +
        "&state=" + enc(state) +
        "&code_challenge_method=S256" +
        "&code_challenge=" + enc(challenge(verifier))

    /** The code in [uri] and the verifier it goes with, by the names both were kept under; one use only: a replayed redirect finds nothing. */
    private fun codeOf(uri: Uri, stateKey: String, verifierKey: String): Pair<String, String> {
        val expected = prefs.getString(stateKey, null)
        val verifier = SecureVault.get(prefs, verifierKey)
        SecureVault.remove(prefs, verifierKey)
        prefs.edit().remove(stateKey).apply()
        uri.getQueryParameter("error")?.let { throw ApiError(400, it, "login") }
        val code = uri.getQueryParameter("code")
        if (code == null || verifier.isNullOrEmpty() || !constantTimeEquals(uri.getQueryParameter("state"), expected)) throw ApiError(400, "state mismatch", "login")
        return code to verifier
    }

    private fun exchanged(code: Pair<String, String>): JSONObject {
        val form = "grant_type=authorization_code&code=${enc(code.first)}&redirect_uri=${enc(REDIRECT)}&client_id=${enc(clientId)}&code_verifier=${enc(code.second)}"
        return try { tokenRequest(form) } catch (e: ApiError) { throw e } catch (e: Exception) { throw ApiError(0, e.message ?: e.javaClass.simpleName) }
    }

    fun isRedirect(uri: Uri): Boolean = uri.scheme == "sirenmusic" && uri.host == "callback"

    /** Finishes sign-in from the redirect (network: call off the main thread). Throws [ApiError] on any failure. */
    fun handleRedirect(uri: Uri) {
        val t = exchanged(codeOf(uri, "pkce_state", "pkce_verifier"))
        synchronized(lock) { era++; store(t) }
    }

    // ---------------------------------------------------------------- a sign-in for another of the user's Sirens
    // (docs/ACCOUNT_HANDOVER_PLAN.md: a refresh token dies once it was renewed, so two devices can't share one. The device that gives
    // asks Spotify for one more, and keeps nothing of it)

    /** A sign-in of its own for another device: the developer app it is for, the refresh token, and what it may do. */
    class Grant(val clientId: String, val refresh: String, val scope: String) {
        // (so that it is never written out)
        override fun toString() = "a sign-in"
    }

    /** The page to open for a [Grant]: [grantFrom] takes what comes back. This device's own sign-in goes on as it is. */
    fun grantUrl(): String {
        check(configured) { "no Client ID" }
        val verifier = random(64)
        val state = FOR_ANOTHER + random(16)
        check(SecureVault.put(prefs, GIVE_VERIFIER, verifier)) { "secure storage unavailable" }
        prefs.edit().putString(GIVE_STATE, state).apply()
        return page(state, verifier)
    }

    /** [uri] is what came back to [grantUrl]'s page, not this device's own sign-in. */
    fun isGrant(uri: Uri): Boolean = isRedirect(uri) && uri.getQueryParameter("state").let { it != null && it.length == FOR_ANOTHER.length + 16 && it.startsWith(FOR_ANOTHER) }

    /** The sign-in Spotify gives for [uri] (network). Nothing of it is kept here, and nothing of this device's own changes. */
    fun grantFrom(uri: Uri): Grant {
        val t = exchanged(codeOf(uri, GIVE_STATE, GIVE_VERIFIER))
        val refresh = if (t.isNull("refresh_token")) "" else t.optString("refresh_token")
        if (refresh.isEmpty()) throw ApiError(0, "no refresh token")
        return Grant(clientId, refresh, t.optString("scope", SCOPES))
    }

    /** What [grantUrl] kept goes: nobody waits for its answer. */
    fun dropGrant() {
        SecureVault.remove(prefs, GIVE_VERIFIER)
        prefs.edit().remove(GIVE_STATE).apply()
    }

    /** A [Grant] that Spotify took, or that could not be tried now. */
    class Tried internal constructor(internal val grant: Grant, internal val answer: JSONObject?)

    /** Whether [g] is good (network), before anything here changes for it; null: Spotify refuses it. */
    fun tryGrant(g: Grant): Tried? = try {
        Tried(g, tokenRequest("grant_type=refresh_token&refresh_token=${enc(g.refresh)}&client_id=${enc(g.clientId)}"))
    } catch (e: ApiError) {
        // (busy, or an error of its own: it may still be good)
        if (e.code in 400..499 && e.code != 429) null else Tried(g, null)
    } catch (_: Exception) { Tried(g, null) }

    /** This device is signed in with [t] from now on, whatever it was before. */
    fun take(t: Tried) = synchronized(lock) {
        logout()
        prefs.edit().putString("client_id", t.grant.clientId).putString("granted_scope", t.grant.scope).apply()
        // (trying it may have brought the next one, after which the one that was sent is refused)
        val next = t.answer?.let { if (it.isNull("refresh_token")) "" else it.optString("refresh_token") }.orEmpty()
        if (next.isEmpty()) keep(t.grant.refresh)
        t.answer?.let(::store)
        Unit
    }

    /** A valid access token, refreshed when it has expired (network). [ApiError] 401 "login": signed out, or the sign-in is over. */
    fun token(): String {
        if (unsaved != null) synchronized(lock) { unsaved?.let(::keep) }
        return current() ?: renewed()
    }

    private fun current(): String? = access?.takeIf { now() < it.until }?.token

    /** One refresh at a time; who waited for it takes what it brought. */
    @Synchronized
    private fun renewed(): String {
        while (true) {
            val asked: Int
            val form: String
            synchronized(lock) {
                (current() ?: kept())?.let { return it }
                val refresh = unsaved ?: SecureVault.get(prefs, "refresh_token") ?: throw signedOut()
                asked = era
                form = "grant_type=refresh_token&refresh_token=${enc(refresh)}&client_id=${enc(clientId)}"
            }
            val t = try { tokenRequest(form) } catch (e: ApiError) {
                if (e.code != 400 || e.reason != "invalid_grant") throw e
                null
            }
            val over = synchronized(lock) {
                // (signed in or out meanwhile: what there is now counts)
                if (era != asked) false else if (t != null) return store(t) else { forget(); true }
            }
            if (over) { onLapse(); throw signedOut() }
        }
    }

    private fun signedOut() = ApiError(401, "not logged in", "login")

    /** The access token from before the app's start, while it is good. */
    private fun kept(): String? {
        val until = prefs.getLong("expires_at", 0)
        if (now() >= until) return null
        return SecureVault.get(prefs, "access_token")?.also { access = Access(it, until) }
    }

    /** The next [token] call refreshes (after a 401). */
    fun expire() = synchronized(lock) {
        access = null
        prefs.edit().putLong("expires_at", 0).apply()
    }

    fun logout() = synchronized(lock) {
        forget()
        SecureVault.remove(prefs, "pkce_verifier")
        prefs.edit().remove("granted_scope").remove("pkce_state").apply()
    }

    /** The tokens go. */
    private fun forget() {
        era++
        access = null
        unsaved = null
        SecureVault.remove(prefs, "access_token")
        SecureVault.remove(prefs, "refresh_token")
        prefs.edit().remove("expires_at").apply()
    }

    /** What Spotify answered; refused: an [ApiError] with its message in words and its own code for it as the reason. */
    private fun tokenRequest(form: String): JSONObject {
        val r = http.request("POST", TOKEN_URL, mapOf("Content-Type" to "application/x-www-form-urlencoded"), form)
        if (r.code >= 400) {
            val o = runCatching { JSONObject(r.body) }.getOrDefault(JSONObject())
            val error = o.optString("error")
            throw ApiError(r.code, "token ${r.code} ${o.optString("error_description", error)}", error)
        }
        // (a JSON error carries the text it was found in, here with the tokens)
        return try { JSONObject(r.body).also { it.getString("access_token") } } catch (_: JSONException) { throw JSONException("no tokens in the answer") }
    }

    /** Keeps the tokens in [t]; the access token. */
    private fun store(t: JSONObject): String {
        val token = t.getString("access_token")
        val until = now() + t.optLong("expires_in", 3600) * 1000L - 60_000L
        access = Access(token, until)
        SecureVault.put(prefs, "access_token", token)
        val e = prefs.edit()
        if (t.has("scope")) e.putString("granted_scope", t.optString("scope"))
        e.putLong("expires_at", until).apply()
        t.optString("refresh_token").takeIf { it.isNotEmpty() && !t.isNull("refresh_token") }?.let(::keep)
        return token
    }

    /**
     * The refresh token in the vault, and on the disk before this returns: the one before it is refused from now on. One the
     * vault does not take is held for as long as the app runs and put there again with the next [token].
     */
    private fun keep(refresh: String) {
        unsaved = refresh
        // (what the vault wrote is on its way to the disk: an edit committed after it waits until it is there)
        if (SecureVault.put(prefs, "refresh_token", refresh) && prefs.edit().commit()) unsaved = null
    }
}
