package com.oneuibook.siren.next.desktop

import android.content.Context
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmCatalog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.SocketTimeoutException

/** A sign-in that YouTube stopped taking (the user's PC, 12-24: an empty home, no songs in a search, none that starts). */
class PcYtmSessionTest {
    @get:Rule val tmp = TemporaryFolder()
    private val old = "SID=a; SAPISID=secret/ONE; HSID=x"
    private val new = "SID=b; SAPISID=secret/ONE; HSID=y"
    /** The cookies YouTube takes. */
    private val good = HashSet<String>()
    private val sent = ArrayList<String?>()
    private var fresh: String? = new
    private var renewals = 0
    private var told = 0
    private var ms = 1_000L
    private var was = SecureVault.seal
    private val web = Http { _, _, headers, _ ->
        sent += headers["Cookie"]
        ms += 10
        answer(headers["Cookie"] in good)
    }
    private val session = PcYtmSession(web, renew = { renewals++; fresh }, over = { told++ }, now = { ms })

    /** (the head of a real answer, 12-24) */
    private fun answer(known: Boolean) = HttpResponse(200, """{"responseContext": {"serviceTrackingParams": [{"service": "GFEEDBACK", "params": [{"key": "browse_id", "value": "FEmusic_home"},
        {"key": "logged_in", "value": "${if (known) 1 else 0}"}]}]}, "contents": {"sectionListRenderer": {"header": {"chipCloudRenderer": {}}, "contents": [""" +
        (if (known) """{"musicCarouselShelfRenderer": {"title": "Quiet Song"}}, {"musicCarouselShelfRenderer": {}}""" else """{"musicTastebuilderShelfRenderer": {}}""") + "]}}}")

    @Before fun signIn() {
        Libraries.find()
        was = SecureVault.seal
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        YtmAuth.init(Context(tmp.root).getSharedPreferences("s", 0))
        assertTrue(YtmAuth.save(old))
    }

    @After fun signOut() { YtmAuth.signOut(); SecureVault.seal = was }

    private fun home(body: String = """{"browseId":"FEmusic_home"}""") =
        session.request("POST", YtmCatalog.API_BASE + "browse?prettyPrint=false", mapOf("Origin" to "x") + YtmAuth.headers().orEmpty(), body)

    @Test fun `an answer to a stranger has the sign-in renewed and is asked for again`() {
        good += new
        YtmAuth.noteNeedsToken(true)
        assertTrue(PcYtmSession.known(home().body)!!)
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
        val session = PcYtmSession(web, renew = { renewals++; if (there) new else throw PcYtm.Unasked("no browser engine") }, over = { told++ }, now = { ms })
        fun home() = session.request("POST", YtmCatalog.API_BASE + "browse?prettyPrint=false", YtmAuth.headers().orEmpty(), "{}")
        assertFalse(PcYtmSession.known(home().body)!!)
        assertEquals("no word that it is over", 0, told)
        assertFalse(session.isOver)
        // (and it is asked again, once a minute at most)
        home(); assertEquals(1, renewals)
        there = true; ms += 60_001
        assertTrue(PcYtmSession.known(home().body)!!)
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
            val s = PcYtmSession(web, renew = { renewals++; fresh }, over = { told++ }, now = { ms })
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
            val s = PcYtmSession({ _, _, _, _ -> if (n++ < breaks) throw how() else answer(true) }, renew = { null }, over = {}, now = { ms })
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
              browse FEmusic_home: HTTP 200, account NOT taken, chipCloud 1 musicTastebuilderShelf 1, 10 ms
              sign-in renewed: yes
              browse FEmusic_home again: HTTP 200, account taken, chipCloud 1 musicCarouselShelf 2, 10 ms
              browse a page (filtered): HTTP 200, account taken, chipCloud 1 musicCarouselShelf 2, 10 ms
              search: HTTP 200, account taken, chipCloud 1 musicCarouselShelf 2, 10 ms
        """.trimIndent(), said)
        for (s in listOf("secret", "SAPISID", "SID=", "Quiet", "PL")) assertFalse(s, s in said)
    }
}
