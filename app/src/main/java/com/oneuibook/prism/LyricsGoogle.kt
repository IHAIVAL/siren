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
import org.json.JSONObject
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
    @Volatile private var lastPage = ""
    @Volatile private var hostRef: java.lang.ref.WeakReference<android.app.Activity>? = null

    /**
     * The app's window, which the search's WebView sits in behind the app's own views: a WebView in no window draws
     * nothing, and Google's phone page puts its results in only as it draws (0.9.81 on the phone: the results page,
     * 56 links on it, none a result).
     */
    @JvmStatic
    fun host(a: android.app.Activity) { hostRef = java.lang.ref.WeakReference(a) }

    /** The app's window for a hidden page ([LyricsVideoWeb] too), or null when none is open. */
    @JvmStatic
    fun hostActivity(): android.app.Activity? = hostRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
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
            lastPage = ""
            lastOutcome = "no answer in " + (if (shown) 60 else TIMEOUT_MS / 1000) + " s"
            Spotify.MAIN.post { holder[0] = open(c, SEARCH + Spotify.enc(q), f) }
            val out = try { f.get(if (shown) 60_000L else TIMEOUT_MS, TimeUnit.MILLISECONDS) } catch (e: Exception) { null }
            if (out != null) lastOutcome = "${out.size} links" + (if (out.isEmpty() && lastPage.isNotEmpty()) " (page $lastPage)" else "")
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

    /**
     * The page's result links as a JSON object string: `l` the links (Google's "/url?q=" redirects unwrapped), first
     * those around a result heading (`h3`, or the phone page's `role="heading"`), else any link off Google inside the
     * results (`#rso`, `#search`, `#main`), else any link off Google on the page; `t` the page title, `u` its address and
     * `n` how many links it has, for the diagnostics when no result is found (0.9.53 on the phone: 0 links, the phone
     * page has no `h3`).
     */
    private const val READ = "(function(){" +
        "function out(a){var h=a.href;try{var u=new URL(h);if(u.hostname.indexOf('google.')>=0&&u.pathname=='/url'){h=u.searchParams.get('q')||u.searchParams.get('url')||'';u=new URL(h);}" +
        "if(u.protocol!='https:'&&u.protocol!='http:')return null;var host=u.hostname;" +
        "if(/(^|\\.)(google\\.[a-z.]+|gstatic\\.com|googleusercontent\\.com|googleadservices\\.com|doubleclick\\.net|blogger\\.com)$/.test(host))return null;" +
        "return h;}catch(e){return null;}}" +
        "function pick(as,head){var o=[];for(var i=0;i<as.length;i++){var a=as[i];" +
        "if(head&&!a.querySelector('h3,[role=heading]')&&!(a.closest&&a.closest('h3,[role=heading]')))continue;" +
        "var h=out(a);if(h&&o.indexOf(h)<0)o.push(h);}return o;}" +
        "var all=document.querySelectorAll('a[href]');var box=document.querySelector('#rso')||document.querySelector('#search')||document.querySelector('#main');" +
        "var l=pick(all,true);if(!l.length&&box)l=pick(box.querySelectorAll('a[href]'),false);if(!l.length)l=pick(all,false);" +
        "var s=[];for(var j=0;j<all.length&&s.length<8;j++){var x=all[j].getAttribute('href')||'';if(x.length>70)x=x.substring(0,70);if(s.indexOf(x)<0&&x.indexOf('#')!=0)s.push(x);}" +
        "return JSON.stringify({l:l,t:document.title||'',u:location.host+location.pathname,n:all.length,r:document.querySelectorAll('#rso a[href],[data-ved] a[href]').length,s:s});})()"

    @SuppressLint("SetJavaScriptEnabled")
    private fun open(c: Context, url: String, f: CompletableFuture<List<String>?>): WebView? {
        val w = try { WebView(hostRef?.get()?.takeIf { viewer == null && !it.isDestroyed } ?: c) } catch (e: Throwable) { broken = true; lastOutcome = "no WebView"; f.complete(null); return null }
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
        val v = viewer
        val root = hostRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }?.findViewById<android.view.ViewGroup>(android.R.id.content)
        if (v != null) v.addView(w, android.view.ViewGroup.LayoutParams(-1, -1))
        else if (root != null) {
            // under the app's views (first child), see-through and out of touch and accessibility: drawn, never seen
            w.alpha = 0f
            w.isFocusable = false
            w.isClickable = false
            w.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            w.setOnTouchListener { _, _ -> true }
            root.addView(w, 0, android.view.ViewGroup.LayoutParams(-1, -1))
        } else {   // no window yet: still a phone-sized page
            val dm = c.resources.displayMetrics
            w.layout(0, 0, dm.widthPixels, dm.heightPixels)
        }
        w.loadUrl(url)
        return w
    }

    /** Reads the links; the page may draw them a moment after it loads, so it looks again a few times. */
    private fun read(w: WebView, f: CompletableFuture<List<String>?>, n: Int) {
        w.evaluateJavascript(READ) { v ->
            if (f.isDone) return@evaluateJavascript
            val (links, page) = answer(v)
            if (links.isNotEmpty() || n >= 9) {
                if (links.isEmpty()) lastPage = page
                f.complete(links)
            }
            else Spotify.MAIN.postDelayed({ if (!f.isDone) read(w, f, n + 1) }, 500)
        }
    }

    /** evaluateJavascript's answer (a JSON string holding [READ]'s object, or a bare array of links) as links. */
    @JvmStatic
    fun parse(v: String?): List<String> = answer(v).first

    /** [READ]'s answer: the links, and a line on the page for the diagnostics ("title · address · N links on it"). */
    private fun answer(v: String?): Pair<List<String>, String> {
        if (v.isNullOrEmpty() || v == "null") return Pair(emptyList(), "no page")
        return try {
            val inner = JSONTokener(v).nextValue() as? String ?: return Pair(emptyList(), "no page")
            val any = JSONTokener(inner).nextValue()
            val a = (any as? JSONArray) ?: (any as? JSONObject)?.optJSONArray("l") ?: JSONArray()
            val links = (0 until a.length()).map { a.getString(it) }.filter { it.startsWith("http") }
            val o = any as? JSONObject
            val page = if (o == null) "" else "\"" + o.optString("t").take(60) + "\" · " + o.optString("u") + " · " + o.optInt("n") +
                " links on it, " + o.optInt("r") + " in results; some: " + (o.optJSONArray("s")?.let { s -> (0 until s.length()).joinToString(" | ") { s.optString(it) } } ?: "")
            Pair(links, page)
        } catch (e: Exception) { Pair(emptyList(), "unreadable answer") }
    }
}
