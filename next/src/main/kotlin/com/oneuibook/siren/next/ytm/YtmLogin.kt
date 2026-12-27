package com.oneuibook.siren.next.ytm

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import com.oneuibook.siren.next.web.PageClient
import java.lang.ref.WeakReference
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * YouTube Music sign-in (YTM mode, docs/YTM_MODE.md): Google's own sign-in page in a full-screen WebView; once it lands
 * on music.youtube.com with a SAPISID cookie, the cookie goes to [YtmAuth] (SecureVault) and the window closes. Siren
 * never sees the password. Only https pages of Google / YouTube open inside; anything else is refused.
 */
object YtmLogin {
    const val START = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
        "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

    /** The pages the sign-in may walk through (Google's sign-in, YouTube's hand-over, YouTube Music). */
    fun isAllowed(url: String): Boolean {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (u.scheme != "https") return false
        val h = u.host?.lowercase() ?: return false
        return h == "google.com" || h.endsWith(".google.com") || h == "youtube.com" || h.endsWith(".youtube.com") ||
            h.endsWith(".gstatic.com") || h.endsWith(".googleusercontent.com") || Regex("^accounts\\.google\\.[a-z.]+$").matches(h)
    }

    /**
     * A page of YouTube after the sign-in: its cookie may be read there. b92 (user's recording 12-12 23:17 KST): with an
     * account already on the phone Google's chooser dropped the "next" and landed on m.youtube.com, where the old check
     * (music.youtube.com only) never ran, and the window stayed on YouTube's home with nothing to do but close it.
     * The SAPISID cookie is set on .youtube.com, so it is read the same from any youtube.com page.
     */
    fun onYouTube(url: String?): Boolean {
        val h = runCatching { Uri.parse(url ?: return false) }.getOrNull()?.takeIf { it.scheme == "https" }?.host?.lowercase() ?: return false
        return h == "youtube.com" || h.endsWith(".youtube.com")
    }

    /** What a page of the sign-in may do: YouTube's scripts, but no file, and nothing of the app's. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun WebView.settle() {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        // (Google refuses sign-in in a page that says it is a WebView: the "; wv" mark is taken out of the user agent)
        settings.userAgentString = settings.userAgentString.replace("; wv", "")
    }

    // ---- a sign-in that YouTube stopped taking

    private const val RENEW_MS = 15_000L
    /** How long the page has, once it is there, to renew its cookies. */
    private const val SETTLE_MS = 4_000L
    private val main by lazy { Handler(Looper.getMainLooper()) }
    /** The page being asked, and the sign-in window. Main thread. */
    private var asking: Asking? = null
    private var window = WeakReference<Dialog>(null)
    private val signingIn get() = window.get()?.let { it.isShowing && it.ownerActivity?.isDestroyed != true } == true
    /** Tests look at the page. */
    internal var page: (Context) -> WebView = ::WebView

    /** Siren's own YouTube page could not be asked whether somebody is signed in there. */
    class Unasked(why: String) : Exception(why)

    /**
     * The account's cookie as it is now, read from YouTube Music's page in the app's own browser, where the user signed in: the
     * page is loaded unseen, which renews its cookies as in any browser, and closed again. Null when nobody is signed in there.
     * For [YtmSession] alone, which asks when YouTube answered a request as a stranger's. A worker thread.
     */
    @Throws(Unasked::class)
    fun renewed(ctx: Context): String? {
        if (Looper.myLooper() == Looper.getMainLooper()) throw Unasked("asked on the main thread")
        val got = ArrayBlockingQueue<Result<String?>>(1)
        main.post {
            when {
                signingIn -> got.offer(Result.failure(Unasked("the sign-in is open")))
                else -> runCatching { asking?.end(Result.failure(Unasked("asked anew"))); Asking(ctx, got).also { asking = it }.load() }
                    .onFailure { stopAsking("no web page"); got.offer(Result.failure(Unasked("no web page"))) }
            }
        }
        try {
            return (got.poll(RENEW_MS, TimeUnit.MILLISECONDS) ?: throw Unasked("no answer")).getOrThrow()
        } finally {
            main.post { stopAsking("late") }
        }
    }

    private fun stopAsking(why: String) { asking?.end(Result.failure(Unasked(why))) }

