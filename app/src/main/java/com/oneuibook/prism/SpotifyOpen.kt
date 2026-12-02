package com.oneuibook.prism

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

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
 */
object SpotifyOpen {
    const val PREF = "spotify_open_fallback"
    private const val HOME = "https://open.spotify.com/"
    private const val QUERY = "https://api-partner.spotify.com/pathfinder/v2/query"
    /** The page is let go after this long without a question (it holds a whole web app in memory). */
    private const val IDLE_MS = 10 * 60 * 1000L

    @Volatile private var web: WebView? = null
    @Volatile private var ready = false
    @Volatile private var broken: String? = null
    @Volatile private var nonce = newNonce()
    @Volatile private var lastUse = 0L
    private val seq = AtomicInteger()
    private val answers = ConcurrentHashMap<Int, CompletableFuture<Pair<Int, String>>>()
    private val slots = Semaphore(2, true)
    private val readyWait = ArrayList<CompletableFuture<Boolean>>()

    /** Operation hashes the page used last (learned from its own queries), saved so a later start knows them. */
    private val hashes = ConcurrentHashMap<String, String>()

    @JvmStatic fun enabled(): Boolean {
        val p = Spotify.prefs ?: return false
        return p.getBoolean(PREF, true)
    }

    /** Fallback can be tried for this request: a catalog GET, switched on, not in tests. */
    @JvmStatic fun handles(path: String?): Boolean =
        enabled() && Spotify.fixtures == null && Img.appContext != null && SpotifyOpenMap.handles(path)

    /** Fallback is on and has not failed for good this run (screens that wait for Spotify's wait can go on instead). */
    @JvmStatic fun usable(): Boolean =
        enabled() && Spotify.fixtures == null && broken == null && Img.appContext != null && System.currentTimeMillis() >= failedUntil

    /**
     * The answer for a developer-API catalog [path], in that API's shape, or null (not a path it knows, the page did not
     * come up, or the query failed). Blocks: call off the main thread only.
     */
    @JvmStatic fun get(path: String): JSONObject? {
        if (!handles(path) || Looper.myLooper() == Looper.getMainLooper()) return null
        val plan = SpotifyOpenMap.plan(path) ?: return null
        lastUse = System.currentTimeMillis()
        if (!awaitReady(30_000)) return null
        val parts = ArrayList<JSONObject>()
        for (q in plan.queries) {
            val raw = query(q.op, q.vars, q.learnPath) ?: return null
            parts.add(raw)
        }
        return try { plan.build(parts) } catch (e: Exception) { null }
    }

    // ------------------------------------------------------------------ queries

    private fun hashFor(op: String): String? = hashes[op] ?: savedHash(op) ?: SpotifyOpenMap.DEFAULT_HASHES[op]

    private fun query(op: String, vars: JSONObject, learnPath: String?): JSONObject? {
        var learned = false
        var restarted = false
        while (true) {
            var hash = hashFor(op)
            if (hash == null) {
                if (learned || learnPath == null || !learn(op, learnPath)) return null
                learned = true
                hash = hashFor(op) ?: return null
            }
            val (code, text) = send(op, hash, vars) ?: return null
            if (code == 401 || code == 403) {
                // the page's session ran out: the page starts again and gets a new one
                if (restarted) return null
                restarted = true
                restart()
                if (!awaitReady(30_000)) return null
                continue
            }
            if (code == 429) { coolUntil = System.currentTimeMillis() + 60_000; return null }
            val o = try { JSONObject(text) } catch (e: Exception) { return null }
            if (o.optJSONObject("data") == null) {
                // an old hash (Spotify changed the query): the page goes where it asks this query itself, to learn the new one
                if (!learned && learnPath != null && text.contains("PersistedQuery", true)) {
                    learned = true
                    hashes.remove(op)
                    forgetHash(op)
                    if (learn(op, learnPath)) continue
                }
                return null
            }
            return o
        }
    }

    @Volatile private var coolUntil = 0L

    private fun send(op: String, hash: String, vars: JSONObject): Pair<Int, String>? {
        if (System.currentTimeMillis() < coolUntil) return null
        if (!slots.tryAcquire(20, TimeUnit.SECONDS)) return null
        try {
            val id = seq.incrementAndGet()
            val f = CompletableFuture<Pair<Int, String>>()
            answers[id] = f
            val body = JSONObject().put("variables", vars).put("operationName", op)
                .put("extensions", JSONObject().put("persistedQuery", JSONObject().put("version", 1).put("sha256Hash", hash)))
            val js = "window.__sirenQ && window.__sirenQ(" + id + "," + JSONObject.quote(nonce) + "," +
                JSONObject.quote(QUERY) + "," + JSONObject.quote(body.toString()) + ")"
            Spotify.MAIN.post {
                val w = web
                if (w == null) f.complete(Pair(0, "")) else w.evaluateJavascript(js, null)
            }
            return try { f.get(20, TimeUnit.SECONDS) } catch (e: Exception) { null } finally { answers.remove(id) }
        } finally {
            slots.release()
        }
    }

