package com.oneuibook.siren.next.desktop

import android.content.Context
import android.content.FilePreferences
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.EventQueue
import java.util.concurrent.CopyOnWriteArrayList

/** YouTube Music's songs in the PC's player, with nothing asked of YouTube, and the phone's hidden page on the PC. */
class PcYtmTest {
    @get:Rule val tmp = TemporaryFolder()
    private val store = PlayerStore()
    private val asked = CopyOnWriteArrayList<Pair<String?, String?>>()
    private val failures = CopyOnWriteArrayList<String>()
    private var more: (String?) -> Pair<List<LocalSong>, String?>? = { null }
    private var endless = true
    private lateinit var player: PcPlayer
    private lateinit var library: PcLibrary
    private lateinit var play: PcPlay

    @Before fun open() {
        Libraries.find()
        val wav = tmp.newFile("song.wav").also { writeTestWav(it.path) }.readBytes()
        player = PcPlayer(SongOut { rate, ahead, _ -> FakeOutput("out", rate, ahead) }) { Stream(wav).let { s -> PcPlayer.Sound.Bytes(s, s::close) } }
        library = PcLibrary(tmp.newFolder("music"), FilePreferences(null)) { "?" }
        val nobody = object : SpotifyPc.Backend {
            override val signedIn = false
            override fun token() = ""
            override fun call(method: String, path: String, json: String?) = JSONObject()
            override fun refused() {}
            override fun returned(address: String) {}
        }
        play = PcPlay(store, player, SpotifyPc({ it.run() }, nobody), library, { Thread(it).start() }, { Quality("Opus", 256, 0, 48f) }, { _, _ -> },
            failed = { where, _ -> failures += where }, radio = { seed, page -> asked += seed.ytm to page; more(page) }, autoplay = { endless })
    }

    @After fun close() { player.close(); library.close() }

