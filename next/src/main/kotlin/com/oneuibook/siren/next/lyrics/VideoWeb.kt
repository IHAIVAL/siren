package com.oneuibook.siren.next.lyrics

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import com.oneuibook.siren.next.web.PageClient
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * A lyric video's picture read by watching it (user 2026-12-02, "그럼 해결법 찾아", after YouTube refused the video file
 * with HTTP 403 on the phone): the video plays muted on YouTube's own phone page in a WebView that sits behind the app's
 * views, and a script draws the frame on screen into a canvas and hands back its
 * brightness. Nothing is downloaded or kept but the brightness of the frames being read, and no request is made in
 * another app's name: YouTube serves its page and player to a viewer like any browser.
 *
 * The page stays on YouTube (any other address is refused), the script runs only while YouTube's page is shown, and there
 * is no bridge into the app. Adverts are waited out (no frame is taken while one plays). The video plays at [RATE]×; it
 * is paused while the reader is behind. Worker thread; one video at a time.
 */
object VideoWeb {
    private const val RATE = 2.0
    /** The frame is scaled to fit this (the reading models read 360p lines; CI's probe, 2026-12-02). */
    private const val MAX_W = 640
    private const val MAX_H = 360
    private const val BACKLOG = 4
    private const val NO_VIDEO_MS = 25_000L
    private val lock = Any()

    private class Frame(val tMs: Long, val g: VideoOcr.Gray)

    /** The app's activity (set while it lives): the page is played under its views. */
    @Volatile var activity: java.lang.ref.WeakReference<android.app.Activity>? = null

    fun host(): android.app.Activity? = activity?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    /** YouTube's pages only. */
    fun allowed(u: Uri?): Boolean {
        if (u == null || !"https".equals(u.scheme, true)) return false
        val h = (u.host ?: return false).lowercase()
        return h == "m.youtube.com" || h == "www.youtube.com" || h == "youtube.com" || h == "consent.youtube.com"
    }

    /**
     * Plays [videoId] and hands its frames, one per [stepMs] of the video, to [f] on this thread. The frames read, or -1
     * when the page could not be played here (no app window, no WebView); why it stopped goes to [log].
     */
    fun play(videoId: String, stepMs: Long, log: StringBuilder, maxFrames: Int = Int.MAX_VALUE, stopIf: (() -> String?)? = null,
             f: (Long, VideoOcr.Gray) -> Unit): Int {
        if ("robolectric" == Build.FINGERPRINT || Looper.myLooper() == Looper.getMainLooper()) return -1
        if (!Regex("[A-Za-z0-9_-]{3,20}").matches(videoId)) return -1
        if (!com.oneuibook.siren.next.playback.HeavyPages.awaitOpen()) { log.append("watching: held (no new web page now)\n"); return -1 }
        val a = host() ?: run { log.append("watching: the app has no window open\n"); return -1 }
        synchronized(lock) {
            val q = LinkedBlockingQueue<Any>()
            val backlog = AtomicInteger()
            val stop = java.util.concurrent.atomic.AtomicBoolean()
            val holder = arrayOfNulls<WebView>(1)
            VideoOcr.MAIN.post { holder[0] = open(a, videoId, stepMs, q, backlog, stop)?.also {
                com.oneuibook.siren.next.ci.WebPages.opened(com.oneuibook.siren.next.ci.WebPages.YOUTUBE)
                com.oneuibook.siren.next.playback.EventLogs.buds.add("lyric video page started, muted")
            } }
            var frames = 0
            try {
                while (true) {
                    val x = q.poll(40, TimeUnit.SECONDS)
                    if (x == null) { log.append("watching: no frame in 40 s\n"); break }
                    if (x is String) { log.append("watching: ").append(x).append('\n'); break }
                    val fr = x as Frame
                    frames++
                    try { f(fr.tMs, fr.g) } finally { backlog.decrementAndGet() }
                    if (frames >= maxFrames) { log.append("watching: stopped after ").append(frames).append(" frames\n"); break }
                    if (frames % 10 == 0) stopIf?.invoke()?.let { log.append("watching: stopped (").append(it).append(")\n"); break }
                }
            } finally {
                stop.set(true)
                VideoOcr.MAIN.post {
                    holder[0]?.let { w ->
                        com.oneuibook.siren.next.ci.WebPages.closed(com.oneuibook.siren.next.ci.WebPages.YOUTUBE)
                        try { (w.parent as? android.view.ViewGroup)?.removeView(w); w.stopLoading(); w.destroy() } catch (_: Throwable) {}
                    }
                }
            }
            return if (frames == 0 && holder[0] == null) -1 else frames
        }
    }

