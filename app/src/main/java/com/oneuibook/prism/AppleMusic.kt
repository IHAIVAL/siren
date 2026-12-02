package com.oneuibook.prism

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Color
import android.net.Uri
import android.os.Message
import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/**
 * Apple Music through Apple's own web player (music.apple.com) in a hidden WebView (user 2026-12-01: a tester uses
 * only Apple Music; no Apple developer account, so the unofficial web-player route was accepted for personal tests).
 *
 * The page signs in, holds its own tokens and plays the songs itself (Widevine in the WebView, like the in-app Spotify
 * player). Siren only drives the page's own MusicKit instance through [JS]: no token ever leaves the page, no stream is
 * read or saved. Built like [SpotifyWeb]: main-frame host allow list, protected media only for apple.com, a bridge
 * that answers only calls carrying this session's nonce.
 */
@SuppressLint("StaticFieldLeak")
object AppleMusic {
    /** Track uris of Apple songs: "apple:<type>:<id>" (type: songs, library-songs). */
    const val URI_PREFIX = "apple:"
    private const val HOME = "https://music.apple.com/"
    private const val PREF_USED = "apple_used"
    /** Signed in before on this device (only the fact, never a token): a start waits for the page to restore it. */
    private const val PREF_SIGNED = "apple_signed_in"

    @JvmStatic var web: WebView? = null
        private set
    private var ctx: MutableContextWrapper? = null

    /** The page's MusicKit instance was found. */
    @JvmStatic var kitReady = false
        private set
    @JvmStatic var authorized = false
        private set
    /** Why the page could not start (null: fine or still loading). */
    @JvmStatic var problem: String? = null
        private set

    /** Apple plays the current song: set when Siren starts Apple playback, cleared when another source starts. */
    @JvmStatic var owner = false
        private set

    /** Anything that shows Apple state (pages, sign-in card) listens here. */
    @JvmField val listeners = ArrayList<Runnable>()

    @Volatile private var nonce = newNonce()
    private var seq = 0
    private val calls = HashMap<Int, (JSONObject?, String?) -> Unit>()
    private val whenKit = ArrayList<Runnable>()

    /** The page's queue as Siren tracks, and where the playing song is in it. */
    @JvmField val queue = ArrayList<Player.Track>()
    @JvmStatic var index = -1
        private set

    @JvmStatic fun isApple(t: Player.Track?): Boolean = t?.uri?.startsWith(URI_PREFIX) == true

    /** True while the current song is Apple's and Apple's player is the one making the sound. */
    @JvmStatic fun owns(): Boolean = owner && web != null && isApple(Player.track)

    @JvmStatic fun used(c: Context): Boolean = MainActivity.prefs(c).getBoolean(PREF_USED, false)

    /**
     * True while a start brings back an earlier sign-in (user 2026-12-01: "로그인을 기억하지 못함"): the screens wait
     * instead of asking to sign in again.
     */
    @JvmStatic var restoring = false
        private set

    private fun signedBefore(): Boolean = ctx?.let { MainActivity.prefs(it).getBoolean(PREF_SIGNED, false) } ?: false

    private fun rememberSigned(on: Boolean) {
        ctx?.let { MainActivity.prefs(it).edit().putBoolean(PREF_SIGNED, on).apply() }
    }

    /** Writes the WebView's cookies to disk now (Chromium otherwise does it some seconds later: a quick close lost the sign-in). */
    @JvmStatic fun persist() {
        if (web == null) return
        try { CookieManager.getInstance().flush() } catch (_: Exception) {}
    }

    /**
     * After the page is up: an earlier sign-in that MusicKit has not picked up by itself is asked for again with a
     * silent authorize() (Apple answers at once while its sign-in is still valid; only an expired one shows Apple's
     * sign-in).
     */
    private fun restoreSignIn() {
        if (authorized || !signedBefore()) return
        restoring = true
        changed()
        // MusicKit may still be reading its storage: give it a few seconds before asking Apple
        Spotify.MAIN.postDelayed({
            if (authorized || web == null) { restoring = false; changed(); return@postDelayed }
            command("auth", null) { o2, _ ->
                if (o2 != null) applyStatus(o2)
                restoring = false
                changed()
            }
        }, 4000)
    }

    /** The cookies of an Apple sign-in (names only; Apple's own cookies, values never logged or kept elsewhere). */
    private val SESSION_COOKIES = listOf("media-user-token", "itre", "itspod", "itua", "pldfltcid", "pltvcid", "mut-refresh")

