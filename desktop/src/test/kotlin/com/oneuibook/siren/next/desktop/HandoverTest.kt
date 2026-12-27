package com.oneuibook.siren.next.desktop

import android.net.Uri
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.ffi.Passing
import com.oneuibook.siren.next.core.ffi.Taking
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.ffi.GrantListener
import com.oneuibook.siren.next.desktop.ffi.PassListener
import com.oneuibook.siren.next.desktop.ffi.WebPlayerInterface
import com.oneuibook.siren.next.link.Handover.Trip
import com.oneuibook.siren.next.lyrics.MachineTranslate
import com.oneuibook.siren.next.settings.SignIns.Kind
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The user's sign-ins from one whole PC app to another ([TwoSirens]), over real sockets; Spotify and the browser are made up, and so is
 * every value (docs/ACCOUNT_HANDOVER_PLAN.md 7).
 */
class HandoverTest : TwoSirens() {
    private val client = "0123456789abcdef0123456789abcdef"
    /** What was asked of Spotify's sign-in, by whom. */
    private val asked = CopyOnWriteArrayList<String>()
    /** Spotify does not take the sign-in that came. */
    @Volatile private var refuses = false

    override fun http(name: String) = Http { _, url, _, body ->
        if (!url.startsWith("https://accounts.spotify.com/api/token")) return@Http HttpResponse(404, "{}")
        asked += "$name ${body!!.substringBefore('&')}" + (Regex("refresh_token=([^&]+)").find(body.substringAfter('&'))?.let { " ${it.groupValues[1]}" } ?: "")
        when {
            "grant_type=authorization_code" in body -> HttpResponse(200, """{"access_token":"SECRET-a1","refresh_token":"SECRET-for-the-other","expires_in":3600,"scope":"streaming"}""")
            refuses -> HttpResponse(400, """{"error":"invalid_grant"}""")
            "SECRET-for-the-other" in body -> HttpResponse(200, """{"access_token":"SECRET-a2","refresh_token":"SECRET-next","expires_in":3600}""")
            else -> HttpResponse(200, """{"access_token":"SECRET-a3","expires_in":3600}""")
        }
    }

    /** The browser engine of one PC: what it was asked, and the session in it. */
    private class Browser(var session: Pair<String, String?>? = null) {
        val calls = CopyOnWriteArrayList<String>()
        @Volatile var address: String? = null
        @Volatile var kept = false
        @Volatile var window: GrantListener? = null
        val web = Proxy.newProxyInstance(HandoverTest::class.java.classLoader, arrayOf(WebPlayerInterface::class.java)) { _, m, a ->
            val name = m.name.substringBefore('-')
            calls += name
            when (name) {
                "signInOther" -> { address = a[0] as String; kept = a[2] as Boolean; window = a[3] as GrantListener }
                "siteSession" -> (a[0] as PassListener).there(session?.first, session?.second)
                "siteSessionPut" -> { session = a[0] as String to a[1] as String?; (a[2] as PassListener).there(a[0] as String, a[1] as String?) }
            }
            Unit
        } as WebPlayerInterface
        /** Back from Spotify's page. */
        fun back(with: String = "code=C") = window!!.returned("sirenmusic://callback?$with&state=" + Uri.parse(address!!).getQueryParameter("state"))
    }

    private val here = Browser("SECRET-dc" to "SECRET-key")
    private val there = Browser()

    private fun PcApp.kept(k: String) = SecureVault.get(prefs, k)

    /** [laptop] is signed in to everything, and both are of one group. */
    private fun ready() {
        ui {
            laptop.browser = { here.web }; desk.browser = { there.web }
            laptop.auth.switchClient(client)
            SecureVault.put(laptop.prefs, "refresh_token", "SECRET-own")
            SecureVault.put(laptop.prefs, MachineTranslate.KEY_DEEPL, "SECRET-deepl")
            SecureVault.put(laptop.prefs, "ytm_cookie", "SECRET-ytm")
            laptop.browse.scrobbler.takeLastfm("SECRET-lk", "SECRET-ls", "SECRET-lt", "listener")
            laptop.spotifyOpen.signed(true)
        }
        pair()
    }

    private fun code() = (laptop.link.handover.passing.value as Passing.Showing).code

    /** What is said of it anywhere: nothing of a sign-in. */
    private fun quiet(vararg codes: String) {
        for (a in listOf(laptop, desk)) {
            lateinit var said: String
            ui { said = a.report() + a.link.core.now() + a.spotify.errors + a.spotifyOpen.line() }
            for (no in listOf("SECRET", *codes)) assertFalse("$no in $said", no in said)
        }
        assertTrue("$told", told.none { "SECRET" in it })
    }

