package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.SpotifySoloist.Step
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.state.Quality
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

/** The whole app with Soloist, from the phone's rules to what Spotify is asked. */
class SoloistAppTest {
    private val dir: File = Files.createTempDirectory("siren").toFile()
    private val stage = SoloistStage(dir)
    private val id = "0123456789abcdef0123456789abcdef01234567"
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
            else if (url.endsWith("/me/player/devices")) HttpResponse(200, """{"devices":[{"id":"$id","name":"${DeviceNames.PC_HIFI}","type":"Speaker","is_active":false,"is_restricted":false}]}""")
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
            assertTrue(r, Regex("soloist: ready, in use, 2\\.1\\.0\\.17, -?\\d+ days left, lossless 24 bit").containsMatchIn(r))
            for (never in listOf("Song a", FakeSoloist.KEY, FakeSoloist.ACCOUNT, id)) assertFalse(never, never in r)

            // The switch turned off: the web player goes on
            asked.clear()
            EventQueue.invokeAndWait { app.useSoloist(false) }
            assertNull(app.soloist.quality)
            app.spotify.heard(listOf("ready", "device1"))
            waitFor("the song on the web player", app) { asked.any { it.first == "/me/player/play?device_id=device1" } }
            app.spotify.heard(listOf("state", """{"id":"a","uri":"spotify:track:a","name":"Song a","artists":[],"paused":false,"position":46000,"duration":210000}"""))
            waitFor("the web player's quality", app) { Quality.of(app.store.value) == Quality.SPOTIFY_WEB }
            assertFalse(app.prefs.getBoolean(PcApp.SOLOIST, true))
        } finally { SecureVault.seal = was; EventQueue.invokeAndWait { app.close() }; dir.deleteRecursively() }
    }
}

/** 설정 > 소리 > Spotify 무손실 재생, at both ends of its way. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class SoloistPageTest : PcWindowRig() {
    override val answers = mapOf("/me/player/devices" to """{"devices":[{"id":"hifi","name":"${DeviceNames.PC_HIFI}","type":"Speaker","is_active":false,"is_restricted":false}]}""")

    private fun page(name: String) { EventQueue.invokeAndWait { app.browse.open(Route.Settings("soloist")) }; assertTrue(colours(shot(name, 0.8f)) > 20) }
    private fun waitFor(done: () -> Boolean) { val until = System.nanoTime() + 20_000_000_000; while (!done()) { check(System.nanoTime() < until) { app.report() }; Thread.sleep(20) } }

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
        val v = SoloistView(app.soloist, app.device.hifi)
        assertEquals("Vorbis 160kbps" to true, v.arrives to v.lossy)
        soloist.say(soloist.playing())
        waitFor { app.soloist.quality?.lossless == true }
        assertFalse(v.lossy)
        page("soloist_lossless")
    }
}
