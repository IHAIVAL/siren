package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

/** A sign-in that YouTube stopped taking (the user's PC, 12-24: an empty home, no songs in a search, none that starts), on the phone and the PC. */
abstract class YtmSessionCases {
    /** Where the account is kept: empty. */
    protected abstract fun prefs(): SharedPreferences

    private class Unasked(why: String) : Exception(why)
    private val old = "SID=a; SAPISID=secret/ONE; HSID=x"
    private val new = "SID=b; SAPISID=secret/ONE; HSID=y"
    /** The cookies YouTube takes. */
    private val good = HashSet<String>()
    private val sent = ArrayList<String?>()
    private var fresh: String? = new
    private var renewals = 0
    private var told = 0
    private var ms = 1_000L
    private val web = Http { _, _, headers, _ ->
        sent += headers["Cookie"]
        ms += 10
        answer(headers["Cookie"] in good)
    }
    private val session = YtmSession(web, renew = { renewals++; fresh }, over = { told++ }, now = { ms })

    /** (the head of a real answer, 12-24) */
    private fun answer(known: Boolean) = HttpResponse(200, """{"responseContext": {"serviceTrackingParams": [{"service": "GFEEDBACK", "params": [{"key": "browse_id", "value": "FEmusic_home"},
        {"key": "logged_in", "value": "${if (known) 1 else 0}"}]}]}, "contents": {"sectionListRenderer": {"header": {"chipCloudRenderer": {}}, "contents": [""" +
        (if (known) """{"musicCarouselShelfRenderer": {"title": "Quiet Song"}}, {"musicCarouselShelfRenderer": {}}""" else """{"musicTastebuilderShelfRenderer": {}}""") + "]}}}")

    @Before fun signIn() {
        YtmAuth.init(prefs())
        assertTrue(YtmAuth.save(old))
    }

    @After fun signOut() = YtmAuth.signOut()

    private fun home(body: String = """{"browseId":"FEmusic_home"}""") =
        session.request("POST", YtmCatalog.API_BASE + "browse?prettyPrint=false", mapOf("Origin" to "x") + YtmAuth.headers().orEmpty(), body)

    @Test fun `an answer to a stranger has the sign-in renewed and is asked for again`() {
        good += new
        YtmAuth.noteNeedsToken(true)
        assertTrue(YtmSession.known(home().body)!!)
        assertEquals(listOf(old, new), sent)
        assertEquals(new, YtmAuth.playerCookie())
        assertTrue("what was learnt of the account stays", YtmAuth.needsToken)
        home()
        assertEquals(listOf(old, new, new), sent)
        assertEquals(1 to 0, renewals to told)
        assertFalse(session.isOver)
    }

    @Test fun `a browser that could not be asked says nothing of the sign-in`() {
        good += new
        var there = false
        val session = YtmSession(web, renew = { renewals++; if (there) new else throw Unasked("no browser engine") }, over = { told++ }, now = { ms })
        fun home() = session.request("POST", YtmCatalog.API_BASE + "browse?prettyPrint=false", YtmAuth.headers().orEmpty(), "{}")
        assertFalse(YtmSession.known(home().body)!!)
        assertEquals("no word that it is over", 0, told)
        assertFalse(session.isOver)
        // (and it is asked again, once a minute at most)
        home(); assertEquals(1, renewals)
        there = true; ms += 60_001
        assertTrue(YtmSession.known(home().body)!!)
        assertEquals(new, YtmAuth.playerCookie())
        assertEquals(2 to 0, renewals to told)
    }

    @Test fun `nothing is renewed for one that YouTube takes, or for nobody's`() {
        good += old
        home()
        YtmAuth.signOut()
        home()
        assertEquals(listOf(old, null), sent)
        assertEquals(0, renewals)
    }

    @Test fun `a sign-in that is over is said once and not tried again until another one is there`() {
        for (f in listOf(null, old, new)) {
            YtmAuth.save(old); fresh = f; renewals = 0; told = 0; ms += 120_000
            val s = YtmSession(web, renew = { renewals++; fresh }, over = { told++ }, now = { ms })
            repeat(4) { s.request("POST", YtmCatalog.API_BASE + "browse", YtmAuth.headers()!!, null); ms += 120_000 }
            assertEquals("$f", 1 to true, told to s.isOver)
            assertTrue("$f: $renewals", renewals <= 2)
            good += "SAPISID=other"; YtmAuth.save("SAPISID=other")
            s.request("POST", YtmCatalog.API_BASE + "browse", YtmAuth.headers()!!, null)
            assertFalse(s.isOver)
            good.clear()
        }
    }

    @Test fun `before a song the account is asked about, once in a while`() {
        good += old
        repeat(3) { session.sure { home() } }
        assertEquals(1, sent.size)
        ms += 6 * 60_000
        session.sure { home() }
        assertEquals(2, sent.size)
        YtmAuth.signOut()
        session.sure { home() }
        assertEquals(2, sent.size)
    }

    @Test fun `a list whose connection broke is asked for once more, an edit or a silence is not`() {
        fun tries(at: String, breaks: Int, how: () -> Exception): Pair<Int, Boolean> {
            var n = 0
            val s = YtmSession({ _, _, _, _ -> if (n++ < breaks) throw how() else answer(true) }, renew = { null }, over = {}, now = { ms })
            val ok = runCatching { s.request("POST", YtmCatalog.API_BASE + at, emptyMap(), null) }.isSuccess
            return n to ok
        }
        val broke = { IOException("peer closed connection") }
        assertEquals(2 to true, tries("search?prettyPrint=false", 1, broke))
        assertEquals(2 to false, tries("browse?prettyPrint=false", 5, broke))
        assertEquals(1 to false, tries("browse/edit_playlist?prettyPrint=false", 1, broke))
        assertEquals(1 to false, tries("like/like?prettyPrint=false", 1, broke))
        assertEquals(1 to false, tries("browse?prettyPrint=false", 1) { SocketTimeoutException("timeout") })
    }

