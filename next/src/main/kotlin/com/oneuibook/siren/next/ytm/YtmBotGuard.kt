package com.oneuibook.siren.next.ytm

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.potoken.parseAttestationChallengeData
import com.metrolist.innertubex.extraction.potoken.parseAttestationInterpreterUrl
import com.metrolist.innertubex.extraction.potoken.parseIntegrityTokenData
import com.metrolist.innertubex.extraction.potoken.requireTrustedAttestationInterpreterUrl
import com.metrolist.innertubex.extraction.potoken.stringToU8
import com.metrolist.innertubex.extraction.potoken.u8ToBase64
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.UrlHttp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/**
 * PO tokens for YouTube's web clients (InnerTubeX asks for them, [YtmItx]), minted by YouTube's own BotGuard in a hidden
 * WebView, as BitChord and yt-dlp's BgUtils do (user 12-13 "bitchord 구현법을 참고해 걍 안되는건 전부"; approach only, the
 * page and the steps written here). Steps: the attestation challenge (`youtubei/v1/att/get`), Google's BotGuard
 * interpreter (only from the hosts InnerTubeX trusts), its program run in the page, the integrity token
 * (`api/jnn/v1/GenerateIT`), then one minter that binds a token to a visitor id (the session's) or a video id (each song's).
 * One page is kept while its integrity token lives; tokens are never logged or reported.
 */
class YtmBotGuard(private val app: Context, private val http: Http = UrlHttp) : TokenProvider {
    override val capabilities: TokenProviderCapabilities
        get() = TokenProviderCapabilities(providers = setOf(PoTokenProviderKind.WEB_BOTGUARD), usesWebView = true)

    private val lock = Mutex()
    private var page: Page? = null
    private var pageVisitor: String? = null
    private var sessionToken: String? = null

    /** The last failure in words (the self test shows it); no token. */
    @Volatile var lastError: String? = null
        private set
    /** Tokens minted since the app started. */
    @Volatile var minted = 0
        private set

    override suspend fun getPoToken(videoId: String, visitorData: String, cookie: String?): PoTokenResult? =
        withTimeoutOrNull(TOKEN_TIMEOUT_MS) {
            lock.withLock {
                try {
                    tokens(videoId, visitorData, fresh = false)
                } catch (e: Exception) {
                    // (a page that broke or expired between two songs: one fresh page)
                    try { tokens(videoId, visitorData, fresh = true) } catch (e2: Exception) {
                        lastError = e2.javaClass.simpleName + ": " + (e2.message ?: "").take(120)
                        drop()
                        null
                    }
                }
            }
        }

    private suspend fun tokens(videoId: String, visitor: String, fresh: Boolean): PoTokenResult {
        var p = page
        if (fresh || p == null || p.dead || p.expired() || pageVisitor != visitor) {
            drop()
            p = Page.open(app, http)
            page = p
            pageVisitor = visitor
            sessionToken = p.mint(visitor)
        }
        val forVideo = p.mint(videoId)
        minted += 2
        lastError = null
        return PoTokenResult(playerRequestToken = sessionToken!!, streamingDataToken = forVideo, visitorData = visitor)
    }

    override suspend fun invalidateAttestation() { lock.withLock { drop() } }

    override suspend fun close() { lock.withLock { drop() } }

    private fun drop() {
        page?.close()
        page = null; pageVisitor = null; sessionToken = null
    }

    /** One loaded BotGuard and its minter. */
    @SuppressLint("SetJavaScriptEnabled")
    private class Page private constructor(private val web: WebView, private val nonce: String) {
        @Volatile var dead = false
        @Volatile private var expiresAt = 0L
        private val loaded = CompletableDeferred<Unit>()
        private val ran = CompletableDeferred<String>()
        private val ready = CompletableDeferred<Unit>()
        private val waiting = ConcurrentHashMap<String, CompletableDeferred<String>>()
        private var count = 0