    /**
     * One look at the page: holds the video ([hold]) or keeps it playing muted at [RATE]×, and when the video has moved
     * on by a step since the last frame, the frame's brightness (base64, one byte a pixel). States: `ok`, `skip` (not a
     * step on yet), `ad`, `wait` (loading), `hold`, `end`, `error` (YouTube's own message), `novideo`, `taint`.
     */
    private fun grab(stepMs: Long, hold: Boolean): String = "(function(){" +
        "var v=document.querySelector('video');if(!v){var er=document.querySelector('.ytp-error,.player-unavailable,.ytm-error-message');" +
        "return JSON.stringify({s:er?'error':'novideo',m:er?(er.innerText||'').substring(0,120):document.title});}" +
        "var p=v.closest?v.closest('.html5-video-player'):null;var ad=!!(p&&p.classList.contains('ad-showing'));" +
        "var t=v.currentTime||0,d=v.duration||0;" +
        "if(" + hold + "){if(!v.paused)v.pause();return JSON.stringify({s:'hold',t:t,d:d});}" +
        "v.muted=true;if(v.paused&&!v.ended){var pr=v.play();if(pr&&pr.catch)pr.catch(function(){});}" +
        "if(ad){var sk=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');if(sk)sk.click();return JSON.stringify({s:'ad',t:t,d:d});}" +
        "if(v.playbackRate!=" + RATE + ")v.playbackRate=" + RATE + ";" +
        // (user 2026-12-02, battery and data) the picture is read at 360p at most: the player asked for that
        "if(!window.__sirenQ){window.__sirenQ=1;try{var mp=document.getElementById('movie_player');" +
        "if(mp&&mp.setPlaybackQualityRange)mp.setPlaybackQualityRange('medium','medium');else if(mp&&mp.setPlaybackQuality)mp.setPlaybackQuality('medium');}catch(e){}}" +
        "if(v.ended||(d>0&&t>=d-0.25))return JSON.stringify({s:'end',t:t,d:d});" +
        "if(!v.videoWidth||v.readyState<2)return JSON.stringify({s:'wait',t:t,d:d});" +
        "if(window.__sirenT!==undefined&&t<window.__sirenT+" + (stepMs / 1000.0) + "&&t>=window.__sirenT)return JSON.stringify({s:'skip',t:t});" +
        "var w=v.videoWidth,h=v.videoHeight,k=Math.min(1," + MAX_W + "/w," + MAX_H + "/h);w=Math.max(1,Math.round(w*k));h=Math.max(1,Math.round(h*k));" +
        "var c=window.__sirenC||(window.__sirenC=document.createElement('canvas'));c.width=w;c.height=h;" +
        "var x=c.getContext('2d',{willReadFrequently:true});var dt;" +
        "try{x.drawImage(v,0,0,w,h);dt=x.getImageData(0,0,w,h).data;}catch(e){return JSON.stringify({s:'taint',m:String(e).substring(0,120)});}" +
        "window.__sirenT=t;var g=new Uint8Array(w*h);for(var i=0,j=0;i<g.length;i++,j+=4)g[i]=(dt[j]*77+dt[j+1]*150+dt[j+2]*29)>>8;" +
        "var s='';for(var o=0;o<g.length;o+=8192)s+=String.fromCharCode.apply(null,g.subarray(o,Math.min(g.length,o+8192)));" +
        "return JSON.stringify({s:'ok',t:t,d:d,w:w,h:h,g:btoa(s)});})()"

