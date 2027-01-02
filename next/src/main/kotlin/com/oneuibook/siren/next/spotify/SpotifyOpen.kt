package com.oneuibook.siren.next.spotify

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import com.oneuibook.siren.next.playback.HeavyPages
import com.oneuibook.siren.next.settings.SignIns
import com.oneuibook.siren.next.web.PageClient

/**
 * Catalog answers from Spotify's own web player when the developer API asks the app to wait (user 2026-12-02, approved:
 * "비공식 웹 API ... 공식이 막힐 때만 쓰는 예비"; alpha for friends, terms set aside by the user, like the Apple Music page).
 *
 * open.spotify.com runs in a hidden WebView and gets its own (anonymous) session as any visitor does. A CI probe showed
 * that this session is refused at once on api.spotify.com/v1 (429 on every path), while the page reads its catalog
 * through api-partner pathfinder (persisted GraphQL queries). So the page is asked to send the same kind of query it sends
 * itself, with the headers it uses; the answer comes back through a bridge that takes only this session's nonce, and is
 * turned into the developer API's shape ([SpotifyOpenMap]) so every screen reads it as before.
 * Line kept (as with Apple Music): the page's tokens never leave the page; only catalog data (artists, albums, songs,
 * search) is read; nothing is played or saved from it besides those answers in the usual cache.
 *
 * Signed in (user 2026-12-02 chose "웹 플레이어로 넓히기", after the daily quota proved to be the account's, not each
 * developer app's): the user signs in to Spotify's own sign-in page once in [signIn]; the page then has the user's own
 * session (its cookies, kept by the WebView like any browser's), and the user's library and playlists are read the same
 * way while the developer API waits. Only reading: saving, following and playback stay with the developer API.
 * In a test build the user may hand this session's cookies to another of their own Sirens ([session], [takeSession];
 * card 2026-12-27 "Spotify 웹까지 시험", docs/ACCOUNT_HANDOVER_PLAN.md): the tokens the page makes of them are never read.
 *
 * Siren Next (PORT_PLAN P6): ported as it is from 0.20.0; the app hands it its context and settings once ([init]), and
 * [SpotifyBrowse] asks it through [WebCatalog]. Since the PC app reads the same page, all but the phone's WebView and its
 * sign-in is in [OpenReader]. Off in the unit tests and the emulator checks' build (made-up Spotify).
 */
object SpotifyOpen : OpenReader() {
    const val PREF = OpenReader.PREF

    @Volatile private var appContext: Context? = null
    /** Off: the unit tests (no web page to ask) and the emulator checks' build (its Spotify is made up, see ci/Ci.kt). */
    @Volatile private var off = "robolectric" == Build.FINGERPRINT

    /** Once, from the app: where the page runs and where the learned queries and the switch are kept. */
    @JvmStatic fun init(c: Context, p: SharedPreferences, ci: Boolean) {
        appContext = c.applicationContext
        prefs = p
        if (ci) off = true
    }

    /** The web player's sign-in is asked for (browse/WebGate): switched on, a real app (not the emulator checks). */
    @JvmStatic fun required(): Boolean = enabled() && there()

    // ---- a trial for the frame record: the page does without Widevine

    /** The Debug switch for [refuseDrm] (the test app's own settings, off as it comes). */
    private const val PREF_NO_DRM = "catalog_no_widevine"

    /** The page is told that there is no Widevine, so that its engine makes no MediaDrm on the main thread. */
    fun refusesDrm(): Boolean = com.oneuibook.siren.next.BuildConfig.TEST_APP && prefs?.getBoolean(PREF_NO_DRM, false) == true

    /** The page there is starts anew with it, or without. */
    fun refuseDrm(on: Boolean) {
        prefs?.edit()?.putBoolean(PREF_NO_DRM, on)?.apply()
        reword()
    }

    /** What runs as a page starts: [hook], and before it the refusal where it [refuses] Widevine. */
    internal fun atStart(hook: String, refuses: Boolean): String = if (refuses) "$NO_DRM\n$hook" else hook

    /** As the engine itself answers where there is none. (Run again on the same page it is the same.) */
    private val NO_DRM = """
(function(){
  try {
    Object.defineProperty(navigator, 'requestMediaKeySystemAccess', { configurable: true, writable: true, value: function () {
      return Promise.reject(new DOMException('Unsupported keySystem or supportedConfigurations.', 'NotSupportedError'));
    } });
  } catch (e) {}
})();""".trimIndent()

    override fun there(): Boolean = !off && appContext != null
    override fun account(): Boolean = signedIn()
    override fun holdLeft(): Long = HeavyPages.holdLeft()
    override fun awaitOpen() { HeavyPages.awaitOpen() }

    // ------------------------------------------------------------------ signing in (the user's own account)

    private const val SIGN_IN = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
    @Volatile private var signedCache: Pair<Long, Boolean>? = null