    /** YouTube Music's page, loaded unseen for its cookies. Main thread. */
    private class Asking(ctx: Context, private val got: ArrayBlockingQueue<Result<String?>>) {
        private val web = page(ctx)
        private var over = false
        private val read = Runnable {
            val cookies = CookieManager.getInstance()
            cookies.flush()
            end(Result.success(cookies.getCookie(YtmCatalog.ORIGIN)?.takeIf { YtmAuth.sapisid(it) != null }))
        }

        fun load() {
            CookieManager.getInstance().setAcceptCookie(true)
            web.settle()
            web.webViewClient = object : PageClient() {
                override fun gone(view: WebView) = end(Result.failure(Unasked("the page's engine ended")))
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = !isAllowed(request.url.toString())
                override fun onPageFinished(view: WebView, url: String?) { main.removeCallbacks(read); if (!over) main.postDelayed(read, SETTLE_MS) }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) end(Result.failure(Unasked("the page did not load")))
                }
            }
            web.loadUrl(YtmCatalog.ORIGIN + "/")
        }

        fun end(r: Result<String?>) {
            if (over) return
            over = true
            if (asking === this) asking = null
            main.removeCallbacks(read)
            got.offer(r)
            web.destroy()
        }
    }

    // ---- the window

    /** Opens the sign-in window; [done] gets true once an account was kept. */
    fun open(a: Activity, done: (Boolean) -> Unit = {}) {
        stopAsking("the sign-in opened")
        // (with the cookies of a sign-in that YouTube no longer takes the window would close at once and keep that one again)
        val dead = if (Ytm.session?.isOver == true) YtmAuth.playerCookie() else null
        if (dead != null) forgetCookies()
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setOwnerActivity(a)
        val frame = FrameLayout(a)
        frame.setBackgroundColor(Color.BLACK)
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        val web = WebView(a)
        cookies.setAcceptThirdPartyCookies(web, true)
        web.settle()
        var kept = false
        var sentToMusic = false
        fun check(url: String?) {
            if (kept || !onYouTube(url)) return
            val c = cookies.getCookie(YtmCatalog.ORIGIN)
            if (c != null && c != dead && YtmAuth.save(c)) {
                kept = true
                cookies.flush()
                runCatching { d.dismiss() }
            } else if (!url!!.startsWith(YtmCatalog.ORIGIN) && !url.contains("/signin") && !sentToMusic) {
                // (YouTube's own page with no account cookie yet: once, on to YouTube Music, whose page sets it)
                sentToMusic = true
                web.loadUrl(YtmCatalog.ORIGIN + "/")
            }
        }
        web.webViewClient = object : PageClient() {
            override fun gone(view: WebView) = d.dismiss()
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !isAllowed(request.url.toString())
            override fun onPageFinished(view: WebView, url: String?) = check(url)
            // (YouTube's pages move on without loading a new page: each step is looked at too)
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) = check(url)
        }
        frame.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // (the same close pill as the other sign-in windows: 15 sp semibold white on dark grey, bottom end)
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
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
            done(kept)
        }
        d.show()
        window = WeakReference(d)
        web.loadUrl(START)
    }

    /**
     * Signs out: the kept cookie goes, and the WebView's Google / YouTube cookies with it (only those: the Spotify web
     * player's cookies live in the same CookieManager and stay).
     */
    fun signOut() {
        YtmAuth.signOut()
        stopAsking("signed out")
        forgetCookies()
    }

    private fun forgetCookies() {
        runCatching {
            val cm = CookieManager.getInstance()
            for ((url, domains) in listOf(
                "https://music.youtube.com" to listOf(".youtube.com", "music.youtube.com"),
                "https://www.youtube.com" to listOf(".youtube.com", "www.youtube.com"),
                "https://accounts.google.com" to listOf(".google.com", "accounts.google.com"),
                "https://www.google.com" to listOf(".google.com"),
            )) {
                val names = cm.getCookie(url)?.split(';')?.map { it.trim().substringBefore('=') }?.filter { it.isNotEmpty() } ?: continue
                for (n in names) {
                    cm.setCookie(url, "$n=; Max-Age=0; Path=/; Secure")
                    for (d in domains) cm.setCookie(url, "$n=; Max-Age=0; Path=/; Domain=$d; Secure")
                }
            }
            cm.flush()
        }
    }
}
