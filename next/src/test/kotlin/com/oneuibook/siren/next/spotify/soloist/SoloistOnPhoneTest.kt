package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import android.content.res.Configuration
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Job
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException
import java.util.Locale

/** The PC's rules for Soloist (its own tests: desktop/…/SpotifySoloistTest) where a phone answers for the machine. */
@RunWith(RobolectricTestRunner::class)
class SoloistOnPhoneTest : PhoneRig() {
    private val heard = mutableListOf<String>()

    @After fun end() { soloist.close(); phone.player?.let { p -> window.wait("the player's end") { p.exit != null } } }

    private fun begin(on: Boolean = true) {
        soloist.listener = object : SpotifySoloist.Listener {
            override fun onReady(deviceId: String) { heard += "ready $deviceId" }
            override fun onState(state: SdkState) { heard += "${state.trackId} ${if (state.paused) "stands" else "plays"}" }
        }
        var there = false
        soloist.load(on) { there = true }
        window.wait("the look at what is here") { there }
    }

    @Test fun `off, nothing is started, fetched or asked for`() {
        set()
        begin(on = false)
        window.pass(100)
        assertEquals(Step.OFF, soloist.step)
        assertEquals(listOf("begin"), phone.did)
        assertEquals("", heard.joinToString())
    }

    /** There is no command that pairs on a phone: the player runs as ever, and the phone tells the network of it while it has no account. */
    @Test fun `without an account it waits for one, and the phone is told so`() {
        set(account = false)
        begin()
        step(Step.PAIRING)
        assertEquals(true, player.announced)
        assertEquals(SetUp.CONNECT, SoloistView(soloist).setUp)
        assertEquals(phone.connectName, SoloistView(soloist).name)
        val first = player
        player.picked()
        step(Step.READY)
        assertEquals("the same player goes on", first, player)
        assertEquals(false, player.announced)
        // (the web player of the same name is a "Computer")
        assertEquals("sol_1", soloist.deviceId)
        assertEquals(listOf("ready sol_1"), heard)
        assertEquals("sol_1 is the one of the two", "devices 2, of its name 2, usable 1", soloist.looked)
    }

    @Test fun `another account - the one it has is forgotten, and the next player waits by itself`() {
        set()
        begin()
        step(Step.READY)
        val first = player
        soloist.pair()
        window.wait("the next player") { player !== first }
        assertEquals("the first one had ended", 143, first.exit)
        assertNull("nothing is told of it any more", first.announced)
        assertEquals(listOf("begin", "play", "forget the account", "play"), phone.did)
        step(Step.PAIRING)
        assertNull(soloist.refused)
        player.picked()
        step(Step.READY)
    }

    @Test fun `it is told what to do in Soloist's own words, and how loud by the phone's own way`() {
        set()
        begin()
        step(Step.READY)
        player.plays("a")
        window.wait("the song") { heard.lastOrNull() == "a plays" }
        assertEquals("FLAC 24bit/44.1kHz", SoloistView(soloist).arrives)
        assertEquals(R.string.sol_now, SoloistView(soloist).status.id)
        soloist.seek(61_000); soloist.togglePlay(wasPlaying = true, fadeMs = 0); soloist.next(); soloist.previous(); soloist.askState()
        window.wait("the commands") { player.sent.size == 5 }
        assertEquals(listOf("seek 61000", "pause", "skip_next", "skip_prev", "get_state"), player.commands())
        assertEquals("""{"type":"command","command":"pause"}""", player.sent[1])
        soloist.setLevel(0.5f)
        assertEquals(0.25f, player.level, 0.001f)
        soloist.fade(0f, 30, "x")
        window.wait("the fade") { player.level == 0f }
        soloist.restoreVolume()
        assertEquals(0.25f, player.level, 0.001f)
    }

    /** The file comes when the user presses, and only then; the song playing is not cut off for it. */
    @Test fun `the program is fetched on a press, and taken once the song stands`() {
        begin()
        step(Step.NO_FILE)
        window.pass(60)
        assertEquals(listOf("begin"), phone.did)
        assertEquals(SetUp.FILE, SoloistView(soloist).setUp)
        soloist.fetch()
        assertEquals(R.string.sol_fetch_stop, SoloistView(soloist).fetch.id)
        step(Step.NO_KEY)
        assertEquals(listOf("begin", "fetch", "take", "swap"), phone.did)
        assertEquals("2.1.1.8", soloist.version?.number)
        assertEquals(SetUp.KEY, SoloistView(soloist).setUp)

        phone.hasAccount = true
        assertFalse("a space cannot be in one", soloist.saveKey("not a key"))
        assertTrue(soloist.saveKey("sk-1"))
        step(Step.READY)
        assertEquals("sk-1\n", phone.key)
        assertTrue("nothing of it stays", phone.keyBytes!!.all { it == 0.toByte() })

        player.plays("a")
        window.wait("the song") { heard.lastOrNull() == "a plays" }
        val first = player
        soloist.fetch()
        window.wait("the new one") { soloist.hasNew && soloist.job == null }
        window.pass(100)
        assertEquals("the song plays on", first to null, player to first.exit)
        assertEquals(R.string.sol_file_new, SoloistView(soloist).file?.id)
        first.plays("a", status = "paused")
        window.wait("the next player") { player !== first }
        step(Step.READY)
        assertFalse(soloist.hasNew)
        assertEquals("never under the one that runs", 2, phone.did.count { it == "swap" })
    }