    /** The web player has the user's session (Spotify's own sign-in cookie for open.spotify.com is there). */
    @JvmStatic fun signedIn(): Boolean {
        val c = signedCache
        val now = System.currentTimeMillis()
        if (c != null && now - c.first < 5_000) return c.second
        val v = try { CookieManager.getInstance().getCookie("https://open.spotify.com")?.contains("sp_dc=") == true } catch (_: Throwable) { false }
        signedCache = Pair(now, v)
        return v
    }

    /** Spotify's own sign-in pages only (accounts, challenge, open …): every other site is refused in the sign-in window. */
    @JvmStatic fun allowedInSignIn(u: Uri?): Boolean {
        if (u == null || !"https".equals(u.scheme, true)) return false
        val h = u.host?.lowercase() ?: return false
        return h == "spotify.com" || h.endsWith(".spotify.com")
    }

    private var signInDialog: Dialog? = null

    /**
     * 2.5.0 round L1: the sign-in buttons of other providers (Google, Facebook, Apple, …) lead off Spotify's own pages,
     * which the sign-in window refuses (the allow-list stays as it is); such a refusal says to sign in with e-mail and
     * password instead.
     */
    @JvmStatic fun socialProvider(u: Uri?): Boolean = socialProvider(u?.host)

    /** L1: a host for the trace, never more of the address. */
    private fun hostOf(u: Uri?): String = u?.host?.lowercase() ?: "?"