    /** "a=1; b=2" → {a=1, b=2}. */
    @JvmStatic fun parseCookies(header: String?): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        if (header.isNullOrBlank()) return out
        for (part in header.split(';')) {
            val i = part.indexOf('=')
            if (i <= 0) continue
            val k = part.substring(0, i).trim()
            if (k.isNotEmpty() && !out.containsKey(k)) out[k] = part.substring(i + 1).trim()
        }
        return out
    }

    /**
     * The cookies to set for music.apple.com when Apple left a finished sign-in only on its sign-in hosts (user
     * 2026-12-02 "로그인 튕기는건 여전": the same as megarohas/apple-music-android-tv#2 in Android WebView: after the
     * popup closes, media-user-token & co. sit on .authorize.music.apple.com / .mediaauth.apple.com only, the page's
     * auth.music.apple.com check gets 403 and MusicKit signs out a second later). Each one goes to .apple.com, as a
     * browser that keeps the sign-in has it. Empty when the site already sees a sign-in, or there is none to copy.
     */
    @JvmStatic fun cookiesToCopy(signInHosts: List<String?>, site: String?): List<String> {
        val have = parseCookies(site)
        if (!have["media-user-token"].isNullOrEmpty()) return emptyList()
        val from = LinkedHashMap<String, String>()
        for (h in signInHosts) for ((k, v) in parseCookies(h)) if (!from.containsKey(k)) from[k] = v
        if (from["media-user-token"].isNullOrEmpty()) return emptyList()
        val out = ArrayList<String>()
        for (name in SESSION_COOKIES) {
            val v = from[name] ?: continue
            if (v.isEmpty() || have.containsKey(name)) continue
            out.add("$name=$v; Domain=.apple.com; Path=/; Secure; Max-Age=15552000")
        }
        return out
    }

    /** Copies a sign-in left on Apple's sign-in hosts to apple.com (see [cookiesToCopy]); true if anything was copied. */
    private fun liftSignInCookies(): Boolean {
        return try {
            val cm = CookieManager.getInstance()
            val set = cookiesToCopy(
                listOf(cm.getCookie("https://authorize.music.apple.com/"), cm.getCookie("https://mediaauth.apple.com/")),
                cm.getCookie("https://music.apple.com/"))
            for (c in set) cm.setCookie("https://music.apple.com/", c)
            if (set.isNotEmpty()) cm.flush()
            set.isNotEmpty()
        } catch (_: Exception) { false }
    }

    private fun newNonce(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING)
    }

    @JvmStatic fun verifyNonce(candidate: String?): Boolean {
        val cur = nonce
        if (candidate == null) return false
        return MessageDigest.isEqual(cur.toByteArray(Charsets.UTF_8), candidate.toByteArray(Charsets.UTF_8))
    }

    private fun host(u: Uri?): String? {
        if (u == null || !"https".equals(u.scheme, ignoreCase = true)) return null
        return u.host?.lowercase(Locale.ROOT)
    }

    /** apple.com and its subdomains (music.apple.com, idmsa.apple.com, authorize.music.apple.com, appleid.apple.com). */
    @JvmStatic fun isAppleHost(u: Uri?): Boolean {
        val h = host(u) ?: return false
        return h == "apple.com" || h.endsWith(".apple.com")
    }

    /** Top-level pages may only be Apple's (the player, the sign-in pages); everything else is refused. */
    @JvmStatic fun shouldAllowNavigation(u: Uri?): Boolean = isAppleHost(u)

    /** Desktop Chrome on Linux with the WebView's own engine version: MusicKit's Android path has no full-song player. */
    @JvmStatic fun desktopUa(def: String?): String {
        val m = Regex("Chrome/(\\d+)").find(def ?: "")
        val major = m?.groupValues?.get(1) ?: "140"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
    }

    // ------------------------------------------------------------------ the WebView

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(w: WebView) {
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
        s.mediaPlaybackRequiresUserGesture = false
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = true
        s.userAgentString = desktopUa(s.userAgentString)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
    }

    /** Starts the page (once per process), or moves the running one into this activity's views. */
    @JvmStatic
    @SuppressLint("AddJavascriptInterface")
    fun start(a: Activity, root: ViewGroup) {
        MainActivity.prefs(a).edit().putBoolean(PREF_USED, true).apply()
        val w0 = web
        if (w0 != null) { attach(a, root); return }
        nonce = newNonce()
        kitReady = false
        problem = null
        val c = MutableContextWrapper(a)
        ctx = c
        val w = WebView(c)
        web = w
        configure(w)
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean {
                if (req == null) return true
                return !shouldAllowNavigation(req.url)
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                // the page's own media session would fight Siren's for the lock screen and volume keys
                view.evaluateJavascript(NO_MEDIA_SESSION, null)
            }
            override fun onPageFinished(view: WebView, url: String?) {
                if (!isAppleHost(Uri.parse(url ?: ""))) return
                view.evaluateJavascript(NO_MEDIA_SESSION, null)
                view.evaluateJavascript(JS.replace("__N__", nonce), null)
            }
        }
        w.webChromeClient = Chrome(root)
        w.addJavascriptInterface(Bridge(), "SirenAM")
        attach(a, root)
        liftSignInCookies()   // (a sign-in an earlier version lost this way comes back)
        w.loadUrl(HOME)
        // a page that never finds MusicKit (blocked, changed, no network) must not leave the screens spinning
        Spotify.MAIN.postDelayed({
            if (web === w && !kitReady && problem == null) { problem = "timeout"; changed() }
        }, 45000)
    }

    private fun attach(a: Activity, root: ViewGroup) {
        val w = web ?: return
        if (signIn != null) return   // on screen in the sign-in window; it goes back when that closes
        ctx?.baseContext = a
        (w.parent as? ViewGroup)?.removeView(w)
        root.addView(w, 0, FrameLayout.LayoutParams(1, 1))
        w.alpha = 0f
        hiddenRoot = root
    }

    private var hiddenRoot: ViewGroup? = null

    /** The activity is going away; the page keeps playing under the media service. */
    @JvmStatic fun detach(a: Activity) {
        val w = web ?: return
        persist()
        val c = ctx
        if (c != null && c.baseContext === a) c.baseContext = a.applicationContext
        val p = w.parent as? ViewGroup
        if (p != null && p.context === a) p.removeView(w)
        if (hiddenRoot?.context === a) hiddenRoot = null
        signIn?.let { if (it.ownerActivity === a) { try { it.dismiss() } catch (_: Exception) {} } }
    }

    @JvmStatic fun stop() {
        val w = web ?: return
        persist()
        try { signIn?.dismiss() } catch (_: Exception) {}
        signIn = null
        (w.parent as? ViewGroup)?.removeView(w)
        w.destroy()
        web = null
        ctx = null
        kitReady = false
        authorized = false
        calls.clear()
        if (owns()) {
            Player.playing = false
            LocalMusic.PlaybackService.stopNow()
        }
        owner = false
    }

    private class Chrome(val root: ViewGroup) : WebChromeClient() {
        override fun onPermissionRequest(r: PermissionRequest) {
            // Apple's player decrypts with Widevine (EME); nothing else is granted, and only to apple.com
            if (!isAppleHost(r.origin)) { r.deny(); return }
            val ok = r.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
            if (ok.isEmpty()) r.deny() else r.grant(ok.toTypedArray())
        }

        /** MusicKit's authorize() opens Apple's sign-in in a new window: it gets a child WebView in the sign-in window. */
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            val host = signInHost ?: run {
                // asked outside Siren's sign-in (e.g. the page's own sign-in button): open the window first
                val act = (ctx?.baseContext as? Activity) ?: return false
                openSignInWindow(act, false)
                signInHost
            } ?: return false
            val child = WebView(view.context)
            configure(child)
            child.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest?): Boolean =
                    req == null || !shouldAllowNavigation(req.url)
            }
            child.webChromeClient = object : WebChromeClient() {
                override fun onCloseWindow(window: WebView) {
                    (window.parent as? ViewGroup)?.removeView(window)
                    window.destroy()
                    popup = null
                    // the sign-in finished (or was cancelled). Apple may have left it on its sign-in hosts only: copied
                    // to apple.com at once (before the page's own check signs out), and the page opened again with it
                    if (liftSignInCookies()) {
                        rememberSigned(true)
                        web?.reload()
                    } else {
                        persist()
                        Spotify.MAIN.postDelayed({ checkAuth() }, 600)
                    }
                }
            }
            host.addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            popup = child
            (resultMsg.obj as WebView.WebViewTransport).webView = child
            resultMsg.sendToTarget()
            return true
        }
    }

    // ------------------------------------------------------------------ sign-in window

    private var signIn: Dialog? = null
    private var signInHost: FrameLayout? = null
    private var popup: WebView? = null

    /** Shows Apple's page full screen with Apple's sign-in over it; closes itself once signed in. */
    @JvmStatic fun signIn(a: Activity) {
        if (web == null) start(a, a.findViewById(android.R.id.content))
        openSignInWindow(a, true)
    }

    private fun openSignInWindow(a: Activity, ask: Boolean) {
        val w = web ?: return
        if (signIn == null) {
            val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
            d.requestWindowFeature(Window.FEATURE_NO_TITLE)
            d.setOwnerActivity(a)
            val frame = FrameLayout(a)
            frame.setBackgroundColor(Color.BLACK)
            (w.parent as? ViewGroup)?.removeView(w)
            w.alpha = 1f
            frame.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            val close = Ui.text(a, a.getString(R.string.apple_close), 15f, Ui.semibold, Color.WHITE)
            close.setPadding(Ui.dp(18f), Ui.dp(10f), Ui.dp(18f), Ui.dp(10f))
            close.background = Ui.round(Color.argb(200, 30, 30, 30), 14f)
            close.setOnClickListener { d.dismiss() }
            val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END)
            lp.setMargins(Ui.dp(16f), Ui.dp(16f), Ui.dp(16f), Ui.dp(28f))
            frame.addView(close, lp)
            d.setContentView(frame)
            d.setOnDismissListener {
                popup?.let { p -> (p.parent as? ViewGroup)?.removeView(p); p.destroy() }
                popup = null
                signIn = null
                signInHost = null
                val ww = web
                if (ww != null) {
                    (ww.parent as? ViewGroup)?.removeView(ww)
                    val r = hiddenRoot
                    if (r != null) { r.addView(ww, 0, FrameLayout.LayoutParams(1, 1)); ww.alpha = 0f }
                }
                checkAuth()
            }
            signIn = d
            signInHost = frame
            d.show()
        }
        if (ask) whenKitReady { if (!authorized) command("auth", null) { _, _ -> checkAuth() } }
    }

    private fun checkAuth() {
        command("status", null) { o, _ ->
            if (o != null) applyStatus(o)
            if (authorized) { try { signIn?.dismiss() } catch (_: Exception) {} }
        }
    }

    @JvmStatic fun signOut() {
        rememberSigned(false)
        command("unauth", null) { _, _ ->
            authorized = false
            persist()
            if (owns()) { Player.playing = false; Player.notifyAll0() }
            changed()
        }
    }

    // ------------------------------------------------------------------ commands into the page

    /** Runs [r] once the page's MusicKit is there (at once if it is). */
    @JvmStatic fun whenKitReady(r: Runnable) {
        if (kitReady) r.run() else whenKit.add(r)
    }

    /** Calls the page: [name] is one of the cases in [JS]'s cmd; [cb] gets the answer's data, or an error. */
    @JvmStatic fun command(name: String, arg: Any?, cb: ((JSONObject?, String?) -> Unit)?) {
        val w = web
        if (w == null) { cb?.invoke(null, "noweb"); return }
        val id = ++seq
        if (cb != null) calls[id] = cb
        val a = when (arg) {
            null -> "null"
            is JSONObject, is JSONArray -> arg.toString()
            is String -> JSONObject.quote(arg)
            else -> arg.toString()
        }
        w.evaluateJavascript("window.__siren&&window.__siren.cmd($id,${JSONObject.quote(name)},$a)", null)
        if (cb != null) Spotify.MAIN.postDelayed({ calls.remove(id)?.invoke(null, "timeout") }, 30000)
    }

    /** Apple Music API through the page's own MusicKit ("{{storefrontId}}" in [path] is filled in by MusicKit). */
    @JvmStatic fun api(path: String, cb: (JSONObject?, String?) -> Unit) {
        command("api", JSONObject().put("path", path), cb)
    }

    // ------------------------------------------------------------------ playback

    /** Another source starts (Spotify, on-device): Apple stops and lets go of the player state. */
    @JvmStatic fun yieldToOther() {
        if (!owner) return
        owner = false
        command("pause", null, null)
    }

    /** Plays [tracks] from [start] (Apple ids in the tracks' uris), or a whole album / playlist when [collection] is set. */
    @JvmStatic fun play(tracks: List<Player.Track>, start: Int, collection: JSONObject?, sourceUri: String?, sourceTitle: String?) {
        if (tracks.isEmpty() && collection == null) return
        val i = start.coerceIn(0, maxOf(0, tracks.size - 1))
        // the other sources stop first
        UnifiedPlaylist.clearActive()
        LocalMusic.stopForOther()
        if (SpotifyWeb.active() && Player.playing) SpotifyWeb.togglePlay()
        owner = true
        Player.setSource(sourceUri, sourceTitle, if (sourceTitle != null) tracks.size else -1)
        val preview = tracks.getOrNull(i)
        if (preview != null) showTrack(preview, true)
        queue.clear(); queue.addAll(tracks); index = i
        Player.playing = true
        Player.progress = 0
        Player.stamp = SystemClock.elapsedRealtime()
        Player.notifyAll0()
        val q = JSONObject()
        if (collection != null) {
            q.put(collection.optString("kind"), collection.optString("id"))
        } else {
            val ids = JSONArray()
            for (t in tracks) ids.put(idOf(t))
            q.put("songs", ids)
        }
        q.put("startWith", i)
        whenKitReady {
            command("queue", q) { _, err ->
                if (err != null) {
                    Player.playing = false
                    Player.notifyAll0()
                    Player.toast(if (authorized) R.string.apple_play_failed else R.string.apple_signin_needed)
                }
            }
        }
        web?.context?.let { PlaybackGuard.requestFocus(it) }
    }

    /** "apple:songs:123" → "123". */
    @JvmStatic fun idOf(t: Player.Track): String = t.uri?.substringAfterLast(':') ?: (t.id ?: "")

    @JvmStatic fun toggle() {
        val wasPlaying = Player.playing
        Player.progress = Player.position()
        Player.stamp = SystemClock.elapsedRealtime()
        Player.playing = !wasPlaying
        Player.notifyAll0()
        command(if (wasPlaying) "pause" else "play", null, null)
    }

    @JvmStatic fun next() { Player.progress = 0; Player.stamp = SystemClock.elapsedRealtime(); command("next", null, null) }
    @JvmStatic fun prev() { Player.progress = 0; Player.stamp = SystemClock.elapsedRealtime(); command("prev", null, null) }

    @JvmStatic fun seek(ms: Long) {
        Player.progress = ms
        Player.stamp = SystemClock.elapsedRealtime()
        Player.notifyAll0()
        command("seek", maxOf(0L, ms), null)
    }

    /** MusicKit: shuffle 0 off / 1 songs. */
    @JvmStatic fun setShuffle(on: Boolean) = command("shuffle", if (on) 1 else 0, null)

    /** Siren's repeat ("off", "context", "track") → MusicKit's (0 none, 2 all, 1 one). */
    @JvmStatic fun setRepeat(r: String?) = command("repeat", when (r) { "track" -> 1; "context" -> 2; else -> 0 }, null)

    /** Jumps to a song of the page's queue (the queue list in the player). */
    @JvmStatic fun playQueued(t: Player.Track?): Boolean {
        if (t == null) return false
        val i = queue.indexOfFirst { it.id == t.id }
        if (i < 0) return false
        command("at", i, null)
        return true
    }

    /** The swipe's neighbour from the page's queue. */
    @JvmStatic fun neighbor(dir: Int): Player.Track? = queue.getOrNull(index + dir)

    /** The queue in the Web API's shape, so the player's queue list reads it like Spotify's. */
    @JvmStatic fun queueJson(): JSONObject {
        val up = JSONArray()
        for (k in index + 1 until queue.size) up.put(asSpotifyJson(queue[k]))
        val o = JSONObject().put("queue", up)
        Player.track?.let { o.put("currently_playing", asSpotifyJson(it)) }
        return o
    }

    private fun asSpotifyJson(t: Player.Track): JSONObject {
        val imgs = JSONArray()
        if (t.art != null) imgs.put(JSONObject().put("url", t.art).put("width", 600))
        if (t.artSmall != null) imgs.put(JSONObject().put("url", t.artSmall).put("width", 120))
        return JSONObject().put("id", t.id).put("uri", t.uri).put("name", t.name)
            .put("duration_ms", t.duration)
            .put("artists", JSONArray().put(JSONObject().put("name", t.artist ?: "")))
            .put("album", JSONObject().put("name", t.album ?: "").put("images", imgs))
    }

    // ------------------------------------------------------------------ like = Apple's "love" rating

    @JvmStatic fun checkLoved() {
        val t = Player.track ?: return
        command("rating", JSONObject().put("id", idOf(t))) { o, _ ->
            if (Player.track === t) { Player.liked = (o?.optInt("v") ?: 0) == 1; Player.notifyAll0() }
        }
    }

    @JvmStatic fun toggleLove() {
        val t = Player.track ?: return
        val now = !Player.liked
        Player.liked = now
        Player.notifyAll0()
        command("rate", JSONObject().put("id", idOf(t)).put("v", if (now) 1 else 0)) { _, err ->
            if (err != null && Player.track === t) { Player.liked = !now; Player.notifyAll0(); Player.toast(R.string.action_failed) }
        }
    }

    // ------------------------------------------------------------------ Apple resources → Siren

    /** artwork.url is a template: "{w}x{h}bb.{f}". */
    @JvmStatic fun art(attrs: JSONObject?, px: Int): String? {
        val u = attrs?.optJSONObject("artwork")?.optString("url", "") ?: return null
        if (u.isEmpty()) return null
        return u.replace("{w}", px.toString()).replace("{h}", px.toString()).replace("{f}", "jpg")
    }

    /** A song resource (catalog "songs" or "library-songs") as a Siren track; null for anything else. */
    @JvmStatic fun track(o: JSONObject?): Player.Track? {
        if (o == null) return null
        val type = o.optString("type")
        if (type != "songs" && type != "library-songs") return null
        val a = o.optJSONObject("attributes") ?: return null
        val t = Player.Track()
        t.id = o.optString("id")
        t.uri = "$URI_PREFIX$type:${t.id}"
        t.name = a.optString("name")
        t.artist = a.optString("artistName")
        t.album = a.optString("albumName")
        t.duration = a.optLong("durationInMillis", 0)
        t.art = art(a, 600)
        t.artSmall = art(a, 120)
        t.trackNo = a.optInt("trackNumber", 0)
        t.disc = a.optInt("discNumber", 0)
        val isrc = a.optString("isrc", "").trim()
        t.isrc = if (isrc.isEmpty()) null else isrc
        return t
    }

    // ------------------------------------------------------------------ state from the page

    private fun applyStatus(o: JSONObject) {
        val was = authorized
        authorized = o.optBoolean("auth", authorized)
        if (authorized) {
            rememberSigned(true)
            if (restoring) restoring = false
            if (!was) persist()
        }
        if (was != authorized) changed()
    }

    private fun changed() { for (r in ArrayList(listeners)) r.run() }

    /** Puts [t] on screen as the current song (lyrics, notification and cover follow the track listeners). */
    private fun showTrack(t: Player.Track, isNew: Boolean) {
        val cur = Player.track
        val differs = cur == null || cur.id != t.id
        Player.track = t
        if (differs || isNew) {
            Player.liked = false
            for (r in ArrayList(Player.trackListeners)) r.run()
            Spotify.MAIN.postDelayed({ if (Player.track === t) checkLoved() }, 800)
        }
    }

    private var lastSig: String? = null

    private fun onState(o: JSONObject) {
        if (!owner) return
        val it = o.optJSONObject("item")
        val wasPlaying = Player.playing
        val expected = Player.position()
        var trackChanged = false
        if (it != null && it.optString("id").isNotEmpty()) {
            val id = it.optString("id")
            if (Player.track == null || Player.track.id != id) {
                // the page's item: the same fields as a resource
                val t = Player.Track()
                t.id = id
                t.uri = URI_PREFIX + it.optString("type", "songs") + ":" + id
                t.name = it.optString("name")
                t.artist = it.optString("artist")
                t.album = it.optString("album")
                t.duration = it.optLong("dur", 0)
                val tpl = it.optString("art", "")
                if (tpl.isNotEmpty()) {
                    val at = JSONObject().put("artwork", JSONObject().put("url", tpl))
                    t.art = art(at, 600); t.artSmall = art(at, 120)
                }
                val isrc = it.optString("isrc", "")
                t.isrc = if (isrc.isEmpty()) null else isrc
                // a song from the list Siren sent: keep its richer fields (album art size, numbers)
                val known = queue.firstOrNull { q -> q.id == id }
                showTrack(known ?: t, true)
                trackChanged = true
            } else if (Player.track.duration <= 0 && it.optLong("dur", 0) > 0) {
                Player.track.duration = it.optLong("dur")
                trackChanged = true
            }
        }
        val qi = o.optInt("idx", -1)
        if (qi >= 0) index = qi
        o.optJSONArray("queue")?.let { arr ->
            val l = ArrayList<Player.Track>()
            for (k in 0 until arr.length()) {
                val q = arr.optJSONObject(k) ?: continue
                val t = Player.Track()
                t.id = q.optString("id"); t.uri = URI_PREFIX + q.optString("type", "songs") + ":" + t.id
                t.name = q.optString("name"); t.artist = q.optString("artist"); t.album = q.optString("album")
                t.duration = q.optLong("dur", 0)
                val tpl = q.optString("art", "")
                if (tpl.isNotEmpty()) {
                    val at = JSONObject().put("artwork", JSONObject().put("url", tpl))
                    t.art = art(at, 600); t.artSmall = art(at, 120)
                }
                l.add(queue.firstOrNull { x -> x.id == t.id } ?: t)
            }
            queue.clear(); queue.addAll(l)
        }
        Player.playing = o.optBoolean("playing")
        Player.progress = o.optLong("pos", Player.progress)
        Player.stamp = SystemClock.elapsedRealtime()
        Player.shuffle = o.optInt("shuffle", 0) == 1
        Player.hasDevice = true
        Player.deviceId = null
        val sig = (Player.track?.id ?: "") + "|" + Player.playing + "|" + Player.shuffle
        val changed = trackChanged || sig != lastSig || Math.abs(Player.position() - expected) > 1500L
        lastSig = sig
        if (Player.playing && !wasPlaying) web?.context?.let { PlaybackGuard.requestFocus(it) }
        if (changed) {
            Player.notifyAll0()
            ctx?.applicationContext?.let { LocalMusic.PlaybackService.claimControl(it) }
        }
    }

    class Bridge {
        @JavascriptInterface fun on(n: String?, kind: String?, json: String?) {
            if (!verifyNonce(n) || kind == null) return
            val o = try { JSONObject(json ?: "{}") } catch (_: Exception) { return }
            Spotify.MAIN.post {
                when (kind) {
                    "kit" -> {
                        kitReady = true
                        problem = null
                        applyStatus(o)
                        val l = ArrayList(whenKit); whenKit.clear()
                        for (r in l) r.run()
                        if (authorized) { try { signIn?.dismiss() } catch (_: Exception) {} }
                        // (an earlier sign-in: the screens wait for it instead of flashing the sign-in card)
                        if (!authorized && signedBefore()) restoreSignIn() else changed()
                    }
                    "auth" -> {
                        applyStatus(o)
                        if (authorized) { try { signIn?.dismiss() } catch (_: Exception) {} }
                    }
                    "state" -> onState(o)
                    "error" -> {
                        if (owns()) { Player.playing = false; Player.notifyAll0() }
                        Player.toast(R.string.apple_play_failed)
                    }
                    "res" -> {
                        val cb = calls.remove(o.optInt("id")) ?: return@post
                        val err = o.optString("err", "")
                        if (err.isNotEmpty()) cb(null, err)
                        else {
                            val d = o.opt("data")
                            cb(if (d is JSONObject) d else JSONObject().put("value", d ?: JSONObject.NULL), null)
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ scripts

    private const val NO_MEDIA_SESSION = "try{Object.defineProperty(navigator,'mediaSession',{configurable:true,get:function(){return {" +
        "metadata:null,playbackState:'none',setActionHandler:function(){},setPositionState:function(){}};}});}catch(e){}"

    /**
     * Runs in music.apple.com after each load. Finds the page's MusicKit instance, reports its state, and answers
     * Siren's commands. Only the page's public MusicKit calls are used; tokens stay inside the page.
     */
    private val JS = """
(function(){
if (window.__siren) return;
var N='__N__';
var S=window.__siren={};
function post(k,o){try{SirenAM.on(N,k,JSON.stringify(o||{}));}catch(e){}}
function mk(){try{return window.MusicKit&&MusicKit.getInstance&&MusicKit.getInstance();}catch(e){return null;}}
function flat(it){
  if(!it) return null;
  var a=it.attributes||{};
  var art=(a.artwork&&a.artwork.url)||(it.artwork&&it.artwork.url)||'';
  var pp=a.playParams||it.playParams||{};
  return {id:String(it.id||pp.id||''), type:it.type||'songs', name:a.name||it.title||'', artist:a.artistName||it.artistName||'',
    album:a.albumName||it.albumName||'', dur:a.durationInMillis||0, art:art, isrc:a.isrc||it.isrc||''};
}
var lastId='', lastTime=0;
// (2c54dd7 kept a copy of the sign-in in this page's storage; setting it back by hand can trip MusicKit's own
// sign-out, so it is removed and the old copy deleted)
try{localStorage.removeItem('siren.am.mut');}catch(e){}
var lastAuth=null;
function authNow(m){var a=!!m.isAuthorized;if(a!==lastAuth){lastAuth=a;post('auth',{auth:a});}}
function state(force){
  var m=mk(); if(!m) return;
  var it=m.nowPlayingItem, f=flat(it), o={playing:!!m.isPlaying, st:m.playbackState,
    pos:Math.round((m.currentPlaybackTime||0)*1000), shuffle:m.shuffleMode||0, repeat:m.repeatMode||0,
    idx:(typeof m.nowPlayingItemIndex==='number'?m.nowPlayingItemIndex:-1), item:f};
  if(f && f.id!==lastId){
    lastId=f.id;
    try{var q=(m.queue&&m.queue.items)||[], l=[];for(var i=0;i<q.length&&i<400;i++){l.push(flat(q[i]));} o.queue=l;}catch(e){}
  }
  post('state',o);
}
function hook(m){
  if(S.hooked) return; S.hooked=true;
  try{m.suppressErrorDialog=true;}catch(e){}
  var E=window.MusicKit&&MusicKit.Events||{};
  function on(n,f){try{m.addEventListener(E[n]||n,f);}catch(e){}}
  on('playbackStateDidChange',function(){state();});
  on('nowPlayingItemDidChange',function(){state();});
  on('shuffleModeDidChange',function(){state();});
  on('queueItemsDidChange',function(){lastId='';state();});
  on('playbackTimeDidChange',function(){var t=Date.now();if(t-lastTime>5000){lastTime=t;state();}});
  on('authorizationStatusDidChange',function(){authNow(m);});
  on('authReflectionDidComplete',function(){authNow(m);});
  on('userTokenDidChange',function(){authNow(m);});
  // a restored sign-in can land after the instance appears without an event: look again for a while
  [800,2000,4000,7000,11000].forEach(function(d){setTimeout(function(){authNow(m);},d);});
  on('mediaPlaybackError',function(e){post('error',{msg:String(e&&(e.errorCode||e.message)||e)});});
  lastAuth=!!m.isAuthorized;
  post('kit',{auth:lastAuth, sf:m.storefrontId||''});
}
var tries=0;
(function wait(){var m=mk(); if(m){hook(m);return;} if(++tries<120) setTimeout(wait,500);})();
document.addEventListener('musickitloaded',function(){var m=mk(); if(m) hook(m);});
function done(id,p){
  Promise.resolve(p).then(function(r){
    var d=(r&&r.data!==undefined)?r.data:(r===undefined?null:r);
    if(d!==null && typeof d!=='object') d={value:d};
    post('res',{id:id,data:d}); setTimeout(state,50);
  },function(e){post('res',{id:id,err:String(e&&(e.errorCode||e.message||e.status)||e||'error')});});
}
S.cmd=function(id,name,arg){
  var m=mk(); if(!m){post('res',{id:id,err:'nokit'});return;}
  var p;
  try{switch(name){
    case 'status': p={auth:!!m.isAuthorized, sf:m.storefrontId||''}; break;
    case 'auth': p=m.authorize().then(function(){return {auth:!!m.isAuthorized};}); break;
    case 'unauth': p=m.unauthorize(); break;
    case 'play': p=m.play(); break;
    case 'pause': p=m.pause(); break;
    case 'next': p=m.skipToNextItem(); break;
    case 'prev': p=m.skipToPreviousItem(); break;
    case 'seek': p=m.seekToTime(arg/1000); break;
    case 'at': p=m.changeToMediaAtIndex(arg); break;
    case 'shuffle': m.shuffleMode=arg; p=null; break;
    case 'repeat': m.repeatMode=arg; p=null; break;
    case 'queue': arg.startPlaying=true; p=m.setQueue(arg).then(function(){return m.play();}); break;
    case 'api': p=m.api.music(arg.path, arg.params||{}); break;
    case 'rating':
      p=m.api.music('/v1/me/ratings/'+(String(arg.id).indexOf('i.')===0?'library-songs':'songs')+'/'+encodeURIComponent(arg.id))
        .then(function(r){var d=r&&r.data&&r.data.data;return {v:(d&&d[0]&&d[0].attributes&&d[0].attributes.value)||0};},function(){return {v:0};});
      break;
    case 'rate':
      var path='/v1/me/ratings/'+(String(arg.id).indexOf('i.')===0?'library-songs':'songs')+'/'+encodeURIComponent(arg.id);
      p=arg.v?m.api.music(path,{},{fetchOptions:{method:'PUT',body:JSON.stringify({type:'rating',attributes:{value:1}})}})
             :m.api.music(path,{},{fetchOptions:{method:'DELETE'}});
      p=p.then(function(){return {v:arg.v};});
      break;
    default: post('res',{id:id,err:'unknown'}); return;
  }}catch(e){post('res',{id:id,err:String(e&&e.message||e)});return;}
  done(id,p);
};
})();
""".trimIndent()
}