    /**
     * Sends the page to [path] (where it runs [op] itself) and waits until it has, so its hash is known: first inside the
     * page (its own router, the session stays), then as a new page load.
     */
    private fun learn(op: String, path: String): Boolean {
        val w = web ?: return false
        val had = hashes[op]
        fun waitFor(ms: Long): Boolean {
            val until = System.currentTimeMillis() + ms
            while (System.currentTimeMillis() < until) {
                Thread.sleep(400)
                val h = hashes[op]
                if (h != null && h != had) return true
            }
            return false
        }
        Spotify.MAIN.post { w.evaluateJavascript(go(path), null) }
        if (waitFor(12_000)) return true
        Spotify.MAIN.post { if (web === w) w.loadUrl(HOME.trimEnd('/') + path) }
        if (!waitFor(20_000)) return false
        awaitReady(15_000)
        return true
    }

    /** The page's own router to [path] (as a click on a link would). */
    private fun go(path: String): String =
        "try{history.pushState({},'',${JSONObject.quote(path)});window.dispatchEvent(new PopStateEvent('popstate',{state:{}}));}catch(e){}"

    private fun savedHash(op: String): String? = Spotify.prefs?.getString("open_hash_$op", null)?.also { hashes[op] = it }
    private fun forgetHash(op: String) { Spotify.prefs?.edit()?.remove("open_hash_$op")?.apply() }

    // ------------------------------------------------------------------ the page

    /** The page did not come up: asked again only after this (so screens do not wait half a minute each time). */
    @Volatile private var failedUntil = 0L

    private fun awaitReady(ms: Long): Boolean {
        if (ready && web != null) return true
        if (broken != null || System.currentTimeMillis() < failedUntil) return false
        val f = CompletableFuture<Boolean>()
        synchronized(readyWait) { readyWait.add(f) }
        Spotify.MAIN.post { if (web == null) start() else checkReady(0) }
        val ok = try { f.get(ms, TimeUnit.MILLISECONDS) } catch (e: Exception) { false }
        if (!ok) failedUntil = System.currentTimeMillis() + 5 * 60_000L
        return ok
    }

    private fun settle(ok: Boolean) {
        val l = synchronized(readyWait) { ArrayList(readyWait).also { readyWait.clear() } }
        for (f in l) f.complete(ok)
    }

