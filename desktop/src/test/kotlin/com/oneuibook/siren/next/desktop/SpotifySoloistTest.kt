package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.MadeUpServer.Companion.file
import com.oneuibook.siren.next.desktop.MadeUpServer.Companion.head
import com.oneuibook.siren.next.desktop.ffi.Signature
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.soloist.SoloistTimes
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import com.oneuibook.siren.next.spotify.soloist.SoloistView
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Job
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.state.Quality
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.OutputStream
import java.util.concurrent.CopyOnWriteArrayList

/** Soloist from the user's zip to its last song. */
class SpotifySoloistTest : SoloistRig() {
    private val heard = CopyOnWriteArrayList<String>()

    private fun load(on: Boolean = true) {
        onWindow {
            soloist.listener = object : SpotifySoloist.Listener {
                override fun onReady(deviceId: String) { heard += "ready $deviceId" }
                override fun onState(state: SdkState) { heard += "${state.trackId} ${if (state.paused) "stands" else "plays"}" }
                override fun onNoState() { heard += "gone" }
                override fun onEnd(left: SdkState?) { heard += "end ${left?.trackId}" }
                override fun onNothingLoaded() { heard += "nothing loaded" }
            }
            soloist.load(on) { heard += "loaded" }
        }
        wait("the look at the disk") { "loaded" in heard }
    }
    private fun ready() { given(); load(); step(Step.READY) }

    @Test fun `from the user's zip and key to the account's device, and back to nothing`() {
        load(on = false)
        assertEquals(Step.OFF, soloist.step); assertEquals(0, starts())
        onWindow { soloist.turn(true) }
        assertEquals(Step.NO_FILE, soloist.step)
        assertFalse(soloist.hope || soloist.running)
        onWindow { soloist.take(zip("soloist/soloist.exe", "soloist/README.md")) }
        step(Step.NO_KEY)
        assertEquals("2.1.0.17", soloist.version!!.number)
        for (bad in listOf("", "two words", "ㅋ", "a".repeat(4097))) assertFalse(onWindow { soloist.saveKey(bad) })
        assertTrue(onWindow { soloist.saveKey(FakeSoloist.KEY) })
        assertEquals(Job.KEY, soloist.job)
        // (nobody is signed in there yet, and the account does not list it)
        listed = emptyList()
        step(Step.PAIRING)
        assertFalse(soloist.hope || soloist.ready)
        pick()
        step(Step.NOT_LISTED)
        assertEquals(listOf("loaded"), heard)
        listed = listOf(Device(id, Pc.connectName, "Speaker"))
        step(Step.READY)
        assertEquals(id, soloist.deviceId); assertEquals(id, kept.id)
        assertEquals(listOf("loaded", "ready $id"), heard)

        // Documented arguments only, and the key in Soloist's own store only
        assertEquals(listOf("setup-api-key --data-dir ROOT/data", "-n ${Pc.connectName} --ws 127.0.0.1:0 --data-dir ROOT/data --cache-dir ROOT/cache --cache-size 1024 --initial-volume 100 --volume-normalization off"), told())
        assertEquals(listOf("store"), dir.walkTopDown().filter { it.isFile && FakeSoloist.KEY in it.readText(Charsets.ISO_8859_1) }.map { it.name }.toList())

        onWindow { soloist.erase() }
        assertEquals(Job.ERASE, soloist.job)
        step(Step.OFF)
        assertFalse(root.exists() || soloist.on || soloist.hasFile || soloist.hasKey || soloist.ready)
        assertNull(soloist.version); assertEquals("", kept.id); assertEquals(0, held.get())
    }

    @Test fun `Spotify evens out the loudness only when it is asked to, and it is told so either way`() {
        ready()
        assertFalse("as it was already", onWindow { soloist.even(false) })
        say(playing())
        wait("the song") { "a plays" in heard }
        fun runs() = told().filter { "--ws" in it }
        assertTrue(onWindow { soloist.even(true) })
        wait("another one") { runs().size == 2 && soloist.ready }
        assertTrue(onWindow { soloist.even(false) })
        wait("the third") { runs().size == 3 && soloist.ready }
        assertEquals(listOf("off", "normal", "off"), runs().map { it.substringAfter("--volume-normalization ") })
    }

