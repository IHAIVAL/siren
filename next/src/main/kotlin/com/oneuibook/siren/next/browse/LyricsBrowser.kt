package com.oneuibook.siren.next.browse

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.Window
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.LinearLayout
import android.widget.TextView
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.lyrics.LyricsLink
import com.oneuibook.siren.next.web.PageClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "브라우저로 찾기" (old LyricsPick.openBrowser, same views and values): the search in Siren's own browser, full screen;
 * its "이 가사 연결" button links the page on screen. Pages stay in it: only https loads, an app link's https fallback
 * opens here, and other schemes (the YouTube app, the store, intents) are never handed to another app. No bridge to
 * the page, no file access.
 */
object LyricsBrowser {
    const val SEARCH = "https://www.google.com/search?q="

    /** The views of the browser that is open (for the checks). */
    class Open(val dialog: Dialog, val web: WebView, val link: TextView, val status: TextView, val close: TextView)

    @Volatile var open: Open? = null
        private set

    /** The search's address for [words] and the language's word for "lyrics". */
    fun searchUrl(words: String, lyricsWord: String): String =
        SEARCH + java.net.URLEncoder.encode((words.trim() + " " + lyricsWord).trim(), "UTF-8")

    /**
     * Where the browser goes for a link to [url]: the address itself for https, the https fallback of an app link
     * ("intent://…;S.browser_fallback_url=…"), and null (stay on the page) for anything else.
     */
    fun inAppTarget(url: String): String? {
        val lower = url.lowercase()
        if (lower.startsWith("https://")) return url
        if (lower.startsWith("intent:")) {
            val fb = Regex("S\\.browser_fallback_url=([^;]+)").find(url)?.groupValues?.get(1) ?: return null
            val dec = try { java.net.URLDecoder.decode(fb, "UTF-8") } catch (_: Exception) { return null }
            return if (dec.lowercase().startsWith("https://")) dec else null
        }
        return null
    }

    /** The most of a page's HTML that is read for its lyrics (a Namuwiki article is about 1 MB). */
    const val PAGE_MAX = 4_000_000

    /** The page on screen's HTML, as the browser has it now, or null. Main thread. */
    private suspend fun pageHtml(w: WebView): String? = kotlinx.coroutines.withTimeoutOrNull(3000) {
        kotlinx.coroutines.suspendCancellableCoroutine { k ->
            try {
                w.evaluateJavascript("(function(){var d=document.documentElement;return d?d.outerHTML:''})()") { v -> if (k.isActive) k.resume(decodeJsString(v)) {} }
            } catch (e: Throwable) { if (k.isActive) k.resume(null) {} }
        }
    }

    /** evaluateJavascript's answer (a JSON string, or "null") as text; null when empty or too long. */
    fun decodeJsString(v: String?): String? {
        if (v.isNullOrEmpty() || v == "null" || v.length > PAGE_MAX) return null
        return runCatching { org.json.JSONArray("[$v]").getString(0) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun activity(c: Context): Activity? {
        var x: Context? = c
        while (x is ContextWrapper) { if (x is Activity) return x; x = x.baseContext }
        return null
    }

    /**
     * Opens the browser on the search for [words]. [link]: links the page at an address to the song (off the main
     * thread); [done]: its lyrics are the song's now; [reading]: a video's picture is being read for it. False when the device has no WebView to show.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun open(a: Activity, words: String, accent: Int, link: (String, String?) -> LyricsLink.Outcome, done: () -> Unit, reading: () -> Unit = {}): Boolean {
        val w = try { WebView(a) } catch (e: Throwable) { return false }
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
        s.setSupportMultipleWindows(false)   // (a page's new window opens here)

        val den = a.resources.displayMetrics.density
        fun dp(v: Float) = Math.round(v * den)
        fun text(str: String, sp: Float, bold: Boolean, color: Int) = TextView(a).apply {
            text = str
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            typeface = Typeface.create("sans-serif-medium", if (bold) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(color)
        }
        val bar = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.rgb(24, 24, 24))
            setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
        }
        val close = text(a.getString(R.string.close), 15f, true, Color.WHITE)
        close.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        close.setOnClickListener { d.dismiss() }
        val address = text("", 14f, false, Color.argb(190, 255, 255, 255)).apply {
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
        }
        bar.addView(close)
        bar.addView(address, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val button = text(a.getString(R.string.lyrics_hook_browser_button), 15f, true, Color.WHITE).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            background = GradientDrawable().apply { setColor(accent); cornerRadius = 14f * den }
        }
        val status = text("", 13f, false, Color.argb(200, 255, 255, 255)).apply { gravity = Gravity.CENTER }
        val bottom = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(24, 24, 24))
            setPadding(dp(16f), dp(8f), dp(16f), dp(20f))
            addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val root = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        fun shown(url: String?) {
            address.text = try { Uri.parse(url ?: "").host ?: "" } catch (_: Exception) { "" }
            status.text = ""
        }
        w.webViewClient = object : PageClient() {
            override fun gone(view: WebView) = d.dismiss()
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest?): Boolean {
                val u = req?.url ?: return true
                val target = inAppTarget(u.toString()) ?: return true
                if (target != u.toString()) view.loadUrl(target)
                return target != u.toString()
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { shown(url) }
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) { shown(url) }
        }
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        var linking = false
        button.setOnClickListener {
            val url = w.url
            if (linking || url == null) return@setOnClickListener
            linking = true
            status.setText(R.string.lyrics_hook_loading)
            scope.launch {
                // (b106, user 12-13 "나무위키 가사 있는데 못불러옴": the page as it is on screen, used when the app's own
                // request for the address gives nothing; read once, no bridge to the page)
                val html = pageHtml(w)
                val out = withContext(Dispatchers.IO) { runCatching { link(url, html) }.getOrDefault(LyricsLink.Outcome.NOTHING) }
                linking = false
                when (out) {
                    LyricsLink.Outcome.OK -> { done(); try { d.dismiss() } catch (_: Exception) {} }
                    // (a YouTube video without captions: its picture is being read; the browser closes as when linked)
                    LyricsLink.Outcome.READING -> { reading(); try { d.dismiss() } catch (_: Exception) {} }
                    LyricsLink.Outcome.UNSUPPORTED -> status.setText(R.string.lyrics_hook_unsupported)
                    LyricsLink.Outcome.NOTHING -> status.setText(R.string.lyrics_hook_failed)
                    LyricsLink.Outcome.HAS_TRANS -> status.setText(R.string.lyrics_video_has_trans)
                    LyricsLink.Outcome.NO_FIT -> status.setText(R.string.lyrics_hook_no_fit)
                }
            }
        }
        // Back: the page before; the browser closes only from its first page
        d.setOnKeyListener { _, key, e ->
            if (key == KeyEvent.KEYCODE_BACK && e.action == KeyEvent.ACTION_UP && w.canGoBack()) { w.goBack(); true }
            else key == KeyEvent.KEYCODE_BACK && w.canGoBack()
        }
        d.setContentView(root)
        val mine = Open(d, w, button, status, close)
        d.setOnDismissListener {
            scope.cancel()
            if (open === mine) open = null
            try { w.stopLoading(); w.destroy() } catch (_: Exception) {}
        }
        open = mine
        d.show()
        w.loadUrl(searchUrl(words, a.getString(R.string.lyrics_hook_search_word)))
        return true
    }
}
