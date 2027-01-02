package com.oneuibook.siren.next.spotify

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.MutableContextWrapper
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import com.oneuibook.siren.next.web.PageClient
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Siren Next as a Spotify Connect device: Spotify's official Web Playback SDK in a hidden WebView (Premium, scope
 * "streaming"). The sound is played by this app, so the Spotify app need not be installed or open. Same design as the old
 * SpotifyWeb: the page outlives activities (closing from Recents does not stop the song), the browser's own media session
 * is switched off (the app's Media3 session is the only one), the SDK script is kept on disk for a quick cold start, and
 * song changes fade over ~110 ms so they do not click.
 *
 * It only reports ([Listener]) and obeys; what the player shows is decided by the playback controller.
 */
object SpotifyWebDevice : InAppDevice {
    interface Listener {
        fun onReady(deviceId: String) {}
        fun onNotReady(deviceId: String) {}
        fun onState(state: SdkState) {}
        /** The page reported no state at all (playback left this device; N1). */
        fun onNoState() {}
        fun onError(kind: String, message: String) {}
    }

    /**
     * The Connect name's prefix: "Siren" for the release app, "Siren 테스트" for the test build beside it (b84, user 12-12
     * "테스트앱 쓸때 자꾸 본앱 잡혀서 불편함 / 커넥트": both called themselves "Siren Next (Galaxy Z Fold6)").
     */
    val NAME_PREFIX: String = DeviceNames.sirenPrefix(com.oneuibook.siren.next.BuildConfig.APPLICATION_ID)

    /** The name this app's in-app player has on Spotify Connect (set as the page is made; "" before). */
    @Volatile override var connectName: String = ""
    private const val SDK_URL = "https://sdk.scdn.co/spotify-player.js"
    private const val SDK_TTL_MS = 24L * 60 * 60 * 1000
    private const val SWITCH_FADE_MS = 110
    private const val SWITCH_FADE_IN_MS = 180
    /** The longest a skip waits for the fade-out (the fade's own time and a little more). */
    internal const val SWITCH_WAIT_MS = SWITCH_FADE_MS + 140L
    /** The Debug switch for [setRest] (the test app's own settings, off as it comes). */
    const val PREF_REST = "web_player_rests"
    /** How long nothing plays on the page before it rests. */
    internal const val REST_AFTER_MS = 30_000L

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var web: WebView? = null
    private var ctx: MutableContextWrapper? = null
    @Volatile private var nonce: String = WebPlaybackGuard.newNonce()
    private var activated = false
    private var fadeInPending = false
    private var fadeSeq = 0
    private var fadeFromId = ""
    /** The skip waiting for the fade-out to end (0.0.7 feedback 3, "곡 넘길때마다 튓튓"): sent once the level is down. */
    private var pendingSend: (() -> Unit)? = null
    /** The last fades as the page timed them (tag, ms, steps), newest last, for the self-test report. */
    val fades = java.util.concurrent.ConcurrentLinkedDeque<String>()

    override var deviceId: String? = null
        private set
    override var failed = false
        private set
    override var lastError: String? = null
        private set
    var listener: Listener? = null
    /** Whether a Spotify sign-in exists (no reconnect without one). */
    var signedIn: () -> Boolean = { true }
    /** Marks the access token as expired, so the page's next [tokenSource] call gets a new one (an authentication error). */
    var expireToken: () -> Unit = {}
    /** C2: when the page asks Spotify again after it dropped the device; the count is in the self-test report. */
    internal val reconnect = Reconnect(android.os.SystemClock::elapsedRealtime)
    private var netCb: android.net.ConnectivityManager.NetworkCallback? = null
    private val netChanged = Runnable { onNetworkChanged() }
    /** Starts the device in the current window (the activity sets it; it may refuse, e.g. without scope "streaming"). */
    var starter: (() -> Unit)? = null

    /**
     * Android Auto (docs/ANDROID_AUTO_PLAN.md 4.1): where a page may be made while no window of Siren's is open (the
     * application), or null. The page itself is the same one: a window that opens later takes it ([start]).
     */
    var windowless: () -> Context? = { null }
    /** What became of a page made without a window, for the self test. */
    var onAlone: (String) -> Unit = {}
    private var aloneAt = 0L

    /** The way to start the device now; null: there is none. */
    private fun opener(): (() -> Unit)? = if (off) null else starter ?: windowless()?.let { c -> { startAlone(c) } }

    // ---- off Spotify's list of devices while this phone's lossless player is used in its place (spotify/soloist/PhoneWeb.kt).
    // Not [setRest], where the page is only told that it is hidden: here there is none.

    /** No page is made, whoever asks. */
    @Volatile internal var off = false
        private set
    /** On its way to that list. */
    internal val connecting: Boolean get() = web != null && !ready && !failed

    internal fun goOff() {
        off = true
        stop()
    }

    /** Back: a page of its own at once, in the window or, when there is none, without one ([app]). */
    internal fun comeBack(app: Context) {
        off = false
        if (web != null && !failed || !signedIn()) return
        opener()?.invoke() ?: startAlone(app)
    }

    /** Whether a Spotify song plays on this device now (C1; the app sets it from the player's state). */
    var playingHere: () -> Boolean = { false }
    @Volatile private var preserveUntil = Long.MIN_VALUE / 2
    /** C1: the page is kept awake (a song plays here, or one was asked for in the last 15 s). */
    internal fun holds(): Boolean = playingHere() || screenOffOnTop || android.os.SystemClock.elapsedRealtime() < preserveUntil

    /**
     * 2.0.0 item 30 (user "커넥트 화면 꺼진 기기로는 안보내짐"): the screen went off with Siren on top. The page was paused
     * with the window, and a transfer from another device found no one answering. It now stays awake until Siren comes
     * on screen again (or another app's): the process is not frozen then, only its window is hidden. In the background
     * behind another app Android may freeze the process; that is not changed here.
     */
    @Volatile private var screenOffOnTop = false

    // ---- the page rests while nothing plays on it (12-25, battery; user "ㅇㅇ" to "일시정지 30초 뒤에는 뒤에서 도는 스포티파이 웹
    // 플레이어를 쉬게", to be measured before it goes in: Settings > Debug of the test app, off as it comes)

    /** Whether it may rest ([PREF_REST]). */
    @Volatile private var restOn = false
    /** The page's last word: a song plays on it. */
    private var pagePlays = false
    /** What it last said of its song, and when (elapsedRealtime). */
    private var lastState: SdkState? = null
    private var lastStateAt = 0L
    /** Since when nothing has played on it (elapsedRealtime). */
    private var idleSince = 0L
    /** Since when it rests; 0: awake. */
    private var restsSince = 0L
    internal val rests: Boolean get() = restsSince > 0L

    /** The switch, as it is kept or as the user has set it. Main thread. */
    fun setRest(on: Boolean) {
        restOn = on
        if (on) restLater() else { main.removeCallbacks(goToRest); stir() }
    }

    /**
     * This page's own WebView.onPause, nothing else: the page is told that it is hidden, as it is when Siren is behind another
     * app with nothing playing. Its script, its connection and its place in the song stay; never pauseTimers() or the
     * renderer's priority, which are the whole process's and stop the other pages with it.
     */
    private val goToRest = Runnable {
        val w = web ?: return@Runnable
        // (screen off with Siren on top: another device may want to play here, [screenOffOnTop]; looked at again on the way back)
        if (!restOn || rests || pagePlays || screenOffOnTop) return@Runnable
        if (holds()) { restLater(); return@Runnable }
        w.onPause()
        restsSince = android.os.SystemClock.elapsedRealtime()
        InAppTrace.rests.add("rests")
    }

    /** Something was asked of the page, or it is done with it: [REST_AFTER_MS] from now it rests, if nothing plays on it then. */
    private fun restLater() {
        main.removeCallbacks(goToRest)
        if (restOn && web != null && !rests && !pagePlays) main.postDelayed(goToRest, REST_AFTER_MS)
    }

    /** Awake again, before anything is asked of it. */
    private fun stir() {
        if (!rests) return
        restsSince = 0L
        InAppTrace.rests.add("awake")
        web?.let { runCatching { it.onResume() } }
    }

    /** What the page says of its song. Main thread. */
    internal fun said(s: SdkState) {
        lastState = s
        lastStateAt = android.os.SystemClock.elapsedRealtime()
        // (a song that another device started here: from now on this device sounds)
        if (!s.paused) activate()
        heard(!s.paused)
    }

    /** The page says whether a song plays on it (null: it has none, playback left it). Main thread. */
    internal fun heard(plays: Boolean?) {
        val on = plays == true
        if (on) {
            main.removeCallbacks(goToRest)
            InAppTrace.sounds()
            // (another device started it here while it rested)
            stir()
        } else if (pagePlays) idleSince = android.os.SystemClock.elapsedRealtime()
        val ended = pagePlays && !on
        pagePlays = on
        if (ended) restLater()
    }

    /** ▶ was pressed with nothing playing on the page: from here to its first sound is measured ([InAppTrace.starts]). */
    private fun asked() {
        if (pagePlays) return
        val now = android.os.SystemClock.elapsedRealtime()
        InAppTrace.asked(when {
            web == null -> "no page yet"
            rests -> "rested ${(now - restsSince) / 1000} s"
            idleSince == 0L -> "awake, nothing played on it yet"
            else -> "awake, paused ${(now - idleSince) / 1000} s"
        })
    }

    /** The activity stopped ([screenOff]: because the screen went off) or started again (false). Main thread. */
    fun onScreenOff(screenOff: Boolean) {
        screenOffOnTop = screenOff
        if (!screenOff) { restLater(); return }
        stir()
        (web as? KeepAliveWebView)?.keepVisible()
        web?.let { runCatching { it.onResume(); it.resumeTimers() } }
    }

    /**
     * C1 (Prism SpotifyWeb.wakeForBackground): a play is coming; for 15 s the page is kept awake even in the background,
     * and its timers run again if the system had paused them.
     */
    fun wakeForBackground() {
        preserveUntil = android.os.SystemClock.elapsedRealtime() + 15_000L
        stir()
        web?.let { runCatching { it.onResume(); it.resumeTimers() } }
        restLater()
    }

    /**
     * C1 (Prism SpotifyWebView, MIT): Android pauses a WebView whose window is hidden (screen off, app in the background),
     * and the SDK's page slows or stops between songs. While [holds], it is told it is visible and is not paused.
     */
    private class KeepAliveWebView(c: Context) : WebView(c) {
        override fun onWindowVisibilityChanged(visibility: Int) =
            super.onWindowVisibilityChanged(if (holds()) android.view.View.VISIBLE else visibility)
        override fun onVisibilityChanged(changedView: android.view.View, visibility: Int) =
            super.onVisibilityChanged(changedView, if (holds()) android.view.View.VISIBLE else visibility)
        override fun onPause() { if (!holds()) super.onPause() }
        /** The window was already hidden when [holds] began: the page is told it is visible again. */
        fun keepVisible() = super.onWindowVisibilityChanged(android.view.View.VISIBLE)
    }

    override fun wake() {
        // at once on the main thread, so the play that follows knows whether a page is coming (old Player.play)
        val r = Runnable { asked(); if (web == null || failed) opener()?.invoke(); wakeForBackground() }
        if (Looper.myLooper() == Looper.getMainLooper()) r.run() else main.post(r)
    }

    /** Gives the page a valid access token (called on a WebView thread). */
    var tokenSource: () -> String = { "" }

    override val running: Boolean get() = web != null || restarting
    @Volatile private var restarting = false
    /** Pages made again because Spotify forgot this device's id (self-test). */
    @Volatile var restarts = 0
        private set

    /**
     * C3 (Prism restartForStaleDevice): a new page in the current window, which registers with a new id. Without a window
     * (no activity has started the device) nothing is done: a page cannot be made there ([windowless]: from the car it may).
     */
    override fun restart() {
        val open = opener() ?: return
        deviceId = null
        restarting = true
        val r = Runnable {
            try {
                failed = false
                lastError = null
                reconnect.ready()
                if (web != null) stop()
                restarts++
                open()
            } finally { restarting = false }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) r.run() else main.post(r)
    }
    override val ready: Boolean get() = deviceId != null

    /** Starts the device inside [activity] (or moves the running one there). Main thread. */
    fun start(activity: Activity) {
        if (off) return
        if (web != null && failed) stop()
        web?.let { attach(activity, it); return }
        make(activity) { attach(activity, it) }
    }

    /** Starts the device with no window (Main thread): a page never attached to one counts as seen, so it is not paused. */
    private fun startAlone(app: Context) {
        if (off) return
        if (web != null && failed) stop()
        if (web != null) return
        make(app.applicationContext) {}
        aloneAt = android.os.SystemClock.elapsedRealtime()
        onAlone("made, not ready yet")
    }

    private val holder = WidevineHold.Owner("player")

    /** [placed]: puts the page into a window, before it loads. */
    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun make(c: Context, placed: (WebView) -> Unit) {
        WidevineHold.take(holder)
        aloneAt = 0L
        failed = false
        lastError = null
        val sdk = File(c.cacheDir, "spotify_sdk.js")
        if (!sdk.isFile || System.currentTimeMillis() - sdk.lastModified() > SDK_TTL_MS) refreshSdk(sdk)
        nonce = WebPlaybackGuard.newNonce()
        val w: WebView = KeepAliveWebView(MutableContextWrapper(c).also { ctx = it })
        w.settings.apply {
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION") allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION") allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }
        w.webViewClient = object : PageClient() {
            override fun gone(view: WebView) { if (web === view) pageGone() }

            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean =
                !WebPlaybackGuard.allowNavigation(req.isForMainFrame, req.url)

            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                // (the emulator checks' build: a stand-in for the SDK, see ci/Ci.kt)
                if (com.oneuibook.siren.next.ci.Ci.on && req.url?.toString() == SDK_URL)
                    return runCatching { WebResourceResponse("application/javascript", "utf-8", c.assets.open("ci_sdk.js")) }.getOrNull()
                if (req.url?.toString() == SDK_URL && sdk.isFile && sdk.length() > 1024) {
                    return runCatching { WebResourceResponse("application/javascript", "utf-8", FileInputStream(sdk)) }.getOrNull()
                }
                return super.shouldInterceptRequest(view, req)
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            // the SDK plays through Widevine (EME) in its sdk.scdn.co frame: that and nothing else, from Spotify's hosts only
            override fun onPermissionRequest(r: PermissionRequest) {
                val ok = r.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
                if (!WebPlaybackGuard.trustedOrigin(r.origin) || ok.isEmpty()) r.deny() else r.grant(ok.toTypedArray())
            }
        }
        w.addJavascriptInterface(Bridge(), "Siren")
        if (com.oneuibook.siren.next.ci.Ci.on) com.oneuibook.siren.next.ci.CiSpotify.page = { s -> main.post { js(s) } }
        w.alpha = 0f
        web = w
        placed(w)
        registerNetworkCallback(c.applicationContext)
        w.loadDataWithBaseURL(WebPlaybackGuard.BASE_URL, html(nameOf(c).also { connectName = it }), "text/html", "utf-8", null)
    }

    /**
     * C2 (Prism SpotifyWeb.registerNetworkCallback): Wi-Fi ↔ mobile data drops the SDK's connection; 1.2 s after the
     * default network settles, a page that lost its device connects again. Not under Robolectric (as Prism).
     * 2.11.1 (user 12-15, "Authentication failed" again and again): only a network that comes or goes counts; a change
     * of the same network's details (its speed estimate changes all the time) started the sign-in retries over each time.
     */
    private fun registerNetworkCallback(c: Context) {
        if (netCb != null || android.os.Build.FINGERPRINT == "robolectric") return
        runCatching {
            val cm = c.getSystemService(android.net.ConnectivityManager::class.java) ?: return
            val cb = object : android.net.ConnectivityManager.NetworkCallback() {
                private fun bump() { main.removeCallbacks(netChanged); main.postDelayed(netChanged, 1200L) }
                // (the network's internet checked again, as Prism; not its other details)
                private var validated: Boolean? = null
                override fun onAvailable(network: android.net.Network) { validated = null; bump() }
                override fun onLost(network: android.net.Network) = bump()
                override fun onCapabilitiesChanged(network: android.net.Network, nc: android.net.NetworkCapabilities) {
                    val v = nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    if (validated != null && v != validated && v) bump()
                    validated = v
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            netCb = cb
            netCtx = c
        }
    }
    private var netCtx: Context? = null

    private fun unregisterNetworkCallback() {
        val cb = netCb ?: return
        netCb = null
        runCatching { netCtx?.getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
    }

    internal fun onNetworkChanged() {
        if (web == null || failed || !signedIn()) return
        reconnect.network()
        if (!ready) connect()
    }

    private fun connect() = js("window.sirenPlayer && window.sirenPlayer.connect()")

    /** The page registered (Prism Bridge.onReady): an earlier failure and the retry count are cleared. */
    internal fun ready(id: String) {
        reconnect.ready()
        failed = false
        lastError = null
        deviceId = id
        // (no sound unlock here: [activate])
        if (aloneAt > 0) onAlone("ready after " + sinceAlone() + " ms, no sound yet")
        listener?.onReady(id)
    }

    /** C2: Spotify dropped the device (`not_ready`): connect again 3.5 s later, at most 3 times in 30 s. */
    internal fun notReady(id: String) {
        if (id == deviceId) deviceId = null
        if (rests) InAppTrace.rests.add("Spotify dropped the device while it rested")
        val wait = reconnect.notReady(web != null && !failed && signedIn())
        if (wait >= 0) main.postDelayed({ if (web != null && deviceId == null && signedIn()) connect() }, wait)
        listener?.onNotReady(id)
    }

    /**
     * C2: an authentication error gets a new token and connects again (twice at most) before it counts as failed; the
     * other fatal errors fail at once (the next play starts a new page, [wake]).
     */
    internal fun errored(kind: String, message: String) {
        lastError = "$kind: $message"
        if (aloneAt > 0) onAlone("$kind after " + sinceAlone() + " ms")
        if (kind == "authentication_error") {
            val wait = reconnect.authError(signedIn())
            if (wait >= 0) {
                expireToken()
                io.execute { runCatching { tokenSource() } }
                main.postDelayed({ if (web != null && signedIn()) connect() }, wait)
                return
            }
        }
        if (kind == "initialization_error" || kind == "account_error" || kind == "authentication_error") failed = true
        // (a song another device sent here, and the page was not let sound yet: now it is, and the song goes on)
        if (kind == "autoplay_failed" && !activated && web != null) { activate(); js(playScript(false, 0)) }
        listener?.onError(kind, message)
    }

    private fun sinceAlone() = android.os.SystemClock.elapsedRealtime() - aloneAt

    /** The activity goes away: the page keeps playing on the application context. */
    fun detach(activity: Activity) {
        val w = web ?: return
        if (ctx?.baseContext === activity) ctx?.baseContext = activity.applicationContext
        (w.parent as? ViewGroup)?.takeIf { it.context === activity }?.removeView(w)
    }

    fun stop() {
        unregisterNetworkCallback()
        web?.evaluateJavascript("window.sirenPlayer && window.sirenPlayer.disconnect()", null)
        letGo()
    }

    /**
     * The page's engine is gone, and the song with it: the player is told that it stopped where it was, and the next play
     * makes a new page ([wake]).
     */
    private fun pageGone() {
        InAppTrace.rests.add("the page's engine is gone")
        com.oneuibook.siren.next.playback.HeavyPages.onInAppGone()
        val now = android.os.SystemClock.elapsedRealtime()
        val s = lastState?.takeIf { !it.paused }
        if (s != null) listener?.onState(s.copy(paused = true, positionMs = (s.positionMs + now - lastStateAt).coerceAtMost(maxOf(s.durationMs, s.positionMs))))
        val id = deviceId
        unregisterNetworkCallback()
        letGo()
        if (id != null) listener?.onNotReady(id)
    }

    private fun letGo() {
        val w = web ?: return
        (w.parent as? ViewGroup)?.removeView(w)
        w.destroy()
        WidevineHold.letGo(holder)
        web = null
        ctx = null
        deviceId = null
        activated = false
        main.removeCallbacks(goToRest)
        restsSince = 0L; pagePlays = false; idleSince = 0L
        lastState = null
    }

    private fun attach(activity: Activity, w: WebView) {
        // (Siren comes on the screen: ▶ may be pressed next)
        stir()
        ctx?.baseContext = activity
        (w.parent as? ViewGroup)?.removeView(w)
        // 1 px and invisible, but in a window so the page keeps running
        activity.findViewById<ViewGroup>(android.R.id.content).addView(w, 0, FrameLayout.LayoutParams(1, 1))
        restLater()
    }

    private fun js(s: String) {
        val w = web ?: return
        // (2.0.1 b69 P1: every command the page is sent, and by whom, for the self test)
        InAppTrace.command(s)
        stir()
        w.evaluateJavascript(s, null)
        restLater()
    }

    /**
     * Pause when [wasPlaying], else play, with a fade of [fadeMs] (0: at once). 2.0.1 b69 item 3 P1-3 ("3초쯤에서 돌아"):
     * the page is told which one, never to toggle, so a page whose state differs from the app's does not do the
     * opposite (the SDK's togglePlay() was sent when there was no fade).
     */
    override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) {
        if (fadeMs > 0) { fadeInPending = false; barAsked = -1 }
        if (!wasPlaying) { asked(); activate() }
        js(playScript(wasPlaying, fadeMs))
    }

    /** The page's script for [togglePlay]: an explicit pause() or resume(), or the soft fade that ends in one. */
    internal fun playScript(wasPlaying: Boolean, fadeMs: Int): String =
        if (fadeMs > 0) "window.sirenSoft && window.sirenSoft($wasPlaying, $fadeMs)"
        else "window.sirenPlayer && window.sirenPlayer." + (if (wasPlaying) "pause()" else "resume()")
    override fun next() = js("window.sirenPlayer && window.sirenPlayer.nextTrack()")
    override fun previous() = js("window.sirenPlayer && window.sirenPlayer.previousTrack()")
    override fun seek(ms: Long) = js("window.sirenPlayer && window.sirenPlayer.seek(${ms.coerceAtLeast(0)})")
    override fun fade(to: Float, ms: Int, tag: String) {
        if (tag == "end") fadeInPending = false
        barAsked = -1
        js("window.sirenFade && window.sirenFade(${to.coerceIn(0f, 1f)}, ${ms.coerceAtLeast(1)}, '${tag.filter { it.isLetter() }}')")
    }
    override fun restoreVolume() = js("window.sirenRestoreVol && window.sirenRestoreVol()")
    override fun askState() = js("window.sirenAsk && window.sirenAsk()")
    /** The app's own level over the fades (0..1): the sleep timer's fade-out. */
    fun setLevel(k: Float) {
        level = k.coerceIn(0f, 1f); barAsked = -1
        js("window.sirenSetMul && window.sirenSetMul($level)")
    }
    private var level = 1f
    /** Set from another device, as Spotify's server sets it: it holds until the next fade, which ends at [level]. -1: none. */
    private var barAsked = -1
    override val volume: Int get() = if (barAsked >= 0) barAsked else Math.round(level * 100)
    override fun setVolume(percent: Int): Boolean {
        if (!ready || web == null) return false
        barAsked = percent.coerceIn(0, 100)
        js("window.sirenPlayer && window.sirenPlayer.setVolume(${(barAsked / 100f).coerceAtLeast(0.0001f)})")
        return true
    }

    /**
     * Browsers allow sound only after a gesture: once per page (every time made a tick at each new song), and only when
     * this device is about to sound: ▶ or a song started here ([togglePlay], [switchTrack]), a song that another device
     * started here ([said], `autoplay_failed`). Until 27.0102.2 it was done as the page registered, at every start of the
     * app: a silent Siren then opened a sound path, and the user's Buds, which stay connected to every device of theirs,
     * went over to it from the device that played (user 01-02 "갤럭시 버즈 루프", "와리가리").
     */
    fun activate() {
        if (activated || web == null) return
        activated = true
        com.oneuibook.siren.next.playback.EventLogs.buds.add("sound unlock asked of the Spotify page")
        js("window.sirenPlayer && window.sirenPlayer.activateElement()")
    }
    /** The page may sound (the tests). */
    internal val unlocked: Boolean get() = activated

    /**
     * Starts another song without a click: when this device is playing, fade out over [SWITCH_FADE_MS], [send] the
     * request, and fade in once the new song's state arrives (or after 900 ms).
     */
    override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) {
        activate()
        if (web == null || !ready || !playingHere) {
            if (ready) js("window.sirenRestoreVol && window.sirenRestoreVol()")
            fadeInPending = false
            send()
            return
        }
        val seq = ++fadeSeq
        fadeFromId = currentId
        fadeInPending = true
        // (0.0.7 feedback 3: the request went out as the fade began, and the new song cut the old one off before it was
        // quiet. Now the request waits for the page's word that the level is down, at most SWITCH_WAIT_MS)
        pendingSend?.invoke()
        pendingSend = send
        js("window.sirenFade && window.sirenFade(0, $SWITCH_FADE_MS, 'out')")
        main.postDelayed({ if (seq == fadeSeq) sendPending() }, SWITCH_WAIT_MS)
        main.postDelayed({ if (seq == fadeSeq) fadeIn() }, SWITCH_WAIT_MS + 900)
    }

    private fun sendPending() {
        val s = pendingSend ?: return
        pendingSend = null
        s()
    }

    /** The page's fade [tag] ended after [ms] in [steps] level changes. */
    internal fun onFaded(tag: String?, ms: Int, steps: Int) {
        fades.addLast("$tag ${ms}ms ${steps} steps")
        while (fades.size > 8) fades.pollFirst()
        if (tag == "out" || tag == "cut") sendPending()
    }

    private fun fadeIn() {
        if (!fadeInPending) return
        fadeInPending = false
        js("window.sirenFade && window.sirenFade(1, $SWITCH_FADE_IN_MS, 'in')")
    }

    private fun refreshSdk(f: File) = io.execute {
        runCatching {
            val c = URL(SDK_URL).openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 15000
            if (c.responseCode == 200) {
                val tmp = File(f.parentFile, "spotify_sdk.js.tmp")
                c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
                if (tmp.length() > 1024) tmp.renameTo(f) else tmp.delete()
            }
        }
    }

    /** The name this phone has on Spotify Connect, whether its page is there or not. */
    internal fun nameOf(c: Context): String {
        // (C6: the phone's official name, "Siren 테스트 (Galaxy Z Fold6)", not its model code)
        val label = DeviceNames.localDeviceName(c).ifEmpty { null }
            ?: runCatching { Settings.Global.getString(c.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            ?: android.os.Build.MODEL
        return WebPlaybackGuard.deviceName(label, NAME_PREFIX)
    }

    private fun html(name: String) = PAGE.replace("__NAME__", WebPlaybackGuard.jsSafe(name)).replace("__NONCE__", nonce)

    private class Bridge {
        private fun ok(n: String?) = WebPlaybackGuard.nonceMatches(nonce, n)

        @JavascriptInterface fun token(n: String?): String = if (!ok(n)) "" else runCatching { tokenSource() }.getOrDefault("")

        @JavascriptInterface fun onReady(n: String?, id: String) {
            if (!ok(n)) return
            main.post { ready(id) }
        }

        @JavascriptInterface fun onNotReady(n: String?, id: String) {
            if (!ok(n)) return
            main.post { notReady(id) }
        }

        @JavascriptInterface fun onError(n: String?, kind: String, message: String) {
            if (!ok(n)) return
            main.post { errored(kind, message) }
        }

        @JavascriptInterface fun onState(n: String?, json: String) {
            if (!ok(n)) return
            val s = SdkState.parse(json) ?: return
            InAppTrace.state(s.paused, s.positionMs, s.trackId)
            com.oneuibook.siren.next.playback.HeavyPages.onInApp(s.trackId, s.paused)
            if (com.oneuibook.siren.next.ci.Ci.on) {
                com.oneuibook.siren.next.ci.CiSpotify.heard(s.paused, s.positionMs, s.trackId)
                com.oneuibook.siren.next.ci.Ci.note("sdk paused=${s.paused} pos=${s.positionMs}")
            }
            main.post {
                said(s)
                // the new song runs (another id, or the same one from the top): the level back up
                if (fadeInPending && !s.paused && (s.trackId != fadeFromId || s.positionMs < 2000)) main.postDelayed({ fadeIn() }, 40)
                if (aloneAt > 0 && !s.paused && s.positionMs > 0) { onAlone("playing after " + sinceAlone() + " ms"); aloneAt = 0L }
                listener?.onState(s)
            }
        }

        @JavascriptInterface fun onNoState(n: String?) {
            if (!ok(n)) return
            com.oneuibook.siren.next.playback.HeavyPages.onInAppGone()
            main.post { heard(null); lastState = null; listener?.onNoState() }
        }

        /** (2.0.1 b69 P1) The page's heartbeat: its longest stand-still in the last 10 s. */
        @JavascriptInterface fun beat(n: String?, maxGapMs: Int) {
            if (!ok(n)) return
            InAppTrace.beat(maxGapMs)
        }

        @JavascriptInterface fun faded(n: String?, tag: String?, ms: Int, steps: Int) {
            if (!ok(n)) return
            main.post { onFaded(tag, ms, steps) }
        }
    }

    private val PAGE = """<!DOCTYPE html><html><head><meta charset='utf-8'>
<script>try{Object.defineProperty(navigator,'mediaSession',{configurable:true,get:function(){return {metadata:null,playbackState:'none',setActionHandler:function(){},setPositionState:function(){}};}});}catch(e){}</script>
<link rel='preconnect' href='https://apresolve.spotify.com' crossorigin>
<link rel='preconnect' href='https://api.spotify.com' crossorigin>
<link rel='preconnect' href='https://dealer.spotify.com' crossorigin>
<link rel='preconnect' href='https://spclient.wg.spotify.com' crossorigin>
<script>
(function(){ var __N = '__NONCE__';
window.onSpotifyWebPlaybackSDKReady = function() {
  var player = new Spotify.Player({ name: '__NAME__', volume: 1.0, enableMediaSession: false,
    getOAuthToken: function(cb) { cb(Siren.token(__N)); } });
  window.sirenPlayer = player;
  player.addListener('ready', function(e) { Siren.onReady(__N, e.device_id); });
  player.addListener('not_ready', function(e) { Siren.onNotReady(__N, e.device_id); });
  ['initialization_error','authentication_error','account_error','playback_error','autoplay_failed'].forEach(function(n) {
    player.addListener(n, function(e) { Siren.onError(__N, n, '' + ((e && e.message) || '')); });
  });
  function song(t) {
    var al = t && t.album;
    return { id: (t && t.id) || '', uri: (t && t.uri) || '', name: (t && t.name) || '', duration: (t && t.duration_ms) || 0,
      album_name: (al && al.name) || '', album_uri: (al && al.uri) || '',
      images: (al && al.images) ? al.images.map(function(im){ return {url: im.url || '', width: im.width || 0}; }) : [],
      artists: (t && t.artists) ? t.artists.map(function(a){ return {name: a.name || '', uri: a.uri || ''}; }) : [] };
  }
  function send(s) {
    var w = s.track_window || {}, t = w.current_track, o = song(t);
    o.paused = !!s.paused; o.position = s.position || 0; o.duration = s.duration || o.duration;
    o.shuffle = !!s.shuffle; o.repeat_mode = s.repeat_mode || 0; o.context_uri = (s.context && s.context.uri) || '';
    // (0.0.12 feedback C: the songs it plays next, autoplay's too, known here without asking Spotify's queue)
    o.next = (w.next_tracks || []).map(song);
    window.sirenBeat(!o.paused);
    Siren.onState(__N, JSON.stringify(o));
  }
  player.addListener('player_state_changed', function(s) {
    if (!s) { window.sirenBeat(false); Siren.onNoState(__N); return; }
    send(s);
  });
  // (2.11.1: its state as it is now, asked; nothing when it plays nothing)
  window.sirenAsk = function() {
    Promise.resolve(player.getCurrentState()).then(function(s) { if (s) send(s); }, function() {});
  };
  player.connect();
};
// (2.0.1 b69 P1: a tick every 250 ms; every 10 s the longest wait between two ticks, to see the page stand still. 12-25,
// battery: while a song plays, and for 30 s after; it woke the paused page four times a second for as long as the app lived)
(function(){ var last, max, t0, on = 0, off = 0;
  function tick() { var n = performance.now(); max = Math.max(max, n - last); last = n;
    if (n - t0 >= 10000) { try { Siren.beat(__N, Math.round(max)); } catch (e) {} max = 0; t0 = n; } }
  window.sirenBeat = function(plays) { if (!plays && !on) return; clearTimeout(off);
    if (!on) { last = t0 = performance.now(); max = 0; on = setInterval(tick, 250); }
    if (!plays) off = setTimeout(function() { clearInterval(on); on = 0; }, 30000); };
  window.sirenBeat(true); window.sirenBeat(false); })();
window.sirenVol = 1; window.sirenMul = 1;
window.sirenApply = function() { var p = window.sirenPlayer; if (!p) return; try { p.setVolume(Math.max(0.0001, window.sirenVol * window.sirenMul)); } catch (e) {} };
window.sirenSetMul = function(m) { window.sirenMul = m; window.sirenApply(); };
window.sirenRestoreVol = function() { window.sirenFadeId = (window.sirenFadeId || 0) + 1; if (window.sirenVol < 0.99) { window.sirenVol = 1; window.sirenApply(); } };
window.sirenFade = function(to, ms, tag) {
  var p = window.sirenPlayer; if (!p) { Siren.faded(__N, tag, 0, 0); return; }
  var from = window.sirenVol, t0 = performance.now(), n = 0; window.sirenFadeId = (window.sirenFadeId || 0) + 1; var id = window.sirenFadeId;
  (function step() {
    if (id !== window.sirenFadeId) { if (tag === 'out') Siren.faded(__N, 'cut', Math.round(performance.now() - t0), n); return; }
    n++;
    var k = Math.min(1, (performance.now() - t0) / ms), e = k * k * (3 - 2 * k);
    window.sirenVol = from + (to - from) * e;
    try { p.setVolume(Math.max(0.0001, window.sirenVol * window.sirenMul)); } catch (e2) {}
    if (k < 1) { setTimeout(step, 16); return; }
    if (tag === 'pause') { Promise.resolve(p.pause()).then(function() { if (id === window.sirenFadeId) { window.sirenVol = 1; window.sirenApply(); } }); }
    Siren.faded(__N, tag, Math.round(performance.now() - t0), n);
  })();
};
window.sirenSoft = function(wasPlaying, ms) {
  var p = window.sirenPlayer; if (!p) return;
  if (wasPlaying) { window.sirenFade(0, ms, 'pause'); return; }
  window.sirenFadeId = (window.sirenFadeId || 0) + 1; window.sirenVol = 0; window.sirenApply();
  Promise.resolve(p.resume()).then(function() { window.sirenFade(1, ms, 'in'); });
};
})();
</script><script src='$SDK_URL'></script></head><body></body></html>"""
}

/**
 * C2, Prism SpotifyWeb's reconnect counters (MIT, Bundelldebug/prism-music-android 259c566a): after `not_ready` the page
 * connects again 3.5 s later, at most 3 times in 30 s and never twice within 3 s; after an authentication error with a
 * new token 2.2 s later, at most twice; `ready` and a network change start the count over.
 */
class Reconnect(private val clock: () -> Long) {
    var attempts = 0
        private set
    /** Every reconnect asked for since the app started (self-test). */
    var total = 0
        private set
    private var lastMs = Long.MIN_VALUE / 2

    fun ready() { attempts = 0 }
    fun network() { attempts = 0 }

    /** ms until connect() after `not_ready`, or -1 for none. [canTry]: a page, not failed, signed in. */
    fun notReady(canTry: Boolean): Long {
        val now = clock()
        if (now - lastMs > 30_000L) attempts = 0
        if (!canTry || attempts >= 3 || now - lastMs <= 3000L) return -1
        attempts++
        lastMs = now
        total++
        return 3500L
    }

    /** ms until connect() after an authentication error, or -1: it then counts as failed. */
    fun authError(canTry: Boolean): Long {
        if (!canTry || attempts >= 2) return -1
        attempts++
        total++
        return 2200L
    }
}
