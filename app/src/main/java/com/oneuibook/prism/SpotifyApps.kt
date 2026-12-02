package com.oneuibook.prism

import android.app.Activity
import android.content.Intent
import android.net.Uri
import org.json.JSONObject

/**
 * Several Spotify developer apps (Client IDs) on one account, each with its own request quota (user 2026-12-02: "계정
 * 하나에 api 5개니까 그거 전부 물리면 어때", "재생이랑 검색이랑 … 따로 두는 식"). App 1 is the one in the account
 * settings (keys `client_id`, `access_token`, …, as before); apps 2–5 keep the same keys with `_<n>` after them.
 *
 * Every request has a role (playback, search, artists/albums/songs, library). It goes to the app given that role;
 * while that app waits (a 429 or its daily quota) it goes to the next signed-in app that does not. Only when every app
 * waits does Spotify.cooldownUntil (the wait the screens see) start, and behind that the saved answers and the web
 * player stand in as before. All apps must be signed in with the same Spotify account (checked at sign-in).
 */
object SpotifyApps {
    const val MAX = 5
    const val PLAY = 0
    const val SEARCH = 1
    const val BROWSE = 2
    const val LIBRARY = 3
    @JvmField val ROLES = intArrayOf(PLAY, SEARCH, BROWSE, LIBRARY)

    /** Per app: browsing wait until (ms) and whether it is the daily quota. */
    @JvmField val cool = LongArray(MAX)
    @JvmField val quota = BooleanArray(MAX)
    @JvmField val reason = arrayOfNulls<String>(MAX)

    private fun key(base: String, slot: Int) = if (slot == 0) base else base + "_" + slot

    @JvmStatic fun clientId(slot: Int): String =
        if (slot == 0) Spotify.clientId() else Spotify.prefs?.getString(key("client_id", slot), "")?.trim().orEmpty()

    @JvmStatic fun configured(slot: Int): Boolean = clientId(slot).isNotEmpty()

    @JvmStatic fun signedIn(slot: Int): Boolean {
        val p = Spotify.prefs ?: return false
        return configured(slot) && SecureVault.has(p, key("refresh_token", slot))
    }

    /** Apps 2–5 that are set up and signed in (app 1 is the account's own). */
    @JvmStatic fun extraCount(): Int = (1 until MAX).count { signedIn(it) }

    @JvmStatic fun roleOf(method: String?, path: String?): Int {
        val p = path ?: return BROWSE
        return when {
            p.startsWith("/me/player") -> PLAY
            p.startsWith("/search") -> SEARCH
            p.startsWith("/me") || p.startsWith("/playlists") || p.startsWith("/users") -> LIBRARY
            else -> BROWSE
        }
    }

    /** The app a role goes to first (app 1 when none was chosen or the chosen one is not signed in). */
    @JvmStatic fun assigned(role: Int): Int {
        val s = Spotify.prefs?.getInt("spotify_role_$role", 0) ?: 0
        return if (s in 0 until MAX && signedIn(s)) s else 0
    }

    @JvmStatic fun assign(role: Int, slot: Int) {
        Spotify.prefs?.edit()?.putInt("spotify_role_$role", slot)?.apply()
    }

    @JvmStatic fun waiting(slot: Int): Boolean = System.currentTimeMillis() < cool[slot]

    /**
     * The app for this request: its role's app, else the first other signed-in app that is not waiting; -1 when every
     * app waits. App 1 counts as signed in whenever the account is (tests and older builds have only it).
     */
    @JvmStatic fun pick(method: String?, path: String?): Int {
        val first = assigned(roleOf(method, path))
        if (!waiting(first)) return first
        for (s in 0 until MAX) if (s != first && (s == 0 || signedIn(s)) && !waiting(s)) return s
        return -1
    }

    /**
     * The app for a playback command: the playback role's app, unless it has used up its daily quota (a short 429 on a
     * command is waited out on the same app, as before).
     */
    @JvmStatic fun pickPlay(): Int {
        val first = assigned(PLAY)
        fun out(s: Int) = waiting(s) && quota[s]
        if (!out(first)) return first
        for (s in 0 until MAX) if (s != first && (s == 0 || signedIn(s)) && !out(s)) return s
        return first
    }

