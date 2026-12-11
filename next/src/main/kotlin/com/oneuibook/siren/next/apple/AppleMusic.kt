package com.oneuibook.siren.next.apple

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.MutableContextWrapper
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import com.oneuibook.siren.next.spotify.SpotifyOpen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/**
 * Apple Music through Apple's own web player (music.apple.com) in a hidden WebView (user 2026-12-01: a tester uses only
 * Apple Music; no Apple developer account, so the unofficial web-player route was accepted for personal tests; taken off
 * hold for Siren Next by the user 12-07 "애플뮤직 웹버전 활성화"). Ported from 0.20.0's AppleMusic.kt (PORT_PLAN P6).
 *
 * The page signs in, holds its own tokens and plays the songs itself (Widevine in the WebView, like the in-app Spotify
 * player). Siren only drives the page's own MusicKit instance through [JS]: no token ever leaves the page, no stream is
 * read or saved. Main-frame host allow list (apple.com only), protected media only for apple.com, a bridge that answers
 * only calls carrying this session's nonce.
 *
 * The page's state goes to [listener] ([ApplePlayback] writes it into the player's store); what the screens show of it
 * is [status]. Main thread.
 */
@SuppressLint("StaticFieldLeak")
object AppleMusic : ApplePage {
    private const val HOME = "https://music.apple.com/"
    const val PREF_USED = "apple_used"
    /** Signed in before on this device (only the fact, never a token): a start waits for the page to restore it. */
    private const val PREF_SIGNED = "apple_signed_in"

    /**
     * What the screens show: the page's MusicKit found, signed in, a sign-in being restored, why it could not start,
     * and MusicKit's storefront ([sf], e.g. "kr"; empty until the page says it — b65 G10 wants it in the self test).
     */
    data class Status(val kit: Boolean = false, val auth: Boolean = false, val restoring: Boolean = false, val problem: String? = null,
        val sf: String = "") {
        /** MusicKit is up and signed in: the library can be read. */
        val ready: Boolean get() = kit && auth
    }

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    /** What the page tells about playback ([ApplePlayback]). */
    interface Listener {
        fun onState(o: JSONObject)
        fun onError(message: String)
        /** 2.5.2 B-2: the sign-in went away (expired, or signed out in the page) after it was there. */
        fun onAuthLost() {}
        /** 2.5.2 B-2: the page's renderer went away and the page was let go ([onRenderGone]). */
        fun onPageGone() {}
    }
    var listener: Listener? = null

    private val main = Handler(Looper.getMainLooper())
    @Volatile var web: WebView? = null
        private set
    private var ctx: MutableContextWrapper? = null
    private var prefs: SharedPreferences? = null

    private val kitReady get() = _status.value.kit
    override val authorized get() = _status.value.auth
    /** The page is there and its MusicKit answered (2.5.2 B-2: started, ready and signed in are told apart). */
    override val kitUp: Boolean get() = web != null && kitReady

    @Volatile private var nonce = newNonce()
    private var seq = 0
    private val calls = HashMap<Int, (JSONObject?, String?) -> Unit>()
    private val whenKit = ArrayList<() -> Unit>()

    private fun set(f: (Status) -> Status) { _status.value = f(_status.value) }

    /** Apple Music was chosen once: the page starts with the app (it loads a whole web app, so not before). */
    fun used(p: SharedPreferences): Boolean = p.getBoolean(PREF_USED, false)

    private fun signedBefore(): Boolean = prefs?.getBoolean(PREF_SIGNED, false) ?: false

    private fun rememberSigned(on: Boolean) { prefs?.edit()?.putBoolean(PREF_SIGNED, on)?.apply() }

    /** Writes the WebView's cookies to disk now (Chromium otherwise does it some seconds later: a quick close lost the sign-in). */
    fun persist() {
        if (web == null) return
        try { CookieManager.getInstance().flush() } catch (_: Exception) {}
    }

    /**
     * After the page is up: an earlier sign-in that MusicKit has not picked up by itself is asked for again with a
     * silent authorize() (Apple answers at once while its sign-in is still valid; only an expired one shows Apple's
     * sign-in).
     */
    private fun restoreSignIn() {
        if (authorized || !signedBefore()) return
        set { it.copy(restoring = true) }
        // MusicKit may still be reading its storage: give it a few seconds before asking Apple
        main.postDelayed({
            if (authorized || web == null) { set { it.copy(restoring = false) }; return@postDelayed }
            command("auth", null) { o2, _ ->
                if (o2 != null) applyStatus(o2)
                set { it.copy(restoring = false) }
            }
        }, 4000)
    }

