package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.app.report
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.screens.settings.SignalSets
import com.oneuibook.siren.next.desktop.screens.settings.TAG_EVEN
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SETUP_STEP
import com.oneuibook.siren.next.desktop.screens.settings.signalSteps
import androidx.activity.compose.BackStack
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.MadeUpServer.Companion.head
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import com.oneuibook.siren.next.spotify.soloist.SoloistView
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_DEVICE
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.ui.MenuHost
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The whole app with Soloist, from the phone's rules to what Spotify is asked. */
class SoloistAppTest {
    private val dir: File = Files.createTempDirectory("siren").toFile()
    private val stage = SoloistStage(dir)
    private val id = "0123456789abcdef-89abcdef_01234567"
    private val asked = CopyOnWriteArrayList<Pair<String, JSONObject>>()

    private fun waitFor(what: String, app: PcApp, done: () -> Boolean) {
        val until = System.nanoTime() + 30_000_000_000
        while (!done()) { if (System.nanoTime() > until) throw AssertionError("$what: $asked ${app.report()}"); Thread.sleep(20) }
        EventQueue.invokeAndWait {}
    }

    @Test fun `a song goes to Soloist, on after its end, and to the web player when it is turned off`() {
        val http = Http { method, url, _, body ->
            if (url.startsWith("https://accounts.spotify.com/")) HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
            else if (method == "PUT") { asked += url.substringAfter("/v1") to JSONObject(body ?: "{}"); HttpResponse(204, "") }
            else if (url.endsWith("/me/player/devices")) HttpResponse(200, """{"devices":[{"id":"$id","name":"${Pc.connectName}","type":"Speaker","is_active":false,"is_restricted":false}]}""")
            else HttpResponse(204, "")
        }
        stage.given()
        lateinit var app: PcApp
        EventQueue.invokeAndWait { app = PcApp(File(dir, "app"), http, soloistFiles = stage.files) }
        val was = SecureVault.seal
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        try {
            app.auth.switchClient("client123")
            SecureVault.put(app.prefs, "refresh_token", "RT")
            // (off until the user says so)
            EventQueue.invokeAndWait { app.device.begin(app.prefs.getBoolean(PcApp.SOLOIST, false)) }
            waitFor("the look at the disk", app) { app.soloist.hasKey }
            assertEquals(Step.OFF, app.soloist.step)
            EventQueue.invokeAndWait { app.useSoloist(true) }
            waitFor("Soloist", app) { app.device.hifi && app.soloist.ready }
            // (what the user's other Sirens are told: the player in use, and the name both of this PC's have; docs/DEVICE_LIST_PLAN.md)
            val told = PcLink(app) { _, _ -> error("no network") }
            assertEquals(id to Pc.connectName, told.spotifyDevice to told.spotifyName)

            EventQueue.invokeAndWait { app.play.playContext("spotify:playlist:p", "spotify:track:a", listOf("spotify:track:a", "spotify:track:b"), 0) }
            waitFor("the song asked for", app) { asked.any { it.first == "/me/player/play?device_id=$id" && it.second.optString("context_uri") == "spotify:playlist:p" } }
            stage.say(stage.playing())
            waitFor("the song", app) { app.store.value.track?.title == "Song a" }
            assertEquals("FLAC 24bit/44.1kHz", Quality.of(app.store.value)!!.steps().first())
            // (its quality is not known yet: nothing is claimed)
            stage.say(stage.playing(tier = "unknown", bits = "null"))
            waitFor("the quality's end", app) { Quality.of(app.store.value) == null }
            stage.say(stage.playing())

            // It ends in the song, and goes on with it at its place
            waitFor("the quality", app) { Quality.of(app.store.value) != null }
            asked.clear()
            stage.say("exit 1")
            waitFor("its end", app) { !app.store.value.playback.playing }
            waitFor("the song again", app) { asked.any { it.first == "/me/player/play?device_id=$id" } }
            asked.last { "/play?" in it.first }.second.let { b ->
                assertEquals("spotify:playlist:p" to "spotify:track:a", b.getString("context_uri") to b.getJSONObject("offset").getString("uri"))
                assertTrue("$b", b.getLong("position_ms") in 45_000..60_000)
            }
            stage.say(stage.playing())
            waitFor("the song", app) { app.store.value.playback.playing && Quality.of(app.store.value) != null }

            val r = app.report()
            assertTrue(r, Regex("soloist: ready, in use, 2\\.1\\.0\\.17, -?\\d+ days left, program files 1, not signed by Spotify 0, lossless 24 bit").containsMatchIn(r))
            for (never in listOf("Song a", FakeSoloist.KEY, FakeSoloist.ACCOUNT, id)) assertFalse(never, never in r)

            // The switch turned off: the web player goes on
            asked.clear()
            EventQueue.invokeAndWait { app.useSoloist(false) }
            assertNull(app.soloist.quality)
            app.spotify.heard(listOf("ready", "device1"))
            waitFor("the song on the web player", app) { asked.any { it.first == "/me/player/play?device_id=device1" } }
            app.spotify.heard(listOf("state", """{"id":"a","uri":"spotify:track:a","name":"Song a","artists":[],"paused":false,"position":46000,"duration":210000}"""))
            assertEquals("device1" to Pc.connectName, told.spotifyDevice to told.spotifyName)
            waitFor("the web player's quality", app) { Quality.of(app.store.value) == Quality.SPOTIFY_WEB }
            assertFalse(app.prefs.getBoolean(PcApp.SOLOIST, true))
        } finally { SecureVault.seal = was; EventQueue.invokeAndWait { app.close() }; dir.deleteRecursively() }
    }
}

