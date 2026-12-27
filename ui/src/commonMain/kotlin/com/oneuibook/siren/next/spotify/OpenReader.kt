package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.oneuibook.siren.next.ci.WebPages
import com.oneuibook.siren.next.look.Moving
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** One hidden page with open.spotify.com in it: the phone's WebView, the PC's WebView2. The window's thread only. */
interface OpenPage {
    /** Runs [js] in the page; [then], on the window's thread, is told what it came to, as JSON. */
    fun run(js: String, then: ((String?) -> Unit)? = null)
    /** The page goes to [url]. */
    fun load(url: String)
    /** The page goes, and says nothing any more. */
    fun close()
}

/**
 * Spotify's own web player, read from a hidden page of it: all that the phone and the PC do alike (each one's own is its
 * [SpotifyOpen]; why there is such a page, and since when, is told at the phone's). The page is asked to send the same
 * kind of query it sends itself; this learns the queries' hashes from it, waits for it, cools down after a refusal and
 * lets it go when nobody asks. How a page is made is the one thing that differs ([open]).
 *
 * Line kept: the page's tokens never leave the page. What comes out is the answers and the names, hashes and variables of
 * its queries, and only with this run's nonce.
 */
abstract class OpenReader : WebCatalog {
    /** There is something to make a page with. */
    protected abstract fun there(): Boolean

    /**
     * A page with nothing in it yet, or null (not now); throws where none can ever be made. Its scripts say what they
     * have to [answered] and [learned], as `SirenOpen.answer` and `SirenOpen.learned`; [hook] runs in every document of it;
     * it goes nowhere but [HOME]'s host.
     */
    protected abstract fun open(): OpenPage?

    /** The page has the user's own session: their library can be read in it. */
    protected abstract fun account(): Boolean

    /** The page stays for as long as the app is on screen, asked or not. */
    protected open val keptWhileSeen = true

    /** A screen's question waits for a page that is only starting ([askSoon]); else the developer API is asked at once. */
    protected open val waitsForStart = true

    /** ms until a new page may start (something else needs the machine more); 0: now. */
    protected open fun holdLeft(): Long = 0L

    /** The same, waited out: a worker thread. */
    protected open fun awaitOpen() {}

    /** The page had its half minute and has no session. */
    protected open fun notUp() {}

    /** open.spotify.com only, as the top page (its sign-in and every other site are refused). */
    fun shouldAllowNavigation(u: Uri?): Boolean =
        u != null && "https".equals(u.scheme, true) && "open.spotify.com".equals(u.host, true)

    /** [host] is another provider's sign-in (Google, Facebook, Apple, …), which Spotify's own may not go to. */
    fun socialProvider(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        fun under(d: String) = h == d || h.endsWith(".$d")
        return under("google.com") || under("facebook.com") || under("apple.com") || under("naver.com") ||
            under("kakao.com") || under("line.me")
    }

    @Volatile private var web: OpenPage? = null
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
    @Volatile var lastFailure: String? = null

    protected val MAIN = Handler(Looper.getMainLooper())
    @Volatile protected var prefs: SharedPreferences? = null

    /** 3.15.0: left out for a frame record (look/Without.WEB_PAGE, never kept): as with the setting off, and no page is up. */
    @Volatile private var leftOut = false

    /** Main thread. Back again, the page comes up as after coming on screen. */
    fun leaveOut(out: Boolean) {
        if (out == leftOut) return
        leftOut = out
        if (out) { settle(false); stop() } else if (onScreen) foreground(true)
    }

    fun enabled(): Boolean {
        val p = prefs ?: return false
        if (leftOut) return false
        return p.getBoolean(PREF, true)
    }

    /** Fallback can be tried for this request: a catalog GET (or, signed in, a library one), switched on, not in tests. */
    override fun handles(path: String): Boolean {
        if (!enabled() || !there()) return false
        val plan = SpotifyOpenMap.plan(path) ?: return false
        return !plan.signIn || account()
    }

    /** Fallback is on and has not failed for good this run (screens that wait for Spotify's wait can go on instead). */
    override fun usable(): Boolean =
        enabled() && there() && broken == null && System.currentTimeMillis() >= failedUntil

