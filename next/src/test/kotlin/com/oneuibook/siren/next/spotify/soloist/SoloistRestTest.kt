package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** On, but at rest: 10 minutes without a sound and without Siren on the screen, or before Siren sleeps (docs/SOLOIST_PHONE_SIREN_PLAN.md 3.4). */
@RunWith(RobolectricTestRunner::class)
class SoloistRestTest : PhoneRig() {
    private val web = FakeWeb(phone.connectName)
    private val device = OneSpotifyDevice(web, soloist, window.later)
    private val heard = mutableListOf<String>()
    /** The phone's clock, which goes on while it sleeps, and what waits for it. */
    private var clock = 0L
    private val waits = mutableListOf<Pair<Long, () -> Unit>>()
    private val rest = SoloistRest(soloist, { clock }, { ms, f -> waits += clock + ms to f })
    private val minute = 60_000L

    private fun goes(ms: Long, frozen: Boolean = false) {
        clock += ms
        if (!frozen) while (true) { val w = waits.filter { it.first <= clock }.minByOrNull { it.first } ?: break; waits -= w; w.second() }
    }

    init {
        device.listener = object : OneSpotifyDevice.Listener {
            override fun onReady(deviceId: String) { heard += "ready $deviceId" }
            override fun onMoved(from: String, id: String, going: Boolean) { heard += "moved $from $id${if (going) " going" else ""}" }
            override fun onState(state: SdkState) { rest.sound(!state.paused); heard += "${state.trackId} ${if (state.paused) "stands" else "plays"}" }
            override fun onNoState() { rest.sound(false) }
        }
        device.wakes = rest::wake
    }

    @After fun end() { device.close() }

    private fun last(s: String) = window.wait("\"$s\" as the last of $heard") { heard.lastOrNull() == s }

    /** As the app is opened: ready, and nothing played yet. */
    private fun open(): FakePlayer {
        set()
        rest.screen(true)
        device.begin(on = true)
        step(Step.READY)
        return player
    }

    @Test fun `ten minutes after the last sound it rests, and the web player stays off the list`() {
        val first = open()
        first.plays("a"); last("a plays")
        rest.screen(false)
        goes(60 * minute)
        assertFalse("never while it plays", soloist.resting)
        first.plays("a", status = "paused"); last("a stands")
        goes(10 * minute - 1)
        assertFalse(soloist.resting)
        goes(1)
        assertTrue(soloist.resting)
        window.wait("its end") { first.exit != null }
        window.pass(1700)
        assertEquals("the web player was sent away once, at the start, and never called back", listOf("rest"), web.did)
        assertTrue("Soloist is still the one in use, and it may come", device.hifi && device.running && !device.ready)
        // The user's switch stands, nothing is wrong, and the settings say what they say when nothing plays
        assertTrue(soloist.on)
        assertEquals(listOf(null, 0, 1), listOf(soloist.trouble, soloist.restarts, soloist.rests))
        assertEquals(R.string.sol_on, SoloistView(soloist).status.id)
        assertEquals(SetUp.LOSSLESS, SoloistView(soloist).setUp)
        assertEquals("this phone is still known by its id", "sol_1", device.deviceId)
        assertTrue(device.owns("sol_1"))
        assertEquals("one start and no other", 1, phone.did.count { it == "play" })
    }

    @Test fun `it is ready again as Siren comes on the screen, with the id it has then`() {
        val first = open()
        rest.screen(false)
        goes(10 * minute)
        assertTrue(soloist.resting)
        listed = listOf(Device("web", phone.connectName, "Computer"), Device("sol_2", phone.connectName, "Speaker"))
        rest.screen(true)
        assertFalse(soloist.resting)
        last("moved sol_1 sol_2")
        assertTrue(player !== first && device.hifi)
        assertTrue("both times are told", soloist.firstTook >= 0 && soloist.wokeIn >= 0)
        assertEquals(listOf("rest"), web.did)
    }

    /** The press comes from the notification, the headphones, the watch: no screen is on. */
    @Test fun `a song that is asked for waits for it, and gets the web player only when it does not come`() {
        open()
        rest.screen(false)
        goes(10 * minute)
        device.wake()
        assertTrue("it is on its way, and is what the song waits for", device.hifi && device.running)
        // (Spotify knows no active device: the core asks for the player to be made anew at once)
        device.restart()
        assertTrue(device.hifi)
        step(Step.READY)
        last("moved sol_1 sol_1")
        assertEquals(listOf("rest"), web.did)

        goes(10 * minute)
        assertTrue("the press alone keeps it for ten minutes", soloist.resting)
        phone.ends = 1
        device.wake()
        window.wait("the web player") { web.did.last() == "connect" }
        assertFalse(device.hifi)
    }

    @Test fun `woken from a long freeze it is made anew, and while it is needed never`() {
        val first = open()
        goes(60 * minute)
        device.wake()
        assertEquals("on the screen all the time", first to null, player to first.exit)
        rest.screen(false)
        // (Android froze Siren with Soloist: no timer ran)
        goes(11 * minute, frozen = true)
        assertFalse(soloist.resting)
        rest.screen(true)
        window.wait("a new one") { player !== first }
        assertTrue("the old one had ended", first.exit != null)
        step(Step.READY)
        // Played from another device while Siren's own timer was late: that one lives
        rest.screen(false)
        val second = player
        goes(11 * minute, frozen = true)
        second.plays("b"); last("b plays")
        goes(0)
        assertEquals(second to null, player to second.exit)
    }

    @Test fun `before Siren sleeps it rests at once, but not in a song`() {
        open()
        player.plays("a"); last("a plays")
        rest.screen(false)
        rest.sleep()
        assertFalse(soloist.resting)
        player.plays("a", status = "paused"); last("a stands")
        rest.sleep()
        assertTrue(soloist.resting)
        rest.wake()
        step(Step.READY)
    }

    @Test fun `picking this phone in Spotify's app takes its time, and Siren is not on the screen then`() {
        set(account = false)
        rest.screen(true)
        device.begin(on = true)
        step(Step.PAIRING)
        goes(30 * minute)
        rest.screen(false)
        goes(9 * minute)
        assertEquals("it still waits to be picked", true, player.announced)
        player.picked()
        step(Step.READY)
    }

    @Test fun `started for a widget nothing runs, and the switch off changes nothing`() {
        set()
        device.begin(on = true)
        window.pass(100)
        assertEquals(listOf("begin"), phone.did)
        assertTrue(soloist.resting && device.running)
        assertEquals("it has not rested yet", 0, soloist.rests)
        rest.screen(true)
        last("ready sol_1")
        assertTrue(soloist.firstTook >= 0 && soloist.wokeIn < 0)
        soloist.turn(false)
        window.wait("its end") { player.exit != null }
        window.wait("the web player") { web.did.last() == "connect" }
        rest.screen(false); goes(10 * minute); rest.screen(true); device.wake()
        assertEquals(Step.OFF, soloist.step)
        assertFalse(soloist.resting)
        assertEquals(1, phone.did.count { it == "play" })
    }
}
