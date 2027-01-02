package com.oneuibook.siren.next.playback

import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Looper
import androidx.media3.common.DeviceInfo
import androidx.media3.common.Player
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.link.OldSirens
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.time.Duration

/**
 * This phone as another device's remote, in the whole app (user 12-25, 3.17.0 with the tablet playing: the media card and
 * Siren's own notification at once; "아니아니 위에게 나오고", "아래건 없아도 되는데"): the session shows that device's song
 * and nothing else does, and when that is over it shows none, whoever still keeps the service.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteCardAppTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val card get() = app.sessionPlayer
    private val tab = OutputDevice("tab", "Tab S10+", OutputDevice.Kind.CONNECT, "tablet")
    /** The service as a watch's or a widget app's binding keeps it: alive whatever the app stops. */
    private lateinit var kept: ServiceController<PlaybackService>

    @Before fun fresh() {
        app.noSession = true // (Robolectric has no service to bind)
        kept = Robolectric.buildService(PlaybackService::class.java).create()
    }
    @After fun over() { kept.destroy() }

    private fun play(out: OutputDevice, playing: Boolean = true, title: String = "Lemon") = app.store.update {
        it.copy(track = Track(TrackId("spotify:$title"), title, "米津玄師", "Lemon", 255_000), output = out,
            playback = Playback(playing = playing, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = 255_000))
    }
    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun assertShown(title: String, playing: Boolean = true, remote: Boolean = true) {
        assertEquals(1, card.mediaItemCount)
        assertEquals(title, card.mediaMetadata.title.toString())
        assertEquals(playing, card.playWhenReady)
        assertEquals(if (remote) DeviceInfo.PLAYBACK_TYPE_REMOTE else DeviceInfo.PLAYBACK_TYPE_LOCAL, card.deviceInfo.playbackType)
        assertNoneOfItsOwn()
    }
    private fun assertNone(why: String) {
        assertEquals(why, 0, card.mediaItemCount)
        assertEquals(why, Player.STATE_IDLE, card.playbackState)
        assertFalse(why, card.playWhenReady)
        assertNoneOfItsOwn()
    }
    /** The notification of 12-23: its id and its channel. */
    private fun assertNoneOfItsOwn() {
        assertNull(shadowOf(nm).getNotification(4109))
        assertNull(nm.getNotificationChannel("remote"))
    }

    /** What the user did: a song on the phone, then the tablet plays and the phone is its remote. */
    @Test fun aDeviceFoundPlayingTakesTheOneCardOver() {
        play(OutputDevice.THIS_PHONE)
        assertShown("Lemon", remote = false)
        play(tab, title = "Idol")
        assertShown("Idol")
        play(tab, title = "Shooting Star")
        assertShown("Shooting Star")
        play(tab, playing = false, title = "Shooting Star")
        assertShown("Shooting Star", playing = false)
        // handed to this phone: the same card, its own again
        play(OutputDevice.THIS_PHONE, title = "Shooting Star")
        assertShown("Shooting Star", remote = false)
    }

    /** The cause of the second card: the service outlived the gate and went on showing the store's song as playing. */
    @Test fun onceItIsOverTheKeptServiceShowsNoSong() {
        play(OutputDevice.THIS_PHONE)
        play(tab, playing = false)
        assertNone("found paused, it begins nothing")
        play(tab)
        play(tab, playing = false)
        pass(RemoteCard.PAUSED_MS - 5_000)
        assertShown("Lemon", playing = false)
        pass(5_000)
        assertNone("ten minutes of pause, with no news of it")
        play(tab)
        assertShown("Lemon")
        app.getSharedPreferences("siren", 0).edit().putBoolean(RemoteCard.PREF, false).commit()
        app.remoteCard.look()
        assertNone("switched off")
        app.getSharedPreferences("siren", 0).edit().putBoolean(RemoteCard.PREF, true).commit()
        app.remoteCard.look()
        assertShown("Lemon")
    }

    /** Siren 링크: the other Siren's song and buttons; the card goes when that one is out of reach or is let go. */
    @Test fun anotherSirensSongUntilItIsLost() {
        val s = LinkSession(LinkSession.DEVICE, playing = true, atMs = System.currentTimeMillis(),
            songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)))
        val others = OldSirens(app)
        val pc = others.device("bbbbbbbb2", "RogAlly", "PC")
        // (playback sent to a Connect device before says nothing of this one)
        app.spotify.sentAway = true
        pc.shows(s)
        assertShown("Idol")
        pc.leave()
        assertNone("out of reach")
        val back = others.device("bbbbbbbb2", "RogAlly", "PC")
        back.shows(s)
        assertShown("Idol")
        app.link.remote.end(false)
        // (let go: what is left is this phone's own, and it does not play)
        assertFalse(app.store.value.output.remote)
        assertEquals(DeviceInfo.PLAYBACK_TYPE_LOCAL, card.deviceInfo.playbackType); assertFalse(card.playWhenReady)
    }

    /** Playback this phone sent away is its own to show (2.5.0 round C1): the found one's rules and its switch are not asked. */
    @Test fun whatWasSentFromHereIsNoFoundOne() {
        app.getSharedPreferences("siren", 0).edit().putBoolean(RemoteCard.PREF, false).commit()
        app.spotify.sentAway = true
        play(tab)
        assertFalse(app.remoteCard.live)
        assertShown("Lemon")
        play(tab, playing = false)
        pass(2 * RemoteCard.PAUSED_MS)
        assertShown("Lemon", playing = false)
    }

    /** What only the notification of 12-23 needed is asked for no more. */
    @Test fun itsPermissionsAreGone() {
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!.toSet()
        assertTrue("$asked", "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" in asked)
        for (p in listOf("CHANGE_NETWORK_STATE", "POST_PROMOTED_NOTIFICATIONS")) assertFalse(p, "android.permission.$p" in asked)
        val services = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SERVICES).services!!
        assertTrue(services.none { "RemoteCard" in it.name })
        // (its kind of service came back 01-02 for one thing alone: staying in reach, which is off until it is switched on)
        assertEquals(listOf(com.oneuibook.siren.next.link.StayOn::class.java.name), services.filter { it.foregroundServiceType and android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE != 0 }.map { it.name })
    }
}
