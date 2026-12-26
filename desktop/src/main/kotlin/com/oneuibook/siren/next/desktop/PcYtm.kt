package com.oneuibook.siren.next.desktop

import android.webkit.WebView
import com.oneuibook.siren.next.desktop.ffi.AccountListener
import com.oneuibook.siren.next.desktop.ffi.PageListener
import com.oneuibook.siren.next.desktop.ffi.WebPlayer
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * YouTube Music's browser pages on the PC, in the engine Spotify's player runs in ([engine]): Google's sign-in, whose cookie
 * goes sealed to [YtmAuth] as on the phone, and the hidden pages the phone's YtmBotGuard asks for ([WebView.maker]).
 */
class PcYtm(private val engine: () -> WebPlayer?, private val note: (what: String, why: String) -> Unit) : WebView.Maker {
    private val pages = AtomicInteger()
    @Volatile private var signingIn = false
    /** Whether an engine that is not there yet may still come (the app sets it), and how long [renewed] waits for it. */
    var comes: () -> Boolean = { true }
    internal var comesMs = 30_000L

    init { WebView.maker = this }

    override fun open(base: String, html: String, told: WebView.Told): WebView.Page {
        require(base == YtmStream.YT) { "not a page of YouTube's" }
        val e = engine() ?: throw IllegalStateException("no browser engine")
        val id = pages.incrementAndGet().toUInt()
        e.page(id, html, object : PageListener {
            override fun loaded() = told.loaded()
            override fun said(message: String) = told.said(message)
            override fun failed(reason: String) { note("ytm page", reason); told.gone() }
        })
        return object : WebView.Page {
            override fun run(script: String) = e.pageRun(id, script)
            override fun close() = e.pageEnd(id)
        }
    }

    /** Opens Google's sign-in; [done] on the browser's thread: "" once an account is kept, null when the user closed it, else what went wrong. */
    fun signIn(title: String, done: (String?) -> Unit) {
        val e = engine() ?: return done("no browser engine")
        if (signingIn) return
        signingIn = true
        fun over(what: String?) { signingIn = false; done(what) }
        e.signInYoutube(START, title, object : AccountListener {
            override fun signedIn(cookie: String) = over(if (YtmAuth.save(cookie)) "" else "not kept")
            override fun closed() = over(null)
            override fun hostRefused(host: String) = note("ytm sign-in", "host not on the list: $host")
            override fun failed(reason: String) { note("ytm sign-in", reason); over(reason) }
        })
    }

    /**
     * The account's cookie as it is now, read from YouTube Music's page in Siren's own browser, where the user signed in: the
     * page is loaded unseen and closed again. Null when nobody is signed in there. A page asked for as the app starts waits for
     * the browser, which comes up after the window. A worker thread.
     */
    @Throws(Unasked::class)
    fun renewed(): String? {
        val until = System.nanoTime() + comesMs * 1_000_000
        while (engine() == null && comes() && System.nanoTime() < until) Thread.sleep(50)
        val e = engine() ?: throw Unasked("no browser engine")
        val got = LinkedBlockingQueue<Result<String>>()
        e.renewYoutube(object : AccountListener {
            override fun signedIn(cookie: String) { got.put(Result.success(cookie)) }
            override fun closed() { got.put(Result.success("")) }
            override fun hostRefused(host: String) {}
            override fun failed(reason: String) { note("ytm renewal", reason); got.put(Result.failure(Unasked(reason))) }
        })
        return (got.poll(RENEW_S, TimeUnit.SECONDS) ?: throw Unasked("no answer")).getOrThrow().ifEmpty { null }
    }

    /** Siren's browser could not be asked whether somebody is signed in there. */
    class Unasked(why: String) : Exception(why)

    /** Nothing of the account stays in Siren's browser. */
    fun forget() { engine()?.forgetYoutube() }

    companion object {
        private const val RENEW_S = 40L

        /** Where the phone's sign-in starts (YtmLogin.START). */
        private const val START = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
            "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"
    }
}
