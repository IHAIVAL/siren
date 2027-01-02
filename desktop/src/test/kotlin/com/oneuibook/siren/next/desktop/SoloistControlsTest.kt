package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.playback.EventLogs
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.soloist.SoloistControls
import com.oneuibook.siren.next.spotify.soloist.SoloistNow
import com.oneuibook.siren.next.spotify.soloist.SoloistTimes
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
import java.awt.EventQueue
import java.io.File
import java.time.LocalTime
import java.util.concurrent.CopyOnWriteArrayList
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What becomes of a command that Soloist was told. */
class SoloistControlsTest : SoloistRig() {
    private val refused = CopyOnWriteArrayList<String>()
    override val times = SoloistTimes(login = 150, again = listOf(50, 80, 110), looks = listOf(20, 20, 20), looksLater = 60, answer = 300, result = 250)

    private fun ready() {
        given()
        onWindow {
            soloist.listener = object : SpotifySoloist.Listener { override fun onRefused(command: String) { refused += command } }
            soloist.load(true) {}
        }
        step(Step.READY)
        say(playing())
        wait("the song") { soloist.quality != null }
    }
    private var mark = 0
    /** Soloist says [lines] (or does so from now on), and Siren has heard them. */
    private fun says(vararg lines: String) {
        val n = ++mark
        say(*lines, """{"type":"volume_changed","volume":$n}""")
        wait("that it is heard") { soloist.controlsLine().endsWith("its volume $n") }
    }
    /** The last ten commands with what became of them, without the times. */
    private fun ends() = soloist.controlsLine().substringBefore(';').replace(Regex(" \\d+ ms"), "").split(", ")

    @Test fun `each is taken, refused or not answered, and says so`() {
        ready()
        assertEquals("none; others: none; can nothing known; its volume 100", onWindow { soloist.controlsLine() })
        onWindow { soloist.next() }
        wait("its answer") { ends() == listOf("skip_next ok") }
        says("refuse skip_prev", "refuse pause")
        onWindow { soloist.previous(); soloist.togglePlay(true, 0); soloist.askState() }
        wait("the refusals") { refused == listOf("skip_prev", "pause") }
        assertEquals(listOf("skip_next ok", "skip_prev refused", "pause refused"), onWindow(::ends))

        // No answer: it is asked how it stands, but for a seek, which waits for its song
        says("mute")
        onWindow { soloist.seek(9_000); soloist.togglePlay(false, 0) }
        wait("the end of waiting") { ends().takeLast(2) == listOf("seek no answer", "play no answer") }
        wait("the question") { commands().takeLast(3) == listOf("seek 9000", "play", "get_state") }
        assertEquals(listOf("skip_prev", "pause"), refused)

        // (what its refusal says is nobody's)
        says("""{"type":"volume_changed","volume":42}""", """{"type":"playback_state","status":"playing","available_actions":{"pause":{},"seek":{}},"is_active":true}""")
        assertTrue(onWindow { "can pause seek; its volume $mark" in soloist.controlsLine() })
        for (never in listOf(FakeSoloist.ACCOUNT, "dispatch", "Song", id)) assertFalse(never, onWindow { never in soloist.controlsLine() })
    }

    private val options = CopyOnWriteArrayList<String>()
    /** It can shuffle and repeat, and says [what] of its options; what Spotify's rules here are told of the repeat goes to [options]. */
    private fun canAll() {
        onWindow {
            soloist.listener = object : SpotifySoloist.Listener {
                override fun onState(state: com.oneuibook.siren.next.spotify.SdkState) { options += "repeat ${state.repeatMode}" }
                override fun onRefused(command: String) { refused += command }
                override fun onOptionRefused(shuffle: Boolean) { options += "refused " + if (shuffle) "shuffle" else "repeat" }
            }
        }
        says(playing(can = arrayOf("shuffle", "set_repeat")))
        options.clear()
    }
    private fun repeats(word: String, shuffle: Boolean = false) = """{"type":"options_changed","options":{"shuffle":$shuffle,"repeat":"$word"}}"""

