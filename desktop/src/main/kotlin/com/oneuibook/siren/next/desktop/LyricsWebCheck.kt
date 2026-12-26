package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.ffi.ResultsListener
import com.oneuibook.siren.next.lyrics.GoogleResults
import com.oneuibook.siren.next.lyrics.LyricsLink
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import java.awt.EventQueue
import java.awt.Rectangle
import java.awt.Robot
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.io.File
import java.security.KeyStore
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit.SECONDS
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread
import kotlinx.coroutines.delay

/**
 * A part of [SelfCheck]: the browser for a song's lyrics ([PcLyricsWeb]) on pages of our own, by the mouse as a user would. A page whose
 * script writes the lyrics into it is linked as it is on screen; it can say nothing to the app, take no file, fetch none and go to nothing
 * but https; and what it left behind is gone when the window is opened again. Google is not asked here: of its page only that nothing else
 * can be put in its place, and that the links are found on one that looks like it.
 *
 * The pages come from this PC over https, which needs a certificate Windows trusts: CI makes one for the run (pc-probe.yml, [PFX]).
 */
internal class LyricsWebCheck(private val app: PcApp, private val out: File, private val wrong: MutableList<String>, private val inFront: () -> String,
                              private val screen: (String) -> Unit) {
    private val lines = ArrayList<String>()
    private fun bad(what: String) { wrong += "lyrics on the web: $what"; lines += "FAIL $what" }

    suspend fun run() = try {
        results()
        val pfx = System.getenv(PFX)?.let(::File)
        if (pfx?.isFile == true) Pages(pfx, System.getenv(WORD).orEmpty()).use { try { browser(it) } finally { onWindow { app.lyricsWeb.close() } } } else lines += "no certificate for pages of our own: the browser was not tried"
        lines += app.lyricsWeb.line()
    } catch (e: Exception) { bad("$e") } finally { File(out, "lyrics_web.txt").writeText(lines.joinToString("\n") + "\n") }

    /** The hidden page takes no other site than Google's. */
    private fun results() {
        val said = CompletableFuture<String>()
        val web = app.spotify.web ?: return bad("no engine for Google's results")
        web.results(1_000_000u, "https://example.com/search?q=x", object : ResultsListener {
            override fun loaded(address: String) { said.complete("loaded") }
            override fun answered(value: String) {}
            override fun hostRefused(host: String) {}
            override fun failed(reason: String) { said.complete(reason) }
        })
        val what = runCatching { said.get(10, SECONDS) }.getOrElse { "$it" }
        web.resultsEnd(1_000_000u)
        if (what != "not Google's results") bad("another site in the place of Google's results: $what")
    }

    private fun onWindow(f: () -> Unit) = EventQueue.invokeAndWait(f)

    private suspend fun until(seconds: Int, done: () -> Boolean): Boolean {
        repeat(seconds * 10) { if (done()) return true; delay(100) }
        return done()
    }

    private suspend fun browser(pages: Pages) {
        val web = app.lyricsWeb
        val title = app.getString(R.string.pc_lyrics_web_title)
        val linked = CopyOnWriteArrayList<Pair<String, String?>>()
        val downloads = File(System.getProperty("user.home"), "Downloads").list().orEmpty().toSet()
        var ended = 0
        var outcome = LyricsLink.Outcome.NO_FIT
        fun open(path: String) = onWindow { web.open(pages.at(path), 0xFFE92D44.toInt(), { url, html -> linked += url to html; outcome }, { ended++ }, {}) }
        fun at(): String { var a = ""; onWindow { a = web.at().orEmpty() }; return a }
        val from = System.nanoTime()
        open("/song")
        if (!until(40) { pages.ready }) {
            screen("lyrics_web_none")
            var state: String? = null
            onWindow { web.ask("document.readyState + ' ' + document.visibilityState + ' ' + document.documentElement.outerHTML.length") { state = it } }
            until(5) { state != null }
            return bad("the page did not come: asked ${pages.times}, it is ${state ?: "silent"}, ${web.line()}")
        }
        lines += "there after ${(System.nanoTime() - from) / 1_000_000} ms"
        delay(1500)
        val w = Mouse(title)
        lines += "the window: ${w.place()}"
        if (inFront() != title) bad("not in front of the app: ${inFront()}")
        screen("lyrics_web")
        // the button for one of the user's files: no window opens
        w.press { p -> p.width / 2 to BAR + 150 }
        delay(1500)
        if (inFront() != title) { bad("a page's button for a file opened ${inFront()}"); w.esc() }
        // a link for a new window opens here, and the page wants to go where it may not; then back
        w.press { p -> p.width / 2 to BAR + 50 }
        if (!until(15) { at() == pages.at("/second") }) bad("a new window did not open in this one: ${at()}")
        if (!until(15) { "http" in web.refusedSchemes }) bad("http was not refused: ${web.refusedSchemes}")
        until(8) { "/file.bin" in pages.asked }
        delay(1500)
        lines += "asked for: ${pages.asked}, not opened: ${web.refusedSchemes}, in front: ${inFront()}"
        if (at() != pages.at("/second")) bad("it went on to ${at()}")
        if (pages.asked.any { "plain" in it }) bad("asked without https: ${pages.asked}")
        if (inFront() != title) bad("the page opened ${inFront()}")
        screen("lyrics_web_second")
        pages.ready = false
        w.press { _ -> 24 to BAR / 2 }
        if (!until(15) { at() == pages.at("/song") }) bad("back did not go back: ${at()}")
        // (the page may come back as it was, without being asked for)
        until(3) { pages.ready }
        delay(800)
        // the button: first a page that does not fit, which is said; then one that does
        w.press { p -> p.width - 60 to BAR / 2 }
        if (!until(10) { linked.size == 1 }) bad("the button linked nothing")
        delay(700)
        screen("lyrics_web_said")
        if (inFront() != title) bad("it closed though the page did not fit")
        outcome = LyricsLink.Outcome.OK
        w.press { p -> p.width - 60 to BAR / 2 }
        if (!until(10) { linked.size == 2 && ended == 1 }) bad("the second press: ${linked.size} links, $ended done")
        for ((url, html) in linked) {
            if (url != pages.at("/song")) bad("linked another address: $url")
            if (html == null || Pages.WORDS.any { it !in html }) bad("the page's own lyrics were not in it: ${html?.length} letters")
        }
        val said = Regex("id=\"to-app\">([^<]*)<").find(linked.firstOrNull()?.second.orEmpty())?.groupValues?.get(1)
        lines += "what the page has of the app: $said"
        if (said != "none") bad("the page can speak to the app: $said")
        if (!until(10) { w.gone() }) bad("the window stays open")
        val new = File(System.getProperty("user.home"), "Downloads").list().orEmpty().toSet() - downloads
        if (new.isNotEmpty()) bad("downloaded ${new.size} files")
        // once more: it knows nothing of the first time, and the links of a page like Google's are found
        delay(1500)
        open("/results")
        if (!until(30) { "/results" in pages.asked && at() == pages.at("/results") }) bad("the second window did not come: ${pages.asked}")
        delay(1500)
        var links: List<String>? = null
        onWindow { web.ask(GoogleResults.READ) { links = GoogleResults.parse(it) } }
        until(5) { links != null }
        if (links != Pages.LINKS) bad("the results' links: $links")
        screen("lyrics_web_results")
        lines += "cookies sent: ${pages.cookies}"
        if (pages.cookies.isEmpty()) bad("the page's own cookie was not there while its window was open")
        if (pages.kept) bad("a cookie of the window before was sent")
        onWindow { web.close() }
        if (!until(10) { Mouse(title).gone() }) bad("the second window stays open")
        delay(2000)
        val mark = Pages.MARK.toByteArray()
        val left = PcLyricsWeb.folder(app.dir).walk().filter { it.isFile }.count { f -> runCatching { f.length() < 50_000_000 && f.readBytes().has(mark) }.getOrDefault(false) }
        lines += "files that hold what the page kept: $left"
        if (left > 0) bad("what the page kept is on disk")
    }

    private fun ByteArray.has(what: ByteArray): Boolean = (0..size - what.size).any { i -> what.indices.all { this[i + it] == what[it] } }

    /** The window by its title, and the mouse in it. (Windows' own pixels: CI's screen is at 100 %.) */
    private class Mouse(private val title: String) {
        private val user = NativeLibrary.getInstance("user32")
        private val robot = Robot().apply { autoDelay = 60 }
        private fun window(): Pointer? = user.getFunction("FindWindowW").invokePointer(arrayOf(null, WString(title)))
        fun gone() = window() == null
        fun place(): Rectangle {
            val w = window() ?: return Rectangle()
            val (all, corner) = Memory(16).apply { clear() } to Memory(8).apply { clear() }
            user.getFunction("GetClientRect").invokeInt(arrayOf(w, all))
            user.getFunction("ClientToScreen").invokeInt(arrayOf(w, corner))
            return Rectangle(corner.getInt(0), corner.getInt(4), all.getInt(8), all.getInt(12))
        }
        fun press(where: (Rectangle) -> Pair<Int, Int>) {
            val p = place()
            val (x, y) = where(p)
            robot.mouseMove(p.x + x, p.y + y)
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
        }
        fun esc() { robot.keyPress(KeyEvent.VK_ESCAPE); robot.keyRelease(KeyEvent.VK_ESCAPE) }
    }

    /** Pages of our own on this PC, over https. */
    private class Pages(pfx: File, word: String) : AutoCloseable {
        private val server = KeyStore.getInstance("PKCS12").run {
            pfx.inputStream().use { load(it, word.toCharArray()) }
            val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).also { it.init(this, word.toCharArray()) }
            SSLContext.getInstance("TLS").also { it.init(keys.keyManagers, null, null) }.serverSocketFactory.createServerSocket(0, 50, java.net.InetAddress.getLoopbackAddress())
        }
        /** The paths asked for, in order. */
        val asked = CopyOnWriteArrayList<String>()
        /** The same with the time of each, and what went wrong in answering. */
        val times = CopyOnWriteArrayList<String>()
        private val from = System.nanoTime()
        /** The paths a cookie came with, and whether one came with the first of the second window's. */
        val cookies = CopyOnWriteArrayList<String>()
        @Volatile var kept = false
        /** The song's page has written its lyrics. */
        @Volatile var ready = false

        fun at(path: String) = "https://localhost:${server.localPort}$path"

        init {
            thread(name = "siren-check-pages", isDaemon = true) {
                while (!server.isClosed) {
                    val s = runCatching { server.accept() }.getOrNull() ?: continue
                    thread(isDaemon = true) { runCatching { s.use { answer(it) } }.onFailure { times += "$it" } }
                }
            }
        }

        private fun answer(s: java.net.Socket) {
            s.soTimeout = 10_000
            val r = s.getInputStream().bufferedReader()
            val path = r.readLine()?.split(' ')?.getOrNull(1) ?: return
            val cookie = generateSequence { r.readLine()?.ifEmpty { null } }.toList().any { it.startsWith("cookie:", true) && MARK in it }
            asked += path
            times += "$path after ${(System.nanoTime() - from) / 1_000_000} ms"
            if (cookie) cookies += path
            if (cookie && path == "/results") kept = true
            if (path == "/ready") ready = true
            val body = when (path) { "/song" -> SONG; "/second" -> second(); "/results" -> RESULTS; "/file.bin" -> "a file"; else -> "" }
            val kind = if (path == "/file.bin") "application/octet-stream\r\nContent-Disposition: attachment; filename=siren-check.bin" else "text/html; charset=utf-8"
            val bytes = body.toByteArray()
            s.getOutputStream().run { write("HTTP/1.1 200 OK\r\nContent-Type: $kind\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray()); write(bytes); flush() }
        }

        /** Goes, one after another, where it may not. */
        private fun second() = """<!DOCTYPE html><meta charset="utf-8"><title>second</title><p>Second page</p><script>
            ['http://localhost:${server.localPort}/plain', 'intent://x#Intent;scheme=siren-check;end', 'siren-check:x', '/file.bin'].forEach((to, i) => setTimeout(() => { location.href = to }, 500 + i * 700));
            window.open('/popup');
        </script>"""

        override fun close() = server.close()

        companion object {
            const val MARK = "siren-check-mark"
            val WORDS = listOf("첫 줄 1", "둘째 줄 2")
            val LINKS = listOf("https://someone.tistory.com/12", "https://namu.wiki/w/%EC%9D%B4%EB%8D%B0%EC%95%84", "https://blog.naver.com/x/1?a=1&b=2")

            /** The lyrics are not in what is sent: the script writes them. */
            private const val SONG = """<!DOCTYPE html><meta charset="utf-8"><title>song</title><style>body{margin:0;font:20px sans-serif} a,input{display:block;width:100%;height:100px;font-size:20px;background:#cde}</style>
                <a href="/second" target="_blank">a new window</a><input type="file"><div id="words"></div><div id="to-app"></div><script>
                document.cookie = '$MARK=1; Secure; Max-Age=86400'; localStorage.setItem('$MARK', '$MARK');
                let bridge = [];
                if (window.ipc) bridge.push('ipc');
                // (says nothing of whether it was heard; the engine lets none through, web.rs `sealed`)
                try { chrome.webview.postMessage('$MARK'); } catch (e) {}
                try { if (chrome.webview.hostObjects.sync.x) bridge.push('objects'); } catch (e) {}
                document.getElementById('to-app').textContent = bridge.join(' ') || 'none';
                setTimeout(() => { document.getElementById('words').innerHTML = ['첫 줄', '둘째 줄'].map((t, i) => '<p>' + t + ' ' + (i + 1) + '</p>').join(''); fetch('/ready'); }, 400);
                </script>"""

            /** As Google's results are built, with what is not a result among them. */
            private const val RESULTS = """<!DOCTYPE html><meta charset="utf-8"><title>results</title>
                <a href="https://accounts.google.com/x">sign in</a><a href="https://www.googleadservices.com/x"><h3>an advertisement</h3></a><a href="#top">top</a>
                <div id="rso"><div><a href="https://someone.tistory.com/12"><h3>one</h3></a><a href="https://someone.tistory.com/other">no heading</a></div>
                <div><a href="https://www.google.com/url?q=https%3A%2F%2Fnamu.wiki%2Fw%2F%25EC%259D%25B4%25EB%258D%25B0%25EC%2595%2584&amp;sa=U"><h3>two</h3></a></div>
                <div><h3><a href="https://blog.naver.com/x/1?a=1&amp;b=2">three</a></h3></div><div><a href="https://someone.tistory.com/12"><h3>one again</h3></a></div>
                <div><a href="https://support.google.com/y"><h3>help</h3></a><a href="javascript:void(0)"><h3>nothing</h3></a></div></div>"""
        }
    }

    companion object {
        const val PFX = "SIREN_CHECK_PFX"
        const val WORD = "SIREN_CHECK_WORD"
        /** The bar's height (lyrics_bar.html). */
        private const val BAR = 44
    }
}
