package com.oneuibook.siren.next.link

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playback.BudsSigns
import com.oneuibook.siren.next.state.Playback
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.time.Duration

/** "쓰지 않을 때도 연결" (coordinator 01-02, after the user's "로컬 스트리밍이 안된다"): a phone nobody uses keeps lending its songs, only when switched on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StayOnTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val link get() = app.link
    private var service: ServiceController<StayOn>? = null

    @Before fun paired() {
        app.noSession = true
        while (shadowOf(app).nextStartedService != null) Unit
        link.newGroup()
        app.onScreen = true
        link.wake()
    }
    @After fun off() { link.setStays(false); service?.destroy(); BudsSigns.closed(); link.setOn(false); link.known.forget(); app.onScreen = false }

    /** So long passes, and the link does what it does by itself. */
    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun asked(): Intent? = shadowOf(app).nextStartedService?.takeIf { it.component?.className == StayOn::class.java.name }
    private fun starts(i: Intent) { service = Robolectric.buildService(StayOn::class.java, i).create().startCommand(0, 1) }

    @Test fun offUntilSwitchedOn() {
        assertFalse(link.stays)
        assertNull("no service, so no notification", asked())
        app.onScreen = false
        pass(3 * 60_000)
        assertFalse("the link rests", link.running.value)
    }

    @Test fun switchedOnItStaysWithANotificationUntilItIsSwitchedOffThere() {
        link.setStays(true)
        starts(asked()!!)
        assertTrue(StayOn.up)
        val n = shadowOf(service!!.get()).lastForegroundNotification
        assertEquals(app.getString(R.string.link_stays_on), n.extras.getString("android.title"))
        app.onScreen = false
        // (the app's own start, still waiting, may have asked too: that changes nothing)
        while (shadowOf(app).nextStartedService != null) Unit
        pass(60 * 60_000)
        assertTrue("an hour later", link.running.value)
        assertNull("one service", asked())

        val off = shadowOf(n.actions.single().actionIntent).savedIntent
        service!!.withIntent(off).startCommand(0, 2)
        assertFalse(link.stays)
        assertEquals(StayOn::class.java.name, shadowOf(app).nextStoppedService.component!!.className)
        service!!.destroy(); service = null
        assertFalse(StayOn.up)
        pass(3 * 60_000)
        assertFalse(link.running.value)
    }

    @Test fun onlyWhileTheLinkIsOnAndOnlyFromTheScreen() {
        link.setOn(false)
        link.setStays(true)
        assertNull("the link is off", asked())
        app.onScreen = false
        link.setOn(true)
        assertNull("Android refuses one begun off the screen", asked())
        app.onScreen = true
        link.wake()
        assertNotNull(asked())
    }

    @Test fun itsKindAndItsPermissionsAreInTheManifest() {
        val p = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SERVICES or PackageManager.GET_PERMISSIONS)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE, p.services!!.first { it.name == StayOn::class.java.name }.foregroundServiceType)
        for (own in listOf("FOREGROUND_SERVICE_CONNECTED_DEVICE", "CHANGE_WIFI_MULTICAST_STATE").map { "android.permission.$it" }) {
            assertTrue(own, own in p.requestedPermissions!!)
        }
    }

    @Test fun afterAPauseItRestsTenMinutesLater() {
        BudsSigns.opened(); BudsSigns.foreground(true)
        app.store.update { it.copy(playback = Playback(playing = false, reportedAtMs = SystemClock.elapsedRealtime())) }
        app.onScreen = false
        pass(8 * 60_000)
        assertTrue(link.running.value)
        pass(4 * 60_000)
        // (the session's service may hang on longer: its own timer stands still while the phone sleeps)
        assertTrue(BudsSigns.inFront)
        assertFalse(link.running.value)
    }

    @Test fun aPhoneOutOfReachIsSaidWithWhatHelpsThere() {
        val shown = ArrayList<String>()
        for ((id, form) in listOf("phonephone1" to "FOLDABLE", "pcpcpcpcpc1" to "PC")) {
            link.known.hear(listOf(Peer(id, id, form)), link.myId)
            pass(6_000)
            link.sayAway(LocalSong.lent("net.link.$id.5", "노래", "가수", "", 60_000, "")!!)
            shown += ShadowToast.getTextOfLatestToast()
        }
        assertEquals(listOf(app.getString(R.string.link_song_away_phone, "phonephone1"), app.getString(R.string.link_song_away, "pcpcpcpcpc1")), shown)
    }
}
