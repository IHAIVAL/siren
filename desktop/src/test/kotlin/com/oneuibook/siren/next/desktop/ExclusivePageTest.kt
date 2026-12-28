package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.app.wordsOf
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.ffi.ExclusiveException
import com.oneuibook.siren.next.desktop.screens.settings.SignalSets
import com.oneuibook.siren.next.desktop.screens.settings.SignalStep
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SIGNAL
import com.oneuibook.siren.next.desktop.screens.settings.signalSteps
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.util.concurrent.CopyOnWriteArrayList

/** 독점 출력 in the settings, and what the window says of the sound's way (docs/PC_FEATURES_PLAN.md A1). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class ExclusivePageTest : PcWindowRig() {
    private var dac = FakeDac(44_100, 48_000, 96_000)
    private val mixed = CopyOnWriteArrayList<FakeOutput>()
    override fun output() = SongOut(dac) { rate, ahead, place -> FakeOutput(place ?: "스피커", rate, ahead).also { mixed += it } }

    private fun card() = parts(TAG_SIGNAL).map { it.first }
    private fun quality() = Quality.of(app.store.value)?.steps().orEmpty()

    @Test fun `the switch is off at first, and what it does shows on the card and in the quality line`() {
        songs()
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("sound")) }
        shot("excl_idle", 0.8f)
        assertEquals(listOf("오디오 신호 경로", "소스", "재생 중인 곡 없음"), card().take(3))
        assertFalse(app.exclusive.on)
        EventQueue.invokeAndWait { app.play.playLocal(app.library.songs.take(5), 0) }
        shotUntil("excl_shared") { app.exclusive.way.plain == true && app.store.value.fileQuality != null }
        // (what came true after the last picture was drawn is on the next)
        shot("excl_shared", 0.4f)
        assertTrue("${card()}", "Windows 믹서" in card() && "그대로 통과" in card() && "스피커" in card())
        assertFalse("${quality()}", quality().any { "독점" in it || "비트 그대로" in it })
        find(TAG_SWITCH, app.getString(R.string.pc_excl)).center.let { click(it.x, it.y) }
        shotUntil("excl_alone") { app.exclusive.way.exact(app.store.value.fileQuality) }
        assertTrue(app.exclusive.on && mixed.all { it.closed })
        val khz = Quality.khzText(dac.outputs.last().rate / 1000f)
        shot("excl_alone", 0.6f)
        assertTrue("${card()}", "독점 출력 · 24bit/$khz" in card() && "dac" in card())
        assertTrue("${quality()}", quality() == listOf("PCM 16bit/${khz} 1411kbps · 비트 그대로", "PCM · 비트 그대로", "PCM"))
        // (its line at the foot of the window says so too)
        assertTrue(findAll(words = quality()[1]).isNotEmpty())
        // (quieter than whole: no longer the song's own numbers)
        EventQueue.invokeAndWait { app.loud.set(0.5f, true) }
        shotUntil("excl_quiet") { app.exclusive.way.plain == false }
        shot("excl_quiet", 0.4f)
        assertTrue("${card()}", "Siren 음량 50%" in card() && app.getString(R.string.pc_sig_full) in card())
        assertEquals("PCM · 독점 출력", quality()[1])
        find(TAG_SWITCH, app.getString(R.string.pc_excl)).center.let { click(it.x, it.y) }
        shotUntil("excl_off") { mixed.last().run { !closed && sounded.isNotEmpty() } }
        assertFalse(app.exclusive.on || app.exclusive.way.alone)
    }

    @Test fun `a device that can't be had is said once, on the card with the reason, and the switch is kept`() {
        songs()
        dac.asked = ExclusiveException.NotAllowed("made up")
        EventQueue.invokeAndWait { app.exclusive.turn(true); app.browse.open(Route.Settings("sound")); app.play.playLocal(app.library.songs.take(5), 0) }
        shotUntil("excl_refused") { mixed.isNotEmpty() && app.said != null }
        shot("excl_refused", 0.4f)
        val said = app.getString(R.string.pc_excl_shared, app.getString(R.string.pc_excl_not_allowed))
        assertEquals(said, app.said)
        assertTrue("${card()}", said in card() && "Windows 믹서" in card())
        assertFalse(quality().any { "독점" in it })
        EventQueue.invokeAndWait { app.close(); app = made() }
        assertTrue("kept", app.exclusive.on && app.out.acting)
        assertTrue("exclusive on" in app.report())
    }

    @Test fun `the longest word leaves the buttons alone in the narrowest window`() {
        dac = FakeDac(88_200, 176_400)
        EventQueue.invokeAndWait { app.close(); app = made(); app.exclusive.turn(true); scene.close(); scene = window(720, 640) }
        songs()
        EventQueue.invokeAndWait { app.play.playLocal(app.library.songs.take(5), 0) }
        shotUntil("excl_narrow") { app.exclusive.way.alone && app.store.value.fileQuality != null }
        shot("excl_narrow", 0.4f)
        val tag = find(words = quality()[1])
        val shuffle = find(words = app.getString(R.string.shuffle)); val seek = find(words = app.getString(R.string.pc_seek))
        assertTrue(quality()[1], quality()[1].endsWith("kHz"))
        // (under the song's name, left of what is in the middle)
        assertTrue("$tag, $shuffle, $seek", tag.right < minOf(shuffle.left, seek.left))
    }

    private fun steps(id: String, way: SoundWay, q: Quality? = null, sets: SignalSets = SignalSets(), out: OutputDevice = OutputDevice.THIS_PHONE) =
        app.signalSteps(PlayerState(track = Track(TrackId(id), "", ""), fileQuality = q, output = out), way, sets)

    @Test fun `the card says only what is so`() {
        val cd = Quality("FLAC", 900, 16, 44.1f)
        val alone = SoundWay(true, "DAC", 44_100, 32, 0, true)
        fun List<SignalStep>.at(place: Int) = first { it.place == app.getString(place) }
        assertEquals(app.getString(R.string.pc_sig_spotify), steps("spotify:track:a", alone).at(R.string.pc_sig_out).value)
        assertEquals(listOf("FLAC 16bit/44.1kHz 900kbps", "그대로 통과", "독점 출력 · 32bit/44.1kHz", "DAC"), steps("local:1", alone, cd).map { it.value })
        // (made for a device that does not take it)
        val fitted = steps("local:1", alone.copy(rate = 88_200, plain = false), cd)
        assertEquals("독점 출력 88.2kHz", app.wordsOf(alone.copy(rate = 88_200, plain = false), cd))
        assertEquals("88.2kHz에 맞춤", fitted.at(R.string.bpa_step_engine).value)
        assertTrue(fitted.at(R.string.pc_sig_out).note.let { "44.1kHz" in it && "88.2kHz" in it })
        // (shared: Windows' own rate, and whether it changes the song's)
        val shared = SoundWay(false, "스피커", 44_100, 0, 48_000, true)
        assertEquals("Windows 믹서 · 48kHz", steps("local:1", shared, cd).at(R.string.pc_sig_out).value)
        assertTrue("48kHz" in steps("local:1", shared, cd).at(R.string.pc_sig_out).note)
        assertEquals(app.getString(R.string.pc_sig_mixed), steps("local:1", shared.copy(mixRate = 44_100), cd).at(R.string.pc_sig_out).note)
        // (what is set)
        assertEquals("Siren 음량 70% · 음량 평준화 -6.0dB · 밸런스 L 20% · 크로스페이드 4초", steps("local:1", shared.copy(plain = false), cd, SignalSets(0.7f, 0.5f, -20, 4)).at(R.string.bpa_step_engine).value)
        assertEquals("그대로 통과", steps("local:1", shared, cd, SignalSets(crossfadeS = 4)).at(R.string.bpa_step_engine).value)
        // (standing still: nothing is open, and nothing is claimed)
        assertEquals(listOf("FLAC 16bit/44.1kHz 900kbps", "바꾸는 설정 없음", app.getString(R.string.pc_sig_idle)), steps("local:1", SoundWay(true), cd).map { it.value })
        assertEquals("거실", steps("local:1", alone, cd, out = OutputDevice("x", "거실", OutputDevice.Kind.CONNECT)).single().value)
        assertEquals("손실 음원", steps("ytm:a", alone, Quality("Opus", 160, 0, 48f)).first().note)
    }
}