    @Test fun `it plays what it is told, and says what it plays`() {
        ready()
        onWindow { soloist.setLevel(0.5f) }
        say(playing())
        wait("the song") { "a plays" in heard }
        assertEquals(Quality("FLAC", 0, 24, 44.1f), soloist.quality); assertEquals("lossless 24 bit", soloist.lastTier)
        onWindow { soloist.next(); soloist.previous(); soloist.seek(90_000); soloist.askState(); soloist.togglePlay(true, 0) }
        wait("the commands") { commands().size == 5 }
        assertEquals(listOf("skip_next", "skip_prev", "seek 90000", "get_state", "pause"), commands())
        say(status("paused"))
        wait("the pause") { heard.last() == "a stands" }
        // (heard as loud as Siren's bar says: a program's level is not the ear's)
        assertEquals(0.25f, levels.last(), 0f)
        onWindow { soloist.togglePlay(false, 0) }
        wait("the play") { commands().last() == "play" }
        // (the account plays on elsewhere)
        say("""{"type":"device_changed","is_active":false}""")
        wait("its end here") { heard.last() == "gone" }
        assertNull(soloist.quality); assertEquals("lossless 24 bit", soloist.lastTier)
        onWindow { soloist.togglePlay(false, 0) }
        assertEquals("nothing loaded", heard.last())
        assertFalse(told().any { FakeSoloist.ACCOUNT in it })
    }

    @Test fun `a soft pause is silent before it stops, and the next start has its level`() {
        ready()
        say(playing())
        wait("the song") { "a plays" in heard }
        onWindow { soloist.togglePlay(true, 60) }
        wait("the pause") { commands() == listOf("pause") }
        assertEquals(0f, levels.last(), 0f)
        say(status("paused"))
        wait("the level") { levels.last() == 1f }
        onWindow { soloist.togglePlay(false, 60) }
        assertEquals(0f, levels.last(), 0f)
        say(status("playing"))
        wait("the level") { levels.last() == 1f }
        assertEquals(listOf("pause", "play"), commands())
        // (another song waits for this one to be quiet)
        val sent = CopyOnWriteArrayList<Float>()
        onWindow { soloist.switchTrack(true, "a") { sent += levels.last() } }
        wait("the skip") { sent.size == 1 }
        assertEquals(0f, sent.single(), 0.2f)
        say(playing("b", 0))
        wait("the new song's level") { levels.last() == 1f }
    }

    @Test fun `it dies while it plays, and is there again under the same id`() {
        ready()
        say(playing())
        wait("the song") { "a plays" in heard }
        say("exit 1")
        wait("the end") { "end a" in heard }
        assertTrue(soloist.hope || soloist.ready)
        assertEquals(id, soloist.deviceId)
        wait("the second") { heard.count { it == "ready $id" } == 2 }
        assertEquals(2, starts()); assertNull(soloist.trouble); assertNull(soloist.quality)
    }

    @Test fun `one that does not start is tried three times more, then the user says when`() {
        given()
        mode = "ends"
        load()
        step(Step.FAILED)
        assertEquals(4, starts())
        assertEquals(SoloistTrouble(SoloistTrouble.Kind.ENDED, 1), soloist.trouble)
        assertFalse(soloist.hope || soloist.ready || soloist.running)
        mode = ""
        onWindow { soloist.follow() }
        Thread.sleep(200)
        assertEquals(4, starts())
        onWindow { soloist.tryAgain() }
        assertTrue(soloist.hope)
        step(Step.READY)
        assertNull(soloist.trouble)
    }