    @Test fun `what was picked is there after the code, with a Spotify sign-in of its own`() {
        ready()
        val kinds = setOf(Kind.SPOTIFY, Kind.TRANSLATE, Kind.LASTFM, Kind.WEB)
        ui { assertEquals(kinds, laptop.link.handover.here()); laptop.link.handover.give(kinds) }
        until("Spotify's page is open") { laptop.link.handover.trip.value == Trip.AT_SPOTIFY && here.window != null }
        assertTrue("as who is signed in to the web player", here.kept)
        assertTrue("the player's own sign-in is left alone", "signIn" !in here.calls)
        here.back()
        until("the code is there") { laptop.link.handover.passing.value is Passing.Showing }
        val code = code()
        ui { assertTrue(desk.link.handover.take(code)) }
        until("it came") { desk.link.handover.came.value != null }
        val came = desk.link.handover.came.value!!
        assertEquals("laptop" to emptyList<String>(), came.name to came.failed)
        assertEquals(kinds.map { it.key }.toSet(), came.took.toSet())
        until("and that is known here") { laptop.link.handover.passing.value is Passing.Done }
        val done = laptop.link.handover.passing.value as Passing.Done
        assertEquals(kinds.map { it.key }.toSet() to 0, done.took.toSet() to done.failed.size)

        assertEquals(client, desk.auth.clientId)
        assertEquals("what followed the one that was sent", "SECRET-next", desk.kept("refresh_token"))
        assertTrue(desk.auth.loggedIn && desk.browse.scrobbler.lastfmOn())
        assertEquals("SECRET-deepl", desk.kept(MachineTranslate.KEY_DEEPL))
        assertEquals("SECRET-dc" to "SECRET-key", there.session)
        until("the web player is signed in there") { desk.spotifyOpen.signedIn.value }
        assertNull("YouTube Music stays where it is", desk.kept("ytm_cookie"))
        assertEquals("this one's own is as it was", "SECRET-own", laptop.kept("refresh_token"))
        assertTrue("nothing of the other's stays here", laptop.prefs.all.values.none { "SECRET-for-the-other" in "$it" || "SECRET-a1" in "$it" })
        assertEquals("sign-in handover: sent 1, taken 0" to "sign-in handover: sent 0, taken 1", laptop.link.handover.line() to desk.link.handover.line())
        quiet(code)
    }

    @Test fun `a sign-in Spotify refuses costs the other device nothing, and the rest is taken`() {
        ready()
        ui { desk.auth.switchClient("fedcba9876543210fedcba9876543210"); SecureVault.put(desk.prefs, "refresh_token", "SECRET-desk") }
        ui { laptop.link.handover.give(setOf(Kind.SPOTIFY, Kind.TRANSLATE)) }
        until("Spotify's page is open") { here.window != null }
        here.back()
        until("the code is there") { laptop.link.handover.passing.value is Passing.Showing }
        refuses = true
        ui { desk.link.handover.take(code()) }
        until("it came") { desk.link.handover.came.value != null }
        assertEquals(listOf("translate") to listOf("spotify"), desk.link.handover.came.value!!.run { took to failed })
        assertEquals("SECRET-desk" to "fedcba9876543210fedcba9876543210", desk.kept("refresh_token") to desk.auth.clientId)
        until("and that is said here") { laptop.link.handover.passing.value is Passing.Done }
        assertEquals(listOf("spotify"), (laptop.link.handover.passing.value as Passing.Done).failed)
        quiet()
    }

    @Test fun `after a wrong code nothing goes, and that code is good for nothing more`() {
        ready()
        ui { laptop.link.handover.give(setOf(Kind.TRANSLATE)) }
        until("the code is there") { laptop.link.handover.passing.value is Passing.Showing }
        val right = code()
        val wrong = if (right == "123456") "654321" else "123456"
        ui { desk.link.handover.take(wrong) }
        until("refused on both") { laptop.link.handover.passing.value == Passing.Failed && desk.link.handover.taking.value == Taking.Failed }
        ui { desk.link.handover.take(right) }
        until("nobody shows a code any more", 40) { desk.link.handover.taking.value.let { it == Taking.NotFound || it == Taking.Used } }
        assertNull(desk.kept(MachineTranslate.KEY_DEEPL))
        assertNull(desk.link.handover.came.value)
        quiet(right, wrong)
    }

    @Test fun `Spotify's window closed, or a no in it, sends nothing`() {
        ready()
        ui { laptop.link.handover.give(setOf(Kind.SPOTIFY)) }
        until("open") { here.window != null }
        here.window!!.closed()
        until("called off") { laptop.link.handover.trip.value == Trip.NONE }
        assertEquals(Passing.Idle, laptop.link.handover.passing.value)
        // (what still comes of it is not even fetched)
        here.back()
        until("said") { told.contains(laptop.getString(R.string.handover_lost)) }
        ui { laptop.link.handover.give(setOf(Kind.SPOTIFY)) }
        here.back("error=access_denied")
        until("denied") { laptop.link.handover.trip.value == Trip.DENIED }
        ui { laptop.link.handover.give(setOf(Kind.SPOTIFY)); laptop.link.handover.stopGiving() }
        assertEquals("the window goes with it", "signInOtherEnd", here.calls.last())
        assertTrue("$asked", asked.none { "authorization_code" in it })
        assertTrue(laptop.auth.loggedIn)
    }
}
