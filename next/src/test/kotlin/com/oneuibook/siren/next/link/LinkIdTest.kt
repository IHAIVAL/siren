package com.oneuibook.siren.next.link

import android.content.ComponentName
import android.content.Context
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.playback.PlaybackService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

/**
 * 12-25: a settings backup read on a second device (up to 3.17.1) gave it the first one's id, and neither listed the other
 * any more. The system tells of it (two of one name on the Wi-Fi); the device takes another id (the whole app, no network).
 */
@RunWith(RobolectricTestRunner::class)
class LinkIdTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private fun kept() = app.getSharedPreferences("siren", Context.MODE_PRIVATE).getString(Link.PREF_ID, null)

    @Test fun aDeviceWithThisOnesIdIsListedOnceThisOneHasAnother() {
        val link = app.link
        val was = link.myId
        OldSirens(app).device(was, "Tab", "TABLET")
        assertEquals("taken for this device itself", emptyList<String>(), link.peers.value.map { it.id })

        link.idTaken()
        val now = link.myId
        assertNotEquals(was, now)
        assertEquals(now, kept())
        assertEquals(now, app.playlists.device())
        OldSirens(app).device(was, "Tab", "TABLET")
        assertEquals(listOf(was), link.peers.value.map { it.id })

        // (once in a run, whatever the system says)
        link.idTaken()
        assertEquals(now, link.myId)
    }

    @Test fun theLinkRunsOnInTheSameGroup() {
        val link = app.link
        shadowOf(app).grantPermissions(Link.PERMISSION)
        app.store.update { it.copy(playback = it.playback.copy(playing = true)) }
        link.newGroup()
        assertTrue(link.paired())
        assertTrue(link.running.value)
        val group = app.getSharedPreferences("siren", Context.MODE_PRIVATE).getString(Link.PREF_SECRET, null)
        val was = link.myId
        link.idTaken()
        assertNotEquals(was, link.myId)
        assertTrue(link.running.value)
        assertEquals(group, app.getSharedPreferences("siren", Context.MODE_PRIVATE).getString(Link.PREF_SECRET, null))
        link.setOn(false)
        assertFalse(link.running.value)
    }

    /**
     * docs/STUTTER_ROUND5_PLAN.md W3: the settings' first page asks [Link.paired] on every drawing, and each time the secret was opened with the
     * phone's Keystore on the screen's thread. The answer follows the group at once and is not opened again for the same one.
     */
    @Test fun whetherItIsPairedIsOpenedOnceAndFollowsAtOnce() {
        val link = app.link
        val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
        assertFalse(link.paired())
        link.newGroup()
        assertTrue(link.paired())
        // (the key gone: whatever is opened from here on fails)
        val key = SecureVault::class.java.getDeclaredField("testFallbackKey").apply { isAccessible = true }
        val was = key.get(SecureVault)
        key.set(SecureVault, null)
        assertTrue("asked again, opened again", link.paired())
        key.set(SecureVault, was)
        // out of the group, into another, and with a 2.9.0 group's code alone: at once
        SecureVault.remove(prefs, Link.PREF_SECRET)
        assertFalse(link.paired())
        link.newGroup()
        assertTrue(link.paired())
        SecureVault.remove(prefs, Link.PREF_SECRET)
        assertFalse(link.paired())
        SecureVault.put(prefs, Link.PREF_CODE, "not a code")
        assertFalse("a kept value that is no group", link.paired())
        assertFalse(link.paired())
        link.setOn(false)
    }

    @Test fun aRemoteStaysOneUntilItIsOver() {
        val link = app.link
        val was = link.myId
        // (no media session's service in a test)
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val tab = OldSirens(app).device("tabtabtabtab", "Tab", "TABLET")
        tab.shows(LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)), playing = true))
        assertTrue(link.remote.on)
        link.idTaken()
        assertEquals("still that device's remote", was, link.myId)
        assertTrue(link.remote.on)
        // (the app closed now: the next start has the new one)
        assertNotEquals(was, kept())
        link.remote.end(true)
        ShadowLooper.runUiThreadTasks()
        assertEquals(kept(), link.myId)
    }

    @Test fun theSystemsOtherNameMeansTheIdIsTaken() {
        val main = Handler(Looper.getMainLooper())
        var taken = 0
        val nearby = Nearby(app, main, { app.link.core }) { taken++ }
        fun registered(what: Service, asked: String, got: String): () -> Unit {
            nearby.announce(what, asked, 4000)
            val l = nearby.announced.getValue(what)
            return { l.onServiceRegistered(NsdServiceInfo().apply { serviceName = got }); ShadowLooper.runUiThreadTasks() }
        }
        registered(Service.SIREN, "siren-g-aaaa", "siren-g-aaaa")()
        assertEquals(0, taken)
        registered(Service.PAIRING, "sirenpair-aaaa", "sirenpair-aaaa (2)")()
        assertEquals("a code's name is no matter", 0, taken)
        val late = registered(Service.SIREN, "siren-g-aaaa", "siren-g-aaaa (2)")
        registered(Service.SIREN, "siren-g-bbbb", "siren-g-bbbb")()
        late()
        assertEquals("a name no longer announced", 0, taken)
        registered(Service.SIREN, "siren-g-bbbb", "siren-g-bbbb (2)")()
        assertEquals(1, taken)
    }
}
