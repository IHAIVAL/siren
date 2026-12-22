package com.oneuibook.siren.next.desktop

import android.webkit.WebView
import com.oneuibook.siren.next.core.ffi.SoundReadException
import com.oneuibook.siren.next.core.ffi.SoundSource
import com.oneuibook.siren.next.desktop.ffi.AccountListener
import com.oneuibook.siren.next.desktop.ffi.PageListener
import com.oneuibook.siren.next.desktop.ffi.WebPlayer
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmRange
import com.oneuibook.siren.next.ytm.YtmSource
import com.oneuibook.siren.next.ytm.YtmStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * YouTube Music's browser pages on the PC, in the engine Spotify's player runs in ([engine]): Google's sign-in, whose cookie
 * goes sealed to [YtmAuth] as on the phone, and the hidden pages the phone's YtmBotGuard asks for ([WebView.maker]).
 */
class PcYtm(private val engine: () -> WebPlayer?, private val note: (what: String, why: String) -> Unit) : WebView.Maker {
    private val pages = AtomicInteger()
    @Volatile private var signingIn = false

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

    companion object {
        /** Where the phone's sign-in starts (YtmLogin.START). */
        private const val START = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
            "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"
    }
}

/**
 * A YouTube Music song's bytes for the core, as the phone's SongVoice.openYtm has them: from YouTube's stream in small ranges
 * held in memory, never in a file; its address is asked for first. On the core's threads, which may wait.
 */
class YtmBytes(private val videoId: String) : SoundSource, AutoCloseable {
    @Volatile private var data: YtmSource? = null
    @Volatile private var closed = false

    override fun open(): ULong {
        val a = runCatching { YtmStream.resolve(videoId) }.getOrNull() ?: throw SoundReadException.Failed("no address")
        val d = YtmSource(YtmRange(a, YtmRange::httpsFetch, { YtmStream.resolve(videoId, fresh = true, itag = a.itag) }, FETCH,
            broke = { au, at, e, again -> YtmStream.noteBreak(au, at, e, again) }, head = YtmStream.head(a.url)))
        data = d
        if (closed) d.close()
        return d.getSize().toULong()
    }

    override fun read(at: ULong, len: UInt): ByteArray {
        val b = ByteArray(len.toInt())
        val n = try { data?.readAt(at.toLong(), b, 0, b.size) ?: -1 } catch (e: Exception) { throw SoundReadException.Failed(e.toString()) }
        return if (n == b.size) b else b.copyOf(n.coerceAtLeast(0))
    }

    /** What waits for bytes gets none any more. */
    override fun close() { closed = true; data?.close() }

    private companion object {
        val FETCH = Executors.newFixedThreadPool(3) { r -> Thread(r, "siren-ytm-range").apply { isDaemon = true } }
    }
}
