package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.app.outputName
import com.oneuibook.siren.next.desktop.shell.TAG_DEVICE
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.MenuHost
import java.awt.EventQueue
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** This PC's outputs in the device menu and in 설정 > 소리 (user 12-27, with a picture of the menu over a lossless Spotify song: "일단 출력고르기는 안나오네"). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class OutputMenuTest : PcWindowRig() {
    override val places = FakePlaces("스피커 (Realtek Audio)", "헤드폰 (Buds)", "USB DAC")
    private val opened = CopyOnWriteArrayList<FakeOutput>()
    private fun there(place: String?) = places.there.firstOrNull { it.id == place }
    override fun output() = SongOut { rate, ahead, place -> FakeOutput(there(place)?.name ?: "Windows' own", rate, ahead, usual = there(place) == null).also { opened += it } }

    private val id = "0123456789abcdef-89abcdef_01234567"
    override val answers: Map<String, String> by lazy {
        super.answers + mapOf("/me/player/devices" to """{"devices":[{"id":"$id","name":"${Pc.connectName}","type":"Speaker","is_active":false,"is_restricted":false},
            {"id":"tv","name":"거실 TV","type":"TV","is_active":false,"is_restricted":false}]}""")
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        val until = System.nanoTime() + 20_000_000_000
        while (true) {
            var there = false
            EventQueue.invokeAndWait { there = done() }
            if (there) return
            if (System.nanoTime() > until) throw AssertionError("$what: $asked, said ${app.said}, ${soloist.told()}")
            Thread.sleep(20)
        }
    }

    /** The menu under the device button; what it has of outputs. */
    private fun menu(name: String): List<MenuEntry> {
        shot(name, 1f)
        press(TAG_DEVICE)
        waitFor("the list") { menus.shown is MenuHost.Pop && rows().none { it.title == app.getString(R.string.pc_devices_looking) } && app.outputs.all.size == places.there.size }
        shot(name, 0.6f)
        return outputs()
    }
    private fun rows() = (menus.shown as MenuHost.Pop).entries
    private fun outputs() = rows().dropWhile { it.title != app.getString(R.string.pc_outputs) }.drop(1)
    private fun own(under: String = "스피커 (Realtek Audio)") = Triple("Windows 기본 출력", true, under)
    private fun List<MenuEntry>.said() = map { Triple(it.title, it.checked, it.under) }

    private fun lossless() {
        signIn()
        soloist.given()
        EventQueue.invokeAndWait { app.outputs.start(); app.device.begin(true) }
        waitFor("Soloist") { app.soloist.ready && app.device.hifi }
        soloist.say(soloist.playing())
        waitFor("its song") { app.store.value.run { playback.playing && track != null } && Quality.of(app.store.value)?.lossless == true }
    }
    private fun started() = soloist.told().last { "--ws" in it }
    private fun songAgain() = asked.count { it == "PUT /me/player/play?device_id=$id" }

    @Test fun `a lossless Spotify song has them too, and the one picked is Soloist's from then on`() {
        lossless()
        assertFalse("--audio-device" in started())
        val l = menu("outputs_lossless")
        assertEquals(listOf(own(), Triple("스피커 (Realtek Audio)", false, null), Triple("헤드폰 (Buds)", false, null), Triple("USB DAC", false, null)), l.said())
        assertEquals(listOf(Glyph.SPEAKER, Glyph.SPEAKER, Glyph.HEADPHONES, Glyph.SPEAKER), l.map { it.glyph })
        assertEquals("스피커 (Realtek Audio)", app.outputName())
        press(words = "헤드폰 (Buds)")
        waitFor("Soloist anew") { soloist.starts() == 2 && app.soloist.ready }
        assertTrue(started(), started().endsWith("--audio-device " + FakePlaces.endpoint("헤드폰 (Buds)")))
        assertEquals(app.getString(R.string.pc_output_soloist_moves), app.said)
        waitFor("the song goes on") { songAgain() == 1 }
        soloist.say(soloist.playing())
        waitFor("it plays") { app.store.value.playback.playing }
        assertEquals("헤드폰 (Buds)", app.outputName())
        assertEquals(listOf("헤드폰 (Buds)"), menu("outputs_picked").filter { it.checked }.map { it.title })

        // It is pulled out: the song stands, and is nobody's until it is asked for
        asked.clear()
        places.now("스피커 (Realtek Audio)", "USB DAC")
        waitFor("a word of it") { app.said == app.getString(R.string.pc_output_gone, "헤드폰 (Buds)") }
        // (the list that is open knows)
        waitFor("the list") { outputs().any { it.dim } }
        assertEquals(listOf(own(), Triple("스피커 (Realtek Audio)", false, null), Triple("USB DAC", false, null), Triple("헤드폰 (Buds)", false, app.getString(R.string.pc_output_away))), outputs().said())
        waitFor("Soloist where Windows plays") { soloist.starts() == 3 && app.soloist.ready }
        assertFalse("--audio-device" in started())
        shot("outputs_gone", 1f)
        assertFalse(app.store.value.playback.playing)
        assertEquals(0, songAgain())

        // And back
        places.now("스피커 (Realtek Audio)", "헤드폰 (Buds)", "USB DAC")
        waitFor("Soloist in the headphones again") { soloist.starts() == 4 && app.soloist.ready }
        assertTrue("--audio-device" in started())
        assertEquals(0, songAgain())
    }

    @Test fun `the web player's song has them, with a word on where it sounds, and one output is a list too`() {
        signIn()
        EventQueue.invokeAndWait {
            app.device.begin(false)
            app.spotify.heard(listOf("ready", "web1"))
            app.spotify.heard(listOf("state", """{"id":"a","uri":"spotify:track:a","name":"Song a","artists":[],"paused":false,"position":1200,"duration":210000}"""))
        }
        waitFor("its song") { app.store.value.playback.playing }
        places.now("스피커 (Realtek Audio)")
        val note = app.getString(R.string.pc_output_web) + " " + app.getString(R.string.pc_output_web_how)
        assertEquals(listOf(own(), Triple("스피커 (Realtek Audio)", false, null), Triple(note, false, null)), menu("outputs_web").said())
        // (picked all the same: for the songs it holds for)
        // (its name stands under Windows' own too)
        findAll(words = "스피커 (Realtek Audio)").last().center.let { click(it.x, it.y) }
        waitFor("it is picked") { app.outputs.here != null }
        assertEquals(1, menu("outputs_web_picked").count { it.checked })
    }

    @Test fun `the user's own songs go to the picked one, stand when it is gone, and the settings have the same list`() {
        songs()
        EventQueue.invokeAndWait { app.outputs.start(); app.play.playLocal(app.library.songs.take(5), 0) }
        waitFor("sound") { opened.isNotEmpty() && app.store.value.playback.playing }
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("sound")) }
        shot("outputs_settings", 1f)
        assertTrue(findAll(words = app.getString(R.string.pc_outputs)).isNotEmpty())
        press(words = app.getString(R.string.pc_default_output))
        shot("outputs_settings_list", 0.6f)
        assertEquals(listOf("Windows 기본 출력", "스피커 (Realtek Audio)", "헤드폰 (Buds)", "USB DAC"), rows().map { it.title })
        press(words = "USB DAC")
        waitFor("the DAC") { opened.last().name == "USB DAC" && opened.last().sounded.size > 2000 }
        shot("outputs_settings_picked", 0.6f)
        assertTrue(findAll(words = "USB DAC").isNotEmpty())
        // (kept, also by a Siren opened later)
        assertEquals("USB DAC", app.outputName())
        assertEquals(FakePlaces.id("USB DAC"), PcSettings(java.io.File(dir, "app/settings"))["output"])

        val dac = opened.last()
        places.now("스피커 (Realtek Audio)", "헤드폰 (Buds)")
        dac.gone = true; dac.lost = true
        waitFor("a stop") { !app.store.value.playback.playing }
        waitFor("a word of it") { app.said == app.getString(R.string.pc_output_gone, "USB DAC") }
        assertEquals(dac, opened.last())
        EventQueue.invokeAndWait { app.play.toggle() }
        waitFor("Windows' own") { opened.last().run { usual && sounded.size > 2000 } }
        places.now("스피커 (Realtek Audio)", "헤드폰 (Buds)", "USB DAC")
        waitFor("the DAC again") { opened.last().run { name == "USB DAC" && sounded.size > 2000 } }
        assertNull(app.outputs.all.firstOrNull { it.usual && it.name != "스피커 (Realtek Audio)" })
    }
}