    @SuppressLint("SetJavaScriptEnabled")
    private fun open(a: android.app.Activity, videoId: String, stepMs: Long, q: LinkedBlockingQueue<Any>,
                     backlog: AtomicInteger, stop: java.util.concurrent.atomic.AtomicBoolean): WebView? {
        val root = a.takeIf { !it.isFinishing && !it.isDestroyed }?.findViewById<android.view.ViewGroup>(android.R.id.content)
        if (root == null) { q.put("the app has no window open"); return null }
        val w = try { WebView(a) } catch (e: Throwable) { q.put("no WebView"); return null }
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
        s.mediaPlaybackRequiresUserGesture = false   // (muted, as a page's own muted autoplay)
        s.setSupportMultipleWindows(false)
        var started = false
        val t0 = SystemClock.elapsedRealtime()
        var lastVideo = t0
        var lastFrame = t0
        fun finish(why: String) { if (!stop.getAndSet(true)) q.put(why) }
        fun tick() {
            if (stop.get()) return
            val url = w.url
            if (!allowed(url?.let { Uri.parse(it) })) { finish("left YouTube's page ($url)"); return }
            val now = SystemClock.elapsedRealtime()
            if (now - lastFrame > 15 * 60_000L) { finish("no new frame in 15 minutes"); return }
            w.evaluateJavascript(grab(stepMs, backlog.get() >= BACKLOG)) { v ->
                if (stop.get()) return@evaluateJavascript
                val o = try { JSONObject(JSONTokener(v).nextValue() as String) } catch (e: Exception) { null }
                val st = o?.optString("s") ?: ""
                val at = SystemClock.elapsedRealtime()
                when (st) {
                    "ok" -> {
                        lastVideo = at; lastFrame = at
                        val bytes = try { android.util.Base64.decode(o!!.optString("g"), android.util.Base64.DEFAULT) } catch (e: Exception) { null }
                        val gw = o!!.optInt("w"); val gh = o.optInt("h")
                        if (bytes != null && gw > 0 && gh > 0 && bytes.size == gw * gh) {
                            backlog.incrementAndGet()
                            q.put(Frame(Math.round(o.optDouble("t") * 1000), VideoOcr.Gray(gw, gh, bytes)))
                        }
                    }
                    "end" -> { finish("played to the end (" + Math.round(o!!.optDouble("d")) + " s)"); return@evaluateJavascript }
                    "error" -> { finish("YouTube: " + o!!.optString("m").replace('\n', ' ').trim()); return@evaluateJavascript }
                    "taint" -> { finish("the picture could not be read (" + o!!.optString("m") + ")"); return@evaluateJavascript }
                    "skip", "ad", "wait", "hold" -> lastVideo = at
                    else -> if (at - lastVideo > NO_VIDEO_MS) {
                        finish("no video on the page (\"" + (o?.optString("m") ?: "") + "\")"); return@evaluateJavascript
                    }
                }
                VideoOcr.MAIN.postDelayed({ tick() }, if (st == "ok" || st == "skip") 40L else 150L)
            }
        }
        w.webViewClient = object : PageClient() {
            override fun gone(view: WebView) = finish("the page's engine is gone")
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean =
                req == null || !allowed(req.url)
            override fun onPageFinished(view: WebView, u: String?) {
                if (started || stop.get()) return
                started = true
                tick()
            }
        }
        // under the app's views (first child), see-through and out of touch and accessibility: drawn, never seen
        w.alpha = 0f
        w.isFocusable = false
        w.isClickable = false
        w.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        w.setOnTouchListener { _, _ -> true }
        // (a small player: YouTube picks a low picture quality for it, less data and decoding; user 2026-12-02, battery)
        root.addView(w, 0, android.view.ViewGroup.LayoutParams(MAX_W, MAX_H))
        w.loadUrl("https://m.youtube.com/watch?v=$videoId")
        return w
    }
}