    @Test fun `one past its days, or that is not there, is not tried again`() {
        given()
        mode = "old"
        load()
        step(Step.FAILED)
        assertEquals(SoloistTrouble(SoloistTrouble.Kind.OLD, 10), soloist.trouble)
        Thread.sleep(200)
        assertEquals(1, starts())
        // (a new one from the user: at once)
        mode = "newer"
        onWindow { soloist.take(zip()) }
        step(Step.READY)
        assertEquals("2.2.0.1", soloist.version!!.number)
        // (an antivirus took it)
        onWindow { soloist.turn(false) }
        wait("its end") { held.get() == 0 }
        File(root, "bin/soloist.exe").delete()
        onWindow { soloist.turn(true) }
        step(Step.FAILED)
        assertEquals(SoloistTrouble.Kind.GONE, soloist.trouble!!.kind)
        onWindow { soloist.tryAgain() }
        assertEquals(Step.NO_FILE, soloist.step)
    }

    @Test fun `a newer one takes its place once nothing plays`() {
        ready()
        say(playing())
        wait("the song") { "a plays" in heard }
        mode = "newer"
        onWindow { soloist.take(zip()) }
        wait("the look at the zip") { soloist.job == null && soloist.hasNew }
        assertEquals(Step.READY, soloist.step); assertEquals("2.1.0.17", soloist.version!!.number)
        say(status("paused"))
        wait("the newer one") { soloist.version!!.number == "2.2.0.1" && soloist.ready }
        assertFalse(soloist.hasNew)
        assertEquals(2, starts())
    }

    @Test fun `a zip or a key that is not right is told, and what is there stays`() {
        ready()
        fun refused(z: File): SoloistTrouble.Kind? { onWindow { soloist.take(z) }; wait("the look at it") { soloist.job == null }; return soloist.refused?.also { assertEquals(Job.FILE, it.first) }?.second?.kind }
        assertEquals(SoloistTrouble.Kind.NOT_SOLOIST, refused(zip("readme")))
        assertEquals(SoloistTrouble.Kind.OTHER_SYSTEM, refused(File(dir, "x.tar.gz").apply { writeBytes(byteArrayOf(0x1f, 0x8b.toByte(), 8, 0)) }))
        for (s in listOf(Signature(0x800B0100u, null), Signature(0x800B0100u, "Spotify AB"), Signature(0u, "Somebody Else"))) { signature = s; assertEquals("$s", SoloistTrouble.Kind.NOT_SPOTIFYS, refused(zip())) }
        assertEquals(Step.READY, soloist.step); assertEquals(1, starts()); assertFalse(soloist.hasNew)
        assertEquals(listOf("bin", "cache", "data", "told"), root.list()!!.sorted())
        mode = "bad key"
        onWindow { soloist.saveKey(FakeSoloist.KEY) }
        wait("the key") { soloist.job == null && soloist.refused != null }
        assertEquals(Job.KEY to SoloistTrouble(SoloistTrouble.Kind.KEY, 1), soloist.refused)
    }

    // ---- the file from Spotify's server, by the button

    private val server = MadeUpServer()
    override val fetch = SoloistFetch(server.at("/soloist.zip"))
    @After fun hangUp() = server.close()
    private fun serves(z: File) { val b = z.readBytes(); server.answer = { _, o -> o.file(b) } }
    private fun view() = SoloistView(soloist).let { v -> v.fetch.id to v.file?.id }

