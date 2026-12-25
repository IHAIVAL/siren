package com.oneuibook.siren.next.spotify

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.util.TypedValue
import android.widget.TextView
import android.graphics.drawable.GradientDrawable
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.widget.FrameLayout
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import com.oneuibook.siren.next.web.PageClient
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
 *
 * Signed in (user 2026-12-02 chose "웹 플레이어로 넓히기", after the daily quota proved to be the account's, not each
 * developer app's): the user signs in to Spotify's own sign-in page once in [signIn]; the page then has the user's own
 * session (its cookies, kept by the WebView like any browser's), and the user's library and playlists are read the same
 * way while the developer API waits. Only reading: saving, following and playback stay with the developer API.
 *
 * Siren Next (PORT_PLAN P6): ported as it is from 0.20.0; the app hands it its context and settings once ([init]), and
 * [SpotifyBrowse] asks it through [WebCatalog]. Off in the unit tests and the emulator checks' build (made-up Spotify).
 */
object SpotifyOpen : WebCatalog {
    const val PREF = "spotify_open_fallback"
    private const val HOME = "https://open.spotify.com/"
    private const val QUERY = "https://api-partner.spotify.com/pathfinder/v2/query"
    /**
     * The page is let go after this long without a question (it holds a whole web app in memory), but never while the
     * app is on screen ([foreground], API_MIN_PLAN B1).
     */
    private const val IDLE_MS = 10 * 60 * 1000L

    @Volatile private var web: WebView? = null
    @Volatile private var ready = false
    /** When the page last came up. */
    @Volatile private var readyAt = 0L
    @Volatile private var broken: String? = null
    @Volatile private var nonce = newNonce()
    @Volatile private var lastUse = 0L
    /** The app is on screen (B1): the page is started with it and not let go. */
    @Volatile private var onScreen = false
    private val seq = AtomicInteger()
    private val answers = ConcurrentHashMap<Int, CompletableFuture<Pair<Int, String>>>()
    private val slots = Semaphore(2, true)
    private val readyWait = ArrayList<CompletableFuture<Boolean>>()

    /** Operation hashes the page used last (learned from its own queries), saved so a later start knows them. */
    private val hashes = ConcurrentHashMap<String, String>()

    /** The variables the page itself last sent with each query: what the app asks starts from them (see [merged]). */
    private val templates = ConcurrentHashMap<String, String>()

    /** Why the last answer could not be read (operation, error, the answer's keys without values): for the self test. */
    @JvmStatic @Volatile var lastFailure: String? = null

    private val MAIN = Handler(Looper.getMainLooper())
    @Volatile private var appContext: Context? = null
    @Volatile private var prefs: SharedPreferences? = null
    /** Off: the unit tests (no web page to ask) and the emulator checks' build (its Spotify is made up, see ci/Ci.kt). */
    @Volatile private var off = "robolectric" == Build.FINGERPRINT

    /** Once, from the app: where the page runs and where the learned queries and the switch are kept. */
    @JvmStatic fun init(c: Context, p: SharedPreferences, ci: Boolean) {
        appContext = c.applicationContext
        prefs = p
        if (ci) off = true
    }

    /** The web player's sign-in is asked for (browse/WebGate): switched on, a real app (not the emulator checks). */
    @JvmStatic fun required(): Boolean = enabled() && !off && appContext != null

    /** 3.15.0: left out for a frame record (look/Without.WEB_PAGE, never kept): as with the setting off, and no page is up. */
    @Volatile private var leftOut = false

    /** Main thread. Back again, the page comes up as after coming on screen. */
    fun leaveOut(out: Boolean) {
        if (out == leftOut) return
        leftOut = out
        if (out) { settle(false); stop() } else if (onScreen) foreground(true)
    }

    @JvmStatic fun enabled(): Boolean {
        val p = prefs ?: return false
        if (leftOut) return false
        return p.getBoolean(PREF, true)
    }

    /** Fallback can be tried for this request: a catalog GET (or, signed in, a library one), switched on, not in tests. */
    override fun handles(path: String): Boolean {
        if (!enabled() || off || appContext == null) return false
        val plan = SpotifyOpenMap.plan(path) ?: return false
        return !plan.signIn || signedIn()
    }

    /** Fallback is on and has not failed for good this run (screens that wait for Spotify's wait can go on instead). */
    override fun usable(): Boolean =
        enabled() && !off && broken == null && appContext != null && System.currentTimeMillis() >= failedUntil

    /**
     * The answer for a developer-API catalog [path], in that API's shape, or null (not a path it knows, the page did not
     * come up, or the query failed). Blocks: call off the main thread only.
     */
    @JvmStatic fun get(path: String): JSONObject? = get(path, false)

    override fun ask(path: String, quick: Boolean): JSONObject? = get(path, quick)

    override fun radio(seedUri: String): String? = radioPlaylist(seedUri)

    /**
     * B2 (API_MIN_PLAN): the page asked first, as [get] quick, but a page that is still coming up is waited for up to [ms]
     * (its first own queries teach it the hashes); null then, and the caller asks the developer API. The page failing
     * to come up in that time is not taken as a failure (a slow start is not a broken page).
     */
    override fun askSoon(path: String, ms: Long): JSONObject? {
        if (!handles(path) || Looper.myLooper() == Looper.getMainLooper()) return null
        val plan = SpotifyOpenMap.plan(path) ?: return null
        val until = System.currentTimeMillis() + ms
        lastUse = System.currentTimeMillis()
        if (!ready || web == null) {
            warm()
            while (!(ready && web != null)) {
                if (broken != null || System.currentTimeMillis() >= until || System.currentTimeMillis() < failedUntil) return null
                Thread.sleep(150)
            }
        }
        while (plan.queries.any { hashFor(it.op) == null }) {
            if (!waitingForHash(plan) || System.currentTimeMillis() >= until) return null
            Thread.sleep(150)
        }
        return get(path, true)
    }

    override fun ready(path: String): Boolean = handles(path) && usable() && ready && web != null &&
        SpotifyOpenMap.plan(path)?.queries?.all { hashFor(it.op) != null } == true

    @Volatile private var warmedAt = 0L

    override fun waits(path: String): Boolean {
        if (!handles(path) || broken != null || System.currentTimeMillis() < failedUntil) return false
        val plan = SpotifyOpenMap.plan(path) ?: return false
        lastUse = System.currentTimeMillis()
        if (!ready || web == null) {
            // (asked again and again while waiting: the start is asked for once a second, [warm] may put it off)
            if (lastUse - warmedAt > 1_000) { warmedAt = lastUse; warm() }
            return true
        }
        return plan.queries.any { hashFor(it.op) == null } && waitingForHash(plan)
    }

    /**
     * A hash [plan] lacks may still come: the page started a moment ago (its own first queries are coming in), or the
     * start-up learning (B3) is on one of its queries.
     */
    private fun waitingForHash(plan: SpotifyOpenMap.Plan): Boolean =
        System.currentTimeMillis() - readyAt < 4_000 || plan.queries.any { it.op in learning }

    /**
     * [quick] (the web player asked first, before the developer API; user 2026-12-02 "앨범커버 로딩이 안된다": screens
     * waited on a page still starting or learning its queries): only when the page is already up and knows every query
     * the path needs, otherwise null at once (the page is started for next time) and the caller asks the developer API.
     */
    @JvmStatic fun get(path: String, quick: Boolean): JSONObject? {
        if (!handles(path) || Looper.myLooper() == Looper.getMainLooper()) return null
        val plan = SpotifyOpenMap.plan(path) ?: return null
        lastUse = System.currentTimeMillis()
        if (quick) {
            if (!ready || web == null) { warm(); return null }
            if (plan.queries.any { hashFor(it.op) == null }) return null
        } else if (!awaitReady(30_000)) return null
        val parts = ArrayList<JSONObject>()
        for (q in plan.queries) {
            val raw = query(q.op, merged(q), if (quick) null else q.learnPath, quick)
            if (raw == null) { lastFailure = q.op + ": no answer"; return null }
            parts.add(raw)
        }
        val out = try { plan.build(parts) } catch (e: Exception) {
            lastFailure = plan.queries.joinToString(",") { it.op } + ": " + e.javaClass.simpleName + " " + e.message + "\n" +
                parts.joinToString("\n") { SpotifyOpenMap.skeleton(it, 6).take(1500) }
            return null
        }
        // (a list whose rows came out without names would show as blank cards and be saved: not taken)
        if (!SpotifyOpenMap.sane(out)) {
            lastFailure = plan.queries.joinToString(",") { it.op } + ": rows without names\n" +
                parts.joinToString("\n") { SpotifyOpenMap.skeleton(it, 7).take(1500) }
            return null
        }
        return out
    }

    /**
     * B1 (API_MIN_PLAN, "웹 페이지를 앱 시작 때 띄우지 않음": the first wave of every screen went to the developer API
     * while the page was only starting): on screen, the page is started at once and kept up; off screen, the idle rule.
     */
    override fun foreground(on: Boolean) {
        onScreen = on
        if (!on) return
        lastUse = System.currentTimeMillis()
        // (speed plan S2-1: not in the app's first frames, which home draws from kept answers; a question that needs the
        // page before then starts it at once ([get], [askSoon]))
        if (!off && appContext != null) MAIN.postDelayed({ if (onScreen) warm() }, WARM_AFTER_MS)
    }

    /** After coming on screen, the page is started this much later (speed plan S2-1). */
    private const val WARM_AFTER_MS = 2_500L

    /** Starts the page in the background (for a later question), unless it is up, starting or failed lately. */
    private fun warm() {
        if (web != null || broken != null || System.currentTimeMillis() < failedUntil || !enabled()) return
        // (2.0.1 b69 P2: not while a song starts in the in-app player: tried again when it has played 5 s)
        val hold = com.oneuibook.siren.next.playback.HeavyPages.holdLeft()
        if (hold > 0) { MAIN.postDelayed({ warm() }, hold + 50); return }
        MAIN.post { if (web == null && !leftOut) start() }
    }

    /**
     * The variables for [q]: those the page itself last sent with this query (so a field Spotify adds is sent too), or the
     * plan's defaults when the page has not run it yet, with the plan's own values over them.
     */
    private fun merged(q: SpotifyOpenMap.Q): JSONObject {
        val t = (templates[q.op] ?: prefs?.getString("open_vars_" + q.op, null))?.let {
            try { JSONObject(it) } catch (_: Exception) { null }
        }
        val out = t ?: q.defaults?.let { JSONObject(it.toString()) } ?: JSONObject()
        val k = q.vars.keys()
        while (k.hasNext()) { val n = k.next(); out.put(n, q.vars.get(n)) }
        return out
    }

    // ------------------------------------------------------------------ queries

    private fun hashFor(op: String): String? = hashes[op] ?: savedHash(op) ?: SpotifyOpenMap.DEFAULT_HASHES[op]

    private fun query(op: String, vars: JSONObject, learnPath: String?, quick: Boolean = false): JSONObject? {
        var learned = false
        var restarted = quick
        while (true) {
            var hash = hashFor(op)
            if (hash == null) {
                // (B3: a query the page could not be made to run is not tried again for a while: each try held the
                // screen 32 s, four library lists 128 s in the 12-04 device report)
                if (System.currentTimeMillis() - (learnFailed[op] ?: 0L) < LEARN_AGAIN_MS) { lastFailure = "$op: not learned"; return null }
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

    // ------------------------------------------------------------------ radio (user 2026-12-02, "곡·아티스트 라디오" pick)

    /** Spotify's own "radio" playlist maker, as the web player's "Go to song radio" asks it. Nothing else is asked there. */
    private const val RADIO = "https://spclient.wg.spotify.com/inspiredby-mix/v2/seed_to_playlist/"
    private val SEED = Regex("spotify:(track|artist|album|playlist):[A-Za-z0-9]{22}")

    /** The URL asked for [seedUri]'s radio, or null for anything but a song, artist, album or playlist id. */
    @JvmStatic fun radioUrl(seedUri: String?): String? =
        if (seedUri != null && SEED.matches(seedUri)) "$RADIO$seedUri?response-format=json" else null

    /**
     * The id of the radio playlist Spotify makes for [seedUri] (a song or an artist), asked from inside the web player's
     * page with its own session as the page itself does; null when the page cannot (not up, refused, no answer). Blocks:
     * off the main thread only.
     */
    @JvmStatic fun radioPlaylist(seedUri: String?): String? {
        val url = radioUrl(seedUri) ?: return null
        if (!usable() || Looper.myLooper() == Looper.getMainLooper()) return null
        lastUse = System.currentTimeMillis()
        if (!awaitReady(30_000)) return null
        val (code, text) = send { id ->
            "window.__sirenG && window.__sirenG(" + id + "," + JSONObject.quote(nonce) + "," + JSONObject.quote(url) + ")"
        } ?: return null
        if (code != 200) { lastFailure = "radio: $code"; return null }
        return SpotifyOpenMap.radioId(text) ?: run { lastFailure = "radio: no playlist in the answer"; null }
    }

    // ------------------------------------------------------------------ Canvas (docs/CANVAS_PLAN.md 2.1)

    /** Why the last Canvas question got no answer (status, the answer's keys), for the self test's `canvas:` line. */
    @JvmStatic @Volatile var canvasNote: String? = null

    /** Whether Canvas can be asked now: the page is switched on and allowed here (not in the tests or the CI build). */
    @JvmStatic fun canvasUsable(): Boolean = usable()

    /**
     * Spotify's looping clip for the song [trackUri] ("spotify:track:<id>"), asked with the page's own session as it asks
     * it on its playing screen (G1), or null when it could not be asked (page not up, refused, an error: asked again
     * later). An answer whose [SpotifyOpenMap.CanvasAnswer.url] is null: the song has none. An old hash is learned again
     * from the page's own scripts (G2): the hidden page never opens the playing screen, so it never asks this itself.
     * Blocks: off the main thread only.
     */
    @JvmStatic fun canvas(trackUri: String): SpotifyOpenMap.CanvasAnswer? {
        if (!SpotifyOpenMap.canvasUri(trackUri) || !usable() || Looper.myLooper() == Looper.getMainLooper()) return null
        lastUse = System.currentTimeMillis()
        if (!awaitReady(30_000)) { canvasNote = "page not ready"; return null }
        val vars = JSONObject().put("trackUri", trackUri)
        var relearned = false
        while (true) {
            val hash = hashFor("canvas") ?: return null
            val (code, text) = send("canvas", hash, vars) ?: run { canvasNote = "no answer"; return null }
            if (code == 429) { coolUntil = System.currentTimeMillis() + 60_000; canvasNote = "429"; return null }
            val a = if (code == 200) SpotifyOpenMap.canvasAnswer(text) else null
            if (a != null) {
                canvasNote = "ok " + (if (a.url != null) "clip " + (Uri.parse(a.url).host ?: "?")
                    else if (a.raw.isNotEmpty()) "not a video: " + (Uri.parse(a.raw).host ?: "?") + " " + (Uri.parse(a.raw).path ?: "").substringAfterLast('.').take(8) + " (" + a.type + ")"
                    else "none (" + a.type + ")")
                return a
            }
            canvasNote = "$code " + (try { SpotifyOpenMap.skeleton(JSONObject(text), 4).take(300) } catch (_: Exception) { text.take(120) })
            if (!relearned && text.contains("PersistedQuery", true)) {
                relearned = true
                hashes.remove("canvas"); forgetHash("canvas")
                if (scriptHash()) continue
            }
            return null
        }
    }

    /** G2: the page reads its own scripts for the `canvas` query's hash and tells it ([Bridge.learned]); once a run. */
    @Volatile private var scriptAsked = false

    private fun scriptHash(): Boolean {
        if (scriptAsked) return false
        scriptAsked = true
        val w = web ?: return false
        MAIN.post { w.evaluateJavascript("window.__sirenH && window.__sirenH(" + JSONObject.quote(nonce) + ")", null) }
        val until = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < until) {
            Thread.sleep(400)
            if (hashes["canvas"] != null) return true
        }
        return false
    }

    private fun send(op: String, hash: String, vars: JSONObject): Pair<Int, String>? {
        val body = JSONObject().put("variables", vars).put("operationName", op)
            .put("extensions", JSONObject().put("persistedQuery", JSONObject().put("version", 1).put("sha256Hash", hash)))
        return send { id ->
            "window.__sirenQ && window.__sirenQ(" + id + "," + JSONObject.quote(nonce) + "," +
                JSONObject.quote(QUERY) + "," + JSONObject.quote(body.toString()) + ")"
        }
    }

    /** Runs the page call [js] makes for an answer number, and waits for that answer (status, body). */
    private fun send(call: (Int) -> String): Pair<Int, String>? {
        if (System.currentTimeMillis() < coolUntil) return null
        // (3.15.0, number 1 of the ideas: a question waits while the player is on its way, and is asked as it stands; at
        // most a second. Only the app's own questions here: the page itself, and the one that plays, are left as they are)
        com.oneuibook.siren.next.look.Moving.awaitStill()
        if (!slots.tryAcquire(20, TimeUnit.SECONDS)) return null
        com.oneuibook.siren.next.ci.WebPages.began()
        try {
            val id = seq.incrementAndGet()
            val f = CompletableFuture<Pair<Int, String>>()
            answers[id] = f
            val js = call(id)
            MAIN.post {
                val w = web
                if (w == null) f.complete(Pair(0, "")) else w.evaluateJavascript(js, null)
            }
            return try { f.get(20, TimeUnit.SECONDS) } catch (e: Exception) { null } finally { answers.remove(id) }
        } finally {
            com.oneuibook.siren.next.ci.WebPages.done()
            slots.release()
        }
    }

    /**
     * Sends the page to [path] (where it runs [op] itself) and waits until it has, so its hash is known: first inside the
     * page (its own router, the session stays), then as a new page load ([NO_RELOAD]: not for these).
     */
    private fun learn(op: String, path: String): Boolean = synchronized(learnLock) {
        // (callers come with no hash for [op]: one there now was learned while this one waited its turn)
        if (hashes[op] != null) return true
        com.oneuibook.siren.next.ci.WebPages.began()
        val ok = try { learnNow(op, path) } finally { com.oneuibook.siren.next.ci.WebPages.done() }
        if (ok) learnFailed.remove(op) else learnFailed[op] = System.currentTimeMillis()
        ok
    }

    /**
     * Queries that nothing waits for and whose page was never seen to run them (docs/HOME_MIXES_PLAN.md HM2): the page is
     * not loaded anew to learn one, which would hold up every other question.
     */
    private val NO_RELOAD = setOf("browsePage")
    private val learnLock = Any()
    /** op → when the page last could not be made to run it (B3). */
    private val learnFailed = ConcurrentHashMap<String, Long>()
    private const val LEARN_AGAIN_MS = 30 * 60_000L
    /** Queries the start-up learning is on (B3): questions needing them wait a little ([askSoon]). */
    private val learning = ConcurrentHashMap.newKeySet<String>()

    private fun learnNow(op: String, path: String): Boolean {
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
        MAIN.post { w.evaluateJavascript(go(path), null) }
        if (waitFor(12_000)) return true
        if (op in NO_RELOAD) return false
        MAIN.post { if (web === w) w.loadUrl(HOME.trimEnd('/') + path) }
        if (!waitFor(20_000)) return false
        awaitReady(15_000)
        return true
    }

    /** The page's own router to [path] (as a click on a link would). */
    private fun go(path: String): String =
        "try{history.pushState({},'',${JSONObject.quote(path)});window.dispatchEvent(new PopStateEvent('popstate',{state:{}}));}catch(e){}"

    private fun savedHash(op: String): String? = prefs?.getString("open_hash_$op", null)?.also { hashes[op] = it }
    private fun forgetHash(op: String) { prefs?.edit()?.remove("open_hash_$op")?.apply() }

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
    @JvmStatic fun socialProvider(u: Uri?): Boolean {
        val h = u?.host?.lowercase() ?: return false
        fun under(d: String) = h == d || h.endsWith(".$d")
        return under("google.com") || under("facebook.com") || under("apple.com") || under("naver.com") ||
            under("kakao.com") || under("line.me")
    }

    /** L1: a host for the trace, never more of the address. */
    private fun hostOf(u: Uri?): String = u?.host?.lowercase() ?: "?"

    /**
     * Spotify's sign-in page, full screen; it closes itself once open.spotify.com has the session, and [done] runs. Nothing
     * from the page is passed to the app (no bridge here): the session stays in the WebView's cookies.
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
                failedUntil = 0
                stop()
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

    /** The page did not come up: asked again only after this (so screens do not wait half a minute each time). */
    @Volatile private var failedUntil = 0L
    /** [giveUp] and no page since. */
    @Volatile private var gaveUp = false
    private const val AGAIN_MS = 60_000L

    /** The page has not come up (or its engine is gone): it goes, and the first question after [AGAIN_MS] opens another. Main thread. */
    private fun giveUp() {
        gaveUp = true
        failedUntil = System.currentTimeMillis() + AGAIN_MS
        settle(false)
        stop()
    }

    /** The phone is on a network again: a page that was given up is opened anew now, on screen, or with the next question. Main thread. */
    fun networkBack() {
        if (!gaveUp) return
        gaveUp = false
        failedUntil = 0L
        if (onScreen) warm()
    }

    private fun awaitReady(ms: Long): Boolean {
        if (ready && web != null) return true
        if (broken != null || System.currentTimeMillis() < failedUntil) return false
        // (2.0.1 b69 P2: a page not started yet waits out a song starting in the in-app player)
        if (web == null) com.oneuibook.siren.next.playback.HeavyPages.awaitOpen()
        val f = CompletableFuture<Boolean>()
        synchronized(readyWait) { readyWait.add(f) }
        MAIN.post { if (leftOut) settle(false) else if (web == null) start() else checkReady(0) }
        val ok = try { f.get(ms, TimeUnit.MILLISECONDS) } catch (e: Exception) { false }
        if (!ok && !leftOut) failedUntil = System.currentTimeMillis() + 5 * 60_000L
        return ok
    }

    /** The page is loading (or done with it), for the frame record. Main thread. */
    private fun loading(on: Boolean) {
        if (on == isLoading) return
        isLoading = on
        if (on) com.oneuibook.siren.next.ci.WebPages.began() else com.oneuibook.siren.next.ci.WebPages.done()
    }
    private var isLoading = false

    private fun settle(ok: Boolean) {
        val l = synchronized(readyWait) { ArrayList(readyWait).also { readyWait.clear() } }
        for (f in l) f.complete(ok)
    }

    /** open.spotify.com only, as the top page (its sign-in and every other site are refused). */
    @JvmStatic fun shouldAllowNavigation(u: Uri?): Boolean =
        u != null && "https".equals(u.scheme, true) && "open.spotify.com".equals(u.host, true)

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun start() {
        val c = appContext ?: run { settle(false); return }
        val w = try { WebView(c) } catch (e: Throwable) { broken = "webview"; settle(false); return }
        web = w
        com.oneuibook.siren.next.ci.WebPages.opened(com.oneuibook.siren.next.ci.WebPages.OPEN_SPOTIFY)
        loading(true)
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
        s.userAgentString = desktopUa(s.userAgentString)
        w.webViewClient = object : PageClient() {
            override fun gone(view: WebView) { if (web === view) giveUp() }
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean =
                req == null || !shouldAllowNavigation(req.url)
            override fun onReceivedError(view: WebView, req: WebResourceRequest?, err: android.webkit.WebResourceError?) {
                // (no network, most of all: nothing will come of this page)
                if (req?.isForMainFrame == true) MAIN.post { if (web === view && !ready) giveUp() }
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                view.evaluateJavascript(HOOK, null)
            }
            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript(HOOK, null)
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
            if (v != null && v.contains("y")) {
                ready = true
                gaveUp = false
                readyAt = System.currentTimeMillis()
                loading(false)
                settle(true)
                learnAtStart(w)
                return@evaluateJavascript
            }
            if (n >= 60) { giveUp(); return@evaluateJavascript }
            // (its first queries may have gone out before the watch was in: a search page makes it ask again)
            if (n == 16) w.evaluateJavascript(go("/search"), null)
            MAIN.postDelayed({ checkReady(n + 1) }, 500)
        }
    }

    /**
     * B3 (API_MIN_PLAN): the queries for playlists and, signed in, the library and liked songs, learned as soon as the
     * page is up. They were learned only after the developer API refused (429/403/404), so those lists normally went to
     * the developer API; and on the 12-04 device the library ones were never learned (4 × 32 s, "no answer"). First the
     * page's own scripts are read for them (each query is named there with its hash: no screen needed), then the page is
     * sent where it runs the ones still missing.
     */
    private fun learnAtStart(w: WebView) {
        val signed = signedIn()
        val want = START_LEARN.filter { (op, _, signIn) ->
            hashFor(op) == null && (!signIn || signed) && System.currentTimeMillis() - (learnFailed[op] ?: 0L) >= LEARN_AGAIN_MS
        }
        if (want.isEmpty()) return
        learning.addAll(want.map { it.first })
        val t = Thread {
            try {
                MAIN.post { if (web === w) w.evaluateJavascript("window.__sirenScan && window.__sirenScan(" + JSONObject.quote(nonce) + "," +
                    org.json.JSONArray(want.map { it.first }).toString() + ")", null) }
                val until = System.currentTimeMillis() + SCAN_WAIT_MS
                while (System.currentTimeMillis() < until && want.any { hashFor(it.first) == null }) Thread.sleep(200)
                for ((op, path) in want) {
                    if (web !== w) break
                    if (hashFor(op) == null) learn(op, path)
                    learning.remove(op)
                }
            } catch (_: Exception) {
            } finally {
                learning.removeAll(want.map { it.first }.toSet())
            }
        }
        t.isDaemon = true
        t.start()
    }

    /** B3: queries learned at start (op, where the page runs it, needs the user's web sign-in). */
    private val START_LEARN = listOf(
        Triple("fetchPlaylist", "/playlist/37i9dQZF1DXcBWIGoYBM5M", false),
        Triple("fetchLibraryTracks", "/collection/tracks", true),
        Triple("libraryV3", "/collection/playlists", true),
    )
    private const val SCAN_WAIT_MS = 5_000L

    /** For the self test: which of the queries the app uses have a hash, and which failed to be learned lately. */
    @JvmStatic fun knownQueries(): String {
        val ops = (SpotifyOpenMap.DEFAULT_HASHES.keys + START_LEARN.map { it.first } + NO_RELOAD).toSortedSet()
        val t = System.currentTimeMillis()
        return ops.joinToString(", ") { op ->
            op + "=" + when {
                hashes[op] != null || savedHash(op) != null -> "learned"
                SpotifyOpenMap.DEFAULT_HASHES[op] != null -> "default"
                t - (learnFailed[op] ?: 0L) < LEARN_AGAIN_MS -> "failed"
                else -> "none"
            }
        }
    }

    /** For the self test: the names of the queries the page itself ran since the app started. */
    @JvmStatic fun seenQueries(): String = hashes.keys.sorted().joinToString(", ")

    private fun restart() {
        val f = CompletableFuture<Boolean>()
        MAIN.post { stop(); f.complete(true) }
        try { f.get(5, TimeUnit.SECONDS) } catch (_: Exception) {}
    }

    private fun scheduleIdle() {
        MAIN.postDelayed({
            if (web == null) return@postDelayed
            if (!onScreen && System.currentTimeMillis() - lastUse > IDLE_MS && answers.isEmpty()) stop() else scheduleIdle()
        }, 60_000)
    }

    /** The app goes to sleep (rest/Dormant): the page goes now. */
    fun rest() { onScreen = false; stop() }

    private fun stop() {
        val w = web ?: return
        web = null
        com.oneuibook.siren.next.ci.WebPages.closed(com.oneuibook.siren.next.ci.WebPages.OPEN_SPOTIFY)
        loading(false)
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

        /** The page ran a query itself: its operation name, hash and variables (no tokens pass here). */
        @JavascriptInterface fun learned(n: String?, op: String?, hash: String?, vars: String?) {
            if (!verifyNonce(n) || op.isNullOrEmpty() || !op.matches(Regex("[A-Za-z0-9_]{1,64}")) || hash == null ||
                !hash.matches(Regex("[0-9a-f]{64}"))) return
            if (vars != null && vars.length in 2..4000 && vars.startsWith("{") && templates[op] != vars) {
                templates[op] = vars
                prefs?.edit()?.putString("open_vars_$op", vars)?.apply()
            }
            if (hashes[op] == hash) return
            hashes[op] = hash
            prefs?.edit()?.putString("open_hash_$op", hash)?.apply()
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
          SirenOpen.learned(S.n, j.operationName, j.extensions.persistedQuery.sha256Hash, JSON.stringify(j.variables || {}));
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
  // (B3: a query sent as a GET carries its name, hash and variables in the address)
  function takeUrl(url) {
    try {
      if (url.indexOf('operationName=') < 0) return;
      var q = new URL(url, location.href).searchParams;
      var ext = JSON.parse(q.get('extensions') || '{}');
      if (ext.persistedQuery && window.SirenOpen)
        SirenOpen.learned(S.n, q.get('operationName'), ext.persistedQuery.sha256Hash, q.get('variables') || '{}');
    } catch (e) {}
  }
  var of = window.fetch;
  S.fetch = of;
  window.fetch = function (i, init) {
    try {
      var url = typeof i === 'string' ? i : (i && i.url) || '';
      if (url.indexOf('pathfinder') >= 0) {
        takeUrl(url);
        take(getter((init && init.headers) || (i && i.headers)), init && init.body);
        if (i && typeof i !== 'string' && i.clone && !(init && init.body)) {
          i.clone().text().then(function (t) { take(function () { return null; }, t); }).catch(function () {});
        }
      }
    } catch (e) {}
    return of.apply(this, arguments);
  };
  var oo = XMLHttpRequest.prototype.open, sh = XMLHttpRequest.prototype.setRequestHeader, sd = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function (m, u) { this.__sp = String(u).indexOf('pathfinder') >= 0; this.__h = {}; if (this.__sp) takeUrl(String(u)); return oo.apply(this, arguments); };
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
  window.__sirenH = function (n) {
    if (n !== S.n) return;
    var re = ${SpotifyOpenMap.CANVAS_HASH_JS};
    var urls = [];
    try { Array.prototype.forEach.call(document.scripts, function (s) { if (s.src && s.src.indexOf('https://open.spotifycdn.com/cdn/build/web-player/') === 0) urls.push(s.src); }); } catch (e) {}
    (function next(i) {
      if (i >= urls.length) return;
      S.fetch.call(window, urls[i]).then(function (r) { return r.text(); }).then(function (t) {
        var m = re.exec(t);
        if (m && window.SirenOpen) SirenOpen.learned(n, 'canvas', m[1], null); else next(i + 1);
      }).catch(function () { next(i + 1); });
    })(0);
  };
  // (B3: the page's own scripts name each query with its hash; only the ones asked for are told)
  window.__sirenScan = function (n, ops) {
    if (n !== S.n || !window.SirenOpen) return;
    var want = {}; ops.forEach(function (o) { want[o] = 1; });
    var urls = {};
    try { performance.getEntriesByType('resource').forEach(function (e) { if (/\.js(\?|$)/.test(e.name)) urls[e.name] = 1; }); } catch (e) {}
    try { Array.prototype.forEach.call(document.scripts, function (x) { if (x.src) urls[x.src] = 1; }); } catch (e) {}
    var ok = /^https:\/\/([a-z0-9-]+\.)*(spotify\.com|spotifycdn\.com|scdn\.co)\//;
    Object.keys(urls).forEach(function (u) {
      if (!ok.test(u)) return;
      S.fetch.call(window, u).then(function (r) { return r.text(); }).then(function (t) {
        var re = /"([A-Za-z0-9_]{1,64})","(?:query|mutation)","([0-9a-f]{64})"/g, m;
        while ((m = re.exec(t)) !== null) if (want[m[1]]) SirenOpen.learned(S.n, m[1], m[2], null);
      }).catch(function () {});
    });
  };
  window.__sirenG = function (id, n, url) {
    if (n !== S.n || typeof url !== 'string' || url.indexOf('$RADIO') !== 0) return;
    var h = { 'accept': 'application/json', 'authorization': S.auth };
    if (S.ct) h['client-token'] = S.ct;
    for (var k in S.hdr) h[k] = S.hdr[k];
    S.fetch.call(window, url, { method: 'GET', headers: h })
      .then(function (r) { return r.text().then(function (t) { SirenOpen.answer(n, id, r.status, t); }); })
      .catch(function (e) { SirenOpen.answer(n, id, 0, String(e)); });
  };
})();
""".trimIndent()
}