/** This PC is one thing to the user, whichever program on it plays (user 12-24: "무손실이긴 한데", with this PC's own sound shown as another device's). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class OnePcTest : PcWindowRig() {
    private val id = "0123456789abcdef-89abcdef_01234567"
    private val pc = Pc.name
    /** What Spotify lists, and what it says of the player. */
    @Volatile private var listed = ""
    @Volatile private var player: JSONObject? = null
    private val wifi = Wifi()
    override val net get() = wifi.net
    /** The rows of the list as it was last opened. */
    private var last = emptyList<MenuEntry>()

    @Before fun name() { Pc.name = "PSW-GALAXYBOOKI" }
    @After fun back() { Pc.name = pc }

    override val answers: Map<String, String> = object : AbstractMap<String, String>() {
        override val entries get() = emptySet<Map.Entry<String, String>>()
        override fun get(key: String): String? = when {
            key == "/me/player/devices" -> """{"devices":[$listed]}"""
            key.startsWith("/me/player?") || key == "/me/player" -> player?.toString()
            key.startsWith("/me/player/") -> "{}"
            else -> null
        }
    }

    private fun device(id: String, name: String, type: String) = """{"id":"$id","name":"$name","type":"$type","is_active":false,"is_restricted":false,"volume_percent":100}"""
    private val app1 = device("a0b1", "PSW-GALAXYBOOKI", "Computer")
    private val tv = device("tv", "TV", "TV")
    private val hifi get() = device(id, Pc.connectName, "Speaker")
    /** Spotify says that [on] has the song, when it is asked next. */
    private fun answers(on: String, playing: Boolean) {
        player = JSONObject("""{"is_playing":$playing,"progress_ms":61000,"currently_playing_type":"track","shuffle_state":false,"repeat_state":"off",
            "item":{"type":"track","id":"a","uri":"spotify:track:a","name":"Song a","duration_ms":210000,"artists":[],"album":{"name":"","images":[]}}}""").put("device", JSONObject(on))
    }
    /** The same, and the app has heard it. */
    private fun has(on: String, playing: Boolean) = EventQueue.invokeAndWait {
        answers(on, playing)
        app.connect.applyApi(player!!, android.os.SystemClock.elapsedRealtime())
    }
    private fun waitFor(what: String, done: () -> Boolean) {
        val until = System.nanoTime() + 20_000_000_000
        while (true) {
            var there = false
            EventQueue.invokeAndWait { there = done() }
            if (there) return
            if (System.nanoTime() > until) throw AssertionError("$what: $asked ${app.report()}")
            Thread.sleep(20)
        }
    }
    private fun rows(): List<Pair<String, Boolean>> {
        shot("one_pc_row", 1.5f)
        press(TAG_DEVICE)
        // (it is there at once, and Spotify's devices come into it)
        waitFor("the list") { (menus.shown as? MenuHost.Pop)?.entries?.none { it.title == app.getString(R.string.pc_devices_looking) } == true }
        shot("one_pc_devices", 0.4f)
        // (this PC's own outputs under it: OutputMenuTest)
        last = (menus.shown as MenuHost.Pop).entries.takeWhile { it.title != app.getString(R.string.pc_outputs) }
        val l = last.filter { it.checkable }.map { it.title to it.checked }
        EventQueue.invokeAndWait { BackStack.back() }
        shot("one_pc_list", 1f)
        return l
    }
    private fun line() = app.store.value.let { if (it.output.remote) Quality.remoteLine(it, "by the app") else Quality.line(it) }.first()

    @Test fun `Soloist that another device plays on is this PC, with what really comes`() {
        listed = tv
        signIn()
        soloist.given()
        EventQueue.invokeAndWait { app.device.begin(true) }
        waitFor("the account's session") { app.soloist.looked != null }
        soloist.say(soloist.playing())
        has(hifi, playing = true)
        // (not found yet: this PC all the same, and nothing is claimed of its quality)
        assertEquals(false to true, app.store.value.output.run { elsewhere to remote })
        assertEquals(null, Quality.of(app.store.value))
        // (its name is in what Spotify says plays: that finds it)
        waitFor("Soloist") { app.soloist.ready }
        waitFor("its song here") { !app.store.value.output.remote && app.store.value.playback.playing }
        assertEquals("FLAC 24bit/44.1kHz", line())
        assertTrue(app.device.owns(id))
        shot("one_pc_hifi", 1.5f)
        listed = listOf(hifi, app1, tv, device("0f", Pc.connectName, "Computer")).joinToString()
        assertEquals(listOf("이 PC" to true, "TV" to false), rows())
    }

    private fun pick(song: String) { asked.clear(); EventQueue.invokeAndWait { PcActions(app, {}, {}).playUris(listOf("spotify:track:$song"), 0) } }
    private fun asks(what: String) = waitFor(what) { asked.any { it == what } }

    @Test fun `Spotify's app on this PC is this PC, and a song started here takes the lossless way by itself`() {
        listed = listOf(hifi, app1, tv).joinToString()
        signIn()
        soloist.given()
        EventQueue.invokeAndWait { app.device.begin(true) }
        waitFor("Soloist") { app.soloist.ready }
        has(app1, playing = true)
        shot("one_pc_app", 1.5f)
        assertEquals(false to true, app.store.value.output.run { elsewhere to remote })
        assertEquals("by the app", line())
        assertEquals(listOf("이 PC" to true, "TV" to false), rows())
        pick("b")
        asks("PUT /me/player/play?device_id=$id")
        // (what stands still in Spotify's app goes on in the better player too, and so does this PC picked anew)
        for (press in listOf<() -> Unit>({ app.toggle() }, { app.toThisPc() })) {
            has(app1, playing = false)
            asked.clear()
            EventQueue.invokeAndWait(press)
            assertEquals(id, app.connect.reportedDevice?.id)
            asks("PUT /me/player")
            // (Spotify knows of it from then on: the app may ask at any moment who plays)
            answers(hifi, playing = true)
            soloist.say(soloist.playing())
            waitFor("the song here") { app.store.value.output.let { !it.remote } && app.store.value.playback.playing && Quality.of(app.store.value)?.lossless == true }
        }
        // (another device keeps what is started for it)
        has(tv, playing = true)
        assertTrue(app.store.value.output.elsewhere)
        pick("c")
        asks("PUT /me/player/play?device_id=tv")

        // The switch off: Spotify's app may itself bring lossless, the web player cannot, so nothing is taken from it
        EventQueue.invokeAndWait { app.useSoloist(false) }
        has(app1, playing = true)
        assertFalse(app.store.value.output.elsewhere)
        pick("d")
        asks("PUT /me/player/play?device_id=a0b1")
        has(app1, playing = false)
        asked.clear()
        EventQueue.invokeAndWait { app.toThisPc(); app.toggle() }
        asks("PUT /me/player/play")
        assertEquals("a0b1", app.connect.reportedDevice?.id)
    }

    /** The user's phone: a Siren of its own, paired with this one over the made-up Wi-Fi. */
    private fun phone(name: String = "승원의 Z Fold6"): PcApp {
        val phone = PcApp(File(dir, "phone"), com.oneuibook.siren.next.spotify.Http { _, _, _, _ -> error("no network") }, names = wifi.net, out = SongOut { rate, ahead, _ -> FakeOutput("phone", rate, ahead) })
        EventQueue.invokeAndWait {
            phone.prefs.edit().putBoolean(PcLink.LISTEN, true).apply()
            // (each app that is made sets Windows' own)
            SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
            for (a in listOf(app, phone)) { a.share.install(); a.link.install() }
            phone.link.setName(name)
            phone.link.startPairing()
            app.link.join((phone.link.core.now().pairing as Pairing.Showing).code)
        }
        waitFor("the phone") { app.link.peers.value.isNotEmpty() }
        return phone
    }

    /** User 12-26, with a picture of the list: "이기기 아래에 저것들은 좀 정리해야할닷". */
    @Test fun `the list has this PC first, each device once in a line of its own, and no browser left open`() {
        fun web() = device("web", "Web Player (Microsoft Edge)", "Computer")
        fun its() = device("f", "승원의 Z Fold6", "Smartphone")
        listed = listOf(app1, web(), its(), device("b", "ROG-ALLY", "Computer"), tv).joinToString()
        signIn()
        val phone = phone()
        try {
            has(app1, playing = true)
            // (Spotify tells the phone too what this PC plays, and it says so of itself)
            EventQueue.invokeAndWait { phone.connect.applyApi(JSONObject(player!!.toString()).apply { getJSONObject("item").put("artists", org.json.JSONArray("""[{"id":"x","name":"One"}]""")) }, android.os.SystemClock.elapsedRealtime()) }
            waitFor("what the phone says") { app.link.peers.value.single().run { playing && title == "Song a" } }
            assertEquals(listOf("이 PC" to true, "승원의 Z Fold6" to false, "ROG-ALLY" to false, "TV" to false), rows())
            // (the song is not said again)
            assertEquals(listOf(app.getString(R.string.pc_devices), "이 PC", "승원의 Z Fold6", "ROG-ALLY", "TV"), last.map { it.title })
            assertTrue(last.all { it.under == null })
            // (another song is its own, under its name)
            EventQueue.invokeAndWait { phone.connect.applyApi(JSONObject(player!!.toString()).apply { getJSONObject("item").put("id", "z").put("uri", "spotify:track:z").put("name", "Song z") }, android.os.SystemClock.elapsedRealtime()) }
            waitFor("its own song") { app.link.peers.value.single().title == "Song z" }
            rows()
            assertEquals(app.getString(R.string.pc_link_plays, "Song z"), last.first { it.title == "승원의 Z Fold6" }.under)
            // (the browser that plays is there; Spotify on the phone is the phone)
            has(web(), playing = true)
            assertEquals(listOf("이 PC" to false, "승원의 Z Fold6" to false, "Web Player (Microsoft Edge)" to true, "ROG-ALLY" to false, "TV" to false), rows())
            has(its(), playing = true)
            assertEquals(listOf("이 PC" to false, "승원의 Z Fold6" to true, "ROG-ALLY" to false, "TV" to false), rows())
        } finally { phone.close(); wifi.cut() }
    }

    /** User 12-26, one PC in two rows: "ㅇㅇ 그쪽 정리". The other PC has Siren's two players on Spotify Connect, of one name. */
    @Test fun `another PC is one row, checked while either of its players has the song`() {
        fun web() = device("w2", "Siren PC (6167)", "Computer")
        fun hifi2() = device("s2", "Siren PC (6167)", "Speaker")
        listed = listOf(web(), hifi2(), device("b", "MY-LAPTOP", "Computer"), tv).joinToString()
        signIn()
        val other = phone("거실PC")
        try {
            // (both apps run on this machine: the other one tells its name while the machine goes by that)
            assertEquals("PC", app.link.peers.value.single().form)
            val mine = Pc.name
            Pc.name = "거실PC"
            EventQueue.invokeAndWait { other.link.tellOfMe() }
            waitFor("its name on Connect") { app.link.peers.value.single().spotifyName == "Siren PC (6167)" }
            Pc.name = mine
            has(tv, playing = true)
            assertEquals(listOf("이 PC" to false, "거실PC" to false, "MY-LAPTOP" to false, "TV" to true), rows())
            for (d in listOf(web(), hifi2())) {
                has(d, playing = true)
                assertEquals(listOf("이 PC" to false, "거실PC" to true, "MY-LAPTOP" to false, "TV" to false), rows())
                assertEquals(Glyph.DEVICE_PC, last.single { it.checked }.glyph)
                assertEquals(Glyph.DEVICE_PC, app.glyphOf(app.store.value.output))
                // (picked where the song already is: nothing is asked of anyone)
                asked.clear()
                EventQueue.invokeAndWait { last.single { it.checked }.run() }
                assertTrue("$asked", asked.none { it.startsWith("PUT") })
                assertTrue(app.link.peers.value.isNotEmpty() && !app.link.remote.on)
            }
        } finally { other.close(); wifi.cut() }
    }

    /** User 12-27, two screenshots: each of two PCs was "Siren PC (0581)" in the other's list. Neither is announced; a phone has a way to both. */
    @Test fun `another PC the link does not reach goes by its own name, told by the phone`() {
        listed = listOf(device("w2", "Siren PC (6167)", "Computer"), device("s2", "Siren PC (6167)", "Speaker"), tv).joinToString()
        signIn()
        val phone = phone()
        var made: PcApp? = null
        try {
            EventQueue.invokeAndWait {
                val other = PcApp(File(dir, "other"), com.oneuibook.siren.next.spotify.Http { _, _, _, _ -> error("no network") }, names = wifi.net, out = SongOut { rate, ahead, _ -> FakeOutput("other", rate, ahead) }).also { made = it }
                SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
                other.share.install(); other.link.install()
                other.link.setName("거실PC")
                phone.link.startPairing()
                other.link.join((phone.link.core.now().pairing as Pairing.Showing).code)
            }
            waitFor("the other PC at the phone") { phone.link.peers.value.any { it.name == "거실PC" } }
            // (the apps run on one machine: the other PC tells its name while the machine goes by that)
            val mine = Pc.name
            Pc.name = "거실PC"
            EventQueue.invokeAndWait { made!!.link.tellOfMe() }
            waitFor("its name on Connect, by way of the phone") { app.link.friends.value.any { it.name == "거실PC" && it.spotifyName == "Siren PC (6167)" } }
            Pc.name = mine
            assertEquals("the phone alone is in reach", listOf("승원의 Z Fold6"), app.link.peers.value.map { it.name })
            has(tv, playing = true)
            assertEquals(listOf("이 PC" to false, "승원의 Z Fold6" to false, "거실PC" to false, "TV" to true), rows())
            has(device("s2", "Siren PC (6167)", "Speaker"), playing = true)
            assertEquals(listOf("이 PC" to false, "승원의 Z Fold6" to false, "거실PC" to true, "TV" to false), rows())
            assertEquals(Glyph.DEVICE_PC, last.single { it.checked }.glyph)
            assertTrue(parts(TAG_BAR).toString(), parts(TAG_BAR).any { it.first == "거실PC" })
            // (and with no phone near)
            EventQueue.invokeAndWait { phone.link.setOn(false) }
            waitFor("the phone gone") { app.link.peers.value.isEmpty() }
            assertTrue("거실PC" to true in rows())
        } finally { made?.close(); phone.close(); wifi.cut() }
    }

    /** User 12-27 "리모컨에서 음질 보아게 해달라니까": the phone was no remote of the link, but saw the PC, playing lossless, on Spotify Connect. */
    @Test fun `a phone that sees this PC on Spotify Connect shows what its songs come in here`() {
        listed = hifi
        signIn()
        soloist.given()
        EventQueue.invokeAndWait { app.device.begin(true) }
        waitFor("Soloist") { app.soloist.ready }
        val phone = phone()
        // (of the two apps on this machine the one made last says what Spotify's songs come in)
        val was = Quality.ofSpotify
        Quality.ofSpotify = { app.device.quality }
        /** Spotify tells the phone of [song] on this PC. */
        fun sees(song: String) = EventQueue.invokeAndWait {
            phone.connect.applyApi(JSONObject(player!!.toString()).apply { getJSONObject("item").put("id", song).put("uri", "spotify:track:$song").put("name", "Song $song") }, android.os.SystemClock.elapsedRealtime())
        }
        fun shown() = Quality.of(phone.store.value)?.steps()?.first()
        try {
            answers(hifi, playing = true)
            soloist.say(soloist.playing(tier = "unknown", bits = "null"))
            waitFor("the song here") { app.store.value.run { track?.title == "Song a" && playback.playing && !output.remote } }
            // (with nothing of its own it is this PC's remote as soon as it finds it, 01-02; here Spotify's word of it came first)
            waitFor("it follows by itself") { phone.link.remote.byItself }
            EventQueue.invokeAndWait { phone.link.remote.end(true) }
            sees("a")
            assertEquals(OutputDevice.Kind.CONNECT to "Speaker", phone.store.value.output.run { kind to type })
            assertFalse(phone.link.remote.on)
            waitFor("what this PC says") { phone.link.peers.value.single().title == "Song a" }
            assertNull("not known yet: nothing is claimed", shown())
            // (it is known in the song's middle, and nothing else changes with it)
            soloist.say(soloist.playing())
            waitFor("its quality") { shown() == "FLAC 24bit/44.1kHz" }

            // The next song, which this PC tells of before Spotify does: the figures are never the other song's
            soloist.say(soloist.playing("b", 0, tier = "very_high", bits = "null"))
            waitFor("the next song here") { phone.link.peers.value.single().run { title == "Song b" && sounds != null } }
            assertEquals("FLAC 24bit/44.1kHz", shown())
            sees("b")
            waitFor("its quality") { shown() == "Vorbis 320kbps" }

            // The link rests: what was told of the song stays with it, and nothing is claimed of another
            wifi.shut = true
            wifi.cut()
            waitFor("the PC out of reach") { phone.link.peers.value.isEmpty() }
            assertEquals("Vorbis 320kbps", shown())
            sees("c")
            waitFor("the song after it") { phone.store.value.track?.title == "Song c" }
            assertNull(shown())
        } finally { Quality.ofSpotify = was; phone.close(); wifi.cut() }
    }

    @Test fun `this PC goes by its own name on Spotify Connect`() {
        assertEquals("Siren PC (PSW-GALAXYBOOKI)", Pc.connectName)
        assertEquals("Siren PC", Pc.connectName(""))
        // (into a page's script and onto a command line only plain letters, but still a name for each PC)
        val odd = listOf("거실 PC", "a'b", "x\\y", "A".repeat(40), "작은방 PC").map(Pc::connectName)
        assertEquals(5, odd.toSet().size)
        for (n in odd) assertTrue(n, Regex("Siren PC \\([0-9A-F]{4}\\)").matches(n))
        assertEquals(listOf(true, true, false, false, false), listOf("PSW-GALAXYBOOKI" to "Computer", Pc.connectName to "Speaker", "PSW-GALAXYBOOKI" to "Smartphone",
            "ROG-ALLY" to "Computer", Pc.connectName("ROG-ALLY") to "Speaker").map { (n, t) -> Pc.isHere(n, t) })
    }
}