    @Test fun `the button brings the file, looked at as one of the user's, and nothing else asks for it`() {
        serves(zip())
        root.mkdirs(); File(root, "download.part").writeText("half of one, from before")
        load()
        assertEquals(Step.NO_FILE, soloist.step)
        assertFalse(File(root, "download.part").exists())
        assertEquals(R.string.sol_fetch to null, view())
        onWindow { soloist.turn(false); soloist.turn(true); soloist.tryAgain(); soloist.follow() }
        assertEquals(0, server.asked.size)
        onWindow { soloist.fetch(); soloist.fetch() }
        step(Step.NO_KEY)
        assertEquals("2.1.0.17", soloist.version!!.number)
        assertEquals(R.string.sol_fetch_new to R.string.sol_file_ok, view())
        // (noted as from the internet, then Spotify's signature, and only then it runs)
        assertEquals(listOf("download.part from ${SoloistFetch.ADDRESS}", "signature of soloist.exe", "soloist.exe runs"), looks.take(3))
        assertEquals(1, server.asked.size)
        assertFalse(File(root, "download.part").exists())

        // Past its 90 days: said, and not fetched before the user presses again
        onWindow { soloist.saveKey(FakeSoloist.KEY) }
        pick()
        step(Step.READY)
        mode = "old"
        onWindow { soloist.turn(false); soloist.turn(true) }
        step(Step.FAILED)
        assertEquals(SoloistTrouble.Kind.OLD, soloist.trouble!!.kind)
        Thread.sleep(300)
        assertEquals(1, server.asked.size)
        mode = "newer"
        onWindow { soloist.fetch() }
        step(Step.READY)
        assertEquals("2.2.0.1", soloist.version!!.number)
        assertEquals(2, server.asked.size)
    }

    @Test fun `a file from the server that is not Spotify's never runs, and the button tries again`() {
        serves(zip())
        signature = Signature(0x800B0100u, null)
        load()
        fun pressed(): SoloistTrouble? { onWindow { soloist.fetch() }; wait("its end") { soloist.job == null }; return soloist.refused?.also { assertEquals(Job.FETCH, it.first) }?.second }
        assertEquals(SoloistTrouble(SoloistTrouble.Kind.NOT_SPOTIFYS), pressed())
        assertEquals(R.string.retry to R.string.sol_file_unsigned, view())
        assertFalse(looks.any { "runs" in it } || soloist.hasFile || soloist.hasNew)
        assertEquals(emptyList<String>(), root.list()!!.toList())
        server.answer = { _, o -> o.file("<html>not here</html>".toByteArray()) }
        assertEquals(SoloistTrouble(SoloistTrouble.Kind.NOT_SOLOIST), pressed())
        server.answer = { _, o -> o.head(503, "Content-Length: 0") }
        assertEquals(SoloistTrouble(SoloistTrouble.Kind.NO_ANSWER, 503), pressed())
        assertEquals(R.string.retry to R.string.sol_fetch_code, view())
        server.answer = { _, o -> o.head(200, "Content-Length: 5000"); o.write(ByteArray(2500)) }
        assertEquals(SoloistTrouble(SoloistTrouble.Kind.HALF), pressed())
        assertEquals(R.string.retry to R.string.sol_fetch_half, view())
        assertEquals(emptyList<String>(), root.list()!!.toList())
        // (one of the user's own is theirs to pick again: that is not what the button does)
        onWindow { soloist.take(zip()) }
        wait("the look at it") { soloist.job == null }
        assertEquals(R.string.sol_fetch to R.string.sol_file_unsigned, view())
    }

    @Test fun `Spotify's program with somebody's library beside it is not taken from a zip the user picked`() {
        load()
        unsigned += listOf("version.dll", "notes.txt")
        fun counted() = soloist.programs!!.let { it.all to it.strange }
        fun given(give: () -> Unit): SoloistTrouble.Kind? { onWindow(give); wait("the look at it") { soloist.job == null && files.hasNew == false }; return soloist.refused?.second?.kind }
        // (whatever its name: Windows goes by what is in it)
        for ((name, all) in listOf("soloist/version.dll" to 2, "soloist/more/notes.txt" to 2)) {
            assertEquals(name, SoloistTrouble.Kind.NOT_SPOTIFYS, given { soloist.take(zipWith(name to "MZ, a library", "soloist/CHANGELOG.md" to "# 2.1")) })
            assertEquals(all to 1, counted())
        }
        assertFalse(looks.any { "runs" in it } || soloist.hasFile || soloist.hasNew)
        // A text beside it is nothing to sign, and a library of Spotify's own is Spotify's
        assertNull(given { soloist.take(zipWith("soloist/notes.txt" to "what others made", "soloist/own.dll" to "MZ, too")) })
        assertEquals(2 to 0, counted())
        assertTrue(soloist.hasFile)
        // From Spotify's own server only the program is looked at, and the report tells of the rest
        serves(zipWith("soloist/version.dll" to "MZ, from a maker of libraries"))
        assertNull(given { soloist.fetch() })
        assertEquals(2 to 1, counted())
        unsigned += "soloist.exe"
        assertEquals(SoloistTrouble.Kind.NOT_SPOTIFYS, given { soloist.fetch() })
    }