    @Test fun `shuffle and repeat are its own commands, and a repeat goes from one to the other without a third`() {
        ready()
        assertFalse(onWindow { soloist.setShuffle(true) || soloist.setRepeat(1) })
        canAll()
        val before = commands().size
        assertTrue(onWindow { soloist.setShuffle(true) })
        wait("the shuffle") { commands().size == before + 1 }
        says(repeats("off", shuffle = true))
        // (so it is already)
        assertTrue(onWindow { soloist.setShuffle(true) })
        assertTrue(onWindow { soloist.setRepeat(1) })
        wait("the repeat") { commands().size == before + 3 }
        says(repeats("context", shuffle = true))
        assertTrue(onWindow { soloist.setRepeat(2) })
        wait("the next one") { commands().size == before + 5 }
        // (in between it repeats nothing, which is not told)
        says(repeats("off", shuffle = true), repeats("track", shuffle = true))
        assertTrue(onWindow { soloist.setRepeat(0) })
        wait("none") { commands().size == before + 7 }
        says(repeats("off", shuffle = true))
        assertEquals(listOf("set_shuffle true", "set_repeat_track false", "set_repeat_context true", "set_repeat_context false", "set_repeat_track true",
            "set_repeat_track false", "set_repeat_context false"), commands().drop(before))
        assertEquals(listOf("repeat 0", "repeat 1", "repeat 2", "repeat 2", "repeat 0"), options)
        assertTrue(onWindow { "others: none" in soloist.controlsLine() })
    }

    @Test fun `a refused shuffle or repeat goes back to who asked, and one that never comes is told as it is`() {
        ready()
        canAll()
        says("refuse set_shuffle", "refuse set_repeat_context")
        onWindow { soloist.setShuffle(true) }
        wait("the refusal") { "refused shuffle" in options }
        onWindow { soloist.setRepeat(1) }
        wait("the other") { "refused repeat" in options }
        assertEquals(emptyList<String>(), refused)
        options.clear()
        // (taken, and never done)
        onWindow { soloist.setRepeat(1) }
        wait("what it really does") { options.lastOrNull() == "repeat 0" }
    }

    @Test fun `its volume is set, and what a bar passed through does not come back`() {
        ready()
        val before = commands().size
        onWindow { for (v in listOf(30, 50, 70)) assertTrue(soloist.setVolume(v)) }
        wait("the commands") { commands().size == before + 3 }
        assertEquals(listOf("set_volume 30", "set_volume 50", "set_volume 70"), commands().drop(before))
        fun volume(n: Int) = """{"type":"volume_changed","volume":$n}"""
        say(volume(30), volume(50))
        wait("that it is heard") { soloist.controlsLine().endsWith("its volume 50") }
        assertEquals(70, onWindow { soloist.volume })
        say(volume(70), volume(20))
        wait("somebody else's") { soloist.volume == 20 }
        assertEquals("set_volume ok", onWindow(::ends).single())
    }

    @Test fun `a refused seek is not told of while another waits, and nothing is sent to one that ended`() {
        ready()
        says("refuse seek")
        // (a bar being drawn: only the last place counts)
        onWindow { soloist.seek(10_000); soloist.seek(20_000) }
        wait("the answers") { ends() == listOf("seek refused", "seek ok") }
        assertEquals(emptyList<String>(), refused)
        repeat(12) { onWindow { soloist.next() } }
        wait("the answers") { ends() == List(10) { "skip_next ok" } }
        onWindow { soloist.turn(false); soloist.next() }
        assertEquals("skip_next not sent", onWindow(::ends).last())
    }
}

/** What another device did, told apart from what was asked for here and from what a song does by itself. */
class SoloistOthersTest {
    private var now = 1_000_000L
    private val at = 1747654321000
    private val c = SoloistControls { now }
    private var n = SoloistNow()
    private fun hears(after: Long, vararg said: String): String {
        now += after
        val wall = at + now - 1_000_000
        for (t in said) { val next = n.hears(t.replace("NOW", "$wall"), wall); SoloistControls.change(n, next, wall)?.let { c.changed(it, LocalTime.of(23, 41, 7)) }; n = next }
        return c.line().substringAfter("others: ")
    }
    private fun state(song: String, place: Long, status: String = "playing") = """{"type":"playback_state","status":"$status","item":{"uri":"spotify:track:$song","decorations":{"identity":{"name":"Song $song"},"playback":{"duration_ms":210000}}},"position":{"position_ms":$place,"timestamp_ms":NOW,"speed":1.0},"is_active":true}"""
    private fun status(word: String) = """{"type":"playback_changed","status":"$word"}"""
    private fun place(ms: Long) = """{"type":"position_sync","position":{"position_ms":$ms,"timestamp_ms":NOW,"speed":1.0}}"""
    private fun song(id: String) = """{"type":"track_changed","item":{"uri":"spotify:track:$id","decorations":{"playback":{"duration_ms":210000}}}}"""