    /**
     * The answer for a developer-API catalog [path], in that API's shape, or null (not a path it knows, the page did not
     * come up, or the query failed). Blocks: call off the main thread only.
     */
    fun get(path: String): JSONObject? = get(path, false)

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
            if (!waitsForStart) return null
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
            return waitsForStart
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
    fun get(path: String, quick: Boolean): JSONObject? {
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
        if (there()) MAIN.postDelayed({ if (onScreen) warm() }, WARM_AFTER_MS)
    }

    /** Starts the page in the background (for a later question), unless it is up, starting or failed lately. */
    private fun warm() {
        if (web != null || broken != null || System.currentTimeMillis() < failedUntil || !enabled()) return
        // (2.0.1 b69 P2: not while a song starts in the in-app player: tried again when it has played 5 s)
        val hold = holdLeft()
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

    /** The URL asked for [seedUri]'s radio, or null for anything but a song, artist, album or playlist id. */
    fun radioUrl(seedUri: String?): String? =
        if (seedUri != null && SEED.matches(seedUri)) "$RADIO$seedUri?response-format=json" else null

    /**
     * The id of the radio playlist Spotify makes for [seedUri] (a song or an artist), asked from inside the web player's
     * page with its own session as the page itself does; null when the page cannot (not up, refused, no answer). Blocks:
     * off the main thread only.
     */
    fun radioPlaylist(seedUri: String?): String? {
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
    @Volatile var canvasNote: String? = null

    /** Whether Canvas can be asked now: the page is switched on and allowed here (not in the tests or the CI build). */
    fun canvasUsable(): Boolean = usable()

    /**
     * Spotify's looping clip for the song [trackUri] ("spotify:track:<id>"), asked with the page's own session as it asks
     * it on its playing screen (G1), or null when it could not be asked (page not up, refused, an error: asked again
     * later). An answer whose [SpotifyOpenMap.CanvasAnswer.url] is null: the song has none. An old hash is learned again
     * from the page's own scripts (G2): the hidden page never opens the playing screen, so it never asks this itself.
     * Blocks: off the main thread only.
     */
    fun canvas(trackUri: String): SpotifyOpenMap.CanvasAnswer? {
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

    /** G2: the page reads its own scripts for the `canvas` query's hash and tells it ([learned]); once a run. */
    @Volatile private var scriptAsked = false

    private fun scriptHash(): Boolean {
        if (scriptAsked) return false
        scriptAsked = true
        val w = web ?: return false
        MAIN.post { w.run("window.__sirenH && window.__sirenH(" + JSONObject.quote(nonce) + ")") }
        val until = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < until) {
            Thread.sleep(400)
            if (hashes["canvas"] != null) return true
        }
        return false
    }

    // ------------------------------------------------------------------ the preview feed (docs/PREVIEW_FEED_PLAN.md PF3)

    /** Why the last question for a song's 30 seconds got none, for the self test's line. */
    @Volatile var previewNote: String? = null

    override fun preview(trackId: String): WebCatalog.Preview? {
        if (!TRACK.matches(trackId) || !usable() || Looper.myLooper() == Looper.getMainLooper()) return null
        lastUse = System.currentTimeMillis()
        if (!awaitReady(30_000)) { previewNote = "page not ready"; return null }
        val (code, text) = send { id ->
            "window.__sirenP && window.__sirenP(" + id + "," + JSONObject.quote(nonce) + "," + JSONObject.quote(trackId) + ")"
        } ?: run { previewNote = "no answer"; return null }
        if (code == 429) coolUntil = System.currentTimeMillis() + 60_000
        if (code != 200) { previewNote = "$code " + text.take(80); return null }
        // (the page is Spotify's, but the address it names is taken only where the core will go)
        val url = text.takeIf { com.oneuibook.siren.next.core.ffi.previewAllowed(it) }
        previewNote = if (url != null) "ok" else if (text.isEmpty()) "none" else "elsewhere: " + (Uri.parse(text).host ?: "?")
        return WebCatalog.Preview(url)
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
        Moving.awaitStill()
        if (!slots.tryAcquire(20, TimeUnit.SECONDS)) return null
        WebPages.began()
        try {
            val id = seq.incrementAndGet()
            val f = CompletableFuture<Pair<Int, String>>()
            answers[id] = f
            val js = call(id)
            MAIN.post {
                val w = web
                if (w == null) f.complete(Pair(0, "")) else w.run(js)
            }
            return try { f.get(20, TimeUnit.SECONDS) } catch (e: Exception) { null } finally { answers.remove(id) }
        } finally {
            WebPages.done()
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
        WebPages.began()
        val ok = try { learnNow(op, path) } finally { WebPages.done() }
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
        MAIN.post { w.run(go(path)) }
        if (waitFor(12_000)) return true
        if (op in NO_RELOAD) return false
        MAIN.post { if (web === w) w.load(HOME.trimEnd('/') + path) }
        if (!waitFor(20_000)) return false
        awaitReady(15_000)
        return true
    }

    /** The page's own router to [path] (as a click on a link would). */
    private fun go(path: String): String =
        "try{history.pushState({},'',${JSONObject.quote(path)});window.dispatchEvent(new PopStateEvent('popstate',{state:{}}));}catch(e){}"

    private fun savedHash(op: String): String? = prefs?.getString("open_hash_$op", null)?.also { hashes[op] = it }
    private fun forgetHash(op: String) { prefs?.edit()?.remove("open_hash_$op")?.apply() }

    // ------------------------------------------------------------------ the page

    /** The page did not come up: asked again only after this (so screens do not wait half a minute each time). */
    @Volatile private var failedUntil = 0L

    private fun awaitReady(ms: Long): Boolean {
        if (ready && web != null) return true
        if (broken != null || System.currentTimeMillis() < failedUntil) return false
        // (2.0.1 b69 P2: a page not started yet waits out a song starting in the in-app player)
        if (web == null) awaitOpen()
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
        if (on) WebPages.began() else WebPages.done()
    }
    private var isLoading = false

    private fun settle(ok: Boolean) {
        val l = synchronized(readyWait) { ArrayList(readyWait).also { readyWait.clear() } }
        for (f in l) f.complete(ok)
    }

    private fun start() {
        nonce = newNonce()
        val w = try { open() } catch (e: Throwable) { broken = "webview"; settle(false); return } ?: run { settle(false); return }
        web = w
        WebPages.opened(WebPages.OPEN_SPOTIFY)
        loading(true)
        ready = false
        w.load(HOME)
        checkReady(0)
        scheduleIdle()
    }

    /** Looks every half second for the page's session (its first own query carries it), up to 30 s. */
    private fun checkReady(n: Int) {
        val w = web ?: return
        // (the session token is enough: on CI the page's queries answered the same without its client-token)
        w.run("$hook;(window.__siren && window.__siren.auth) ? 'y' : 'n'") { v ->
            if (web !== w) return@run
            if (v != null && v.contains("y")) {
                ready = true
                readyAt = System.currentTimeMillis()
                loading(false)
                settle(true)
                learnAtStart(w)
                return@run
            }
            if (n >= 60) { loading(false); settle(false); notUp(); return@run }
            // (its first queries may have gone out before the watch was in: a search page makes it ask again)
            if (n == 16) w.run(go("/search"))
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
    private fun learnAtStart(w: OpenPage) {
        val signed = account()
        val want = START_LEARN.filter { (op, _, signIn) ->
            hashFor(op) == null && (!signIn || signed) && System.currentTimeMillis() - (learnFailed[op] ?: 0L) >= LEARN_AGAIN_MS
        }
        if (want.isEmpty()) return
        learning.addAll(want.map { it.first })
        val t = Thread {
            try {
                MAIN.post { if (web === w) w.run("window.__sirenScan && window.__sirenScan(" + JSONObject.quote(nonce) + "," +
                    org.json.JSONArray(want.map { it.first }).toString() + ")") }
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

    /** For the self test: which of the queries the app uses have a hash, and which failed to be learned lately. */
    fun knownQueries(): String {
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
    fun seenQueries(): String = hashes.keys.sorted().joinToString(", ")

    private fun restart() {
        val f = CompletableFuture<Boolean>()
        MAIN.post { stop(); f.complete(true) }
        try { f.get(5, TimeUnit.SECONDS) } catch (_: Exception) {}
    }

    private fun scheduleIdle() {
        MAIN.postDelayed({
            if (web == null) return@postDelayed
            if (!(onScreen && keptWhileSeen) && System.currentTimeMillis() - lastUse > IDLE_MS && answers.isEmpty()) stop() else scheduleIdle()
        }, 60_000)
    }

    /** The app goes to sleep (rest/Dormant): the page goes now. */
    fun rest() { onScreen = false; stop() }

    protected fun stop() {
        val w = web ?: return
        web = null
        WebPages.closed(WebPages.OPEN_SPOTIFY)
        loading(false)
        ready = false
        nonce = newNonce()
        try { w.close() } catch (_: Exception) {}
        for (f in answers.values) f.complete(Pair(0, ""))
    }

    /** The page starts again on its next question, also after it had failed. */
    protected fun startOver() { failedUntil = 0; stop() }

    /** The same, and on screen at once. */
    protected fun again() { startOver(); if (onScreen) warm() }

    /** The app speaks another language: the page starts anew, and answers in that one. */
    fun reword() { MAIN.post { again() } }

    /** The page is gone, or did not come up: none is asked for a while. */
    protected fun lost() {
        failedUntil = System.currentTimeMillis() + 5 * 60_000L
        settle(false)
        stop()
    }

    private fun newNonce(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING)
    }

    fun verifyNonce(candidate: String?): Boolean =
        candidate != null && MessageDigest.isEqual(nonce.toByteArray(Charsets.UTF_8), candidate.toByteArray(Charsets.UTF_8))

    // ------------------------------------------------------------------ what the page says (any thread)

    /** A query's answer (status, body). */
    protected fun answered(n: String?, id: Int, status: Int, body: String?) {
        if (!verifyNonce(n)) return
        answers[id]?.complete(Pair(status, body ?: ""))
    }

    /** The page ran a query itself: its operation name, hash and variables (no tokens pass here). */
    protected fun learned(n: String?, op: String?, hash: String?, vars: String?) {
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

    /**
     * Watches the page's own pathfinder requests for its session headers (kept in the page) and the hashes of its
     * queries (told to the app), and adds the call the app uses to ask a query with those headers.
     */
    protected val hook: String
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
  // (the preview feed: Spotify's public embed page of a song, read as anyone's browser reads it, without the session: no
  // token is put to it and no cookie goes along. Only the address of its 30 seconds is told; none: empty)
  window.__sirenP = function (id, n, track) {
    if (n !== S.n || typeof track !== 'string' || !/^[A-Za-z0-9]{22}$/.test(track)) return;
    S.fetch.call(window, '$EMBED' + track, { credentials: 'omit', cache: 'no-store' })
      .then(function (r) { return r.text().then(function (t) {
        if (r.status !== 200) return SirenOpen.answer(n, id, r.status, '');
        var m = /<script id="__NEXT_DATA__"[^>]*>([\s\S]*?)<\/script>/.exec(t);
        var e = m && ((((JSON.parse(m[1]).props || {}).pageProps || {}).state || {}).data || {}).entity;
        if (!e) return SirenOpen.answer(n, id, 0, 'no song in the page');
        SirenOpen.answer(n, id, 200, String((e.audioPreview || {}).url || ''));
      }); })
      .catch(function (e) { SirenOpen.answer(n, id, 0, String(e)); });
  };
})();
""".trimIndent()

    companion object {
        const val PREF = "spotify_open_fallback"
        const val HOME = "https://open.spotify.com/"
        private const val QUERY = "https://api-partner.spotify.com/pathfinder/v2/query"
        /**
         * The page is let go after this long without a question (it holds a whole web app in memory), but never while the
         * app is on screen ([foreground], API_MIN_PLAN B1).
         */
        private const val IDLE_MS = 10 * 60 * 1000L
        /** After coming on screen, the page is started this much later (speed plan S2-1). */
        private const val WARM_AFTER_MS = 2_500L
        private const val LEARN_AGAIN_MS = 30 * 60_000L
        private const val SCAN_WAIT_MS = 5_000L
        /** Spotify's own "radio" playlist maker, as the web player's "Go to song radio" asks it. Nothing else is asked there. */
        private const val RADIO = "https://spclient.wg.spotify.com/inspiredby-mix/v2/seed_to_playlist/"
        /** The page anyone may put into their own site; it needs no sign-in. Read for the preview feed only. */
        private const val EMBED = "https://open.spotify.com/embed/track/"
        private val TRACK = Regex("[A-Za-z0-9]{22}")
        private val SEED = Regex("spotify:(track|artist|album|playlist):[A-Za-z0-9]{22}")
    }
}
