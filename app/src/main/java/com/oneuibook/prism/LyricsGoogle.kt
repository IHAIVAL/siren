package com.oneuibook.prism

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONTokener
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Google's results for a lyrics search (user 2026-12-02: "구글은 안됨?", after a Tistory post Google listed first was
 * not found). Google answers a plain request with a "turn on JavaScript" page, so the search runs in a hidden WebView the
 * way the phone's browser runs it, and the result links are read off the page with a script; no bridge into the app.
 * The WebView stays on www.google.com (any other address is refused), loads no images and is thrown away after each
 * search. A robot check ("/sorry/"), no WebView, or no answer in time gives null, and the caller asks Naver and Daum.
 * Worker thread; one search at a time.
 */
object LyricsGoogle {
    private const val SEARCH = "https://www.google.com/search?hl=ko&num=10&q="
    private const val TIMEOUT_MS = 9000L

    /** Tests: answers in place of the WebView (query → links, or null for no answer). */
    @JvmField @Volatile var forTest: ((String) -> List<String>?)? = null
    @Volatile private var broken = false
    /** What the last search did ("10 links", "robot check", "no answer in 9 s"…), for the diagnostics. */
    @JvmStatic @Volatile var lastOutcome: String = "not asked"
        private set
    /**
     * Debug (user 2026-12-02, "앱에 그런동작 확인 디버그 세팅을 넣어"): a view the WebView is shown in while it searches,
     * set and cleared on the main thread by an on-device check. While shown, a robot check waits (up to a minute) for
     * the person to answer it.
     */
    @JvmField @Volatile var viewer: android.view.ViewGroup? = null
    private val lock = Any()

    /** The result links for [q], in Google's order; null when Google could not be read. */
    @JvmStatic
    fun search(q: String): List<String>? {
        forTest?.let { val r = it(q); lastOutcome = if (r == null) "no answer" else "${r.size} links"; return r }
        if (broken || "robolectric" == Build.FINGERPRINT) { lastOutcome = "no WebView"; return null }   // (unit tests have none)
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        val c = Img.appContext ?: return null
        synchronized(lock) {
            val f = CompletableFuture<List<String>?>()
            val holder = arrayOfNulls<WebView>(1)
            val shown = viewer != null
            lastOutcome = "no answer in " + (if (shown) 60 else TIMEOUT_MS / 1000) + " s"
            Spotify.MAIN.post { holder[0] = open(c, SEARCH + Spotify.enc(q), f) }
            val out = try { f.get(if (shown) 60_000L else TIMEOUT_MS, TimeUnit.MILLISECONDS) } catch (e: Exception) { null }
            if (out != null) lastOutcome = "${out.size} links"
            Spotify.MAIN.post {
                holder[0]?.let { w ->
                    try { (w.parent as? android.view.ViewGroup)?.removeView(w); w.stopLoading(); w.destroy() } catch (_: Throwable) {}
                }
            }
            return out
        }
    }

    /** True when no search can run here (unit tests), so the diagnostic does not name Google. */
    @JvmStatic
    fun untried(): Boolean = forTest == null && (broken || "robolectric" == Build.FINGERPRINT)

    /** www.google.com only. */
    @JvmStatic
    fun allowed(u: Uri?): Boolean = u != null && "https".equals(u.scheme, true) && "www.google.com".equals(u.host, true)

    /** The page's result headings' links (Google's "/url?q=" redirects unwrapped), as a JSON array string. */
    private const val READ = "(function(){var o=[];var as=document.querySelectorAll('a[href]');" +
        "for(var i=0;i<as.length;i++){var a=as[i];if(!a.querySelector('h3'))continue;var h=a.href;" +
        "try{var u=new URL(h);if(u.hostname.indexOf('google.')>=0&&u.pathname=='/url'){h=u.searchParams.get('q')||u.searchParams.get('url')||'';}}catch(e){}" +
        "if(h&&h.indexOf('http')==0&&h.indexOf('google.')<0&&o.indexOf(h)<0)o.push(h);}" +
        "return JSON.stringify(o);})()"

    @SuppressLint("SetJavaScriptEnabled")
    private fun open(c: Context, url: String, f: CompletableFuture<List<String>?>): WebView? {
        val w = try { WebView(c) } catch (e: Throwable) { broken = true; lastOutcome = "no WebView"; f.complete(null); return null }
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
        s.blockNetworkImage = true
        s.mediaPlaybackRequiresUserGesture = true
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean =
                req == null || !allowed(req.url)
            override fun onPageFinished(view: WebView, u: String?) {
                if (f.isDone) return
                if (u != null && u.contains("/sorry/")) {   // the robot check
                    lastOutcome = "robot check"
                    if (viewer == null) f.complete(null)
                    return
                }
                read(view, f, 0)
            }
        }
        viewer?.addView(w, android.view.ViewGroup.LayoutParams(-1, -1))
        w.loadUrl(url)
        return w
    }

    /** Reads the links; the page may draw them a moment after it loads, so it looks again a few times. */
    private fun read(w: WebView, f: CompletableFuture<List<String>?>, n: Int) {
        w.evaluateJavascript(READ) { v ->
            if (f.isDone) return@evaluateJavascript
            val links = parse(v)
            if (links.isNotEmpty() || n >= 5) f.complete(links)
            else Spotify.MAIN.postDelayed({ if (!f.isDone) read(w, f, n + 1) }, 500)
        }
    }

    /** evaluateJavascript's answer (a JSON string holding a JSON array) as links. */
    @JvmStatic
    fun parse(v: String?): List<String> {
        if (v.isNullOrEmpty() || v == "null") return emptyList()
        return try {
            val inner = JSONTokener(v).nextValue() as? String ?: return emptyList()
            val a = JSONArray(inner)
            (0 until a.length()).map { a.getString(it) }.filter { it.startsWith("http") }
        } catch (e: Exception) { emptyList() }
    }
}