    /** Spotify asked [slot] to wait [sec] seconds; the screens' wait is when the first app is free again. */
    @JvmStatic fun rateLimited(slot: Int, sec: Long, isQuota: Boolean, why: String) {
        val until = System.currentTimeMillis() + sec * 1000L
        cool[slot] = maxOf(cool[slot], until)
        quota[slot] = isQuota
        reason[slot] = why
        Spotify.prefs?.edit()?.putLong(key("rate_cool", slot), cool[slot])?.putBoolean(key("rate_quota", slot), isQuota)?.apply()
        recompute()
    }

    /** Spotify.cooldownUntil = when the first signed-in app stops waiting (0 when one is free now). */
    @JvmStatic fun recompute() {
        val now = System.currentTimeMillis()
        var free = Long.MAX_VALUE
        var anyQuota = false
        for (s in 0 until MAX) {
            if (s != 0 && !signedIn(s)) continue
            if (cool[s] <= now) { free = 0; break }
            if (cool[s] < free) { free = cool[s]; anyQuota = quota[s] }
        }
        val g = if (free == Long.MAX_VALUE) 0L else free
        Spotify.cooldownUntil = g
        if (g > now) Spotify.lastRateQuota = anyQuota
        Spotify.prefs?.edit()?.putLong("rate_cooldown_until", g)?.putBoolean("rate_quota", anyQuota)?.apply()
    }

    @JvmStatic fun clearWait(slot: Int) {
        cool[slot] = 0
        quota[slot] = false
        reason[slot] = null
        Spotify.prefs?.edit()?.remove(key("rate_cool", slot))?.remove(key("rate_quota", slot))?.apply()
    }

    /** Saved waits back after a restart. */
    @JvmStatic fun load() {
        val p = Spotify.prefs ?: return
        val now = System.currentTimeMillis()
        for (s in 0 until MAX) {
            val c = p.getLong(key("rate_cool", s), 0L)
            if (c > now) { cool[s] = c; quota[s] = p.getBoolean(key("rate_quota", s), false) }
        }
        // (builds before this one kept only the one wait: it belongs to app 1)
        if (cool[0] == 0L && Spotify.cooldownUntil > now) { cool[0] = Spotify.cooldownUntil; quota[0] = Spotify.lastRateQuota }
        recompute()
    }

    // ------------------------------------------------------------------ apps 2–5: tokens and sign-in

    private val LOCK = Any()

    /** An access token for app [slot] (app 1: the account's own), refreshed with that app's Client ID. */
    @JvmStatic @Throws(Exception::class) fun token(slot: Int): String {
        if (slot == 0) return Spotify.token()
        val p = Spotify.prefs ?: throw Spotify.ApiError(401, "not logged in", "login")
        synchronized(LOCK) {
            val at = SecureVault.get(p, key("access_token", slot))
            if (at != null && System.currentTimeMillis() < p.getLong(key("expires_at", slot), 0L)) return at
            val rt = SecureVault.get(p, key("refresh_token", slot)) ?: throw Spotify.ApiError(401, "not logged in", "login")
            val t = Spotify.tokenRequest("grant_type=refresh_token&refresh_token=" + Spotify.enc(rt) + "&client_id=" + Spotify.enc(clientId(slot)))
            store(slot, t)
            return t.optString("access_token")
        }
    }

    @JvmStatic fun expire(slot: Int) {
        if (slot == 0) Spotify.prefs?.edit()?.putLong("expires_at", 0)?.apply()
        else Spotify.prefs?.edit()?.putLong(key("expires_at", slot), 0)?.apply()
    }

    private fun store(slot: Int, t: JSONObject) {
        val p = Spotify.prefs ?: return
        SecureVault.put(p, key("access_token", slot), t.optString("access_token"))
        if (t.has("refresh_token")) SecureVault.put(p, key("refresh_token", slot), t.optString("refresh_token"))
        val e = p.edit()
        if (t.has("scope")) e.putString(key("granted_scope", slot), t.optString("scope"))
        e.putLong(key("expires_at", slot), System.currentTimeMillis() + t.optLong("expires_in", 3600) * 1000L - 60000L)
        e.apply()
    }

    /** Sets app [slot]'s Client ID (2–5); a different one drops that app's sign-in and wait. */
    @JvmStatic fun setClientId(slot: Int, id: String?) {
        if (slot == 0) return
        val v = id?.trim()?.replace(Regex("[^A-Za-z0-9]"), "").orEmpty()
        if (v == clientId(slot)) return
        signOut(slot)
        Spotify.prefs?.edit()?.putString(key("client_id", slot), v)?.apply()
        // a role given to an app that is gone goes back to app 1
        if (v.isEmpty()) for (r in ROLES) if ((Spotify.prefs?.getInt("spotify_role_$r", 0) ?: 0) == slot) assign(r, 0)
        recompute()
    }