    private fun song(n: Int) = LocalSong.ofYtm("video%06d".format(n), "Song $n", "Singer", "Album", 1000, "https://i.ytimg.com/$n", "MPREb_$n", "UC$n")
    private fun onWindow(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun waitFor(what: String, done: () -> Boolean) {
        repeat(1000) { if (done()) return; Thread.sleep(10) }
        throw AssertionError("$what: ${store.value.track?.title}, then ${store.value.upNext.map { it.title }}, asked $asked")
    }
    private fun titles() = store.value.upNext.map { it.title }

    @Test fun `the report does not say which song`() {
        assertEquals("a song: none (UNAVAILABLE), a song, visitor id sent", songless("video lYBUbBu4W08: none (UNAVAILABLE), video a-b_cdEFGH1, visitor id sent"))
    }

    @Test fun `an album of YouTube Music's plays under its own name with the stream's quality`() {
        endless = false
        onWindow { play.playLocal(listOf(song(1), song(2), song(3)), 1, "ytm:MPREb_x", "Album") }
        waitFor("the song") { store.value.track?.title == "Song 2" && store.value.playback.playing && store.value.fileQuality != null }
        store.value.run {
            assertEquals("ytm:video000002", track!!.id.value)
            assertEquals("UC2", track!!.artistId)
            assertEquals(Triple(ContextKind.ALBUM, "Album", "ytm:MPREb_x"), Triple(context.kind, context.name, context.uri))
            assertEquals("Opus" to 256, fileQuality!!.codec to fileQuality!!.kbps)
            assertEquals(listOf("Song 3"), upNext.map { it.title })
        }
        assertTrue(asked.isEmpty())
        onWindow { play.playLocal(listOf(song(1)), 0, "ytm:UCx", "Singer") }
        waitFor("the artist") { store.value.context.kind == ContextKind.ARTIST }
        onWindow { play.playLocal(listOf(song(1)), 0, "ytm:PLx", "List") }
        waitFor("the list") { store.value.context.kind == ContextKind.PLAYLIST }
    }

    @Test fun `with the ∞ on, songs like the last one follow a list, once each`() {
        more = { page -> if (page == null) listOf(song(1), song(5), song(6), song(5)) to "next" else listOf(song(7)) to null }
        onWindow { play.playLocal(listOf(song(1)), 0, null, "YouTube Music") }
        waitFor("the songs after it") { titles() == listOf("Song 5", "Song 6") }
        assertEquals(listOf<Pair<String?, String?>>("video000001" to null), asked.toList())
        assertEquals(ContextKind.QUEUE, store.value.context.kind)
        onWindow { play.jump(1) }
        waitFor("its next page") { store.value.track?.title == "Song 6" && titles() == listOf("Song 7") }
        assertEquals("video000006" to "next", asked.last())
        assertEquals(ContextKind.AUTOPLAY, store.value.context.kind)
    }

    @Test fun `no more songs are asked for with the ∞ off, with repeat, or again and again where there are none`() {
        endless = false
        onWindow { play.playLocal(listOf(song(1)), 0) }
        waitFor("the song") { store.value.playback.playing && store.value.fileQuality != null }
        endless = true
        onWindow { play.cycleRepeat() }
        waitFor("repeat") { player.now.repeat == RepeatMode.ALL }
        onWindow { play.seek(100) }
        Thread.sleep(200)
        assertTrue(asked.isEmpty())
        onWindow { play.playLocal(listOf(song(2)), 0); play.cycleRepeat(); play.cycleRepeat() }
        waitFor("one ask") { asked.size == 1 }
        repeat(5) { onWindow { play.seek(100) }; Thread.sleep(30) }
        assertEquals(1, asked.size)
    }

    @Test fun `a radio of the song playing takes the place of what came after it`() {
        endless = false
        onWindow { play.playLocal(listOf(song(1), song(2)), 0, "ytm:MPREb_x", "Album") }
        waitFor("the song") { store.value.playback.playing && titles() == listOf("Song 2") }
        more = { (10..12).map(::song) to null }
        onWindow { play.playRadio(song(1), "Song 1 Radio") }
        waitFor("the radio") { titles() == listOf("Song 10", "Song 11", "Song 12") }
        assertEquals("Song 1", store.value.track?.title)
        assertEquals("Song 1 Radio" to ContextKind.PLAYLIST, store.value.context.run { name to kind })
        onWindow { assertTrue(play.playNext(song(3))) }
        waitFor("a song put next") { titles().first() == "Song 3" }
        assertTrue(failures.isEmpty())
    }

    @Test fun `the phone's hidden page speaks to its objects and to nothing else`() {
        var html = ""
        var told: WebView.Told? = null
        val ran = ArrayList<String>()
        var closed = false
        WebView.maker = WebView.Maker { base, text, t ->
            assertEquals("https://www.youtube.com", base)
            html = text; told = t
            object : WebView.Page { override fun run(script: String) { ran += script }; override fun close() { closed = true } }
        }
        val heard = ArrayList<String>()
        class Bridge {
            @JavascriptInterface fun minted(nonce: String, key: String) { heard += "$nonce/$key" }
            @Suppress("unused") fun secret(what: String) { heard += what }
        }
        val w = WebView(Context(tmp.root))
        var loaded = false; var gone = false
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) { loaded = true }
            override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean { gone = true; return true }
        }
        w.addJavascriptInterface(Bridge(), "SirenBg")
        w.loadDataWithBaseURL("https://www.youtube.com", "<html><head><script>1</script></head></html>", "text/html", "utf-8", null)
        assertTrue(html, html.startsWith("<html><head><script>var SirenBg={minted:function(){window.ipc.postMessage(") && html.endsWith("</script><script>1</script></head></html>"))
        told!!.loaded()
        told!!.said("""["SirenBg","minted","n","k1"]""")
        for (odd in listOf("""["SirenBg","secret","x"]""", """["SirenBg","minted","n"]""", """["Other","minted","n","k"]""", "x", "[]")) told!!.said(odd)
        assertEquals(listOf("n/k1"), heard)
        w.evaluateJavascript("f()", null)
        assertEquals(listOf("f()"), ran)
        told!!.gone()
        w.destroy()
        w.evaluateJavascript("g()", null)
        assertTrue(loaded && gone && closed && ran.size == 1)
        // (no engine to make it with: said at once)
        assertNull(runCatching { PcYtm({ null }) { _, _ -> }.open("https://www.youtube.com", "", told!!) }.getOrNull())
    }
}