    @Test fun `it plays on while a file comes, and goes on as before when that is stopped`() {
        ready()
        say(playing())
        wait("the song") { "a plays" in heard }
        val z = zip().readBytes()
        val half: (String, OutputStream) -> Unit = { _, o -> o.head(200, "Content-Length: ${z.size}"); o.write(z, 0, z.size / 2); o.flush(); Thread.sleep(20_000) }
        server.answer = half
        onWindow { soloist.fetch() }
        wait("half of it") { soloist.fetched > 0.4f }
        assertEquals(Job.FETCH, soloist.job); assertEquals(Step.READY, soloist.step)
        assertEquals(SoloistView.Line(R.string.sol_fetching, listOf("${(z.size / 2 * 100f / z.size).toInt()}%")), SoloistView(soloist).file)
        assertEquals(R.string.sol_fetch_stop to R.string.sol_fetching, view())
        onWindow { soloist.stopFetching() }
        assertNull(soloist.job); assertNull(soloist.refused)
        wait("nothing left of it") { !File(root, "download.part").exists() }
        // (at once anew)
        mode = "newer"
        server.answer = { _, o -> o.file(z) }
        onWindow { soloist.fetch() }
        wait("the newer one") { soloist.job == null && soloist.hasNew }
        assertEquals("2.1.0.17", soloist.version!!.number); assertEquals(1, starts())
        say(status("paused"))
        wait("its turn") { soloist.version!!.number == "2.2.0.1" && soloist.ready }
        // (all of it goes, what is on its way too)
        server.answer = half
        onWindow { soloist.fetch() }
        wait("half of it") { soloist.fetched > 0.4f }
        onWindow { soloist.erase() }
        assertEquals(Job.ERASE, soloist.job)
        step(Step.OFF)
        Thread.sleep(100)
        assertFalse(root.exists())
    }

    @Test fun `it is there while the switch is on and Siren has an account`() {
        ready()
        signed = false
        onWindow { soloist.follow() }
        assertEquals(Step.SIGNED_OUT, soloist.step)
        wait("its end") { held.get() == 0 }
        signed = true
        onWindow { soloist.follow() }
        step(Step.READY)
        onWindow { soloist.turn(false) }
        assertEquals(Step.OFF, soloist.step)
        wait("its end") { held.get() == 0 }
        assertEquals(2, starts())
    }

    @Test fun `the app that closes while it starts leaves nothing running`() {
        given()
        load()
        // (at a different moment of the start each time the test runs; its end is waited for by the rig)
        Thread.sleep(System.nanoTime() % 300)
        onWindow { soloist.close() }
        wait("its end") { held.get() == 0 }
    }

    @Test fun `another account is paired with, or the old one kept`() {
        ready()
        onWindow { soloist.pair() }
        wait("the wait") { soloist.job == Job.PAIR && told().last().endsWith("--pair") }
        assertEquals("-n ${Pc.connectName} --data-dir ROOT/data --cache-dir ROOT/cache --pair", told().last())
        onWindow { soloist.stopPairing() }
        step(Step.READY)
        assertNull(soloist.refused)
        onWindow { soloist.pair() }
        wait("the wait") { told().last().endsWith("--pair") }
        pick()
        step(Step.READY)
        assertEquals(3, starts()); assertNull(soloist.refused)
    }

