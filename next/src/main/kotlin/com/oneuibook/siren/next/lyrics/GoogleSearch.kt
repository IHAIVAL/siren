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
import java.lang.ref.WeakReference
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Google's results for a lyrics search (ported from the old app, user 12-02 "구글은 안됨?"). Google answers a plain
 * request with a "turn on JavaScript" page, so the search runs in a hidden WebView in the app's window, and the result
 * links are read off the page with a script ([GoogleResults], the PC's too); no bridge into the app. The WebView stays on www.google.com (any other
 * address is refused), loads no images and is thrown away after each search. A robot check, no window, no WebView or
 * no answer in 9 s gives null, and the caller asks Naver and Daum. Worker thread; one search at a time.
 */
object GoogleSearch {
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
            main.post { holder[0] = open(a, GoogleResults.address(q), f)?.also { com.oneuibook.siren.next.ci.WebPages.opened(com.oneuibook.siren.next.ci.WebPages.GOOGLE) } }
            val out = runCatching { f.get(GoogleResults.TIMEOUT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
            main.post { holder[0]?.let { w -> com.oneuibook.siren.next.ci.WebPages.closed(com.oneuibook.siren.next.ci.WebPages.GOOGLE); runCatching { (w.parent as? ViewGroup)?.removeView(w); w.stopLoading(); w.destroy() } } }
            return out
        }
    }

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
                if (u != null && GoogleResults.robotCheck(u)) { f.complete(null); return }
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
        w.evaluateJavascript(GoogleResults.READ) { v ->
            if (f.isDone) return@evaluateJavascript
            val links = GoogleResults.parse(v)
            if (GoogleResults.enough(links, n)) f.complete(links)
            else main.postDelayed({ if (!f.isDone) read(w, f, n + 1) }, GoogleResults.AGAIN_MS)
        }
    }
}