    @Test fun `another device's presses are told by their kind and time`() {
        assertEquals("none", hears(0, state("a", 10_000)))
        assertEquals("pause 23:41:07", hears(5_000, status("paused")))
        assertEquals("pause 23:41:07, resume 23:41:07", hears(1_000, status("buffering"), status("playing")))
        // (the bar is not always right to the second)
        assertEquals("pause 23:41:07, resume 23:41:07", hears(10_000, place(27_000)))
        assertEquals("pause 23:41:07, resume 23:41:07, seek 23:41:07", hears(1_000, place(90_000)))
        // (another song comes with its place, wherever that is, and only the last five are told)
        assertEquals("pause 23:41:07, resume 23:41:07, seek 23:41:07, song 23:41:07", hears(1_000, song("b"), place(61_000)))
        assertEquals("resume 23:41:07, seek 23:41:07, song 23:41:07, pause 23:41:07, resume 23:41:07", hears(9_000, status("paused"), status("playing")))
    }

    @Test fun `what was asked for here is none of them, and neither is a song's end`() {
        hears(0, state("a", 10_000))
        c.told("pause"); assertEquals("none", hears(400, status("paused")))
        c.told("play"); assertEquals("none", hears(2_000, status("playing")))
        c.told("seek"); assertEquals("none", hears(500, place(100_000)))
        c.told("skip_next"); assertEquals("none", hears(900, song("b"), place(0)))
        c.told("skip_prev"); assertEquals("none", hears(900, song("a")))
        now += 9_000
        c.started(); assertEquals("none", hears(1_500, song("d"), status("playing"), place(30_000)))
        // (on to the next one by itself, or to its own top again, and the list's end)
        assertEquals("none", hears(179_000, song("e")))
        assertEquals("none", hears(208_500, place(0)))
        assertEquals("none", hears(209_000, status("idle")))
        // (it went to another device, and came back)
        assertEquals("none", hears(9_000, """{"type":"device_changed","is_active":false}"""))
        assertEquals("none", hears(9_000, state("g", 5_000)))
        // (a press here says nothing of one of another kind)
        c.told("seek"); assertEquals("pause 23:41:07", hears(500, status("paused")))
    }
}