    @Test fun `of several listed under this PC's name the one that is there now is found`() {
        kept.id = "ffff"
        // (Siren's web player on this PC has the name too, and another PC's has its own)
        val web = Device("0a1b", Pc.connectName, "Computer", active = true)
        val other = Device("cccc", Pc.connectName("OTHER"), "Speaker", active = true)
        fun mine(id: String, active: Boolean = false) = Device(id, Pc.connectName, "Speaker", active)
        listed = listOf(web, other, mine(id), mine("ffff"))
        ready()
        assertEquals("the one it was before", "ffff", soloist.deviceId)
        // (one it had before is still listed, and Spotify does not know it any more: the next one)
        listed = listOf(web, other, mine("ffff"), mine("a-1"), mine("b_2"))
        onWindow { soloist.restart() }
        step(Step.READY)
        assertEquals("a-1" to "a-1", soloist.deviceId to kept.id)
        // (where it plays there is nothing to choose)
        say(playing())
        wait("the song") { soloist.quality != null }
        listed = listOf(web, other, mine("a-1"), mine("b_2", active = true))
        onWindow { soloist.restart() }
        step(Step.READY)
        assertEquals("b_2", soloist.deviceId)
        // (what is no id, or somebody else's, is not taken; in the report only how many there were)
        listed = listOf(web, other, mine(""), mine("a b"))
        onWindow { soloist.restart() }
        step(Step.NOT_LISTED)
        assertEquals("devices 4, of its name 3, usable 0", soloist.looked)
        // (Spotify's answer to what plays names it before the list does)
        onWindow { for (d in listOf(web, other)) soloist.meets(d) }
        assertEquals(Step.NOT_LISTED, soloist.step)
        onWindow { soloist.meets(mine("c-3", active = true)) }
        assertEquals(Step.READY to "c-3", soloist.step to soloist.deviceId)
    }

    @Test fun `Spotify that does not answer says nothing about it`() {
        listed = emptyList()
        given()
        load()
        step(Step.NOT_LISTED)
        listed = null
        onWindow { soloist.tryAgain() }
        Thread.sleep(200)
        assertEquals(Step.STARTING, soloist.step)
        listed = listOf(Device("a1", Pc.connectName, "Speaker"))
        step(Step.READY)
        assertEquals("a1", kept.id)
    }

    @Test fun `what the check of 0_6_1 left is taken over`() {
        given()
        val old = File(dir, "soloist-probe")
        assertTrue(root.renameTo(old))
        File(old, "report.txt").writeText("x")
        load(on = false)
        assertTrue(soloist.hasFile && soloist.hasKey)
        assertFalse(old.exists() || File(root, "report.txt").exists())
        onWindow { soloist.turn(true) }
        step(Step.READY)
    }
}

/** A player that starts and says nothing. */
class SoloistSilentTest : SoloistRig() {
    override val times = SoloistTimes(start = 1200, again = listOf(50))

    @Test fun `one that does not answer in time is ended`() {
        given()
        mode = "silent"
        onWindow { soloist.load(true) {} }
        step(Step.FAILED)
        assertEquals(SoloistTrouble.Kind.SILENT, soloist.trouble!!.kind)
        assertEquals(2, starts())
        wait("its end") { held.get() == 0 }
    }
}

/** A program Windows will not start. */
class SoloistBlockedTest : SoloistRig() {
    override fun program() = listOf(File(dir, "gone").path)

    @Test fun `a program Windows will not start is told by its number`() {
        given()
        onWindow { soloist.load(true) {} }
        step(Step.FAILED)
        assertEquals(SoloistTrouble(SoloistTrouble.Kind.BLOCKED, 2), soloist.trouble)
        onWindow { soloist.take(zip()) }
        wait("the zip") { soloist.refused != null }
        assertEquals(Job.FILE to SoloistTrouble(SoloistTrouble.Kind.BLOCKED, 2), soloist.refused)
    }
}
