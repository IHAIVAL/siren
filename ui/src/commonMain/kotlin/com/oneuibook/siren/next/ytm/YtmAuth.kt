package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import com.oneuibook.siren.next.SecureVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The signed-in YouTube Music account (YTM mode, docs/YTM_MODE.md, user 12-12 "유튜브 뮤직 메인 소스").
 *
 * Sign-in is YouTube's own page in a WebView ([YtmLogin]); what is kept is the music.youtube.com cookie, encrypted with
 * [SecureVault] (CLAUDE.md "비밀값"), never in plain prefs or logs. Requests to InnerTube carry it with a SAPISIDHASH
 * Authorization made from its SAPISID, the way the web app signs its own requests. Only [YtmCatalog] (search, browse,
 * next, likes, playlist edits) sends these headers; [YtmStream]'s own player request stays signed out ([YtmItx] asks with the cookie).
 */
object YtmAuth {
    const val KEY_COOKIE = "ytm_cookie"
    /** The account's name and picture, kept plain (not secret) so the account card shows them at once. */
    const val PREF_NAME = "ytm_account_name"
    const val PREF_PHOTO = "ytm_account_photo"
    private const val PREF_NEEDS_TOKEN = "ytm_needs_token"

    data class Account(val name: String, val photo: String)

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var cookie: String? = null
    private val _account = MutableStateFlow<Account?>(null)
    /** Null while signed out; the name may be "" until [YtmLibrary.account] has been read. */
    val account: StateFlow<Account?> = _account

    /** Called once by the app with its "siren" prefs. */
    @JvmStatic
    fun init(p: SharedPreferences) {
        prefs = p
        cookie = SecureVault.get(p, KEY_COOKIE)?.takeIf { sapisid(it) != null }
        _account.value = if (cookie == null) null else Account(p.getString(PREF_NAME, "") ?: "", p.getString(PREF_PHOTO, "") ?: "")
    }

    val signedIn: Boolean get() = cookie != null

    /**
     * The signed-in cookie for YouTube Music's own player request ([YtmItx]; user card 12-13 "InnerTubeX 라이브러리
     * 추가", user "국내는 무료 없다니까?": the user's Premium account plays its songs). Null signed out. Never logged.
     */
    fun playerCookie(): String? = cookie

    /**
     * This account's songs are asked for with a PO token from the first ([YtmItx]; 3.15.0, user 12-23 on an account without
     * Premium): without one YouTube refused them. Kept until the account signs out or another one signs in.
     */
    val needsToken: Boolean get() = signedIn && prefs?.getBoolean(PREF_NEEDS_TOKEN, false) == true

    fun noteNeedsToken(needs: Boolean) {
        val p = prefs ?: return
        if (!signedIn || needs == needsToken) return
        if (needs) p.edit().putBoolean(PREF_NEEDS_TOKEN, true).apply() else p.edit().remove(PREF_NEEDS_TOKEN).apply()
    }

    /** Whether two cookies are of one sign-in: YouTube renews what stands around the SAPISID, never the SAPISID itself. */
    fun sameAccount(a: String, b: String): Boolean = sapisid(a).let { it != null && it == sapisid(b) }

    /**
     * [new] in place of [old], the same sign-in renewed ([YtmSession]): all that is known of the account stays. False, and
     * nothing changed, when it is another account's or [old] is no longer the one kept (signed out or in meanwhile).
     */
    @Synchronized
    fun renew(old: String, new: String): Boolean {
        val p = prefs ?: return false
        val clean = new.trim()
        if (cookie != old || !sameAccount(old, clean) || !SecureVault.put(p, KEY_COOKIE, clean)) return false
        cookie = clean
        // (what was answered to a stranger meanwhile is asked for again)
        YtmAges.clear()
        YtmFallback.forgetMisses()
        return true
    }