/** Spotify's lossless in the settings and its first setup, at both ends of its way. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class SoloistPageTest : PcWindowRig() {
    override val answers = mapOf("/me/player/devices" to """{"devices":[{"id":"hifi","name":"${Pc.connectName}","type":"Speaker","is_active":false,"is_restricted":false}]}""")

    private fun page(name: String) { EventQueue.invokeAndWait { app.browse.open(Route.Settings("soloist")) }; assertTrue(colours(shot(name, 0.8f)) > 20) }
    private fun waitFor(done: () -> Boolean) { val until = System.nanoTime() + 20_000_000_000; while (!done()) { check(System.nanoTime() < until) { app.report() }; Thread.sleep(20) } }

    private val server = MadeUpServer()
    override val soloist by lazy { object : SoloistStage(File(dir, "app")) { override val fetch = SoloistFetch(server.at("/soloist.zip")) } }
    @After fun hangUp() = server.close()

    @Test fun `the file is asked for when the user presses, not by the page, the switch or the notice of its end`() {
        EventQueue.invokeAndWait { scene.close() }
        scene = window(1280, 2000)
        signIn()
        soloist.given()
        soloist.mode = "old"
        EventQueue.invokeAndWait { app.device.begin(true) }
        waitFor { app.soloist.trouble?.kind == SoloistTrouble.Kind.OLD }
        EventQueue.invokeAndWait { app.inFront() }
        page("soloist_old")
        waitFor { "새로 받기" in app.said.orEmpty() }
        // (the first setup, opened and shut, asks for nothing either)
        EventQueue.invokeAndWait { app.shell.setup = true }
        shot("soloist_old_setup", 0.8f)
        assertTrue(findAll(TAG_DIALOG).isNotEmpty())
        key(Key.Escape)
        shot("soloist_old_setup_shut", 0.8f)
        assertFalse(app.shell.setup)
        assertEquals(0, server.asked.size)
        val zip = soloist.zip().readBytes()
        val seen = CountDownLatch(1)
        server.answer = { _, o -> o.head(200, "Content-Length: ${zip.size}"); o.write(zip, 0, zip.size / 2); o.flush(); seen.await() }
        press(words = "새로 받기")
        waitFor { app.soloist.fetched > 0.4f }
        page("soloist_fetching")
        assertEquals(SpotifySoloist.Job.FETCH, app.soloist.job)
        seen.countDown()
        waitFor { app.soloist.job == null }
        assertEquals(SoloistTrouble.Kind.HALF, app.soloist.refused?.second?.kind)
        assertTrue(app.report(), "fetch: half 0" in app.report())
        page("soloist_half")
        assertEquals(1, server.asked.size)
    }

    @Test fun `it says how it stands`() {
        EventQueue.invokeAndWait { scene.close() }
        scene = window(1280, 2000)
        page("soloist")
        signIn()
        soloist.given()
        EventQueue.invokeAndWait { app.device.begin(true) }
        waitFor { app.soloist.ready }
        soloist.say(soloist.playing(tier = "high", bits = "null"))
        waitFor { app.soloist.quality != null }
        page("soloist_lossy")
        val v = SoloistView(app.soloist)
        assertEquals("Vorbis 160kbps" to true, v.arrives to v.lossy)
        soloist.say(soloist.playing())
        waitFor { app.soloist.quality?.lossless == true }
        assertFalse(v.lossy)
        page("soloist_lossless")
    }

    @Test fun `Spotify's evening out of loudness is a switch of its own, off at first, and the signal path says it`() {
        EventQueue.invokeAndWait { scene.close() }
        scene = window(1280, 2000)
        signIn()
        page("soloist_even_nothing")
        assertEquals("nothing is set up", 0, findAll(TAG_EVEN) { true }.size)
        soloist.given()
        EventQueue.invokeAndWait { app.device.begin(true) }
        waitFor { app.soloist.ready }
        fun runs() = soloist.told().filter { "--ws" in it }
        fun source() = app.signalSteps(PlayerState(track = Track(TrackId("spotify:track:a"), "", "")), SoundWay(), SignalSets()).first().note
        page("soloist_even_off")
        assertEquals("" to false, source() to app.soloist.evened)
        val row = findAll(TAG_EVEN) { true }.single()
        val switch = findAll(TAG_SWITCH) { true }.single { it.top >= row.top && it.bottom <= row.bottom }
        switch.center.let { click(it.x, it.y) }
        waitFor { runs().size == 2 && app.soloist.ready }
        assertEquals(listOf("off", "normal"), runs().map { it.substringAfter("--volume-normalization ") })
        assertEquals(app.getString(R.string.sig_siren_evened), source())
        assertTrue(app.prefs.getBoolean(PcApp.SOLOIST_EVEN, false))
        assertTrue(app.report(), "loudness evened by Spotify" in app.report())
        page("soloist_even_on")
    }

    @Test fun `the switch opens the first setup, which goes one step at a time and by itself`() {
        fun steps() = findAll(TAG_SETUP_STEP) { true }.size to findAll(TAG_SETUP_STEP) { it.config.getOrNull(SemanticsProperties.Selected) == true }.size
        val zip = soloist.zip().readBytes()
        server.answer = { _, o -> o.head(200, "Content-Length: ${zip.size}"); o.write(zip) }
        signIn()
        page("setup_off")
        press(TAG_SWITCH)
        shot("setup_1", 0.8f)
        assertTrue(app.soloist.on)
        assertEquals(4 to 1, steps())
        assertEquals("opening it asked for the file", 0, server.asked.size)
        press(words = "Soloist 받기")
        waitFor { app.soloist.hasFile }
        assertEquals(1, server.asked.size)
        shot("setup_2", 0.8f)
        // (nothing copied: said, and nothing handed over)
        press(words = "복사한 키 붙여넣기")
        shot("setup_2_bad", 0.6f)
        assertTrue(findAll(words = "키가 아니에요. 다시 복사해 주세요").isNotEmpty())
        press(words = "직접 입력")
        shot("setup_2_typed", 0.6f)
        press(words = "Soloist 키")
        write(FakeSoloist.KEY)
        press(words = "넣기")
        waitFor { app.soloist.hasKey }
        assertFalse(findAll(words = "Soloist 키").isNotEmpty() && FakeSoloist.KEY in app.report())
        shot("setup_3", 0.8f)
        // (a step that is done opens again, and the one that waits comes back)
        press(words = "프로그램 받기")
        shot("setup_3_back", 0.6f)
        assertTrue(findAll(words = "새로 받기").isNotEmpty())
        press(words = "연결하기")
        shot("setup_3_again", 0.6f)
        assertTrue(findAll(words = "새로 받기").isEmpty())
        key(Key.Escape)
        shot("setup_shut", 0.8f)
        assertFalse(app.shell.setup)
        waitFor { app.soloist.step == SpotifySoloist.Step.PAIRING }
        shot("setup_left", 0.5f)
        press(words = "이어서 설정")
        shot("setup_open", 0.8f)
        assertTrue(app.shell.setup)
    }

    @Test fun `the last step waits for a lossless song, and the hint shows it again`() {
        signIn()
        soloist.given()
        EventQueue.invokeAndWait { app.device.begin(true) }
        waitFor { app.soloist.ready }
        EventQueue.invokeAndWait { app.shell.setup = true }
        shot("setup_4", 0.8f)
        soloist.say(soloist.playing())
        waitFor { app.soloist.quality?.lossless == true }
        shot("setup_4_done", 0.8f)
        assertTrue(findAll { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "무손실로 오고 있어요" in it.text } }.isNotEmpty())
    }
}
