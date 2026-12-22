package com.oneuibook.siren.next.playback

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.link.OldSirens
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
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
import org.robolectric.annotation.Config

/** The remote's card in the app: the notification itself, its service, and never beside a media session (b83 item 11). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteCardAppTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val tab = OutputDevice("tab", "Tab S10+", OutputDevice.Kind.CONNECT, "tablet")

    @Before fun fresh() { app.noSession = true; RemoteCardService.live = null; RemoteCardService.starting = false; RemoteCardFace.last = null }

    private fun play(out: OutputDevice, playing: Boolean = true) = app.store.update {
        it.copy(track = Track(TrackId("spotify:x"), "Lemon", "米津玄師", "Lemon", 255_000), output = out,
            playback = Playback(playing = playing, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = 255_000))
    }

    private fun card(playing: Boolean) = RemoteCard.Card(TrackId("spotify:x"), "Lemon", "米津玄師", "Tab S10+", playing, 0, 255_000, true)

    @Test fun theNotificationIsPlainAndFitForALiveUpdate() {
        val n = RemoteCardFace.build(app, card(true), Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888))
        assertEquals("Lemon", n.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("米津玄師", n.extras.getString(Notification.EXTRA_TEXT))
        assertTrue("Tab S10+" in n.extras.getString(Notification.EXTRA_SUB_TEXT)!!)
        assertEquals(3, n.actions.size)
        assertNotNull(n.getLargeIcon())
        // no media session and no media style: nothing the Buds' auto switch or the volume keys could follow
        assertNull(n.extras.get(Notification.EXTRA_MEDIA_SESSION))
        assertNull(n.extras.getString(Notification.EXTRA_TEMPLATE))
        // (developer.android.com, Live Updates: ongoing, a title, no custom views, not colorized)
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNull(n.contentView)
        assertFalse(n.extras.getBoolean(Notification.EXTRA_COLORIZED))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(RemoteCardFace.build(app, card(false), null).extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        val ch = nm.getNotificationChannel(RemoteCardFace.CHANNEL)
        assertNull("it makes no sound", ch.sound)
        assertTrue(ch.importance > NotificationManager.IMPORTANCE_MIN)
    }

    @Test fun itsServiceRunsWhileItIsUpAndTakesItAway() {
        play(tab)
        assertNotNull(app.remoteCard.shown)
        val i = shadowOf(app).nextStartedService
        assertEquals(RemoteCardService::class.java.name, i.component!!.className)
        val c = Robolectric.buildService(RemoteCardService::class.java, i).create().startCommand(0, 1)
        val s = shadowOf(c.get())
        assertEquals(RemoteCardFace.NOTIFY_ID, s.lastForegroundNotificationId)
        assertEquals("not media playback", ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE, c.get().foregroundServiceType)
        play(OutputDevice.THIS_PHONE)
        assertNull(app.remoteCard.shown)
        assertTrue(s.isForegroundStopped && s.isStoppedBySelf)
        assertNull(RemoteCardService.live)
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
    }

    @Test fun goneBeforeItsServiceStartedNothingIsLeft() {
        play(tab)
        val i = shadowOf(app).nextStartedService
        play(OutputDevice.THIS_PHONE)
        val s = shadowOf(Robolectric.buildService(RemoteCardService::class.java, i).create().startCommand(0, 1).get())
        // (it came to the foreground as Android demands of it, and left at once)
        assertEquals(RemoteCardFace.NOTIFY_ID, s.lastForegroundNotificationId)
        assertTrue(s.isStoppedBySelf)
        assertNull(RemoteCardService.live)
    }

    @Test fun aSessionHeldMeansNoCard() {
        app.noSession = false
        app.spotify.sentAway = true
        runCatching { play(tab) }   // (Robolectric has no media service to bind to)
        assertNull(app.remoteCard.shown)
    }

    /** Siren 링크: the other Siren's song and buttons; the card goes when that one is out of reach or is let go. */
    @Test fun anotherSirensRemoteHasOneUntilItIsLost() {
        val s = LinkSession(LinkSession.DEVICE, playing = true, atMs = System.currentTimeMillis(),
            songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)))
        val others = OldSirens(app)
        val pc = others.device("bbbbbbbb2", "RogAlly", "PC")
        pc.shows(s)
        assertEquals("Idol", app.remoteCard.shown?.title)
        assertEquals("RogAlly", app.remoteCard.shown?.device)
        pc.leave()
        assertNull(app.remoteCard.shown)
        val back = others.device("bbbbbbbb2", "RogAlly", "PC")
        back.shows(s)
        assertEquals("Idol", app.remoteCard.shown?.title)
        app.link.remote.end(false)
        assertNull(app.remoteCard.shown)
    }

    @Test fun swipedAway() {
        play(tab)
        val i = shadowOf(app).nextStartedService
        val c = Robolectric.buildService(RemoteCardService::class.java, i).create().startCommand(0, 1)
        c.get().onStartCommand(Intent(app, RemoteCardService::class.java).setAction(RemoteCardService.GONE), 0, 2)
        assertNull(app.remoteCard.shown)
        assertTrue(shadowOf(c.get()).isStoppedBySelf)
        play(tab, playing = false); play(tab)
        assertNull(app.remoteCard.shown)
    }

    @Test fun notificationsOffNoServiceEither() {
        shadowOf(nm).setNotificationsEnabled(false)
        play(tab)
        assertNull(app.remoteCard.shown)
        assertNull(shadowOf(app).nextStartedService)
    }
}