    /** Keeps the cookie of a sign-in; false (nothing kept) when it has no SAPISID or the vault could not encrypt. */
    @Synchronized
    fun save(c: String): Boolean {
        val clean = c.trim()
        if (sapisid(clean) == null) return false
        val p = prefs ?: return false
        if (!SecureVault.put(p, KEY_COOKIE, clean)) return false
        val before = cookie
        // (it may be another account's: nothing that is known of the one before is said of it)
        p.edit().remove(PREF_NEEDS_TOKEN).run { if (before == null || !sameAccount(before, clean)) remove(PREF_NAME).remove(PREF_PHOTO) else this }.apply()
        cookie = clean
        if (before != null && !sameAccount(before, clean)) forgetKept()
        YtmAges.clear()
        _account.value = Account(p.getString(PREF_NAME, "") ?: "", p.getString(PREF_PHOTO, "") ?: "")
        // (the account's search has songs a signed-out one may not: 폴백 모드 looks again for what it did not find)
        YtmFallback.forgetMisses()
        return true
    }

    /** [of]: the cookie it was asked for with. One that comes after somebody else signed in is not theirs. */
    @Synchronized
    fun setProfile(name: String, photo: String, of: String? = cookie) {
        if (cookie == null || of == null || !sameAccount(of, cookie!!)) return
        prefs?.edit()?.putString(PREF_NAME, name)?.putString(PREF_PHOTO, photo)?.apply()
        _account.value = Account(name, photo)
    }

    /** The app's part of a sign-out, or of another account's sign-in. */
    @Volatile var onSignOut: (() -> Unit)? = null

    @Synchronized
    fun signOut() {
        val was = cookie != null
        prefs?.let { SecureVault.remove(it, KEY_COOKIE); it.edit().remove(PREF_NAME).remove(PREF_PHOTO).remove(PREF_NEEDS_TOKEN).apply() }
        cookie = null
        _account.value = null
        // (폴백 모드 needs the account: it stops, and says so)
        if (was) prefs?.let { YtmFallback.signedOut(it) }
        forgetKept()
    }

    private val forget = CopyOnWriteArrayList<() -> Unit>()

    /** [what] is called once the account is gone, signed out or another one in its place: whoever keeps some of it lets go of it. */
    fun whenGone(what: () -> Unit) { forget += what }

    /** (the account's home and explore feeds kept for the next visit go with it, and the pages of this run) */
    private fun forgetKept() {
        YtmKeep.clear()
        YtmAges.clear()
        YtmFactsKeep.app?.clear()
        forget.forEach { it() }
        onSignOut?.invoke()
    }

    /** The headers for [YtmCatalog]'s `auth`, null while signed out. */
    @JvmStatic
    fun headers(): Map<String, String>? = headersFor(cookie ?: return null, System.currentTimeMillis() / 1000)

    fun headersFor(cookie: String, nowSec: Long, origin: String = YtmCatalog.ORIGIN): Map<String, String>? {
        val sid = sapisid(cookie) ?: return null
        return linkedMapOf(
            "Cookie" to cookie,
            "Authorization" to "SAPISIDHASH ${nowSec}_${sapisidHash(sid, nowSec, origin)}",
            "X-Goog-AuthUser" to "0",
            "X-Origin" to origin,
        )
    }

    /** SHA-1 hex of "<time> <SAPISID> <origin>". */
    fun sapisidHash(sapisid: String, nowSec: Long, origin: String): String =
        MessageDigest.getInstance("SHA-1").digest("$nowSec $sapisid $origin".toByteArray()).joinToString("") { "%02x".format(it) }

    /** The cookie's SAPISID (or __Secure-3PAPISID), null when it is not a signed-in cookie. */
    fun sapisid(cookie: String): String? {
        val parts = cookie.split(';').map { it.trim() }
        fun v(name: String) = parts.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.takeIf { it.isNotEmpty() }
        return v("SAPISID") ?: v("__Secure-3PAPISID")
    }
}