    /** The cookies of an Apple sign-in (names only; Apple's own cookies, values never logged or kept elsewhere). */
    private val SESSION_COOKIES = listOf("media-user-token", "itre", "itspod", "itua", "pldfltcid", "pltvcid", "mut-refresh")

    /** "a=1; b=2" → {a=1, b=2}. */
    fun parseCookies(header: String?): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        if (header.isNullOrBlank()) return out
        for (part in header.split(';')) {
            val i = part.indexOf('=')
            if (i <= 0) continue
            val k = part.substring(0, i).trim()
            if (k.isNotEmpty() && !out.containsKey(k)) out[k] = part.substring(i + 1).trim()
        }
        return out
    }

    /**
     * The cookies to set for music.apple.com when Apple left a finished sign-in only on its sign-in hosts (user
     * 2026-12-02 "로그인 튕기는건 여전": the same as megarohas/apple-music-android-tv#2 in Android WebView: after the
     * popup closes, media-user-token & co. sit on .authorize.music.apple.com / .mediaauth.apple.com only, the page's
     * auth.music.apple.com check gets 403 and MusicKit signs out a second later). Each one goes to .apple.com, as a
     * browser that keeps the sign-in has it. Empty when the site already sees a sign-in, or there is none to copy.
     */
    fun cookiesToCopy(signInHosts: List<String?>, site: String?): List<String> {
        val have = parseCookies(site)
        if (!have["media-user-token"].isNullOrEmpty()) return emptyList()
        val from = LinkedHashMap<String, String>()
        for (h in signInHosts) for ((k, v) in parseCookies(h)) if (!from.containsKey(k)) from[k] = v
        if (from["media-user-token"].isNullOrEmpty()) return emptyList()
        val out = ArrayList<String>()
        for (name in SESSION_COOKIES) {
            val v = from[name] ?: continue
            if (v.isEmpty() || have.containsKey(name)) continue
            out.add("$name=$v; Domain=.apple.com; Path=/; Secure; Max-Age=15552000")
        }
        return out
    }

    /** Copies a sign-in left on Apple's sign-in hosts to apple.com (see [cookiesToCopy]); true if anything was copied. */
    private fun liftSignInCookies(): Boolean {
        return try {
            val cm = CookieManager.getInstance()
            val set = cookiesToCopy(
                listOf(cm.getCookie("https://authorize.music.apple.com/"), cm.getCookie("https://mediaauth.apple.com/")),
                cm.getCookie("https://music.apple.com/"))
            for (c in set) cm.setCookie("https://music.apple.com/", c)
            if (set.isNotEmpty()) cm.flush()
            set.isNotEmpty()
        } catch (_: Exception) { false }
    }

    private fun newNonce(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING)
    }

    fun verifyNonce(candidate: String?): Boolean {
        val cur = nonce
        if (candidate == null) return false
        return MessageDigest.isEqual(cur.toByteArray(Charsets.UTF_8), candidate.toByteArray(Charsets.UTF_8))
    }

    private fun host(u: Uri?): String? {
        if (u == null || !"https".equals(u.scheme, ignoreCase = true)) return null
        return u.host?.lowercase(Locale.ROOT)
    }

    /** apple.com and its subdomains (music.apple.com, idmsa.apple.com, authorize.music.apple.com, appleid.apple.com). */
    fun isAppleHost(u: Uri?): Boolean {
        val h = host(u) ?: return false
        return h == "apple.com" || h.endsWith(".apple.com")
    }

    /** Top-level pages may only be Apple's (the player, the sign-in pages); everything else is refused. */
    fun shouldAllowNavigation(u: Uri?): Boolean = isAppleHost(u)

    // ------------------------------------------------------------------ the WebView

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(w: WebView) {
        val s = w.settings
        s.allowFileAccess = false
        s.allowContentAccess = false
        @Suppress("DEPRECATION") run {
            s.allowFileAccessFromFileURLs = false
            s.allowUniversalAccessFromFileURLs = false
            s.saveFormData = false
        }
        s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = true
        // (MusicKit's Android path has no full-song player: desktop Chrome with the WebView's own engine version)
        s.userAgentString = SpotifyOpen.desktopUa(s.userAgentString)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
    }

    /** Starts the page (once per process), or moves the running one into this activity's views. */
    @SuppressLint("AddJavascriptInterface")
    fun start(a: Activity, p: SharedPreferences) {
        AppleKeep.use(a.cacheDir)
        if ("robolectric" == android.os.Build.FINGERPRINT) return
        prefs = p
        p.edit().putBoolean(PREF_USED, true).apply()
        val root = a.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (web != null) { attach(a, root); return }
        nonce = newNonce()
        set { Status() }
        mediaPermission = null
        val c = MutableContextWrapper(a)
        ctx = c
        val w = try { WebView(c) } catch (e: Throwable) { set { it.copy(problem = "webview") }; return }
        web = w
        com.oneuibook.siren.next.ci.WebPages.opened(com.oneuibook.siren.next.ci.WebPages.APPLE)
        configure(w)
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean {
                if (req == null) return true
                return !shouldAllowNavigation(req.url)
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                // the page's own media session would fight Siren's for the lock screen and volume keys
                view.evaluateJavascript(NO_MEDIA_SESSION, null)
            }
            override fun onPageFinished(view: WebView, url: String?) {
                if (!isAppleHost(Uri.parse(url ?: ""))) return
                view.evaluateJavascript(NO_MEDIA_SESSION, null)
                view.evaluateJavascript(JS.replace("__N__", nonce), null)
            }
            // 2.5.2 B-2: without this the whole app is ended with the page's renderer (WebView's default)
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                onRenderGone(view, detail?.didCrash() == true)
                return true
            }
        }
        w.webChromeClient = Chrome()
        w.addJavascriptInterface(Bridge(), "SirenAM")
        attach(a, root)
        liftSignInCookies()   // (a sign-in an earlier version lost this way comes back)
        w.loadUrl(HOME)
        // a page that never finds MusicKit (blocked, changed, no network) must not leave the screens spinning
        main.postDelayed({
            if (web === w && !kitReady && _status.value.problem == null) set { it.copy(problem = "timeout") }
        }, 45000)
    }

    private fun attach(a: Activity, root: ViewGroup) {
        val w = web ?: return
        if (signIn != null) return   // on screen in the sign-in window; it goes back when that closes
        ctx?.baseContext = a
        (w.parent as? ViewGroup)?.removeView(w)
        // 1 px and invisible, but in a window so the page keeps running
        root.addView(w, 0, FrameLayout.LayoutParams(1, 1))
        w.alpha = 0f
        hiddenRoot = root
    }

    private var hiddenRoot: ViewGroup? = null

    /** The activity is going away; the page keeps playing on the application context. */
    fun detach(a: Activity) {
        val w = web ?: return
        persist()
        val c = ctx
        if (c != null && c.baseContext === a) c.baseContext = a.applicationContext
        val p = w.parent as? ViewGroup
        if (p != null && p.context === a) p.removeView(w)
        if (hiddenRoot?.context === a) hiddenRoot = null
        signIn?.let { if (it.ownerActivity === a) { try { it.dismiss() } catch (_: Exception) {} } }
    }

    fun stop() {
        val w = web ?: return
        persist()
        try { signIn?.dismiss() } catch (_: Exception) {}
        signIn = null
        (w.parent as? ViewGroup)?.removeView(w)
        w.destroy()
        web = null
        com.oneuibook.siren.next.ci.WebPages.closed(com.oneuibook.siren.next.ci.WebPages.APPLE)
        ctx = null
        set { Status() }
        failCalls("noweb")
    }

    /** Every command still waiting for the page gets [err] (2.5.2 B-2: a caller never waits on a page that is gone). */
    private fun failCalls(err: String) {
        val l = ArrayList(calls.values)
        calls.clear()
        for (cb in l) cb(null, err)
    }

    // ------------------------------------------------------------------ 2.5.2 B-2: the renderer went away

    /** When the page was brought back after its renderer went away (the last few), so a page that keeps dying stops. */
    private val restarts = ArrayList<Long>()

    /**
     * The page's renderer crashed or the system ended it ([crashed] false: ended for memory). The page is let go at
     * once (a WebView whose renderer is gone can't be used again), every waiting command is told "gone", the player is
     * told ([Listener.onPageGone]) and the page comes back once while an activity is there, at most
     * [RESTARTS_MAX] times in [RESTART_WINDOW_MS]; after that it waits for the next start of the app's screen.
     */
    private fun onRenderGone(view: WebView, crashed: Boolean) {
        val w = web
        if (w == null || view !== w) { (view.parent as? ViewGroup)?.removeView(view); try { view.destroy() } catch (_: Exception) {}; return }
        try { signIn?.dismiss() } catch (_: Exception) {}
        signIn = null
        (w.parent as? ViewGroup)?.removeView(w)
        try { w.destroy() } catch (_: Exception) {}
        web = null
        com.oneuibook.siren.next.ci.WebPages.closed(com.oneuibook.siren.next.ci.WebPages.APPLE)
        val act = ctx?.baseContext as? Activity
        ctx = null
        set { Status(problem = if (crashed) "renderer_crash" else "renderer_gone", sf = it.sf) }
        failCalls("gone")
        listener?.onPageGone()
        val now = android.os.SystemClock.elapsedRealtime()
        restarts.removeAll { now - it > RESTART_WINDOW_MS }
        val p = prefs
        if (act != null && p != null && restartAllowed(restarts.size)) {
            restarts.add(now)
            main.postDelayed({ if (web == null && !act.isFinishing && !act.isDestroyed) start(act, p) }, RESTART_DELAY_MS)
        }
    }

    /** Whether the page may be brought back by itself once more (pure, for tests). */
    fun restartAllowed(recentRestarts: Int): Boolean = recentRestarts < RESTARTS_MAX

    const val RESTARTS_MAX = 2
    const val RESTART_WINDOW_MS = 5 * 60_000L
    const val RESTART_DELAY_MS = 1500L

    /**
     * Whether the page asked for the EME (Widevine) permission and what Siren answered, for the self test's playback
     * line (b65 G10: a play that fails without the page ever asking points at the licence, not at MusicKit).
     * null: never asked. Only the answer is kept, never the origin or anything of the licence.
     */
    @Volatile var mediaPermission: String? = null
        private set

    private class Chrome : WebChromeClient() {
        override fun onPermissionRequest(r: PermissionRequest) {
            // Apple's player decrypts with Widevine (EME); nothing else is granted, and only to apple.com
            if (!isAppleHost(r.origin)) { mediaPermission = "denied (not apple.com)"; r.deny(); return }
            val ok = r.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
            if (ok.isEmpty()) { mediaPermission = "denied (asked for " + r.resources.size + " other)"; r.deny() }
            else { mediaPermission = "granted (protected media)"; r.grant(ok.toTypedArray()) }
        }

        /** MusicKit's authorize() opens Apple's sign-in in a new window: it gets a child WebView in the sign-in window. */
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            val host = signInHost ?: run {
                // asked outside Siren's sign-in (e.g. the page's own sign-in button): open the window first
                val act = (ctx?.baseContext as? Activity) ?: return false
                openSignInWindow(act, false)
                signInHost
            } ?: return false
            val child = WebView(view.context)
            configure(child)
            child.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest?): Boolean =
                    req == null || !shouldAllowNavigation(req.url)
                // (the sign-in window's page shares the renderer: it goes with it, the app stays)
                override fun onRenderProcessGone(v: WebView, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                    (v.parent as? ViewGroup)?.removeView(v)
                    try { v.destroy() } catch (_: Exception) {}
                    if (popup === v) popup = null
                    return true
                }
            }
            child.webChromeClient = object : WebChromeClient() {
                override fun onCloseWindow(window: WebView) {
                    (window.parent as? ViewGroup)?.removeView(window)
                    window.destroy()
                    popup = null
                    // the sign-in finished (or was cancelled). Apple may have left it on its sign-in hosts only: copied
                    // to apple.com at once (before the page's own check signs out), and the page opened again with it
                    if (liftSignInCookies()) {
                        rememberSigned(true)
                        web?.reload()
                    } else {
                        persist()
                        main.postDelayed({ checkAuth() }, 600)
                    }
                }
            }
            host.addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            popup = child
            (resultMsg.obj as WebView.WebViewTransport).webView = child
            resultMsg.sendToTarget()
            return true
        }
    }

    // ------------------------------------------------------------------ sign-in window

    private var signIn: Dialog? = null
    private var signInHost: FrameLayout? = null
    private var popup: WebView? = null

    /** Shows Apple's page full screen with Apple's sign-in over it; closes itself once signed in. */
    fun signIn(a: Activity, p: SharedPreferences) {
        if (web == null) start(a, p)
        openSignInWindow(a, true)
    }

    private fun openSignInWindow(a: Activity, ask: Boolean) {
        val w = web ?: return
        if (signIn == null) {
            val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
            d.requestWindowFeature(Window.FEATURE_NO_TITLE)
            d.setOwnerActivity(a)
            val frame = FrameLayout(a)
            frame.setBackgroundColor(Color.BLACK)
            (w.parent as? ViewGroup)?.removeView(w)
            w.alpha = 1f
            frame.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            // (0.20.0's close pill: 15 sp semibold white on a 200-alpha dark grey, 14 dp corners, bottom end)
            fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.resources.displayMetrics).toInt()
            val close = TextView(a)
            close.text = a.getString(com.oneuibook.siren.next.R.string.close)
            close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            close.setTextColor(Color.WHITE)
            close.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 600, false)
            close.setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
            close.background = GradientDrawable().apply { setColor(Color.argb(200, 30, 30, 30)); cornerRadius = dp(14f).toFloat() }
            close.setOnClickListener { d.dismiss() }
            val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END)
            lp.setMargins(dp(16f), dp(16f), dp(16f), dp(28f))
            frame.addView(close, lp)
            d.setContentView(frame)
            d.setOnDismissListener {
                popup?.let { p -> (p.parent as? ViewGroup)?.removeView(p); p.destroy() }
                popup = null
                signIn = null
                signInHost = null
                val ww = web
                if (ww != null) {
                    (ww.parent as? ViewGroup)?.removeView(ww)
                    val r = hiddenRoot
                    if (r != null) { r.addView(ww, 0, FrameLayout.LayoutParams(1, 1)); ww.alpha = 0f }
                }
                checkAuth()
            }
            signIn = d
            signInHost = frame
            d.show()
        }
        if (ask) whenReady { if (!authorized) command("auth", null) { _, _ -> checkAuth() } }
    }

    private fun checkAuth() {
        command("status", null) { o, _ ->
            if (o != null) applyStatus(o)
            if (authorized) { try { signIn?.dismiss() } catch (_: Exception) {} }
        }
    }

    /** Signs Apple Music out (the page's own sign-out); [done] after. */
    fun signOut(done: () -> Unit = {}) {
        rememberSigned(false)
        AppleKeep.clear()
        command("unauth", null) { _, _ ->
            set { it.copy(auth = false) }
            persist()
            done()
        }
    }

    // ------------------------------------------------------------------ commands into the page

    /** Runs [r] once the page's MusicKit is there (at once if it is). */
    override fun whenReady(r: () -> Unit) {
        if (kitReady) r() else whenKit.add(r)
    }

    /** Calls the page: [name] is one of the cases in [JS]'s cmd; [cb] gets the answer's data, or an error. */
    override fun command(name: String, arg: Any?, cb: ((JSONObject?, String?) -> Unit)?) {
        val w = web
        if (w == null) { cb?.invoke(null, "noweb"); return }
        val id = ++seq
        if (cb != null) calls[id] = cb
        val a = when (arg) {
            null -> "null"
            is JSONObject, is JSONArray -> arg.toString()
            is String -> JSONObject.quote(arg)
            else -> arg.toString()
        }
        w.evaluateJavascript("window.__siren&&window.__siren.cmd($id,${JSONObject.quote(name)},$a)", null)
        if (cb != null) main.postDelayed({ calls.remove(id)?.invoke(null, "timeout") }, 30000)
    }

    /** Apple Music API through the page's own MusicKit ("{{storefrontId}}" in [path] is filled in by MusicKit). */
    fun api(path: String, cb: (JSONObject?, String?) -> Unit) {
        command("api", JSONObject().put("path", path), cb)
    }

    // ------------------------------------------------------------------ state from the page

    private fun applyStatus(o: JSONObject) {
        val was = authorized
        val now = o.optBoolean("auth", was)
        val sf = o.optString("sf", "")
        set { it.copy(auth = now, sf = if (sf.isNotEmpty()) sf else it.sf, restoring = if (now) false else it.restoring) }
        if (now) {
            rememberSigned(true)
            if (!was) persist()
        } else if (was) listener?.onAuthLost()
    }

    // ------------------------------------------------------------------ ISRC (0.0.17 T1)

    /** The ISRCs the page gave for its songs (the playing one, the queue), by Apple id: the lyrics' TTML is found by them. */
    private val isrcs = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>) = size > 600
    }

    private fun keepIsrc(o: JSONObject) {
        val l = ArrayList<JSONObject>()
        o.optJSONObject("item")?.let { l += it }
        o.optJSONArray("queue")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { l += it } }
        synchronized(isrcs) {
            for (x in l) {
                val id = x.optString("id"); val isrc = x.optString("isrc").trim()
                if (id.isNotEmpty() && isrc.isNotEmpty()) isrcs[id] = isrc
            }
        }
    }

    /** An Apple Music song's ISRC as the page gave it, or null (nothing is asked for it). */
    @JvmStatic fun isrcOf(id: String): String? = synchronized(isrcs) { isrcs[id] }

    class Bridge {
        @JavascriptInterface fun on(n: String?, kind: String?, json: String?) {
            if (!verifyNonce(n) || kind == null) return
            val o = try { JSONObject(json ?: "{}") } catch (_: Exception) { return }
            main.post {
                when (kind) {
                    "kit" -> {
                        set { it.copy(kit = true, problem = null) }
                        applyStatus(o)
                        val l = ArrayList(whenKit); whenKit.clear()
                        for (r in l) r()
                        if (authorized) { try { signIn?.dismiss() } catch (_: Exception) {} }
                        // (an earlier sign-in: the screens wait for it instead of flashing the sign-in card)
                        if (!authorized && signedBefore()) restoreSignIn()
                    }
                    "auth" -> {
                        applyStatus(o)
                        if (authorized) { try { signIn?.dismiss() } catch (_: Exception) {} }
                    }
                    "state" -> { keepIsrc(o); listener?.onState(o) }
                    "error" -> listener?.onError(o.optString("msg"))
                    "res" -> {
                        val cb = calls.remove(o.optInt("id")) ?: return@post
                        val err = o.optString("err", "")
                        if (err.isNotEmpty()) cb(null, err)
                        else {
                            val d = o.opt("data")
                            cb(if (d is JSONObject) d else JSONObject().put("value", d ?: JSONObject.NULL), null)
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ scripts

    private const val NO_MEDIA_SESSION = "try{Object.defineProperty(navigator,'mediaSession',{configurable:true,get:function(){return {" +
        "metadata:null,playbackState:'none',setActionHandler:function(){},setPositionState:function(){}};}});}catch(e){}"

    /**
     * Runs in music.apple.com after each load. Finds the page's MusicKit instance, reports its state, and answers
     * Siren's commands. Only the page's public MusicKit calls are used; tokens stay inside the page.
     */
    private val JS = """
(function(){
if (window.__siren) return;
var N='__N__';
var S=window.__siren={};
function post(k,o){try{SirenAM.on(N,k,JSON.stringify(o||{}));}catch(e){}}
function mk(){try{return window.MusicKit&&MusicKit.getInstance&&MusicKit.getInstance();}catch(e){return null;}}
function flat(it){
  if(!it) return null;
  var a=it.attributes||{};
  var art=(a.artwork&&a.artwork.url)||(it.artwork&&it.artwork.url)||'';
  var pp=a.playParams||it.playParams||{};
  return {id:String(it.id||pp.id||''), type:it.type||'songs', name:a.name||it.title||'', artist:a.artistName||it.artistName||'',
    album:a.albumName||it.albumName||'', dur:a.durationInMillis||0, art:art, isrc:a.isrc||it.isrc||''};
}
var lastId='', lastTime=0;
// (2c54dd7 kept a copy of the sign-in in this page's storage; setting it back by hand can trip MusicKit's own
// sign-out, so it is removed and the old copy deleted)
try{localStorage.removeItem('siren.am.mut');}catch(e){}
var lastAuth=null;
function authNow(m){var a=!!m.isAuthorized;if(a!==lastAuth){lastAuth=a;post('auth',{auth:a});}}
function state(force){
  var m=mk(); if(!m) return;
  var it=m.nowPlayingItem, f=flat(it), o={playing:!!m.isPlaying, st:m.playbackState,
    pos:Math.round((m.currentPlaybackTime||0)*1000), shuffle:m.shuffleMode||0, repeat:m.repeatMode||0,
    idx:(typeof m.nowPlayingItemIndex==='number'?m.nowPlayingItemIndex:-1), item:f};
  if(f && f.id!==lastId){
    lastId=f.id;
    try{var q=(m.queue&&m.queue.items)||[], l=[];for(var i=0;i<q.length&&i<400;i++){l.push(flat(q[i]));} o.queue=l;}catch(e){}
  }
  post('state',o);
}
function hook(m){
  if(S.hooked) return; S.hooked=true;
  try{m.suppressErrorDialog=true;}catch(e){}
  var E=window.MusicKit&&MusicKit.Events||{};
  function on(n,f){try{m.addEventListener(E[n]||n,f);}catch(e){}}
  on('playbackStateDidChange',function(){state();});
  on('nowPlayingItemDidChange',function(){state();});
  on('shuffleModeDidChange',function(){state();});
  on('queueItemsDidChange',function(){lastId='';state();});
  on('playbackTimeDidChange',function(){var t=Date.now();if(t-lastTime>5000){lastTime=t;state();}});
  on('authorizationStatusDidChange',function(){authNow(m);});
  on('authReflectionDidComplete',function(){authNow(m);});
  on('userTokenDidChange',function(){authNow(m);});
  // a restored sign-in can land after the instance appears without an event: look again for a while
  [800,2000,4000,7000,11000].forEach(function(d){setTimeout(function(){authNow(m);},d);});
  on('mediaPlaybackError',function(e){post('error',{msg:String(e&&(e.errorCode||e.message)||e)});});
  lastAuth=!!m.isAuthorized;
  post('kit',{auth:lastAuth, sf:m.storefrontId||''});
}
var tries=0;
(function wait(){var m=mk(); if(m){hook(m);return;} if(++tries<120) setTimeout(wait,500);})();
document.addEventListener('musickitloaded',function(){var m=mk(); if(m) hook(m);});
function done(id,p){
  Promise.resolve(p).then(function(r){
    var d=(r&&r.data!==undefined)?r.data:(r===undefined?null:r);
    if(d!==null && typeof d!=='object') d={value:d};
    post('res',{id:id,data:d}); setTimeout(state,50);
  },function(e){post('res',{id:id,err:String(e&&(e.errorCode||e.message||e.status)||e||'error')});});
}
S.cmd=function(id,name,arg){
  var m=mk(); if(!m){post('res',{id:id,err:'nokit'});return;}
  var p;
  try{switch(name){
    case 'status': p={auth:!!m.isAuthorized, sf:m.storefrontId||''}; break;
    case 'auth': p=m.authorize().then(function(){return {auth:!!m.isAuthorized};}); break;
    case 'unauth': p=m.unauthorize(); break;
    case 'play': p=m.play(); break;
    case 'pause': p=m.pause(); break;
    case 'next': p=m.skipToNextItem(); break;
    case 'prev': p=m.skipToPreviousItem(); break;
    case 'seek': p=m.seekToTime(arg/1000); break;
    case 'at': p=m.changeToMediaAtIndex(arg); break;
    case 'shuffle': m.shuffleMode=arg; p=null; break;
    case 'repeat': m.repeatMode=arg; p=null; break;
    case 'queue': arg.startPlaying=true; p=m.setQueue(arg).then(function(){return m.play();}); break;
    case 'api': p=m.api.music(arg.path, arg.params||{}); break;
    case 'rating':
      p=m.api.music('/v1/me/ratings/'+(String(arg.id).indexOf('i.')===0?'library-songs':'songs')+'/'+encodeURIComponent(arg.id))
        .then(function(r){var d=r&&r.data&&r.data.data;return {v:(d&&d[0]&&d[0].attributes&&d[0].attributes.value)||0};},function(){return {v:0};});
      break;
    case 'rate':
      var path='/v1/me/ratings/'+(String(arg.id).indexOf('i.')===0?'library-songs':'songs')+'/'+encodeURIComponent(arg.id);
      p=arg.v?m.api.music(path,{},{fetchOptions:{method:'PUT',body:JSON.stringify({type:'rating',attributes:{value:1}})}})
             :m.api.music(path,{},{fetchOptions:{method:'DELETE'}});
      p=p.then(function(){return {v:arg.v};});
      break;
    default: post('res',{id:id,err:'unknown'}); return;
  }}catch(e){post('res',{id:id,err:String(e&&e.message||e)});return;}
  done(id,p);
};
})();
""".trimIndent()
}
