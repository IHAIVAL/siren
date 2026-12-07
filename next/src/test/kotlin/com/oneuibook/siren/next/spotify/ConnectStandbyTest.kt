package com.oneuibook.siren.next.spotify

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * 2.0.0 item 30 stand-by mode (user's card 12-08 "설정으로 대기 모드 추가"): a foreground service while signed in and
 * the setting is on keeps the in-app Connect device's page awake behind other apps.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConnectStandbyTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs = app.getSharedPreferences("standby_test", Context.MODE_PRIVATE)

    @After fun tearDown() { ConnectStandby.running = false; prefs.edit().clear().apply() }

    @Test fun onlyWhenSignedInAndSwitchedOn() {
        assertFalse("off by default", ConnectStandby.wanted(prefs, signedIn = true))
        prefs.edit().putBoolean(ConnectStandby.PREF, true).apply()
        assertTrue(ConnectStandby.wanted(prefs, signedIn = true))
        assertFalse(ConnectStandby.wanted(prefs, signedIn = false))
    }

    @Test fun theServiceIsAConnectedDeviceForegroundService() {
        val info = app.packageManager.getServiceInfo(android.content.ComponentName(app, ConnectStandby.Service::class.java), PackageManager.GET_META_DATA)
        assertFalse(info.exported)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE, info.foregroundServiceType)
    }

    @Test fun runningKeepsThePageAwakeAndShowsItsNotification() {
        val keep = SpotifyWebDevice.playingHere
        try {
            SpotifyWebDevice.playingHere = { false }
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(20))
            assertFalse(SpotifyWebDevice.holds())
            val c = Robolectric.buildService(ConnectStandby.Service::class.java, Intent()).create().startCommand(0, 1)
            assertTrue(ConnectStandby.running)
            assertTrue(SpotifyWebDevice.holds())
            val n = Shadows.shadowOf(c.get()).lastForegroundNotification
            assertTrue(n != null)
            c.destroy()
            assertFalse(ConnectStandby.running)
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(20))
            assertFalse(SpotifyWebDevice.holds())
        } finally { SpotifyWebDevice.playingHere = keep }
    }

    @Test fun syncStartsAndStops() {
        prefs.edit().putBoolean(ConnectStandby.PREF, true).apply()
        ConnectStandby.sync(app, prefs, signedIn = true)
        val started = Shadows.shadowOf(app).nextStartedService
        assertEquals(ConnectStandby.Service::class.java.name, started?.component?.className)
        ConnectStandby.running = true
        prefs.edit().putBoolean(ConnectStandby.PREF, false).apply()
        ConnectStandby.sync(app, prefs, signedIn = true)
        assertEquals(ConnectStandby.Service::class.java.name, Shadows.shadowOf(app).nextStoppedService?.component?.className)
    }
}