    /** open.spotify.com only, as the top page (its sign-in and every other site are refused). */
    @JvmStatic fun shouldAllowNavigation(u: Uri?): Boolean =
        u != null && "https".equals(u.scheme, true) && "open.spotify.com".equals(u.host, true)

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun start() {
        val c = Img.appContext ?: run { settle(false); return }
        val w = try { WebView(c) } catch (e: Throwable) { broken = "webview"; settle(false); return }
        web = w
        ready = false
        nonce = newNonce()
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
        s.userAgentString = AppleMusic.desktopUa(s.userAgentString)
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean =
                req == null || !shouldAllowNavigation(req.url)
            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                view.evaluateJavascript(HOOK, null)
            }
            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript(HOOK, null)
            }
        }
        w.addJavascriptInterface(Bridge(), "SirenOpen")
        w.loadUrl(HOME)
        checkReady(0)
        scheduleIdle()
    }

    /** Looks every half second for the page's session (its first own query carries it), up to 30 s. */
    private fun checkReady(n: Int) {
        val w = web ?: return
        // (the session token is enough: on CI the page's queries answered the same without its client-token)
        w.evaluateJavascript(HOOK + ";(window.__siren && window.__siren.auth) ? 'y' : 'n'") { v ->
            if (web !== w) return@evaluateJavascript
            if (v != null && v.contains("y")) { ready = true; settle(true); return@evaluateJavascript }
            if (n >= 60) { settle(false); return@evaluateJavascript }
            // (its first queries may have gone out before the watch was in: a search page makes it ask again)
            if (n == 16) w.evaluateJavascript(go("/search"), null)
            Spotify.MAIN.postDelayed({ checkReady(n + 1) }, 500)
        }
    }

    private fun restart() {
        val f = CompletableFuture<Boolean>()
        Spotify.MAIN.post { stop(); f.complete(true) }
        try { f.get(5, TimeUnit.SECONDS) } catch (_: Exception) {}
    }

    private fun scheduleIdle() {
        Spotify.MAIN.postDelayed({
            if (web == null) return@postDelayed
            if (System.currentTimeMillis() - lastUse > IDLE_MS && answers.isEmpty()) stop() else scheduleIdle()
        }, 60_000)
    }

    private fun stop() {
        val w = web ?: return
        web = null
        ready = false
        nonce = newNonce()
        try { w.stopLoading(); w.removeJavascriptInterface("SirenOpen"); w.destroy() } catch (_: Exception) {}
        for (f in answers.values) f.complete(Pair(0, ""))
    }

    private fun newNonce(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING)
    }

    @JvmStatic fun verifyNonce(candidate: String?): Boolean =
        candidate != null && MessageDigest.isEqual(nonce.toByteArray(Charsets.UTF_8), candidate.toByteArray(Charsets.UTF_8))

    private class Bridge {
        /** A query's answer (status, body). */
        @JavascriptInterface fun answer(n: String?, id: Int, status: Int, body: String?) {
            if (!verifyNonce(n)) return
            answers[id]?.complete(Pair(status, body ?: ""))
        }

        /** The page ran a query itself: its operation name and hash (no tokens pass here). */
        @JavascriptInterface fun learned(n: String?, op: String?, hash: String?) {
            if (!verifyNonce(n) || op.isNullOrEmpty() || hash == null || !hash.matches(Regex("[0-9a-f]{64}"))) return
            if (hashes[op] == hash) return
            hashes[op] = hash
            Spotify.prefs?.edit()?.putString("open_hash_$op", hash)?.apply()
        }
    }

    /**
     * Watches the page's own pathfinder requests for its session headers (kept in the page) and the hashes of its
     * queries (told to the app), and adds the call the app uses to ask a query with those headers.
     */
    private val HOOK: String
        get() = """
(function(){
  if (window.__siren) { window.__siren.n = ${JSONObject.quote(nonce)}; return; }
  var S = window.__siren = { auth: null, ct: null, hdr: {}, n: ${JSONObject.quote(nonce)} };
  function take(get, body) {
    try {
      var a = get('authorization'); if (a) S.auth = a;
      var c = get('client-token'); if (c) S.ct = c;
      ['app-platform', 'spotify-app-version', 'accept-language'].forEach(function (k) { var v = get(k); if (v) S.hdr[k] = v; });
      if (typeof body === 'string' && body.indexOf('persistedQuery') >= 0) {
        var j = JSON.parse(body);
        if (j.operationName && j.extensions && j.extensions.persistedQuery && window.SirenOpen)
          SirenOpen.learned(S.n, j.operationName, j.extensions.persistedQuery.sha256Hash);
      }
    } catch (e) {}
  }
  function getter(h) {
    return function (k) {
      if (!h) return null;
      if (typeof h.get === 'function') return h.get(k);
      for (var x in h) if (x.toLowerCase() === k) return h[x];
      return null;
    };
  }
  var of = window.fetch;
  S.fetch = of;
  window.fetch = function (i, init) {
    try {
      var url = typeof i === 'string' ? i : (i && i.url) || '';
      if (url.indexOf('pathfinder') >= 0) {
        take(getter((init && init.headers) || (i && i.headers)), init && init.body);
        if (i && typeof i !== 'string' && i.clone && !(init && init.body)) {
          i.clone().text().then(function (t) { take(function () { return null; }, t); }).catch(function () {});
        }
      }
    } catch (e) {}
    return of.apply(this, arguments);
  };
  var oo = XMLHttpRequest.prototype.open, sh = XMLHttpRequest.prototype.setRequestHeader, sd = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function (m, u) { this.__sp = String(u).indexOf('pathfinder') >= 0; this.__h = {}; return oo.apply(this, arguments); };
  XMLHttpRequest.prototype.setRequestHeader = function (k, v) { if (this.__sp) this.__h[String(k).toLowerCase()] = v; return sh.apply(this, arguments); };
  XMLHttpRequest.prototype.send = function (b) { if (this.__sp) take(getter(this.__h), b); return sd.apply(this, arguments); };
  window.__sirenQ = function (id, n, url, body) {
    if (n !== S.n) return;
    var h = { 'content-type': 'application/json;charset=UTF-8', 'accept': 'application/json', 'authorization': S.auth };
    if (S.ct) h['client-token'] = S.ct;
    for (var k in S.hdr) h[k] = S.hdr[k];
    S.fetch.call(window, url, { method: 'POST', headers: h, body: body })
      .then(function (r) { return r.text().then(function (t) { SirenOpen.answer(n, id, r.status, t); }); })
      .catch(function (e) { SirenOpen.answer(n, id, 0, String(e)); });
  };
})();
""".trimIndent()
}
