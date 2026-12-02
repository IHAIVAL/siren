package com.oneuibook.prism

import android.content.Context
import android.content.SharedPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Several developer apps on one account (user 2026-12-02: "계정 하나에 api 5개니까 그거 전부 물리면 어떄", "재생이랑
 * 검색이랑 … 따로 두는 식"): each request goes to its role's app, the next free one while that one waits, and the screens
 * wait only when every app does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpotifyAppsTest {
    private lateinit var p: SharedPreferences
    private var saved: SharedPreferences? = null

    @Before fun setUp() {
        p = RuntimeEnvironment.getApplication().getSharedPreferences("spotify_apps_test", Context.MODE_PRIVATE)
        p.edit().clear().commit()
        saved = Spotify.prefs
        Spotify.prefs = p
        reset()
        p.edit().putString("client_id", "app1app1app1").commit()
        SecureVault.put(p, "refresh_token", "rt1")
    }

    @After fun tearDown() {
        reset()
        Spotify.prefs = saved
    }

    private fun reset() {
        for (s in 0 until SpotifyApps.MAX) { SpotifyApps.cool[s] = 0; SpotifyApps.quota[s] = false; SpotifyApps.reason[s] = null }
        Spotify.cooldownUntil = 0
        Spotify.lastRateQuota = false
    }

    private fun addApp(slot: Int) {
        SpotifyApps.setClientId(slot, "app${slot + 1}app${slot + 1}")
        SecureVault.put(p, "refresh_token_$slot", "rt$slot")
    }

    @Test fun requestsHaveRoles() {
        assertEquals(SpotifyApps.PLAY, SpotifyApps.roleOf("PUT", "/me/player/play"))
        assertEquals(SpotifyApps.PLAY, SpotifyApps.roleOf("GET", "/me/player?additional_types=track"))
        assertEquals(SpotifyApps.SEARCH, SpotifyApps.roleOf("GET", "/search?type=track&q=x"))
        assertEquals(SpotifyApps.LIBRARY, SpotifyApps.roleOf("GET", "/me/tracks?limit=50"))
        assertEquals(SpotifyApps.LIBRARY, SpotifyApps.roleOf("GET", "/playlists/abc/items?limit=50"))
        assertEquals(SpotifyApps.BROWSE, SpotifyApps.roleOf("GET", "/artists/abc/albums"))
        assertEquals(SpotifyApps.BROWSE, SpotifyApps.roleOf("GET", "/albums/abc"))
    }

    @Test fun oneAppAloneWorksAsBefore() {
        assertEquals(0, SpotifyApps.pick("GET", "/search?q=x"))
        SpotifyApps.rateLimited(0, 600, false, "429 (600s)")
        assertEquals("no other app: wait", -1, SpotifyApps.pick("GET", "/search?q=x"))
        assertTrue(Spotify.isRateLimited())
        assertEquals(SpotifyApps.cool[0], Spotify.cooldownUntil)
    }

    @Test fun roleAppFirstThenTheNextFreeOne() {
        addApp(1)
        addApp(2)
        assertEquals(2, SpotifyApps.extraCount())
        SpotifyApps.assign(SpotifyApps.SEARCH, 1)
        SpotifyApps.assign(SpotifyApps.BROWSE, 2)
        assertEquals(1, SpotifyApps.pick("GET", "/search?q=x"))
        assertEquals(2, SpotifyApps.pick("GET", "/artists/abc"))
        assertEquals(0, SpotifyApps.pick("GET", "/me/tracks"))
        assertEquals(listOf(SpotifyApps.SEARCH), SpotifyApps.rolesOf(1))

        // the search app runs out of its daily quota: search goes to app 1, the screens do not wait
        SpotifyApps.rateLimited(1, 30_000, true, "QUOTA_EXCEEDED (30000s)")
        assertEquals(0, SpotifyApps.pick("GET", "/search?q=x"))
        assertFalse(Spotify.isRateLimited())
        // app 1 has to wait too: app 3 takes it
        SpotifyApps.rateLimited(0, 120, false, "429 (120s)")
        assertEquals(2, SpotifyApps.pick("GET", "/search?q=x"))
        assertFalse(Spotify.isRateLimited())
        // every app waits: the screens wait until the first one is free (app 1, in two minutes)
        SpotifyApps.rateLimited(2, 3_600, true, "QUOTA_EXCEEDED (3600s)")
        assertEquals(-1, SpotifyApps.pick("GET", "/search?q=x"))
        assertTrue(Spotify.isRateLimited())
        assertEquals(SpotifyApps.cool[0], Spotify.cooldownUntil)
        assertFalse("the first free app's wait is a short one", Spotify.lastRateQuota)
    }

    @Test fun playbackLeavesAnAppOnlyOverItsDailyQuota() {
        addApp(1)
        SpotifyApps.assign(SpotifyApps.PLAY, 1)
        assertEquals(1, SpotifyApps.pickPlay())
        SpotifyApps.rateLimited(1, 5, false, "429 (5s)")
        assertEquals("a short wait stays on the same app", 1, SpotifyApps.pickPlay())
        SpotifyApps.rateLimited(1, 30_000, true, "QUOTA_EXCEEDED (30000s)")
        assertEquals(0, SpotifyApps.pickPlay())
    }

    @Test fun removingOrSigningOutAnApp() {
        addApp(3)
        SpotifyApps.assign(SpotifyApps.LIBRARY, 3)
        assertEquals(3, SpotifyApps.assigned(SpotifyApps.LIBRARY))
        SpotifyApps.signOut(3)
        assertFalse(SpotifyApps.signedIn(3))
        assertEquals("a role on an app that is not signed in goes to app 1", 0, SpotifyApps.assigned(SpotifyApps.LIBRARY))
        SecureVault.put(p, "refresh_token_3", "rt3")
        SpotifyApps.setClientId(3, "")
        assertFalse(SpotifyApps.configured(3))
        assertFalse("its sign-in went with it", SecureVault.has(p, "refresh_token_3"))
        assertEquals(0, p.getInt("spotify_role_${SpotifyApps.LIBRARY}", 0))
        // signing out of the account signs out every app; their Client IDs stay
        addApp(1)
        SpotifyApps.signOutAll()
        assertFalse(SpotifyApps.signedIn(1))
        assertTrue(SpotifyApps.configured(1))
    }

    @Test fun waitsComeBackAfterARestart() {
        addApp(1)
        SpotifyApps.rateLimited(1, 7_200, true, "QUOTA_EXCEEDED (7200s)")
        val until = SpotifyApps.cool[1]
        reset()
        SpotifyApps.load()
        assertEquals(until, SpotifyApps.cool[1])
        assertTrue(SpotifyApps.quota[1])
        assertFalse("app 1 is free", Spotify.isRateLimited())
    }

    @Test fun appIdsAndWaitsStayOutOfSettingsBackups() {
        assertFalse(SettingsBackup.allowed("client_id_2", "abc"))
        assertFalse(SettingsBackup.allowed("refresh_token_2", "x"))
        assertFalse(SettingsBackup.allowed("rate_cool_2", 5L))
        assertTrue(SettingsBackup.allowed("spotify_role_1", 2))
    }
}