    @Test fun `a fetch that goes wrong or is stopped leaves all as it was`() {
        begin()
        phone.gives = { SoloistTrouble(SoloistTrouble.Kind.MOVED, 302) }
        soloist.fetch()
        window.wait("its end") { soloist.job == null }
        assertEquals(Job.FETCH to SoloistTrouble(SoloistTrouble.Kind.MOVED, 302), soloist.refused)
        assertEquals(R.string.sol_fetch_moved, SoloistView(soloist).file?.id)
        val stopped = java.util.concurrent.CountDownLatch(1)
        phone.gives = { stopped.await(); null }
        soloist.fetch()
        window.wait("half of it") { soloist.fetched == 0.5f }
        assertEquals("50%", SoloistView(soloist).file?.with?.single())
        soloist.stopFetching()
        stopped.countDown()
        window.wait("the clearing up") { phone.did.last() == "drop" }
        window.pass(50)
        assertNull(soloist.job)
        assertFalse("take" in phone.did || soloist.hasFile)
    }

    @Test fun `past its 90 days it is not started again and again, and says so`() {
        set()
        phone.ends = SoloistText.OLD
        begin()
        step(Step.FAILED)
        window.pass(100)
        assertEquals(1, phone.did.count { it == "play" })
        assertEquals(SoloistTrouble(SoloistTrouble.Kind.OLD, 10), soloist.trouble)
        assertEquals(SoloistView.Way.FETCH to R.string.sol_old_line, SoloistView(soloist).let { it.way to it.status.id })
    }

    @Test fun `one that dies is started a few times, and one the phone will not run is not`() {
        set()
        phone.ends = 139
        begin()
        step(Step.FAILED)
        assertEquals(3, phone.did.count { it == "play" })
        assertEquals(SoloistView.Line(R.string.sol_ended, listOf("139")), SoloistView(soloist).status)
        phone.ends = null
        phone.refuses = IOException("Cannot run program \"/data/soloist\": error=13, Permission denied")
        soloist.tryAgain()
        window.wait("the refusal") { soloist.trouble?.kind == SoloistTrouble.Kind.BLOCKED }
        assertEquals(Step.FAILED, soloist.step)
        assertEquals(SoloistView.Line(R.string.sol_blocked, listOf("13")), SoloistView(soloist).status)
    }

    @Test fun `signed out of Spotify in Siren, none runs`() {
        set()
        begin()
        step(Step.READY)
        signed = false
        soloist.follow()
        window.wait("its end") { player.exit != null }
        assertEquals(Step.SIGNED_OUT, soloist.step)
        assertFalse(soloist.running)
    }

    @Test fun `all of it can be taken away`() {
        set()
        begin()
        step(Step.READY)
        soloist.erase()
        step(Step.OFF)
        assertEquals("erase", phone.did.last())
        assertFalse(soloist.on || soloist.hasFile || soloist.hasKey)
        assertEquals("", soloist.deviceId.orEmpty())
    }

    /** What lists the account's devices may still name an earlier player: the one that plays, then the one known, is this one. */
    @Test fun `of two of its name the active one is it`() {
        set()
        val two = listOf(Device("old", phone.connectName, "Speaker"), Device("sol_2", phone.connectName, "Speaker", active = true))
        listed = emptyList()
        begin()
        window.wait("its start") { phone.player?.talks == true }
        player.plays("a")
        step(Step.NOT_LISTED)
        listed = two
        step(Step.READY)
        assertEquals("sol_2", soloist.deviceId)
    }

    /** The PC says these things in other words (desktop/res): there is no zip to pick here, and no Windows. */
    @Test fun `the phone's words speak of the phone, in three languages`() {
        val app = RuntimeEnvironment.getApplication() as Context
        val ids = R.string::class.java.fields.filter { it.name.startsWith("sol_") }.associate { it.name to it.getInt(null) }
        assertTrue("${ids.size}", ids.size >= 33)
        val said = listOf("en", "ko", "ja").associateWith { l ->
            val c = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(l)) })
            ids.mapValues { c.getString(it.value) }
        }
        for ((l, words) in said) for ((name, text) in words) {
            assertTrue("$l $name: $text", text.isNotBlank() && listOf("Windows", "PC", "zip").none { it in text })
            if (l != "en") assertFalse("$l $name is not translated", text == said.getValue("en")[name])
            assertEquals("$l $name", said.getValue("en").getValue(name).contains("%1\$s"), text.contains("%1\$s"))
        }
    }
}