    @Test fun `only the catalogue is asked`() {
        for (u in listOf("https://music.youtube.com/youtubei/v1/player", "https://www.youtube.com/youtubei/v1/browse", "https://example.org/"))
            assertThrows(IllegalArgumentException::class.java) { session.request("POST", u, YtmAuth.headers()!!, null) }
        assertTrue(sent.isEmpty())
    }

    @Test fun `the report tells what came and nothing of whose it is`() {
        good += new
        home(); home("""{"browseId":"VLPLsecret","params":"abc"}""")
        session.request("POST", YtmCatalog.API_BASE + "search?prettyPrint=false", YtmAuth.headers()!!, """{"query":"secret words"}""")
        val said = session.report().joinToString("\n")
        assertEquals("""
            youtube sign-in: taken by YouTube, renewed 1
              browse FEmusic_home: HTTP 200, account NOT taken, 1 KB, sectionList 1 chipCloud 1 musicTastebuilderShelf 1, greyed 0, 10 ms
              sign-in read again: a newer one
              browse FEmusic_home again: HTTP 200, account taken, 1 KB, sectionList 1 chipCloud 1 musicCarouselShelf 2, greyed 0, 10 ms
              browse a page (filtered): HTTP 200, account taken, 1 KB, sectionList 1 chipCloud 1 musicCarouselShelf 2, greyed 0, 10 ms
              search: HTTP 200, account taken, 1 KB, sectionList 1 chipCloud 1 musicCarouselShelf 2, greyed 0, 10 ms
        """.trimIndent(), said)
        for (s in listOf("secret", "SAPISID", "SID=", "Quiet", "PL")) assertFalse(s, s in said)
    }

    /** (user 12-27 "뮤직 구독 없는 계정": what such an account is sent is not known, so a part Siren has never seen is named too) */
    @Test fun `an answer is told by its parts, known here or not, and by nothing it holds`() {
        val parts = (1..16).joinToString(",") { """{"new${'a' + it}Renderer" : {"text": "Secret song", "videoId": "secretId"}}""" }
        val said = YtmSession.shape("""{"messageRenderer": {"text": "\"SecretRenderer\": x"}, "list": [$parts], "rows": [
            {"musicItemRendererDisplayPolicy": "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT"}, {"musicItemRendererDisplayPolicy": "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT"}]}""")
        assertEquals("2 KB, message 1 " + ('b'..'n').joinToString(" ") { "new$it 1" } + " (+3 kinds), greyed 2", said)
        assertEquals("1 KB, no parts, greyed 0", YtmSession.shape("{}"))
    }

    // ---- a working sign-in is never lost, nor another account's put in its place

    @Test fun `another account in Siren's page is not taken for this one`() {
        fresh = "SID=c; SAPISID=secret/TWO"; good += fresh!!
        home()
        assertEquals("not even tried", listOf<String?>(old), sent)
        assertEquals(old, YtmAuth.playerCookie())
        assertEquals(1 to true, told to session.isOver)
        assertTrue(session.ended.value)
    }

    @Test fun `a cookie YouTube does not take either is not kept`() {
        home()
        assertEquals(listOf(old, new), sent)
        assertEquals(old, YtmAuth.playerCookie())
        assertTrue(session.isOver)
    }

    @Test fun `one that could not be tried out is not kept, and says nothing of the sign-in`() {
        var breaks = false
        val s = YtmSession({ m, u, h, b -> if (breaks) throw SocketTimeoutException("timeout") else web.request(m, u, h, b) },
            renew = { breaks = true; new }, over = { told++ }, now = { ms })
        assertThrows(SocketTimeoutException::class.java) { s.request("POST", YtmCatalog.API_BASE + "browse?x", YtmAuth.headers()!!, null) }
        assertEquals(old, YtmAuth.playerCookie())
        assertEquals(0 to false, told to s.isOver)
    }

    @Test fun `whoever signed out or in while the page was asked stays so`() {
        good += new
        for (meanwhile in listOf(null, "SID=d; SAPISID=secret/THREE")) {
            YtmAuth.save(old); sent.clear(); ms += 60_001
            val s = YtmSession(web, renew = { if (meanwhile == null) YtmAuth.signOut() else YtmAuth.save(meanwhile); new }, over = { told++ }, now = { ms })
            s.request("POST", YtmCatalog.API_BASE + "browse?x", YtmAuth.headers()!!, null)
            assertEquals(meanwhile, YtmAuth.playerCookie())
            assertEquals("the page of one account is not asked for as another", listOf<String?>(old), sent)
            assertEquals(0 to false, told to s.isOver)
        }
    }

    @Test fun `a renewed sign-in keeps what is known of the account`() {
        good += new
        YtmAuth.setProfile("Jiho", "photo")
        home()
        assertEquals(YtmAuth.Account("Jiho", "photo"), YtmAuth.account.value)
        assertFalse("another's", YtmAuth.renew(new, "SAPISID=secret/TWO"))
        assertFalse("no longer the one kept", YtmAuth.renew(old, new))
        assertEquals(new, YtmAuth.playerCookie())
    }

    @Test fun `a name that comes after somebody else signed in is not theirs`() {
        val asked = YtmAuth.playerCookie()
        YtmAuth.save("SAPISID=secret/TWO")
        YtmAuth.setProfile("Jiho", "photo", asked)
        assertFalse("Jiho" == YtmAuth.account.value?.name)
    }
}