    /**
     * Spotify's sign-in page, full screen; it closes itself once open.spotify.com has the session, and [done] runs. Nothing
     * from the page is passed to the app (no bridge here): the session stays in the WebView's cookies, but for the one way out
     * the user starts in a test build ([session], a handover to another device of theirs).
     */
    @SuppressLint("SetJavaScriptEnabled")
    @JvmStatic fun signIn(a: Activity, done: Runnable?) {
        if (signInDialog != null) return
        val w = try { WebView(a) } catch (e: Throwable) { return }
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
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
        s.userAgentString = desktopUa(s.userAgentString)
        CookieManager.getInstance().setAcceptCookie(true)
        var finished = false
        fun check(url: String?) {
            if (finished) return
            val host = try { Uri.parse(url ?: "").host } catch (_: Exception) { null }
            signedCache = null
            if ("open.spotify.com".equals(host, true) && signedIn()) {
                finished = true
                try { CookieManager.getInstance().flush() } catch (_: Throwable) {}
                // the hidden page starts again on its next question, with the session
                startOver()
                try { d.dismiss() } catch (_: Exception) {}
                done?.run()
            }
        }
        // (L1: the window's steps, hosts only, for the self-test)
        val trace = com.oneuibook.siren.next.playback.EventLogs.signIn
        trace.add("opened")
        var hinted = false
        w.webViewClient = object : PageClient() {
            override fun gone(view: WebView) { trace.add("engine gone"); d.dismiss() }
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean {
                if (req == null) return true
                if (allowedInSignIn(req.url)) return false
                trace.add("refused " + hostOf(req.url) + if (req.isForMainFrame) "" else " (frame)")
                if (socialProvider(req.url) && !hinted) {
                    hinted = true
                    android.widget.Toast.makeText(a, com.oneuibook.siren.next.R.string.signin_social_blocked, android.widget.Toast.LENGTH_LONG).show()
                }
                return true
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                trace.add("page " + hostOf(runCatching { Uri.parse(url ?: "") }.getOrNull()))
            }
            override fun onPageFinished(view: WebView, url: String?) { check(url) }
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) { check(url) }
            override fun onReceivedHttpError(view: WebView, req: WebResourceRequest?, res: android.webkit.WebResourceResponse?) {
                val code = res?.statusCode ?: return
                if (code >= 400) trace.add("http $code " + hostOf(req?.url) + if (req?.isForMainFrame == true) " (page)" else "")
            }
            override fun onReceivedError(view: WebView, req: WebResourceRequest?, err: android.webkit.WebResourceError?) {
                if (req?.isForMainFrame == true) trace.add("error " + (err?.errorCode ?: 0) + " " + hostOf(req.url))
            }
        }
        val frame = FrameLayout(a)
        frame.setBackgroundColor(Color.BLACK)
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
            trace.add(if (finished) "signed in" else "closed")
            signInDialog = null
            try { w.stopLoading(); w.destroy() } catch (_: Exception) {}
            if (!finished) done?.run()
        }
        signInDialog = d
        d.show()
        w.loadUrl(SIGN_IN)
    }

    // ---- the session on its way to another of the user's Sirens (link/Handover; test builds): the one moment it is outside the engine

    /** The user's session here; null: nobody is signed in. */
    fun session(): SignIns.Web? = SignIns.Web.of(runCatching { CookieManager.getInstance().getCookie("https://open.spotify.com") }.getOrNull())

    /** The page has [s] from now on, as after its own sign-in; [done] on the main thread. */
    fun takeSession(s: SignIns.Web, done: (Boolean) -> Unit) {
        if (!SignIns.isCookie(s.dc) || s.key?.let(SignIns::isCookie) == false) { MAIN.post { done(false) }; return }
        // (the one of before goes first: two of different accounts are none)
        signOut()
        val cm = try { CookieManager.getInstance() } catch (_: Throwable) { MAIN.post { done(false) }; return }
        cm.setAcceptCookie(true)
        for ((name, value) in listOfNotNull("sp_dc" to s.dc, s.key?.let { "sp_key" to it }))
            cm.setCookie("https://open.spotify.com", "$name=$value; Domain=.spotify.com; Path=/; Secure; HttpOnly; Max-Age=31536000")
        cm.flush()
        signedCache = null
        MAIN.post { again(); done(signedIn()) }
    }

    /** Signs the web player out: Spotify's cookies go (other sites' cookies, such as Apple Music's, stay). */
    @JvmStatic fun signOut() {
        try {
            val cm = CookieManager.getInstance()
            for (site in listOf("https://open.spotify.com", "https://accounts.spotify.com", "https://www.spotify.com")) {
                val all = cm.getCookie(site) ?: continue
                for (part in all.split(';')) {
                    val name = part.substringBefore('=').trim()
                    if (name.isEmpty()) continue
                    cm.setCookie(site, "$name=; Max-Age=0; Path=/")
                    cm.setCookie(site, "$name=; Max-Age=0; Path=/; Domain=.spotify.com")
                }
            }
            cm.flush()
        } catch (_: Throwable) {}
        signedCache = null
        MAIN.post { stop() }
    }

    /**
     * A desktop Chrome user agent with the WebView's own Chrome version (old AppleMusic.desktopUa): the phone's own gets an
     * "open the app" page with no session.
     */
    @JvmStatic fun desktopUa(def: String?): String {
        val m = Regex("Chrome/(\\d+)").find(def ?: "")
        val major = m?.groupValues?.get(1) ?: "140"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
    }

    // ------------------------------------------------------------------ the page

    override fun open(): OpenPage? {
        val c = appContext ?: return null
        // (this page's engine asks for Widevine on the main thread too, and makes a MediaDrm there: [WidevineHold])
        val holder = WidevineHold.Owner("catalog")
        WidevineHold.take(holder)
        return try { made(c, holder) } catch (e: Throwable) { WidevineHold.letGo(holder); throw e }
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun made(c: Context, holder: WidevineHold.Owner): OpenPage {
        val w = WebView(c)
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
        s.mediaPlaybackRequiresUserGesture = true
        s.blockNetworkImage = true
        // (the phone's own user agent gets an "open the app" page with no session: the desktop one, as in the probe)
        s.userAgentString = desktopUa(s.userAgentString)
        w.webViewClient = object : PageClient() {
            override fun gone(view: WebView) { if (page === view) giveUp() }
            override fun onReceivedError(view: WebView, req: WebResourceRequest?, err: android.webkit.WebResourceError?) {
                // (no network, most of all: nothing will come of this page)
                if (req?.isForMainFrame == true) MAIN.post { if (page === view) giveUp() }
            }
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean =
                req == null || !shouldAllowNavigation(req.url)
            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                view.evaluateJavascript(atStart(hook, refusesDrm()), null)
            }
            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript(atStart(hook, refusesDrm()), null)
            }
        }
        // (B3, a guess not seen on a device: a view never laid out is 0×0, and the web player's library sidebar and its
        // lists, drawn only as far as the window shows, may then never ask for their rows; a desktop-sized window)
        runCatching {
            val d = c.resources.displayMetrics.density
            val wpx = (1280 * d).toInt()
            val hpx = (800 * d).toInt()
            w.measure(android.view.View.MeasureSpec.makeMeasureSpec(wpx, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(hpx, android.view.View.MeasureSpec.EXACTLY))
            w.layout(0, 0, wpx, hpx)
        }
        w.addJavascriptInterface(Bridge(), "SirenOpen")
        page = w
        gaveUp = false
        return Page(w, holder)
    }

    /** The page there is, and whether the last one was given up (it did not come up, or its engine is gone). Main thread. */
    private var page: WebView? = null
    private var gaveUp = false
    private fun giveUp() { gaveUp = true; lost() }
    override fun notUp() = giveUp()

    /** The phone is on a network again: a page that was given up is opened anew now, on screen, or with the next question. Main thread. */
    fun networkBack() {
        if (!gaveUp) return
        gaveUp = false
        again()
    }

    private class Page(private val w: WebView, private val holder: WidevineHold.Owner) : OpenPage {
        override fun run(js: String, then: ((String?) -> Unit)?) = w.evaluateJavascript(js, then)
        override fun load(url: String) = w.loadUrl(url)
        override fun close() {
            if (page === w) page = null
            try { w.stopLoading(); w.removeJavascriptInterface("SirenOpen"); w.destroy() } finally { WidevineHold.letGo(holder) }
        }
    }

    private class Bridge {
        @JavascriptInterface fun answer(n: String?, id: Int, status: Int, body: String?) = answered(n, id, status, body)
        @JavascriptInterface fun learned(n: String?, op: String?, hash: String?, vars: String?) = SpotifyOpen.learned(n, op, hash, vars)
    }
}
