package android.webkit

import android.content.Context
import org.json.JSONArray

/** Marks what a page's scripts may call. */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION)
annotation class JavascriptInterface

fun interface ValueCallback<T> { fun onReceiveValue(value: T) }

interface WebResourceRequest
interface RenderProcessGoneDetail

/** What a [WebView] tells of its page. */
open class WebViewClient {
    open fun onPageFinished(view: WebView?, url: String?) {}
    /** Not asked on the PC: its hidden pages are never left (the PC app's browser engine sees to it). */
    open fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
    open fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean = false
}

/**
 * Android's web page view, as far as a page of the app's own that nobody sees goes (ytm/YtmBotGuard.kt): text in, scripts
 * run in it, and its calls to the objects given to it. The PC app makes the page with its browser engine ([maker]).
 */
class WebView(@Suppress("UNUSED_PARAMETER") c: Context) {
    class Settings { var javaScriptEnabled = false; var allowFileAccess = false; var allowContentAccess = false }

    val settings = Settings()
    var webViewClient = WebViewClient()
    private val given = LinkedHashMap<String, Any>()
    private var page: Page? = null

    fun addJavascriptInterface(o: Any, name: String) { given[name] = o }
    fun removeJavascriptInterface(name: String) { given.remove(name) }

    fun loadDataWithBaseURL(base: String, html: String, @Suppress("UNUSED_PARAMETER") mime: String, @Suppress("UNUSED_PARAMETER") encoding: String, @Suppress("UNUSED_PARAMETER") history: String?) {
        page = maker.open(base, html.replaceFirst("<head>", "<head><script>${bridges()}</script>"), object : Told {
            override fun said(message: String) = call(message)
            override fun loaded() = webViewClient.onPageFinished(this@WebView, base)
            override fun gone() { webViewClient.onRenderProcessGone(this@WebView, null) }
        })
    }

    fun evaluateJavascript(script: String, @Suppress("UNUSED_PARAMETER") done: ValueCallback<String>?) { page?.run(script) }
    fun stopLoading() {}
    fun destroy() { page?.close(); page = null }

    /** The given objects as the page's scripts see them: every call goes out as ["object","function",arguments …]. */
    private fun bridges() = given.entries.joinToString("") { (name, o) ->
        "var $name={" + callable(o).keys.joinToString(",") { f -> "$f:function(){window.ipc.postMessage(JSON.stringify(['$name','$f'].concat(Array.prototype.map.call(arguments,String))))}" } + "};"
    }

    private fun callable(o: Any) = o.javaClass.methods.filter { it.isAnnotationPresent(JavascriptInterface::class.java) }.associateBy { it.name }

    private fun call(message: String) {
        val m = runCatching { JSONArray(message) }.getOrNull() ?: return
        val o = given[m.optString(0)] ?: return
        val f = callable(o)[m.optString(1)]?.takeIf { it.parameterCount == m.length() - 2 } ?: return
        f.isAccessible = true
        f.invoke(o, *Array(m.length() - 2) { m.optString(it + 2) })
    }

    /** A page as the PC app made it. */
    interface Page { fun run(script: String); fun close() }
    interface Told { fun said(message: String); fun loaded(); fun gone() }
    /** Makes a hidden page out of its text, as if it had come from `base`; its scripts speak through `window.ipc`. */
    fun interface Maker { fun open(base: String, html: String, told: Told): Page }

    companion object {
        /** Set by the PC app. */
        @Volatile var maker: Maker = Maker { _, _, _ -> throw UnsupportedOperationException("no browser engine") }
    }
}
