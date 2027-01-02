package com.oneuibook.siren.next.output

import androidx.media3.common.DeviceInfo
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.link.OldSirens
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.playback.RemoteCard
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** [RemoteRoute] in the whole app: what the media session carries, and what a pick in the phone's own list does (user 12-26). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteRouteAppTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    /** A system that lists what is published and answers at once. */
    private class Sys : RemoteRoute.Phone {
        override lateinit var heard: RemoteRoute.Heard
        var spots = emptyList<RemoteRoute.Spot>()
        var session: String? = null
        var looking: Boolean? = null
        private var n = 0
        override fun publish(spots: List<RemoteRoute.Spot>) { this.spots = spots }
        override fun look(looking: Boolean?) { this.looking = looking }
        override fun go(route: String): Boolean = spots.any { it.route == route }
        override fun drop() { session = null }
        override fun move(route: String) = answer(spots.first { it.route == route }.name)
        fun answer(name: String) { session = "s" + ++n; heard.on(session!!, spots.first { it.name == name }.route) }
        fun picks(name: String) = heard.picked(spots.first { it.name == name }.route)
    }
    private val sys = Sys()
    private val tab = OutputDevice("tab", "Tab S10+", OutputDevice.Kind.CONNECT, "tablet")

    @Before fun fresh() {
        app.noSession = true // (Robolectric has no service to bind)
        app.nameRemotes(sys)
        app.remoteRoute!!.app(true)
    }

    private fun play(out: OutputDevice, playing: Boolean = true) = app.store.update {
        it.copy(track = Track(TrackId("spotify:Lemon"), "Lemon", "米津玄師", "Lemon", 255_000), output = out,
            playback = Playback(playing = playing, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = 255_000))
    }
    private fun assertCard(route: String?, type: Int = DeviceInfo.PLAYBACK_TYPE_REMOTE) {
        assertEquals(type, app.sessionPlayer.deviceInfo.playbackType)
        assertEquals(route, app.sessionPlayer.deviceInfo.routingControllerId)
    }

    @Test fun theMediaSessionCarriesTheDevicesRouteWhileThatPlays() {
        play(tab)
        assertCard(null)
        sys.answer("Tab S10+")
        assertCard("s1")
        // (no volume command, whoever is named: the volume keys stay the phone's own)
        for (c in listOf(androidx.media3.common.Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS, androidx.media3.common.Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS))
            assertTrue(!app.sessionPlayer.isCommandAvailable(c))
        play(OutputDevice.THIS_PHONE)
        assertCard(null, DeviceInfo.PLAYBACK_TYPE_LOCAL)
        assertNull(sys.session); assertNull(sys.looking); assertTrue(sys.spots.isEmpty())
    }

    /** Below Android 16 the system would start Siren for other apps' searches and media cards: there it finds no such service. */
    @Test fun belowAndroid16TheSystemFindsNoService() {
        val i = android.content.Intent("android.media.MediaRoute2ProviderService").setPackage(app.packageName)
        assertTrue(app.packageManager.queryIntentServices(i, 0).isEmpty())
        assertNull(app.routePhone)
    }

    /** No card, no name: the switch off, and a device found paused. */
    @Test fun aSongTheSessionDoesNotShowIsNotNamed() {
        play(tab, playing = false)
        assertTrue(sys.spots.isEmpty())
        play(tab)
        assertEquals(listOf("Tab S10+"), sys.spots.map { it.name })
        app.getSharedPreferences("siren", 0).edit().putBoolean(RemoteCard.PREF, false).commit()
        app.remoteCard.look()
        assertTrue(sys.spots.isEmpty()); assertNull(sys.looking)
    }

    /** Siren 링크: the user's other Sirens stand in the phone's list; a pick there is the same as in Siren's own list. */
    @Test fun picksInThePhonesListGoToSirensOwnDevices() {
        val others = OldSirens(app)
        val s10 = others.device("tabtabtab1", "탭 S10+", "TABLET")
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        val s = LinkSession(LinkSession.DEVICE, playing = true, atMs = System.currentTimeMillis(),
            songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)))
        s10.shows(s)
        others.pump()
        assertEquals(listOf("탭 S10+", "Z Fold6"), sys.spots.map { it.name })
        sys.answer("탭 S10+")
        assertCard("s1")
        sys.picks("Z Fold6")
        others.pump()
        assertCard("s2")
        assertTrue("the tablet is asked to hand it over: " + s10.log, s10.log.contains("hand foldfold01 done=false"))
        s10.hub.handTo(others.me, "foldfold01", done = true)
        others.pump()
        assertCard("s2")
        assertEquals("Z Fold6", app.store.value.output.name)
        // (this phone picked: that device is asked to hand the song back)
        fold.log.clear()
        sys.heard.left()
        others.pump()
        assertTrue("asked back: " + fold.log, fold.log.any { "back" in it })
        assertTrue(sys.spots.isEmpty())
        app.link.remote.end(false)
    }
}
