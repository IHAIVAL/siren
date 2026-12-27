package com.oneuibook.siren.next.spotify

import android.content.Context
import android.net.Uri
import com.oneuibook.siren.next.SecureVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SpotifyAuthApiTest {
    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("spotify_test", Context.MODE_PRIVATE)
    private var clock = 1_000_000L
    private val sent = mutableListOf<String>()
    private val answers = ArrayDeque<HttpResponse>()
    /** What happens while a request is under way. */
    private var network: () -> Unit = {}
    private val http = Http { method, url, headers, body ->
        sent += "$method $url ${headers["Authorization"] ?: ""} ${body ?: ""}"
        network()
        answers.removeFirstOrNull() ?: HttpResponse(200, "{}")
    }
    private lateinit var auth: SpotifyAuth
    private lateinit var api: SpotifyApi

    @Before fun setUp() {
        prefs.edit().clear().apply()
        auth = SpotifyAuth(prefs, http) { clock }
        auth.switchClient("client123")
        api = SpotifyApi(auth, prefs, http, { clock }, { clock += it })
    }

    private fun signIn(access: String = "AT1", refresh: String = "RT1") {
        val url = Uri.parse(auth.authorizeUrl())
        assertEquals("S256", url.getQueryParameter("code_challenge_method"))
        assertEquals(SpotifyAuth.REDIRECT, url.getQueryParameter("redirect_uri"))
        answers += HttpResponse(200, """{"access_token":"$access","refresh_token":"$refresh","expires_in":3600,"scope":"streaming user-read-private"}""")
        auth.handleRedirect(Uri.parse("sirenmusic://callback?code=C&state=" + url.getQueryParameter("state")))
    }

    @Test fun pkceSignInStoresTokensEncrypted() {
        signIn()
        assertTrue(auth.loggedIn)
        assertTrue(auth.hasScope("streaming"))
        assertTrue(sent.last().contains("code_verifier="))
        assertTrue(SecureVault.isEncryptedValue(prefs.getString("refresh_token", null)))
        assertFalse(prefs.all.values.any { it.toString().contains("RT1") || it.toString().contains("AT1") })
    }

    @Test fun challengeIsS256Base64Url() {
        val v = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r0wAlYJ5Bi4_2w"
        val want = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(v.toByteArray()))
        assertEquals(want, SpotifyAuth.challenge(v))
        assertFalse(want.contains('=') || want.contains('+') || want.contains('/'))
    }

    @Test fun wrongOrReplayedStateIsRefused() {
        val state = Uri.parse(auth.authorizeUrl()).getQueryParameter("state")
        expectError { auth.handleRedirect(Uri.parse("sirenmusic://callback?code=C&state=other")) }
        // the right state after a failed try: already used up
        expectError { auth.handleRedirect(Uri.parse("sirenmusic://callback?code=C&state=$state")) }
        assertFalse(auth.loggedIn)
        assertTrue("no token request was sent", sent.none { it.contains("accounts.spotify.com") })
    }

    @Test fun expiredTokenIsRefreshed() {
        signIn()
        clock += 3_600_000
        answers += HttpResponse(200, """{"access_token":"AT2","expires_in":3600}""")
        assertEquals("AT2", auth.token())
        assertTrue(sent.last().contains("grant_type=refresh_token"))
    }

    @Test fun onlyTheApiHostGetsTheToken() {
        signIn()
        expectError { api.call("GET", "https://evil.example/v1/me") }
        expectError { api.call("GET", "http://api.spotify.com/v1/me") }
        assertTrue(sent.none { it.contains("evil") || it.contains("http://") })
        assertTrue(SpotifyApi.isAllowedApiUrl("https://api.spotify.com/v1/me"))
    }

    @Test fun unauthorizedRefreshesOnceAndRetries() {
        signIn()
        answers += HttpResponse(401, "{}")
        answers += HttpResponse(200, """{"access_token":"AT2","expires_in":3600}""")
        answers += HttpResponse(200, """{"id":"me"}""")
        assertEquals("me", api.call("GET", "/me").getString("id"))
        assertTrue(sent.last().contains("Bearer AT2"))
    }

    /**
     * QUOTA_EXCEEDED is honoured whole and kept; playback still works. API_MIN_PLAN C13: first for its own kind only (other
     * kinds go on); a second kind out of quota while the first waits: every browsing request waits.
     */
    @Test fun quotaWaitIsHonouredAndKeptButPlaybackStillWorks() {
        signIn()
        answers += HttpResponse(429, """{"error":{"status":429,"reason":"QUOTA_EXCEEDED"}}""", mapOf("Retry-After" to "30000"))
        expectError { api.call("GET", "/browse/new-releases") }
        var n = sent.size
        expectError { api.call("GET", "/browse/categories") }
        assertEquals("its kind waits: no request", n, sent.size)
        assertEquals("not every kind", 0L, api.browseWaitMs())
        answers += HttpResponse(200, "{}")
        api.call("GET", "/artists/x")
        assertEquals("another kind goes on", n + 1, sent.size)
        answers += HttpResponse(429, """{"error":{"status":429,"reason":"QUOTA_EXCEEDED"}}""", mapOf("Retry-After" to "30000"))
        expectError { api.call("GET", "/albums/x") }
        n = sent.size
        expectError { api.call("GET", "/search?q=a&type=track") }
        assertEquals("two kinds out: no request while waiting", n, sent.size)
        assertTrue(api.browseWaitMs() > 29_000_000)
        assertEquals("kept across restarts", prefs.getLong("rate_cooldown_until", 0), clock + 30_000_000)
        api.call("PUT", "/me/player/pause")
        api.call("GET", "/me/player/devices")
        assertEquals(n + 2, sent.size)
    }

    @Test fun emptyAndArrayAnswers() {
        signIn()
        answers += HttpResponse(204, "")
        assertEquals(0, api.call("PUT", "/me/player/play").length())
        answers += HttpResponse(200, "[true,false]")
        assertEquals(2, api.call("GET", "/me/tracks/contains?ids=a,b").getJSONArray("items").length())
    }

    // ---- a sign-in for another of the user's Sirens (docs/ACCOUNT_HANDOVER_PLAN.md)

    /** Spotify's page for it, and back with [answer]. */
    private fun grant(answer: String = """{"access_token":"AT9","refresh_token":"RT9","expires_in":3600,"scope":"streaming"}"""): SpotifyAuth.Grant {
        val state = Uri.parse(auth.grantUrl()).getQueryParameter("state")
        val back = Uri.parse("sirenmusic://callback?code=C&state=$state")
        assertTrue(auth.isGrant(back))
        answers += HttpResponse(200, answer)
        return auth.grantFrom(back)
    }

    @Test fun aSignInForAnotherDeviceLeavesThisOnesAsItIsAndIsNotKept() {
        signIn()
        val before = prefs.all.toMap()
        val g = grant()
        assertEquals(listOf("client123", "RT9", "streaming"), listOf(g.clientId, g.refresh, g.scope))
        assertEquals("nothing here is another", before, prefs.all.toMap())
        assertEquals("AT1", auth.token())
        assertEquals("a sign-in", "$g")
        assertTrue(sent.last().contains("grant_type=authorization_code") && sent.last().contains("code_verifier="))
    }

    @Test fun theTwoSignInsThatCanBeUnderWayAreToldApart() {
        val own = Uri.parse(auth.authorizeUrl()).getQueryParameter("state")
        val other = Uri.parse(auth.grantUrl()).getQueryParameter("state")
        fun back(state: String?) = Uri.parse("sirenmusic://callback?code=C&state=$state")
        assertFalse(auth.isGrant(back(own)))
        assertTrue(auth.isGrant(back(other)))
        assertFalse(auth.isGrant(Uri.parse("sirenmusic://callback?code=C")))
        assertFalse(auth.isGrant(Uri.parse("https://callback/?state=$other")))
        // (one's answer is none for the other, and uses up nothing of it)
        expectError { auth.grantFrom(back(own)) }
        answers += HttpResponse(200, """{"access_token":"AT1","refresh_token":"RT1","expires_in":3600}""")
        auth.handleRedirect(back(own))
        assertTrue(auth.loggedIn)
        expectError { auth.grantFrom(back(other)) }
        assertEquals("one question to Spotify, this device's own", 1, sent.count { "api/token" in it })
    }

    @Test fun aSignInCalledOffIsNotFetched() {
        val back = Uri.parse("sirenmusic://callback?code=C&state=" + Uri.parse(auth.grantUrl()).getQueryParameter("state"))
        auth.dropGrant()
        assertTrue("still known as one, so that it is not taken for this device's own", auth.isGrant(back))
        expectError { auth.grantFrom(back) }
        assertTrue(sent.none { "api/token" in it })
        assertTrue(prefs.all.keys.none { it.startsWith("give_") })
        // (said no on Spotify's page)
        val state = Uri.parse(auth.grantUrl()).getQueryParameter("state")
        expectError { auth.grantFrom(Uri.parse("sirenmusic://callback?error=access_denied&state=$state")) }
        assertTrue(sent.none { "api/token" in it })
    }

    @Test fun aSignInThatCameIsUsedWithWhatTryingItBrought() {
        signIn()
        answers += HttpResponse(200, """{"access_token":"AT5","refresh_token":"RT6","expires_in":3600}""")
        val t = auth.tryGrant(SpotifyAuth.Grant("other456", "RT5", "streaming"))!!
        assertTrue(sent.last().contains("refresh_token=RT5") && sent.last().contains("client_id=other456"))
        assertEquals("nothing changed by trying", "client123" to "RT1", auth.clientId to SecureVault.get(prefs, "refresh_token"))
        auth.take(t)
        assertEquals("other456", auth.clientId)
        assertTrue(auth.loggedIn && auth.hasScope("streaming"))
        val asked = sent.size
        assertEquals("AT5", auth.token())
        assertEquals("no other question", asked, sent.size)
        // (the one that was sent is used up: the next question is with what followed it)
        clock += 3_600_000
        answers += HttpResponse(200, """{"access_token":"AT7","expires_in":3600}""")
        assertEquals("AT7", auth.token())
        assertTrue(sent.last().contains("refresh_token=RT6"))
        assertFalse(prefs.all.values.any { v -> listOf("RT5", "RT6", "AT5").any { it in "$v" } })
    }

    @Test fun aRefusedSignInChangesNothingAndOneThatCouldNotBeTriedIsKept() {
        signIn()
        val g = SpotifyAuth.Grant("other456", "RT5", "streaming")
        answers += HttpResponse(400, """{"error":"invalid_grant"}""")
        assertEquals(null, auth.tryGrant(g))
        assertEquals("client123" to "RT1", auth.clientId to SecureVault.get(prefs, "refresh_token"))
        for (code in listOf(503, 429)) { answers += HttpResponse(code, "{}"); assertTrue("$code", auth.tryGrant(g) != null) }
        network = { throw java.io.IOException("no network") }
        auth.take(auth.tryGrant(g)!!)
        assertEquals("other456" to "RT5", auth.clientId to SecureVault.get(prefs, "refresh_token"))
        network = {}
        answers += HttpResponse(200, """{"access_token":"AT5","refresh_token":"RT6","expires_in":3600}""")
        assertEquals("AT5", auth.token())
        assertTrue(sent.last().contains("refresh_token=RT5"))
    }

    @Test fun switchingClientDropsTheSignIn() {
        signIn()
        assertTrue(auth.switchClient("other"))
        assertFalse(auth.loggedIn)
    }

    /** 와이드 폴드 self test 12-20: a phone Spotify was never set up on (self test SKIP) is told from one whose Client ID was emptied (FAIL). */
    @Test fun aClientIdNeverEnteredIsToldFromAnEmptiedOne() {
        prefs.edit().clear().apply()
        val fresh = SpotifyAuth(prefs, http) { clock }
        assertFalse(fresh.configured || fresh.everConfigured)
        fresh.switchClient("abc")
        fresh.switchClient("")
        assertFalse(fresh.configured)
        assertTrue(fresh.everConfigured)
    }

    private fun refused(why: String, code: Int = 400) = HttpResponse(code, """{"error":"$why","error_description":"Refresh token revoked"}""")
    private fun refreshes() = sent.count { "grant_type=refresh_token" in it }
    private fun failure(block: () -> Unit): Exception { try { block() } catch (e: Exception) { return e }; throw AssertionError("expected a failure") }

    /**
     * Code audit 12-25 B: a refresh token Spotify takes no more (it lasts 180 days, or the user took the app's access away)
     * left the app looking signed in, with every request failing and asking the token address again.
     */
    @Test fun aSignInSpotifyEndedIsOverAtOnceAndAskedForOnce() {
        signIn()
        var told = 0
        auth.onLapse = { told++ }
        clock += 3_600_000
        answers += refused("invalid_grant")
        val e = failure { api.call("GET", "/me") } as ApiError
        assertEquals("a page and a play say: sign in", 401 to "login", e.code to e.reason)
        assertFalse(auth.loggedIn)
        assertTrue("it was not the user who signed out", auth.lapsed)
        assertFalse(prefs.contains("refresh_token") || prefs.contains("access_token"))
        val n = sent.size
        repeat(3) { assertEquals(401, (failure { api.call("GET", "/me") } as ApiError).code) }
        assertEquals("nothing more is asked", n, sent.size)
        assertEquals("the pages are told once", 1, told)
        // signed in again: as ever, with the new tokens
        signIn()
        assertTrue(auth.loggedIn)
        assertFalse(auth.lapsed)
        assertEquals("AT1", auth.token())
        auth.logout()
        assertFalse("signed out by the user", auth.loggedIn || auth.lapsed)
    }

    /** Spotify, "When a refresh fails": only invalid_grant is the user's; anything else keeps the tokens for another try. */
    @Test fun nothingButInvalidGrantEndsTheSignIn() {
        signIn()
        auth.onLapse = { fail("told of the end") }
        clock += 3_600_000
        val others = listOf(refused("invalid_client"), refused("invalid_request"), refused("server_error"), HttpResponse(400, "<html>invalid_grant</html>"), HttpResponse(400, ""),
            HttpResponse(400, """{"error":{"status":400,"message":"invalid_grant"}}"""), refused("invalid_grant", 503), HttpResponse(429, "{}", mapOf("Retry-After" to "1")), HttpResponse(500, ""),
            HttpResponse(200, "<html>sign in to this Wi-Fi</html>"), HttpResponse(200, "{}"))
        for (a in others) {
            answers += a
            failure { auth.token() }
            assertTrue("${a.code} ${a.body}", auth.loggedIn)
        }
        for (x in listOf(java.net.SocketTimeoutException("slow"), java.net.UnknownHostException("away"), java.io.IOException("reset"))) {
            network = { throw x }
            assertEquals(x, failure { auth.token() })
            assertTrue("$x", auth.loggedIn)
        }
        network = {}
        answers += HttpResponse(200, """{"access_token":"AT2","expires_in":3600}""")
        assertEquals("the same refresh token still does", "AT2", auth.token())
        assertTrue(sent.last(), "refresh_token=RT1&" in sent.last())
    }

    /** The way back from Spotify's page with the network away: a failure as every other (the app catches [ApiError] only). */
    @Test fun aSignInWithoutAnAnswerFailsAsOneThatIsRefused() {
        for (x in listOf({ throw java.net.UnknownHostException("away") }, { answers += HttpResponse(200, "<html>Wi-Fi</html>") }, { answers += HttpResponse(200, "{}") },
            { answers += HttpResponse(200, """{"access_token":"SECRET","refresh_token":"SEC""") })) {
            val state = Uri.parse(auth.authorizeUrl()).getQueryParameter("state")
            network = x
            val e = failure { auth.handleRedirect(Uri.parse("sirenmusic://callback?code=C&state=$state")) }
            assertTrue("$e", e is ApiError)
            assertFalse("what is said of it holds no token", "SEC" in e.message.orEmpty())
            assertFalse(auth.loggedIn || auth.lapsed)
        }
    }

    /** A sign-in made while the old one was being refused stays, and is what the caller gets. */
    @Test fun aRefusalOfTheOldSignInDoesNotEndTheNewOne() {
        signIn()
        auth.onLapse = { fail("told of the end") }
        clock += 3_600_000
        network = {
            network = {}
            signIn("AT9", "RT9")
            answers += refused("invalid_grant")
        }
        assertEquals("AT9", auth.token())
        assertTrue(auth.loggedIn)
        assertEquals("RT9", SecureVault.get(prefs, "refresh_token"))
    }

    /** Signing out does not wait for a refresh that is under way (it is a tap), and its answer signs nobody in again. */
    @Test fun signingOutDuringARefreshStays() {
        signIn()
        clock += 3_600_000
        network = {
            network = {}
            val tap = Thread { auth.logout() }.apply { start(); join(10_000) }
            assertFalse("the tap waits for the network", tap.isAlive)
            answers += HttpResponse(200, """{"access_token":"AT2","refresh_token":"RT2","expires_in":3600}""")
        }
        assertEquals("login", (failure { auth.token() } as ApiError).reason)
        assertFalse(auth.loggedIn || prefs.contains("refresh_token") || prefs.contains("access_token"))
    }

    /** Spotify takes the old refresh token no more once it gave a new one: the new one is on the disk before it is needed. */
    @Test fun aNewRefreshTokenIsOnTheDiskAtOnce() {
        signIn()
        clock += 3_600_000
        val done = ArrayList<String>()
        val watched = object : android.content.SharedPreferences by prefs {
            override fun edit(): android.content.SharedPreferences.Editor {
                val e = prefs.edit()
                return object : android.content.SharedPreferences.Editor by e {
                    override fun putString(key: String, v: String?) = apply { done += key; e.putString(key, v) }
                    override fun commit() = e.commit().also { done += "on the disk" }
                }
            }
        }
        answers += HttpResponse(200, """{"access_token":"AT2","refresh_token":"RT2","expires_in":3600}""")
        assertEquals("AT2", SpotifyAuth(watched, http) { clock }.token())
        assertTrue("$done", done.lastIndexOf("on the disk") > done.lastIndexOf("refresh_token") && "refresh_token" in done)
        val file = java.io.File(RuntimeEnvironment.getApplication().dataDir, "shared_prefs/spotify_test.xml").readText()
        assertEquals("RT2", SecureVault.get(prefs, "refresh_token"))
        assertTrue(prefs.getString("refresh_token", null)!! in file)
    }

    /** The vault did not take the new refresh token: it is held and put there again, and used meanwhile. */
    @Test fun aRefreshTokenThatCouldNotBeKeptIsKeptLater() {
        signIn()
        clock += 3_600_000
        val key = SecureVault::class.java.getDeclaredField("testFallbackKey").apply { isAccessible = true }
        val good = key.get(SecureVault)
        try {
            network = { network = {}; key.set(SecureVault, javax.crypto.spec.SecretKeySpec(ByteArray(5), "AES")) }
            answers += HttpResponse(200, """{"access_token":"AT2","refresh_token":"RT2","expires_in":3600}""")
            assertEquals("AT2", auth.token())
            assertTrue("still signed in", auth.loggedIn)
            assertEquals("AT2", auth.token())
            assertFalse(prefs.all.values.any { "RT2" in it.toString() || "AT2" in it.toString() })
            clock += 3_600_000
            answers += HttpResponse(200, """{"access_token":"AT3","expires_in":3600}""")
            assertEquals("AT3", auth.token())
            assertTrue("the new one is used", "refresh_token=RT2&" in sent.last())
        } finally { key.set(SecureVault, good) }
        assertEquals("AT3", auth.token())
        assertEquals("RT2", SecureVault.get(prefs, "refresh_token"))
        val n = refreshes()
        assertTrue("the next start has it", SpotifyAuth(prefs, http) { clock }.loggedIn)
        assertEquals(n, refreshes())
    }

    /** Code audit 12-25 D: every request opened the vault again. */
    @Test fun theAccessTokenIsTakenOutOfTheVaultOnce() {
        signIn()
        var reads = 0
        val counted = object : android.content.SharedPreferences by prefs {
            override fun getString(key: String, d: String?): String? { if (key == "access_token") reads++; return prefs.getString(key, d) }
        }
        // (the app's next start)
        val again = SpotifyAuth(counted, http) { clock }
        repeat(20) { assertEquals("AT1", again.token()) }
        assertEquals(1, reads)
        assertEquals("nothing was asked for it", 0, refreshes())
        // what ends it in the vault ends it here
        again.expire()
        answers += HttpResponse(200, """{"access_token":"AT2","expires_in":3600}""")
        assertEquals("AT2", again.token())
        clock += 3_600_000
        answers += HttpResponse(200, """{"access_token":"AT3","expires_in":3600}""")
        assertEquals("AT3", again.token())
        assertTrue(again.switchClient("other"))
        assertEquals("login", (failure { again.token() } as ApiError).reason)
        signIn()
        val third = SpotifyAuth(counted, http) { clock }.also { it.token(); it.logout() }
        assertEquals("login", (failure { third.token() } as ApiError).reason)
    }

    private fun expectError(block: () -> Unit) {
        try { block(); fail("expected ApiError") } catch (_: ApiError) {}
    }
}