/** Every control of this PC, a remote's and another device's while Soloist plays (user 12-26: "PC 무손실 켜둔 상태에서는 리모컨 및 가사 눌러서 이동 등이 안되는듯"). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class LosslessControlsTest : PcWindowRig() {
    private val id = "0123456789abcdef-89abcdef_01234567"
    private val wifi = Wifi()
    override val net get() = wifi.net
    override val answers: Map<String, String> = object : AbstractMap<String, String>() {
        override val entries get() = emptySet<Map.Entry<String, String>>()
        override fun get(key: String): String? = when {
            key == "/me/player/devices" -> """{"devices":[{"id":"$id","name":"${Pc.connectName}","type":"Speaker","is_active":true,"is_restricted":false,"volume_percent":100}]}"""
            key.startsWith("/me/player/") -> "{}"
            else -> null
        }
    }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun waitFor(what: String, done: () -> Boolean) {
        val until = System.nanoTime() + 20_000_000_000
        while (true) {
            var there = false
            ui { there = done() }
            if (there) return
            if (System.nanoTime() > until) throw AssertionError("$what: ${soloist.commands()} $asked ${app.report()}")
            Thread.sleep(20)
        }
    }
    private var mark = 0
    /** Soloist says [lines] (or does so from now on), and the app has heard them. */
    private fun says(vararg lines: String) {
        val n = ++mark
        soloist.say(*lines, """{"type":"volume_changed","volume":$n}""")
        waitFor("that it is heard") { app.soloist.controlsLine().endsWith("its volume $n") }
    }
    private val place get() = app.store.value.playback.positionAt(android.os.SystemClock.elapsedRealtime())

    /** Song a of a playlist plays here, lossless, from 45 s on. */
    private fun plays(start: () -> Unit = { app.play.playContext("spotify:playlist:p", "spotify:track:a", listOf("spotify:track:a", "spotify:track:b"), 0) }) {
        signIn()
        soloist.given()
        ui { app.device.begin(true) }
        waitFor("Soloist") { app.device.hifi && app.soloist.ready }
        ui(start)
        waitFor("the song asked for") { asked.any { it.startsWith("PUT /me/player/play") } }
        says(soloist.playing())
        waitFor("the song") { app.store.value.run { track?.title == "Song a" && playback.playing } && app.connect.inAppActive }
        assertEquals(null, app.said)
    }

    /** [press] is this one command to Soloist, and nothing to Spotify's own server. */
    private fun sends(what: String, press: () -> Unit) {
        val before = soloist.commands().size
        ui(press)
        waitFor(what) { soloist.commands().size > before }
        assertEquals(what, soloist.commands().drop(before).single().substringBefore(' '))
    }
    private fun nothingToSpotify() = assertEquals(emptyList<String>(), asked.filter { a -> listOf("pause", "seek", "next", "previous", "play").any { "/me/player/$it" in a } })

    @Test fun `this PC's own controls each tell Soloist one thing and Spotify's server nothing`() {
        plays()
        asked.clear()
        val before = soloist.commands().size
        sends("pause") { app.toggle() }
        says(soloist.status("paused"))
        waitFor("the pause") { !app.store.value.playback.playing }
        sends("play") { app.toggle() }
        says(soloist.status("playing"))
        waitFor("the play") { app.store.value.playback.playing }
        // (the bar and a line of the lyrics are the same to the app)
        sends("seek") { app.play.seek(100_000) }
        waitFor("the place") { place in 100_000..110_000 }
        sends("skip_next") { app.play.next() }
        says(soloist.playing("b", 0))
        waitFor("the next song") { app.store.value.track?.title == "Song b" }
        sends("skip_prev") { app.play.previous() }
        assertEquals(listOf("pause", "play", "seek 100000", "skip_next", "skip_prev"), soloist.commands().drop(before))
        assertTrue(app.report(), "others: none" in app.report())
        nothingToSpotify()
        assertEquals(null, app.said)
    }

    @Test fun `a seek that is refused goes once more, and then it is said and the bar goes back`() {
        plays()
        says("refuse seek")
        ui { app.play.seek(100_000) }
        waitFor("the second try") { soloist.commands().count { it.startsWith("seek ") } == 2 }
        waitFor("its answer") { "seek ok" in app.soloist.controlsLine() }
        assertTrue("${soloist.commands()}", soloist.commands().last { it.startsWith("seek ") }.substringAfter(' ').toLong() in 100_000..105_000)
        assertEquals(null, app.said)

        says("refuse seek", "refuse seek", "state " + soloist.playing(at = 61_000).replace("\n", " "))
        ui { app.play.seek(150_000) }
        waitFor("the word") { app.said == app.getString(R.string.pc_spotify_failed) }
        waitFor("where it is") { place in 61_000..75_000 }
        assertEquals(4, soloist.commands().count { it.startsWith("seek ") })
        assertEquals("get_state", soloist.commands().last())

        val r = app.report()
        assertTrue(r, Regex("soloist controls: seek refused \\d+ ms, seek ok \\d+ ms, seek refused \\d+ ms, seek refused \\d+ ms; others: .*; the buttons go to its socket").containsMatchIn(r))
        for (never in listOf("Song a", FakeSoloist.KEY, FakeSoloist.ACCOUNT, "dispatch", id)) assertFalse(never, never in r)
    }

    @Test fun `a refused pause goes back to what plays`() {
        plays()
        says("refuse pause", "state " + soloist.playing(at = 50_000).replace("\n", " "))
        ui { app.toggle() }
        waitFor("the word") { app.said == app.getString(R.string.pc_spotify_failed) }
        waitFor("how it stands") { app.store.value.playback.playing }
        assertEquals(listOf("pause", "get_state"), soloist.commands().takeLast(2))
    }

    /** Another device of the account presses: Soloist says so without having been asked. */
    private fun pressedElsewhere(next: String) {
        // (what comes so soon after a start from here is taken for what came of it; and the queue looks at its songs only a moment after they began)
        Thread.sleep(3_100)
        val before = soloist.commands().size
        asked.clear()
        says(soloist.status("paused"))
        waitFor("the pause") { !app.store.value.playback.playing }
        Thread.sleep(1_500)
        assertFalse(app.store.value.playback.playing)
        says(soloist.status("playing"))
        waitFor("the play") { app.store.value.playback.playing }
        says("""{"type":"position_sync","position":{"position_ms":120000,"timestamp_ms":${System.currentTimeMillis()},"speed":1.0}}""")
        waitFor("the place") { place in 120_000..130_000 }
        says("""{"type":"track_changed","item":{"uri":"spotify:track:$next","decorations":{"identity":{"name":"Song $next"},"playback":{"duration_ms":180000}}}}""")
        waitFor("the song") { app.store.value.track?.title == "Song $next" }
        Thread.sleep(1_500)
        assertEquals("Song $next" to true, app.store.value.run { track?.title to playback.playing })
        assertTrue("$place", place in 0..10_000)
        assertEquals(emptyList<String>(), soloist.commands().drop(before))
        val others = Regex("others: pause T, resume T, seek T, song T;".replace("T", "\\d\\d:\\d\\d:\\d\\d"))
        assertTrue(app.report(), others.containsMatchIn(app.report()))
        nothingToSpotify()
        assertEquals(null, app.said)
    }

    @Test fun `what another device does is shown as it is, and nothing is done against it`() {
        plays()
        pressedElsewhere("b")
    }

    @Test fun `with the app's own queue too`() {
        val songs = listOf("a", "b", "c").map { Entry(id = it, uri = "spotify:track:$it", title = "Song $it", artist = "One", durationMs = 210_000) }
        plays { PcActions(app, {}, {}).playSongs(songs, 0, "", "섞은 목록", false) }
        assertTrue(app.play.mixed.isActive)
        pressedElsewhere("b")
        assertTrue(app.play.mixed.isActive)
    }

    /** The user's phone: a Siren of its own, paired with this one, that has [http] for a network. */
    private fun phone(http: Http): PcApp {
        val phone = PcApp(File(dir, "phone"), http, names = wifi.net, out = SongOut { rate, ahead, _ -> FakeOutput("phone", rate, ahead) })
        ui {
            phone.prefs.edit().putBoolean(PcLink.LISTEN, true).apply()
            // (each app that is made sets Windows' own, and what its own player gets)
            SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
            Quality.ofSpotify = { app.device.quality }
            for (a in listOf(app, phone)) { a.share.install(); a.link.install() }
            phone.link.startPairing()
            app.link.join((phone.link.core.now().pairing as Pairing.Showing).code)
        }
        waitFor("each other") { app.link.peers.value.isNotEmpty() && phone.link.peers.value.isNotEmpty() }
        return phone
    }

    @Test fun `a remote over Siren's link presses Soloist's buttons and sees what comes of it`() {
        plays()
        val phone = phone(Http { _, _, _, _ -> error("no network") })
        try {
            ui { phone.link.attach(phone.link.peers.value.single()) }
            fun there() = phone.store.value
            waitFor("the remote") { phone.link.remote.on && there().track?.title == "Song a" && there().playback.playing }
            waitFor("what is heard there") { Quality.of(there())?.steps()?.first() == "FLAC 24bit/44.1kHz" }
            asked.clear()

            sends("pause") { phone.toggle() }
            says(soloist.status("paused"))
            waitFor("the pause, there too") { !app.store.value.playback.playing && !there().playback.playing }
            sends("play") { phone.toggle() }
            says(soloist.status("playing"))
            waitFor("the play, there too") { app.store.value.playback.playing && there().playback.playing }
            sends("seek") { phone.play.seek(100_000) }
            assertEquals("seek 100000", soloist.commands().last())
            waitFor("the place, there too") { there().playback.positionAt(android.os.SystemClock.elapsedRealtime()) in 100_000..110_000 }
            sends("skip_next") { phone.play.next() }
            says(soloist.playing("b", 0))
            waitFor("the next song, there too") { there().track?.title == "Song b" }
            sends("skip_prev") { phone.play.previous() }
            nothingToSpotify()
        } finally { phone.close(); wifi.cut() }
    }

    /** With nothing of its own [phone] is this PC's remote as soon as it finds it (01-02); here Spotify's word of it came first. */
    private fun knowsItFromSpotify(phone: PcApp) {
        waitFor("it follows by itself") { phone.link.remote.byItself }
        ui { phone.link.remote.end(true) }
        assertFalse(phone.link.remote.on)
    }

    /** The user's way (12-26): the phone is no remote, it sees this PC's Soloist on Spotify Connect as any other device of the account. */
    @Test fun `a phone that sees this PC on Spotify Connect presses Soloist over the link, and asks Spotify's server only when it is not in reach`() {
        plays()
        val told = CopyOnWriteArrayList<String>()
        // (what Spotify's server says of the player)
        var shown = ""
        fun shows(song: String, playing: Boolean, at: Long, shuffle: Boolean = false) {
            shown = """{"device":{"id":"$id","name":"${Pc.connectName}","type":"Speaker","is_active":true,"is_restricted":false,"volume_percent":100},"is_playing":$playing,"progress_ms":$at,
                "shuffle_state":$shuffle,"repeat_state":"off","context":{"uri":"spotify:playlist:p"},"item":{"id":"$song","uri":"spotify:track:$song","name":"Song $song","duration_ms":210000,"artists":[{"id":"x","name":"One"}],"album":{"id":"y","name":"Y","images":[]}}}"""
        }
        shows("a", true, 45_000)
        val phone = phone(Http { method, url, _, _ ->
            val path = url.substringAfter("/v1").substringBefore('?')
            when {
                url.startsWith("https://accounts.spotify.com/") -> HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
                method != "GET" -> { told += "$method $path"; HttpResponse(204, "") }
                path == "/me/player" -> HttpResponse(200, shown)
                else -> HttpResponse(404, "")
            }
        })
        fun there() = phone.store.value
        fun placeThere() = there().playback.positionAt(android.os.SystemClock.elapsedRealtime())
        fun log() = EventLogs.connect.lines()
        try {
            knowsItFromSpotify(phone)
            ui {
                phone.auth.switchClient("client123")
                SecureVault.put(phone.prefs, "refresh_token", "RT")
                phone.connect.applyApi(JSONObject(shown), android.os.SystemClock.elapsedRealtime())
            }
            assertEquals(OutputDevice.Kind.CONNECT to id, there().output.run { kind to this.id })
            asked.clear()

            sends("pause") { phone.play.toggle() }
            shows("a", false, 46_000)
            assertFalse(there().playback.playing)
            says(soloist.status("paused"))
            waitFor("the pause") { !app.store.value.playback.playing }
            sends("play") { phone.play.toggle() }
            shows("a", true, 47_000)
            says(soloist.status("playing"))
            waitFor("the play") { app.store.value.playback.playing }
            // (the bar and a line of the lyrics)
            sends("seek") { phone.play.seek(100_000) }
            shows("a", true, 100_500)
            assertEquals("seek 100000", soloist.commands().last())
            Thread.sleep(1_500)
            assertTrue("${placeThere()}", placeThere() in 100_000..110_000)
            sends("skip_next") { phone.play.next() }
            shows("b", true, 500)
            says(soloist.playing("b", 0))
            waitFor("the next song, there too") { there().track?.title == "Song b" }
            sends("skip_prev") { phone.play.previous() }
            for (what in listOf("toggle", "seek", "next", "prev")) assertTrue("$what: ${log()}", log().any { "$what via link" in it })
            nothingToSpotify()
            // (Soloist has no button for this one: the PC asks the server itself, as for its own)
            ui { phone.play.toggleShuffle() }
            shows("b", true, 5_000, shuffle = true)
            waitFor("the shuffle") { asked.any { it.startsWith("PUT /me/player/shuffle?state=true") } }
            assertEquals(emptyList<String>(), told)
            assertFalse(phone.link.remote.on)

            // Out of reach: Spotify's server is asked, as before
            wifi.shut = true
            wifi.cut()
            waitFor("that it is gone") { phone.link.peers.value.isEmpty() }
            val before = soloist.commands().size
            ui { phone.play.toggle() }
            waitFor("the server") { told.isNotEmpty() }
            assertEquals("PUT /me/player/pause", told.first())
            assertEquals(before, soloist.commands().size)
            assertTrue("${log()}", log().any { "toggle via Spotify: unreachable" in it })
            assertFalse("${log()}", log().any { l -> "via" in l && (id in l || Pc.connectName in l) })
        } finally { phone.close(); wifi.cut() }
    }

    /** docs/SPOTIFY_ROLES_PLAN.md: the PC says over the link what it plays, so the phone asks Spotify only for a new song's name. */
    @Test fun `a phone that sees this PC on Spotify Connect follows it over the link, and asks Spotify once a song`() {
        val can = arrayOf("shuffle", "set_repeat")
        plays()
        says(soloist.playing(can = can))
        val told = CopyOnWriteArrayList<String>()
        fun shown(song: String) = """{"device":{"id":"$id","name":"${Pc.connectName}","type":"Speaker","is_active":true,"is_restricted":false,"volume_percent":100},"is_playing":true,"progress_ms":45000,
            "shuffle_state":false,"repeat_state":"off","context":{"uri":"spotify:playlist:p"},"item":{"id":"$song","uri":"spotify:track:$song","name":"Song $song","duration_ms":210000,"artists":[{"id":"x","name":"One"}],"album":{"id":"y","name":"Y","images":[]}}}"""
        var song = "a"
        val phone = phone(Http { method, url, _, _ ->
            val path = url.substringAfter("/v1").substringBefore('?')
            if (url.startsWith("https://accounts.spotify.com/")) HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
            else { told += "$method $path"; if (path == "/me/player") HttpResponse(200, shown(song)) else HttpResponse(404, "") }
        })
        fun there() = phone.store.value
        fun placeThere() = there().playback.positionAt(android.os.SystemClock.elapsedRealtime())
        try {
            knowsItFromSpotify(phone)
            ui {
                phone.auth.switchClient("client123")
                SecureVault.put(phone.prefs, "refresh_token", "RT")
                phone.connect.applyApi(JSONObject(shown("a")), android.os.SystemClock.elapsedRealtime())
            }
            waitFor("its word") { phone.connect.pollMs() in 1..25_000 }
            told.clear(); asked.clear()

            // done on the PC
            ui { app.toggle() }
            says(soloist.status("paused"))
            waitFor("the pause, there too") { !there().playback.playing }
            says(soloist.status("playing"))
            waitFor("the play, there too") { there().playback.playing }
            sends("seek") { app.play.seek(100_000) }
            waitFor("the place, there too") { placeThere() in 100_000..110_000 }
            // done on the phone
            sends("set_shuffle") { phone.play.toggleShuffle() }
            says("""{"type":"options_changed","options":{"shuffle":true,"repeat":"off"}}""")
            val before = soloist.commands().size
            ui { phone.play.cycleRepeat() }
            waitFor("the repeat") { soloist.commands().size == before + 2 }
            says("""{"type":"options_changed","options":{"shuffle":true,"repeat":"context"}}""")
            waitFor("both, there too") { there().shuffle && there().repeat == com.oneuibook.siren.next.state.RepeatMode.ALL }
            ui { phone.connect.setRemoteVolume(35, true) }
            waitFor("the volume") { soloist.commands().last() == "set_volume 35" }
            // (as the app looks now and then)
            ui { phone.connect.look(); phone.connect.onForeground() }
            Thread.sleep(2_000)
            assertEquals(emptyList<String>(), told)
            assertEquals(emptyList<String>(), asked.filter { "/me/player" in it && "queue" !in it })

            song = "b"
            says(soloist.playing("b", 0, can = can))
            waitFor("the next song, there too") { there().track?.title == "Song b" }
            Thread.sleep(2_500)
            assertEquals(listOf("GET /me/player"), told.filter { it == "GET /me/player" })
            assertTrue("${placeThere()}", placeThere() in 0..20_000)
        } finally { phone.close(); wifi.cut() }
    }
}