    @JvmStatic fun signOut(slot: Int) {
        if (slot == 0) return
        val p = Spotify.prefs ?: return
        SecureVault.remove(p, key("access_token", slot))
        SecureVault.remove(p, key("refresh_token", slot))
        p.edit().remove(key("expires_at", slot)).remove(key("granted_scope", slot)).apply()
        clearWait(slot)
    }

    /** Signing out of the account: every app's sign-in goes (the Client IDs and roles stay). */
    @JvmStatic fun signOutAll() {
        for (s in 1 until MAX) signOut(s)
        clearWait(0)
    }

    /** Opens Spotify's sign-in for app [slot] (the same scopes as app 1). */
    @JvmStatic fun login(a: Activity, slot: Int) {
        if (slot == 0) { Spotify.login(a); return }
        val p = Spotify.prefs ?: return
        val verifier = Spotify.random(64)
        val state = Spotify.random(16)
        SecureVault.put(p, "pkce_verifier", verifier)
        p.edit().putString("pkce_state", state).putInt("pkce_slot", slot).apply()
        val url = "https://accounts.spotify.com/authorize?response_type=code" +
            "&client_id=" + Spotify.enc(clientId(slot)) +
            "&scope=" + Spotify.enc(Spotify.SCOPES) +
            "&redirect_uri=" + Spotify.enc(Spotify.REDIRECT) +
            "&state=" + Spotify.enc(state) +
            "&code_challenge_method=S256" +
            "&code_challenge=" + Spotify.enc(Spotify.challenge(verifier)) +
            // (another app of the same account: Spotify shows its consent page, not a fresh sign-in)
            "&show_dialog=false"
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        a.startActivity(i)
    }

    /**
     * The sign-in came back for app [slot] (2–5): the code becomes that app's tokens, then /me through that app must be
     * the account already signed in (another account's library and playlists would mix in). Off the main thread.
     */
    @JvmStatic @Throws(Exception::class) fun finishLogin(slot: Int, code: String, verifier: String) {
        val t = Spotify.tokenRequest("grant_type=authorization_code&code=" + Spotify.enc(code) +
            "&redirect_uri=" + Spotify.enc(Spotify.REDIRECT) + "&client_id=" + Spotify.enc(clientId(slot)) +
            "&code_verifier=" + Spotify.enc(verifier))
        store(slot, t)
        clearWait(slot)
        val want = Spotify.userId()
        if (want.isNotEmpty()) {
            val me = try { Spotify.callWith(slot, "GET", "/me", null) } catch (e: Spotify.ApiError) {
                if (e.code == 429) null else { signOut(slot); throw e }
            }
            if (me != null && me.optString("id") != want) {
                signOut(slot)
                throw Spotify.ApiError(403, "other account", "account")
            }
        }
        recompute()
    }

    // ------------------------------------------------------------------ for the settings page and the self test

    /** The app's state in a few words, for a settings row. */
    @JvmStatic fun status(c: android.content.Context, slot: Int): String {
        if (!configured(slot)) return c.getString(R.string.apps_empty)
        val signed = if (slot == 0) Spotify.loggedIn() else signedIn(slot)
        if (!signed) return c.getString(R.string.apps_sign_in_needed)
        val left = cool[slot] - System.currentTimeMillis()
        if (left > 0) {
            return if (quota[slot] || left > 3_600_000L) c.getString(R.string.apps_wait_hours, Math.max(1, Math.round(left / 3_600_000.0).toInt()))
            else c.getString(R.string.apps_wait_min, Math.max(1, Math.ceil(left / 60_000.0).toInt()))
        }
        return c.getString(R.string.apps_ok)
    }

    /** The roles that go to [slot] first, as "0,2" (self test). */
    @JvmStatic fun rolesOf(slot: Int): List<Int> = ROLES.filter { assigned(it) == slot }

    @JvmStatic fun roleName(c: android.content.Context, role: Int): String = c.getString(when (role) {
        PLAY -> R.string.apps_role_play
        SEARCH -> R.string.apps_role_search
        LIBRARY -> R.string.apps_role_library
        else -> R.string.apps_role_browse
    })
}