        fun expired(): Boolean = System.currentTimeMillis() > expiresAt

        /** What the page's script may call: each call carries the page's nonce, anything else is ignored. */
        inner class Bridge {
            @JavascriptInterface fun ran(n: String, response: String) { if (n == nonce) ran.complete(response) }
            @JavascriptInterface fun ready(n: String) { if (n == nonce) ready.complete(Unit) }
            @JavascriptInterface fun failed(n: String, why: String) {
                if (n != nonce) return
                val e = IOException("BotGuard: " + why.take(160))
                dead = true
                ran.completeExceptionally(e); ready.completeExceptionally(e)
            }
            @JavascriptInterface fun minted(n: String, key: String, bytes: String) { if (n == nonce) waiting.remove(key)?.complete(bytes) }
            @JavascriptInterface fun mintFailed(n: String, key: String, why: String) {
                if (n == nonce) waiting.remove(key)?.completeExceptionally(IOException("mint: " + why.take(160)))
            }
        }

        private suspend fun run(js: String) = withContext(Dispatchers.Main) { web.evaluateJavascript(js, null) }

        suspend fun mint(identifier: String): String {
            val key = "k" + (++count)
            val d = CompletableDeferred<String>()
            waiting[key] = d
            run("sirenMint(${JSONObject.quote(nonce)}, ${JSONObject.quote(key)}, ${stringToU8(identifier)})")
            val bytes = try { withTimeout(MINT_TIMEOUT_MS) { d.await() } } catch (e: Exception) { dead = true; waiting.remove(key); throw e }
            return u8ToBase64(bytes)
        }

        fun close() {
            dead = true
            MAIN.post { runCatching { web.stopLoading(); web.removeJavascriptInterface(BRIDGE); web.destroy() } }
        }

