package com.oneuibook.siren.next.desktop

import android.content.Context
import android.webkit.WebView
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.ytm.YtmBotGuard
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Base64

/**
 * The tokens of phone and PC (12-27): made from the song's own page, asked for as the browser that runs BotGuard, with the
 * visitor and the account the song is asked with. YouTube and the browser are made up; what BotGuard itself does is not seen here.
 */
class YtmTokenTest {
    @get:Rule val tmp = TemporaryFolder()

    private class Ask(val method: String, val url: String, val headers: Map<String, String>, val body: String?)
    private val asks = ArrayList<Ask>()
    private val urls get() = asks.map { it.url }
    private var pages = 0
    @Volatile private var closed = 0
    /** (a page is closed on the window's thread, a moment later) */
    private fun closed(n: Int) { repeat(500) { if (closed == n) return; Thread.sleep(10) }; assertEquals("pages closed", n, closed) }
    private val ran = ArrayList<String>()

    private val challenge = """{"bgChallenge":{"interpreterUrl":{"privateDoNotAccessOrElseTrustedResourceUrlWrappedValue":"$INTERPRETER"},"interpreterHash":"h","program":"PROGRAM","globalName":"vm1"}}"""
    private var song: () -> HttpResponse = { HttpResponse(200, page(challenge)) }
    private fun page(challenge: String) = "<html><script>ytcfg.set({\"EVENT_ID\": \"ev'1\"});window.ytAtR = '${challenge.replace("\"", "\\x22")}';</script></html>"

    private val youtube = Http { method, url, headers, body ->
        asks += Ask(method, url, headers, body)
        when {
            url.startsWith("https://www.youtube.com/watch") -> song()
            url == "https:$INTERPRETER" -> HttpResponse(200, "var vm1 = {};")
            url == YtmBotGuard.GENERATE_IT_URL -> HttpResponse(200, """["AQID",43200]""")
            else -> HttpResponse(404, "")
        }
    }

    /** A browser that says of every step that it went well; a token of its is the bytes it was asked to bind, turned round. */
    private fun guard(): YtmBotGuard {
        WebView.maker = WebView.Maker { base, _, told ->
            assertEquals("https://www.youtube.com", base)
            pages++
            told.loaded()
            object : WebView.Page {
                override fun run(script: String) {
                    ran += script
                    val nonce = script.substringAfter("(\"").substringBefore("\"")
                    fun say(vararg what: String) = told.said(JSONArray(listOf("SirenBg") + what).toString())
                    when (script.substringBefore('(')) {
                        "sirenAgent" -> say("agent", nonce, AGENT)
                        "sirenRun" -> say("ran", nonce, "SNAPSHOT")
                        "sirenMinter" -> say("ready", nonce)
                        "sirenMint" -> say("minted", nonce, script.split("\"")[3], script.substringAfter('[').substringBefore(']').split(',').reversed().joinToString(","))
                    }
                }
                override fun close() { closed++ }
            }
        }
        return YtmBotGuard(Context(tmp.root), youtube)
    }

    private fun YtmBotGuard.token(video: String, visitor: String, cookie: String?) = runBlocking { getPoToken(video, visitor, cookie) }
    private fun bound(token: String) = String(Base64.getUrlDecoder().decode(token).reversedArray())

    @Test fun `a token comes from the song's page, asked for as the browser that makes it`() {
        val g = guard()
        assertEquals(setOf(PoTokenProviderKind.WEBPAGE_ATTESTATION), g.capabilities.providers)
        val t = g.token("abcdefghijk", "VISITOR", "SAPISID=mine")!!
        assertEquals("the audio's is the song's, the player's the visitor's", "abcdefghijk" to "VISITOR", bound(t.streamingDataToken) to bound(t.playerRequestToken))
        assertEquals("VISITOR", t.visitorData)
        // (never the challenge that knows no page: the audio servers refuse what is made from it)
        assertEquals(listOf("https://www.youtube.com/watch?v=abcdefghijk&app=desktop", "https:$INTERPRETER", YtmBotGuard.GENERATE_IT_URL), urls)
        assertEquals(setOf(AGENT), asks.map { it.headers["User-Agent"] }.toSet())
        assertEquals("VISITOR", asks[0].headers["X-Goog-Visitor-Id"])
        assertEquals("""["${YtmBotGuard.REQUEST_KEY}","SNAPSHOT"]""", asks[2].body)
        // (the account's cookie goes to YouTube's page and to no other request)
        assertEquals(listOf("SAPISID=mine", null, null), asks.map { it.headers["Cookie"] })
        val run = ran.single { it.startsWith("sirenRun(") }
        assertTrue(run, "PROGRAM" in run && run.endsWith("""}, "ev'1")"""))
        assertEquals("minted 2, ok", "minted ${g.minted}, ${g.lastError ?: "ok"}")
    }

    @Test fun `one page serves the songs of one visitor and account`() {
        val g = guard()
        val a = g.token("abcdefghijk", "VISITOR", null)!!
        assertNull("nobody's cookie", asks[0].headers["Cookie"])
        val b = g.token("bcdefghijkl", "VISITOR", null)!!
        assertEquals(1 to 3, pages to asks.size)
        assertEquals(a.playerRequestToken to "bcdefghijkl", b.playerRequestToken to bound(b.streamingDataToken))
        g.token("bcdefghijkl", "OTHER", null)
        assertEquals("another visitor", 2, pages); closed(1)
        // (an account's cookie changes while it stays signed in: YtmSession.renew)
        g.token("bcdefghijkl", "OTHER", "SAPISID=mine; SIDCC=1")
        g.token("bcdefghijkl", "OTHER", "SAPISID=mine; SIDCC=2")
        assertEquals(4, pages); closed(3)
        assertEquals(listOf(null, null, "SAPISID=mine; SIDCC=1", "SAPISID=mine; SIDCC=2"), asks.filter { "/watch" in it.url }.map { it.headers["Cookie"] })
        runBlocking { g.close() }
        closed(4)
    }

    @Test fun `what YouTube says no to is told and not asked again at once`() {
        val g = guard()
        for ((answer, why) in listOf(HttpResponse(302, "") to "the song's page HTTP 302", HttpResponse(200, "<html>Are you a robot?</html>") to "no challenge in the song's page")) {
            asks.clear()
            song = { answer }
            assertNull(g.token("abcdefghijk", "VISITOR", "SAPISID=mine"))
            assertEquals(1, asks.size)
            assertTrue(g.lastError, why in g.lastError!!)
        }
        // (an interpreter from anywhere else is not fetched)
        asks.clear()
        song = { HttpResponse(200, page(challenge.replace("//www.google.com", "//www.example.com"))) }
        assertNull(g.token("abcdefghijk", "VISITOR", null))
        assertTrue(urls.toString(), urls.all { it.startsWith("https://www.youtube.com/watch") })
        assertFalse(g.lastError!!, "VISITOR" in g.lastError!!)
        closed(pages)
    }

    private companion object {
        const val AGENT = "Mozilla/5.0 (made up) Chrome/150"
        const val INTERPRETER = "//www.google.com/js/th/abcdefghijklmnopqrstuvwxyz0123456789.js"
    }
}
