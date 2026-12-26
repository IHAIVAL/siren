package com.oneuibook.siren.next.web

import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * What every web page of the app's is watched by. All of them run in one engine process, which Android ends when memory is
 * short; unless each page's client says that it saw to it, Android ends the app too, song and all.
 */
abstract class PageClient : WebViewClient() {
    /** The engine under [view] is gone: its owner lets go of it, and makes another when one is wanted. Main thread. */
    protected abstract fun gone(view: WebView)

    final override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail?): Boolean {
        runCatching { gone(view) }
        return true
    }
}