        companion object {
            suspend fun open(app: Context, http: Http): Page {
                // (the challenge and its interpreter, off the main thread)
                val challenge = withContext(Dispatchers.IO) {
                    val att = http.request("POST", ATT_URL, linkedMapOf("Content-Type" to "application/json", "Origin" to YtmStream.YT),
                        JSONObject().put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB")
                            .put("clientVersion", WEB_VERSION).put("hl", "ko").put("gl", "KR")))
                            .put("engagementType", "ENGAGEMENT_TYPE_UNBOUND").toString())
                    if (att.code != 200) throw IOException("att/get HTTP ${att.code}")
                    val url = requireTrustedAttestationInterpreterUrl(parseAttestationInterpreterUrl(att.body))
                    val js = http.request("GET", url, emptyMap(), null)
                    if (js.code != 200 || js.body.isEmpty()) throw IOException("interpreter HTTP ${js.code}")
                    parseAttestationChallengeData(att.body, js.body)
                }
                val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
                val p = withContext(Dispatchers.Main) {
                    val w = WebView(app)
                    w.settings.javaScriptEnabled = true
                    w.settings.allowFileAccess = false
                    w.settings.allowContentAccess = false
                    val page = Page(w, nonce)
                    w.addJavascriptInterface(page.Bridge(), BRIDGE)
                    w.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) { page.loaded.complete(Unit) }
                        // (nothing is navigated to: the page is ours)
                        override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?) = true
                        override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                            page.dead = true
                            val e = IOException("BotGuard page gone")
                            page.ran.completeExceptionally(e); page.ready.completeExceptionally(e)
                            page.waiting.values.forEach { it.completeExceptionally(e) }; page.waiting.clear()
                            return true
                        }
                    }
                    w.loadDataWithBaseURL(YtmStream.YT, HTML, "text/html", "utf-8", null)
                    page
                }
                try {
                    withTimeout(OPEN_TIMEOUT_MS) {
                        p.loaded.await()
                        p.run("sirenRun(${JSONObject.quote(nonce)}, $challenge)")
                        val response = p.ran.await()
                        val it = withContext(Dispatchers.IO) {
                            val r = http.request("POST", GENERATE_IT_URL, linkedMapOf("Content-Type" to "application/json+protobuf",
                                "x-goog-api-key" to WEB_API_KEY, "x-user-agent" to "grpc-web-javascript/0.1", "Origin" to YtmStream.YT),
                                JSONArray().put(REQUEST_KEY).put(response).toString())
                            if (r.code != 200) throw IOException("GenerateIT HTTP ${r.code}")
                            parseIntegrityTokenData(r.body)
                        }
                        // (10 minutes short of the token's own life, as the open clients do)
                        p.expiresAt = System.currentTimeMillis() + maxOf(60L, it.lifetimeSeconds - 600) * 1000
                        p.run("sirenMinter(${JSONObject.quote(nonce)}, ${it.tokenJavaScript})")
                        p.ready.await()
                    }
                } catch (e: Exception) {
                    p.close()
                    throw e
                }
                return p
            }
        }
    }

    companion object {
        private val MAIN = Handler(Looper.getMainLooper())
        const val BRIDGE = "SirenBg"
        const val ATT_URL = "${YtmStream.YT}/youtubei/v1/att/get?prettyPrint=false"
        const val GENERATE_IT_URL = "${YtmStream.YT}/api/jnn/v1/GenerateIT"
        /** The web player's public BotGuard request key and API key (as the web page sends them). */
        const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
        const val WEB_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
        const val WEB_VERSION = "2.20260708.00.00"
        const val TOKEN_TIMEOUT_MS = 20_000L
        const val OPEN_TIMEOUT_MS = 15_000L
        const val MINT_TIMEOUT_MS = 6_000L

        /**
         * The page: runs the interpreter and the program, keeps the signal output the snapshot fills (its first entry
         * makes the minter), and mints bound tokens as byte lists. Every call back names the page's nonce.
         */
        val HTML = """<!DOCTYPE html><html><head><meta charset="utf-8"><script>
var siren = { snap: null, signals: [], minter: null };
function sirenRun(n, data) {
  try {
    new Function(data.interpreterJavascript.privateDoNotAccessOrElseSafeScriptWrappedValue)();
    var vm = window[data.globalName];
    if (!vm || !vm.a) throw new Error('no BotGuard VM');
    vm.a(data.program, function (snapshot) { siren.snap = snapshot; }, true, undefined, function () {}, [[], []]);
    var waited = 0;
    var t = setInterval(function () {
      if (siren.snap) {
        clearInterval(t);
        try {
          siren.snap(function (response) { $BRIDGE.ran(n, response); }, [undefined, undefined, siren.signals, undefined]);
        } catch (e) { $BRIDGE.failed(n, 'snapshot ' + e); }
      } else if (++waited > 2000) { clearInterval(t); $BRIDGE.failed(n, 'VM did not start'); }
    }, 5);
  } catch (e) { $BRIDGE.failed(n, 'run ' + e); }
}
function sirenMinter(n, token) {
  Promise.resolve().then(function () {
    var make = siren.signals[0];
    if (typeof make !== 'function') throw new Error('no minter factory');
    return make(token);
  }).then(function (m) {
    if (typeof m !== 'function') throw new Error('minter is not a function');
    siren.minter = m;
    $BRIDGE.ready(n);
  }).catch(function (e) { $BRIDGE.failed(n, 'minter ' + e); });
}
function sirenMint(n, key, id) {
  Promise.resolve().then(function () {
    if (!siren.minter) throw new Error('no minter');
    return siren.minter(id);
  }).then(function (r) {
    if (!(r instanceof Uint8Array)) throw new Error('not bytes');
    $BRIDGE.minted(n, key, Array.prototype.join.call(r, ','));
  }).catch(function (e) { $BRIDGE.mintFailed(n, key, String(e)); });
}
</script></head><body></body></html>"""
    }
}
