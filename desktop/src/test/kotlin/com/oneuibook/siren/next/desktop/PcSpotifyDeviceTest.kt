package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.soloist.OneSpotifyDevice
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.state.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Which of this PC's two players of Spotify is the one device the phone's rules know. */
class PcSpotifyDeviceTest : SoloistRig() {
    private val heard = CopyOnWriteArrayList<String>()
    private val web = SpotifyPc({ it.run() }, object : SpotifyPc.Backend {
        override val signedIn get() = signed
        override fun token() = "x".repeat(40)
        override fun expire() {}
        override fun refused() {}
        override fun returned(address: String) {}
    }, later)
    private val device by lazy {
        OneSpotifyDevice(web, soloist, later).also { d ->
            d.listener = object : OneSpotifyDevice.Listener {
                override fun onReady(deviceId: String) { heard += "ready $deviceId" }
                override fun onMoved(from: String, id: String, going: Boolean) { heard += "moved $from $id${if (going) " going" else ""}" }
                override fun onState(state: SdkState) { heard += "${state.trackId} ${if (state.paused) "stands" else "plays"}" }
                override fun onNoState() { heard += "gone" }
                override fun onError(kind: String, message: String) { heard += "$kind $message" }
                override fun onNothingLoaded() { heard += "nothing loaded" }
            }
        }
    }
    private val page = "web1"

    /** The web player's page says so. */
    private fun web(vararg m: String) = onWindow { web.heard(m.toList()) }
    private fun webPlays(song: String, paused: Boolean = false) = web("state", """{"id":"$song","uri":"spotify:track:$song","name":"Song","artists":[],"paused":$paused,"position":1200,"duration":200000}""")
    private fun last(s: String) = wait("\"$s\" as the last of $heard") { heard.lastOrNull() == s }
    private fun begin(on: Boolean = true) { given(); onWindow { device.begin(on) } }

    @Test fun `with the switch off all is the web player's, as before`() {
        begin(on = false)
        web("ready", page)
        last("ready $page")
        assertEquals(listOf(true, page, Pc.connectName), listOf(device.ready, device.deviceId, device.connectName))
        webPlays("a"); last("a plays")
        assertEquals(Quality.SPOTIFY_WEB, device.quality)
        web("gone"); last("gone")
        web("error", "playback_error", "x"); last("playback_error x")
        assertFalse(web.resting || device.hifi)
        assertEquals(0, starts())
    }

    @Test fun `with it on Soloist is the one, and the web player does not come up beside it`() {
        begin()
        assertTrue(device.hifi && web.resting)
        last("ready $id")
        assertEquals(listOf(true, id, Pc.connectName), listOf(device.ready, device.deviceId, device.connectName))
        say(playing()); last("a plays")
        assertEquals("FLAC 24bit/44.1kHz", device.quality!!.steps().first())
        // (what the page still says is nobody's, but for the account)
        web("ready", page); webPlays("z"); web("error", "playback_error", "x"); web("error", "token", "400")
        last("token 400")
        assertEquals(listOf("ready $id", "a plays", "token 400"), heard)
        assertFalse(web.ready)
        assertTrue(device.owns(id)); assertFalse(device.owns("phone"))
    }

    @Test fun `Soloist that will not start leaves all to the web player, and comes in once nothing plays`() {
        mode = "ends"
        begin()
        wait("the web player") { !device.hifi && !web.resting }
        assertTrue(heard.isEmpty())
        web("ready", page); last("ready $page")
        webPlays("a"); last("a plays")
        step(Step.FAILED)
        mode = ""
        onWindow { soloist.tryAgain() }
        step(Step.READY)
        // (never in the midst of a song, nor between two)
        webPlays("a", paused = true); webPlays("b")
        Thread.sleep(1700)
        assertFalse(device.hifi); assertEquals("b plays", heard.last())
        webPlays("b", paused = true)
        last("moved $page $id")
        assertTrue(device.hifi); assertEquals(id, device.deviceId)
        // (until something plays on Soloist the web player may stay on Spotify's list; it is the PC's own there)
        assertTrue(device.owns(page))
        say(playing("c")); last("c plays")
        wait("the web player's rest") { web.resting }
    }

    @Test fun `Soloist that dies in a song goes on with it when it is back`() {
        begin()
        last("ready $id")
        say(playing()); last("a plays")
        say("exit 1")
        last("moved $id $id going")
        assertEquals(listOf("ready $id", "a plays", "a stands", "moved $id $id going"), heard)
        assertTrue(device.hifi)
    }

    @Test fun `Soloist that dies and does not come back leaves the song to the web player`() {
        begin()
        last("ready $id")
        say(playing()); last("a plays")
        mode = "ends"
        say("exit 1")
        wait("the web player") { !device.hifi && !web.resting }
        // (the rules keep the id they know until there is another)
        assertEquals(id to false, device.deviceId to device.ready)
        web("ready", page)
        last("moved $id $page going")
    }

