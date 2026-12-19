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
    private val http = Http { method, url, headers, body ->
        sent += "$method $url ${headers["Authorization"] ?: ""} ${body ?: ""}"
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

    private fun signIn() {
        val url = Uri.parse(auth.authorizeUrl())
        assertEquals("S256", url.getQueryParameter("code_challenge_method"))
        assertEquals(SpotifyAuth.REDIRECT, url.getQueryParameter("redirect_uri"))
        answers += HttpResponse(200, """{"access_token":"AT1","refresh_token":"RT1","expires_in":3600,"scope":"streaming user-read-private"}""")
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

    private fun expectError(block: () -> Unit) {
        try { block(); fail("expected ApiError") } catch (_: ApiError) {}
    }
}
