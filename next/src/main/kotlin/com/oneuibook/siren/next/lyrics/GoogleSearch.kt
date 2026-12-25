package com.oneuibook.siren.next.lyrics

import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import com.oneuibook.siren.next.web.PageClient
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.lang.ref.WeakReference
import java.net.URLEncoder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Google's results for a lyrics search (ported from the old app, user 12-02 "구글은 안됨?"). Google answers a plain
 * request with a "turn on JavaScript" page, so the search runs in a hidden WebView in the app's window, and the result
 * links are read off the page with a script; no bridge into the app. The WebView stays on www.google.com (any other
 * address is refused), loads no images and is thrown away after each search. A robot check, no window, no WebView or
 * no answer in 9 s gives null, and the caller asks Naver and Daum. Worker thread; one search at a time.
 */
object GoogleSearch {
    private const val SEARCH = "https://www.google.com/search?hl=ko&num=10&q="
    private const val TIMEOUT_MS = 9000L
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    @Volatile private var broken = false
    @Volatile private var hostRef: WeakReference<Activity>? = null

    /** The app's window: a WebView in no window draws nothing, and Google's phone page fills its results as it draws. */
    fun host(a: Activity?) { hostRef = a?.let { WeakReference(it) } }

    fun allowed(u: Uri?): Boolean = u != null && "https".equals(u.scheme, true) && "www.google.com".equals(u.host, true)

    /** The result links for [q], in Google's order; null when Google could not be read. */
    fun search(q: String): List<String>? {
        if (broken || "robolectric" == Build.FINGERPRINT || Looper.myLooper() == Looper.getMainLooper()) return null
        // (2.0.1 b69 P2: not while a song starts in the in-app player; the lyrics probe "웹 조회" holds it all)
        if (!com.oneuibook.siren.next.playback.HeavyPages.awaitOpen()) return null
        val a = hostRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed } ?: return null
        synchronized(lock) {
            val f = CompletableFuture<List<String>?>()
            val holder = arrayOfNulls<WebView>(1)
            main.post { holder[0] = open(a, SEARCH + URLEncoder.encode(q, "UTF-8"), f)?.also { com.oneuibook.siren.next.ci.WebPages.opened(com.oneuibook.siren.next.ci.WebPages.GOOGLE) } }
            val out = runCatching { f.get(TIMEOUT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
            main.post { holder[0]?.let { w -> com.oneuibook.siren.next.ci.WebPages.closed(com.oneuibook.siren.next.ci.WebPages.GOOGLE); runCatching { (w.parent as? ViewGroup)?.removeView(w); w.stopLoading(); w.destroy() } } }
            return out
        }
    }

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
    private fun open(a: Activity, url: String, f: CompletableFuture<List<String>?>): WebView? {
        val w = try { WebView(a) } catch (e: Throwable) { broken = true; f.complete(null); return null }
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
        w.webViewClient = object : PageClient() {
            override fun gone(view: WebView) { f.complete(null) }
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean = req == null || !allowed(req.url)
            override fun onPageFinished(view: WebView, u: String?) {
                if (f.isDone) return
                if (u != null && "/sorry/" in u) { f.complete(null); return }   // the robot check: never answered by the app
                read(view, f, 0)
            }
        }
        // under the app's views, see-through and out of touch and accessibility: drawn, never seen
        val root = a.findViewById<ViewGroup>(android.R.id.content)
        w.alpha = 0f
        w.isFocusable = false
        w.isClickable = false
        w.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        w.setOnTouchListener { _, _ -> true }
        root.addView(w, 0, ViewGroup.LayoutParams(-1, -1))
        w.loadUrl(url)
        return w
    }

    /** Reads the links; the page may draw them a moment after it loads, so it looks again a few times. */
    private fun read(w: WebView, f: CompletableFuture<List<String>?>, n: Int) {
        w.evaluateJavascript(READ) { v ->
            if (f.isDone) return@evaluateJavascript
            val links = parse(v)
            if (links.isNotEmpty() || n >= 9) f.complete(links)
            else main.postDelayed({ if (!f.isDone) read(w, f, n + 1) }, 500)
        }
    }

    /** evaluateJavascript's answer (a JSON string holding [READ]'s object, or a bare array of links) as links. */
    fun parse(v: String?): List<String> {
        if (v.isNullOrEmpty() || v == "null") return emptyList()
        return runCatching {
            val inner = JSONTokener(v).nextValue() as? String ?: return emptyList()
            val any = JSONTokener(inner).nextValue()
            val arr = (any as? JSONArray) ?: (any as? JSONObject)?.optJSONArray("l") ?: JSONArray()
            (0 until arr.length()).map { arr.getString(it) }.filter { it.startsWith("http") }
        }.getOrDefault(emptyList())
    }
}