    @Test fun `a song picked while Soloist is gone is the web player's at once`() {
        begin()
        last("ready $id")
        say(playing()); last("a plays")
        mode = "silent"
        say("exit 1")
        last("a stands")
        assertTrue(device.hifi)
        onWindow { device.wake() }
        assertFalse(device.hifi)
        web("ready", page)
        // (the song that was left is not brought along)
        last("moved $id $page")
        val sent = CopyOnWriteArrayList<String>()
        onWindow { device.switchTrack(true, "a") { sent += "b" } }
        wait("the song") { sent.isNotEmpty() }
    }

    private val headset = "{0.0.0.00000000}.{aaaa}"
    /** What each player was to sound on, in turn; null: where Windows plays. */
    private fun outputs() = told().filter { it.startsWith("-n") && "--ws" in it }.map { it.substringAfter("--audio-device ", "").ifEmpty { null } }
    private fun output(to: String?, again: Boolean = false) = onWindow { soloist.output(to, again) }

    @Test fun `Soloist sounds on the picked output, and for another one begins anew and goes on with the song`() {
        assertFalse(output(headset))
        begin()
        last("ready $id")
        assertEquals(listOf<String?>(headset), outputs())
        say(playing()); last("a plays")
        assertFalse("the same", output(headset))
        assertTrue(output(null))
        assertTrue("it is waited for", device.hifi && device.running && web.resting)
        last("moved $id $id going")
        assertEquals(listOf("ready $id", "a plays", "a stands", "moved $id $id going"), heard)
        assertEquals(listOf(headset, null), outputs())
        assertFalse(soloist.outputRefused)
    }

    @Test fun `the picked output gone, the song stands until it is asked for`() {
        output(headset)
        begin()
        last("ready $id")
        say(playing()); last("a plays")
        assertTrue(onWindow { soloist.output(null); device.stand() })
        last("moved $id $id")
        assertEquals(listOf(headset, null), outputs())
        assertTrue(device.hifi && web.resting)
    }

    @Test fun `a song asked for while Soloist changes its output waits for it`() {
        begin()
        last("ready $id")
        say(playing()); last("a plays")
        onWindow { soloist.output(headset); device.wake() }
        assertTrue(device.hifi && web.resting)
        last("moved $id $id")
        assertTrue(device.hifi)
    }

    @Test fun `an output Soloist cannot open leaves it where Windows plays, until it is picked again`() {
        begin()
        last("ready $id")
        say(playing()); last("a plays")
        output(FakeSoloist.NONE)
        last("moved $id $id going")
        assertEquals(listOf(null, FakeSoloist.NONE, null), outputs())
        assertTrue(device.hifi && soloist.outputRefused)
        assertFalse(output(FakeSoloist.NONE))
        assertTrue(output(FakeSoloist.NONE, again = true))
        wait("it once more") { soloist.outputRefused && soloist.ready }
        assertEquals(listOf(FakeSoloist.NONE, null), outputs().takeLast(2))
        // (pulled out now it is nothing to Soloist, which sounds elsewhere)
        assertFalse(output(null))
        assertTrue(output(FakeSoloist.NONE))
        wait("it once more") { soloist.outputRefused && soloist.ready }
        assertTrue(output(headset))
        step(Step.READY)
        assertEquals(headset, outputs().last())
        assertFalse(soloist.outputRefused)
    }

    @Test fun `the switch turned off in a song leaves it to the web player`() {
        begin()
        last("ready $id")
        say(playing()); last("a plays")
        onWindow { device.turn(false) }
        assertFalse(device.hifi || web.resting)
        last("a stands")
        web("ready", page)
        last("moved $id $page going")
        // (and on again while the web player plays: from the next song that is asked for)
        webPlays("a"); last("a plays")
        onWindow { device.turn(true) }
        step(Step.READY)
        assertFalse(device.hifi)
        onWindow { device.wake() }
        assertTrue(device.hifi); assertEquals(id, device.deviceId)
        assertEquals("a plays", heard.last())
        val sent = CopyOnWriteArrayList<Boolean>()
        // (it goes out where it plays: on the page)
        onWindow { device.switchTrack(true, "a") { sent += device.hifi } }
        assertTrue(sent.isEmpty())
        web("faded", "out")
        wait("the next song") { sent == listOf(true) }
    }

    @Test fun `picked in Spotify's app on a phone it is the one, in the midst of a song too`() {
        begin(on = false)
        web("ready", page); webPlays("a"); last("a plays")
        onWindow { device.turn(true) }
        step(Step.READY)
        say(playing("b")); last("b plays")
        assertTrue(device.hifi); assertEquals(id, device.deviceId)
        assertFalse(heard.any { it.startsWith("moved") })
        wait("the web player's rest") { web.resting }
    }

    @Test fun `signed out there is none, and the next account starts as the switch stands`() {
        begin()
        last("ready $id")
        signed = false
        onWindow { device.signOut() }
        assertFalse(device.hifi || device.ready || device.running)
        assertNull(web.deviceId)
        wait("Soloist's end") { held.get() == 0 }
        signed = true
        onWindow { device.signedIn() }
        assertTrue(device.hifi && web.resting)
        wait("the next") { heard.count { it == "ready $id" } == 2 }
    }
}
