package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.state.Quality
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The one device in front of a web player and Soloist where neither is a PC's (the PC's own: desktop/…/PcSpotifyDeviceTest). */
@RunWith(RobolectricTestRunner::class)
class OneSpotifyDeviceTest : PhoneRig() {
    /** A web player that can leave Spotify's list of devices and come back, as [InAppWeb] asks. */
    private inner class Web : InAppWeb {
        val did = mutableListOf<String>()
        override var listener: InAppListener = object : InAppListener {}
        override var resting = false
        override var connecting = false
        override val connectName get() = phone.connectName
        override var deviceId: String? = null
        override val ready get() = deviceId != null
        override val failed = false
        override fun rest() { did += "rest"; resting = true; deviceId = null }
        override fun connect() { did += "connect"; resting = false; connecting = true; deviceId = null }
        override fun signOut() { did += "sign out"; deviceId = null }
        override fun setLevel(k: Float) { did += "level $k" }
        override fun close() { did += "close" }
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) { did += if (wasPlaying) "pause" else "play" }
        override fun next() { did += "next" }
        override fun previous() { did += "previous" }
        override fun seek(ms: Long) { did += "seek $ms" }
        override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) { did += "switch"; send() }
        override fun restart() { did += "restart" }

        fun arrives(id: String) { connecting = false; deviceId = id; listener.onReady(id) }
        fun plays(song: String, paused: Boolean = false) = listener.onState(SdkState(paused, 1000, 200000, false, 0, "", song, "spotify:track:$song", "Song $song", "", "", listOf("A"), emptyList(), emptyList()))
    }

    private val web = Web()
    private val device = OneSpotifyDevice(web, soloist, window.later)
    private val heard = mutableListOf<String>()

    init {
        device.listener = object : OneSpotifyDevice.Listener {
            override fun onReady(deviceId: String) { heard += "ready $deviceId" }
            override fun onMoved(from: String, id: String, going: Boolean) { heard += "moved $from $id${if (going) " going" else ""}" }
            override fun onState(state: SdkState) { heard += "${state.trackId} ${if (state.paused) "stands" else "plays"}" }
            override fun onError(kind: String, message: String) { heard += kind }
        }
    }

    @After fun end() { device.close(); assertEquals("close", web.did.last()) }

    private fun last(s: String) = window.wait("\"$s\" as the last of $heard") { heard.lastOrNull() == s }

    @Test fun `with the switch off all goes to the web player and comes from it, and it is never sent away`() {
        set()
        device.begin(on = false)
        web.arrives("web1"); web.plays("a"); web.plays("a", paused = true)
        window.pass(1700)
        assertEquals(listOf("ready web1", "a plays", "a stands"), heard)
        device.seek(5); device.next(); device.previous(); device.togglePlay(false, 0); device.switchTrack(true, "a") {}; device.restart(); device.setLevel(1f)
        assertEquals(listOf("seek 5", "next", "previous", "play", "switch", "restart", "level 1.0"), web.did)
        assertEquals(listOf("web1", phone.connectName, Quality.SPOTIFY_WEB, false), listOf(device.deviceId, device.connectName, device.quality, device.hifi))
        assertEquals("nothing of Soloist's ran", null, phone.player)
    }

    @Test fun `with it on the web player leaves the list, Soloist plays, and the name stays`() {
        set()
        device.begin(on = true)
        assertEquals(listOf("rest"), web.did)
        last("ready sol_1")
        player.plays("a"); last("a plays")
        assertTrue(device.hifi)
        assertEquals(listOf("sol_1", phone.connectName, "FLAC 24bit/44.1kHz"), listOf(device.deviceId, device.connectName, device.quality!!.steps().first()))
        device.seek(9)
        window.wait("the command") { player.commands() == listOf("seek 9") }
        web.listener.onError("playback_error", ""); web.listener.onError("token", "")
        assertEquals("token", heard.last())
    }

    @Test fun `not set up yet, the web player plays, and Soloist takes over once it is and nothing plays`() {
        set(account = false)
        device.begin(on = true)
        window.wait("the web player's return") { "connect" in web.did }
        web.arrives("web1"); web.plays("a")
        soloistReady()
        window.pass(100)
        assertFalse("not in the midst of a song", device.hifi)
        web.plays("a", paused = true)
        last("moved web1 sol_1")
        assertTrue(device.hifi && device.owns("web1") && device.owns("sol_1"))
    }
    private fun soloistReady() { player.picked(); step(Step.READY) }

    @Test fun `Soloist that dies for good in a song leaves it to the web player`() {
        set()
        device.begin(on = true)
        last("ready sol_1")
        player.plays("a"); last("a plays")
        phone.ends = 1
        player.over.complete(1)
        window.wait("the web player's return") { web.did.last() == "connect" }
        // (it connects: asked again at once, it is let be)
        device.restart()
        assertEquals("connect", web.did.last())
        web.arrives("web2")
        last("moved sol_1 web2 going")
    }
}
