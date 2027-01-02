package com.oneuibook.siren.next.settings

import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioFormat
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.output.ExactTest
import com.oneuibook.siren.next.output.FakeWired
import com.oneuibook.siren.next.output.HardwareOut
import com.oneuibook.siren.next.output.SignalFacts
import com.oneuibook.siren.next.output.SignalFacts.Offer
import com.oneuibook.siren.next.output.SignalFacts.Out
import com.oneuibook.siren.next.output.SignalFacts.Wired
import com.oneuibook.siren.next.output.SignalProbe
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.state.OutputDevice.Kind
import com.oneuibook.siren.next.state.Quality
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Settings > 소리 > 신호 경로 확인 (docs/WIRED_LOSSLESS_PLAN.md W1) drawn by the app's own page with made-up facts: it
 * opens from 소리, says each step and the wired gear, and its button copies the lines to send.
 * Pictures: build/outputs/ui-screens/signal_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-420dpi")
class SignalPathPageTest {
    private val out = File("build/outputs/ui-screens").apply { mkdirs() }

    private val takes = Wired(7, "USB-C DAC", usb = true, rates = listOf(44_100, 48_000, 96_000, 192_000, 384_000),
        encodings = listOf(AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_32BIT), channels = listOf(2), offers = emptyList())
    private val converted = SignalFacts(SignalFacts.Song.FILE, quality = Quality("FLAC", 0, 16, 44.1f), engine = SignalFacts.Engine.CORE, trackHz = 44_100,
        volume = SignalFacts.Volume(9, 15, -14.2f), mixerHz = 48_000, opened = SignalFacts.Opened(48_000, AudioFormat.ENCODING_PCM_24BIT_PACKED, 2), out = Out(Kind.USB, "USB-C DAC", id = 7), wired = listOf(takes), sdk = 36, android = "16")
    private val exact = converted.copy(opened = SignalFacts.Opened(44_100, AudioFormat.ENCODING_PCM_32BIT, 2), volume = SignalFacts.Volume(15, 15, 0f), wired = listOf(takes.copy(offers = listOf(
        Offer(44_100, AudioFormat.ENCODING_PCM_16BIT, 2, true), Offer(48_000, AudioFormat.ENCODING_PCM_16BIT, 2, true), Offer(96_000, AudioFormat.ENCODING_PCM_24BIT_PACKED, 2, true),
        Offer(48_000, AudioFormat.ENCODING_PCM_16BIT, 2, false)))))
    private val spotify = SignalFacts(SignalFacts.Song.SPOTIFY, engine = SignalFacts.Engine.WEB, volume = SignalFacts.Volume(9, 15, -14.2f), mixerHz = 48_000, sdk = 36, android = "16")

    private val want = WiredLossless.Want(7, Offer(44_100, AudioFormat.ENCODING_PCM_32BIT, 2, false))
    private val offered = takes.copy(offers = FakeWired.RHODIUM)
    private val lossless = converted.copy(opened = SignalFacts.Opened(44_100, AudioFormat.ENCODING_PCM_32BIT, 2, 7), untouched = true, volume = SignalFacts.Volume(7, 15, -27f), wired = listOf(offered),
        lossless = WiredLossless.State(on = true, usb = true, acting = true, want = want, opened = SignalFacts.Opened(44_100, AudioFormat.ENCODING_PCM_32BIT, 2, 7), there = true, plain = true))
    private val failed = SignalFacts.Opened(384_000, AudioFormat.ENCODING_PCM_32BIT, 2, 7).let { o ->
        lossless.copy(opened = o, lossless = WiredLossless.State(on = true, usb = true, why = WiredLossless.Why.FAILED, want = want, failed = WiredLossless.Failed(want, o))) }

    private val model = Fixtures("signal_page").model
    private val actions = object : com.oneuibook.siren.next.browse.BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    // (12-26: Compose's dispatcher left stuck by an earlier test: the probe answered and nothing moved, now and then on GitHub)
    @Before fun first() { com.oneuibook.siren.next.ui.Frames.firstPicture(); com.oneuibook.siren.next.ui.Frames.fresh() }
    @After fun end() { SignalProbe.test = null; FakeWired.end() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes(act: ComponentActivity) = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    private fun texts(act: ComponentActivity) = nodes(act).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    /** The page as the app draws it; [name]: also a picture. */
    private fun <T> page(page: String, facts: SignalFacts?, name: String? = null, dark: Boolean = true, then: (ComponentActivity, List<String>) -> T): T {
        SignalProbe.test = facts
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val look = Look(dark = dark)
        act.setContent {
            CompositionLocalProvider(LocalLook provides look) {
                Box(Modifier.fillMaxSize().background(look.bg)) { SettingsPage(model, actions, page, PaddingValues(top = 30.dp, bottom = 16.dp), root = false) }
            }
        }
        repeat(20) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        if (name != null) {
            val v = act.window.decorView
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            File(out, "signal_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return try { then(act, texts(act)) } finally { act.finish(); ShadowLooper.idleMainLooper() }
    }

    /** Presses the row that holds [text]. */
    private fun press(act: ComponentActivity, text: String) {
        var n: SemanticsNode? = nodes(act).first { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }
        while (n != null && n.config.getOrNull(SemanticsActions.OnClick) == null) n = n.parent
        n!!.config[SemanticsActions.OnClick].action!!.invoke()
        ShadowLooper.idleMainLooper()
    }

    @Test fun theSoundPageHasTheRowThatOpensIt() = page("sound", null, "sound") { act, t ->
        assertTrue("$t", act.getString(R.string.sig_check) in t)
        press(act, act.getString(R.string.sig_check))
        assertEquals(Route.Settings("signal_path"), model.stack().last())
    }

    @Config(qualifiers = "ko-w411dp-h1500dp-420dpi")
    @Test fun aConvertedSongAndAPhoneThatOffersNothing() = page("signal_path", converted, "converted") { act, t ->
        for (s in listOf(R.string.sig_converted, R.string.sig_steps, R.string.sig_siren_none, R.string.sig_inside_maker, R.string.sig_wired_nothing, R.string.sig_copy, R.string.sig_note))
            assertTrue("${act.getString(s)} in $t", act.getString(s) in t)
        assertTrue("$t", "44.1kHz에서 48kHz로" in t)
        press(act, act.getString(R.string.sig_copy))
        val clip = act.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertTrue(clip, clip.startsWith("Siren ") && "Android opened: 48000 Hz 24, 2 ch\nphone's general output: 48000 Hz" in clip && "BIT_PERFECT offered by the phone: no" in clip)
    }

    @Config(qualifiers = "ko-w411dp-h1500dp-420dpi")
    @Test fun aPhoneThatOffersBitPerfect() = page("signal_path", exact, "exact") { act, t ->
        assertTrue("$t", act.getString(R.string.sig_wired_exact) in t && act.getString(R.string.sig_same) in t)
    }

    @Test fun aSpotifySongWithNothingPluggedIn() = page("signal_path", spotify, "spotify") { act, t ->
        assertTrue("$t", act.getString(R.string.sig_spotify) in t && act.getString(R.string.sig_wired_empty) in t)
    }

    @Test fun lightLooksTheSame() = page("signal_path", converted, "light", dark = false) { act, t -> assertTrue(act.getString(R.string.sig_converted) in t) }

    @Config(qualifiers = "en-w411dp-h1500dp-420dpi")
    @Test fun inEnglish() = page("signal_path", exact, "en") { _, t -> assertTrue("$t", "This phone, from Android to USB" in t) }

    @Config(qualifiers = "ja-w411dp-h1500dp-420dpi")
    @Test fun inJapanese() = page("signal_path", converted, "ja") { _, t -> assertTrue("$t", "このスマートフォンの内部からUSBまで" in t) }

    @Config(qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun onTheUnfoldedPhone() = page("signal_path", converted, "fold") { act, t -> assertTrue(act.getString(R.string.sig_wired_nothing) in t) }

    /** With the real probe: the page fills in by itself and nothing is needed to be playing. */
    @Test fun itReadsByItself() = page("signal_path", null) { act, _ ->
        // (the probe reads on another thread, which a busy machine lets wait: looked at once it has answered)
        var tries = 0
        while (act.getString(R.string.sig_none) !in texts(act) && tries++ < 500) { Thread.sleep(20); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        val t = texts(act)
        // (12-25: on GitHub's machines it sometimes never answers, here always: what every thread does then)
        if (act.getString(R.string.sig_none) !in t) Thread.getAllStackTraces().forEach { (th, at) -> println("SIGDUMP ${th.name} ${th.state} <- ${at.take(16).joinToString(" < ")}") }
        assertTrue("$t", act.getString(R.string.sig_none) in t && act.getString(R.string.sig_wired_empty) in t)
        assertFalse("no steps without a song", act.getString(R.string.sig_steps) in t)
    }

    // ---------------------------------------------------------------- the bit-perfect test (docs/WIRED_LOSSLESS_PLAN.md 14)

    private val quiet = SignalFacts(volume = SignalFacts.Volume(9, 15, -14.2f), mixerHz = 48_000, out = Out(Kind.USB, "USB-C DAC", id = 7), wired = listOf(offered), sdk = 36, android = "16")
    private val first = Offer(44_100, AudioFormat.ENCODING_PCM_32BIT, 2, true)
    private val tested = ExactTest.Result(7, "USB-C DAC", ExactTest.formats(offered).map { ExactTest.Seen(it, true, true, SignalFacts.Opened(it.hz, it.encoding, 2)) },
        tone = ExactTest.Tone(first, 2000, listOf(11, 10, 9), 15), heard = ExactTest.Heard.SAME)
    private fun button(act: ComponentActivity, text: String): SemanticsNode? {
        var n: SemanticsNode? = nodes(act).first { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }
        while (n != null && n.config.getOrNull(SemanticsActions.OnClick) == null) n = n.parent
        return n
    }

    @Config(qualifiers = "ko-w411dp-h1500dp-420dpi")
    @Test fun theTestSaysFirstToTakeTheHeadphonesOff() = page("signal_path", quiet, "exact_test") { act, t ->
        val (ears, play) = listOf(R.string.sig_xt_ears, R.string.sig_xt_play).map(act::getString)
        assertTrue("$t", ears in t && t.indexOf(ears) < t.indexOf(play) && act.getString(R.string.sig_xt_ask) !in t)
        assertTrue(button(act, play) != null)
    }

    @Config(qualifiers = "ko-w411dp-h1700dp-420dpi")
    @Test fun whatCameOfTheTest() = page("signal_path", quiet.copy(exact = listOf(tested)), "exact_likely") { act, t ->
        for (s in listOf(R.string.sig_xt_likely, R.string.sig_xt_ask, R.string.sig_xt_same, R.string.sig_xt_nothing)) assertTrue("${act.getString(s)} in $t", act.getString(s) in t)
        press(act, act.getString(R.string.sig_copy))
        val clip = act.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertTrue(clip, "bit-perfect test: USB-C DAC" in clip && "volume keys changed the tone: no" in clip)
    }

    @Config(qualifiers = "ko-w411dp-h1700dp-420dpi")
    @Test fun theTestRefusedByAndroid() = page("signal_path", quiet.copy(exact = listOf(tested.copy(seen = tested.seen.map { ExactTest.Seen(it.want, false) }, tone = null, heard = null))), "exact_refused", dark = false) { act, t ->
        assertTrue("$t", act.getString(R.string.sig_xt_refused) in t && act.getString(R.string.sig_xt_ask) !in t)
    }

    @Config(qualifiers = "en-w411dp-h1700dp-420dpi")
    @Test fun theTestInEnglish() = page("signal_path", quiet.copy(exact = listOf(tested.copy(heard = null))), "exact_en") { act, t -> assertTrue("$t", act.getString(R.string.sig_xt_answer_note) in t) }

    @Config(qualifiers = "ja-w411dp-h1700dp-420dpi")
    @Test fun theTestInJapanese() = page("signal_path", quiet.copy(exact = listOf(tested.copy(heard = ExactTest.Heard.CHANGED, back = false))), "exact_ja") { act, t ->
        assertTrue("$t", act.getString(R.string.sig_xt_volume) in t && act.getString(R.string.sig_xt_back_not) in t)
    }

    /** Sound that goes elsewhere, a song playing here, or nothing to ask of: no button to press, and said why. */
    @Config(qualifiers = "ko-w411dp-h1500dp-420dpi")
    @Test fun whereTheTestCannotRun() {
        page("signal_path", quiet.copy(out = Out())) { act, t ->
            assertTrue("$t", act.getString(R.string.sig_xt_elsewhere) in t)
            assertEquals(null, button(act, act.getString(R.string.sig_xt_play)))
        }
        val app = org.robolectric.RuntimeEnvironment.getApplication() as com.oneuibook.siren.next.SirenApp
        val was = app.store.value
        app.store.update { it.copy(playback = it.playback.copy(playing = true)) }
        try {
            page("signal_path", quiet) { act, t ->
                assertTrue("$t", act.getString(R.string.sig_xt_busy) in t)
                assertEquals(null, button(act, act.getString(R.string.sig_xt_play)))
            }
        } finally { app.store.update { was } }
        for (f in listOf(quiet.copy(wired = emptyList()), quiet.copy(wired = listOf(takes.copy(offers = null))), quiet.copy(sdk = 33)))
            page("signal_path", f) { act, t -> assertFalse("$t", act.getString(R.string.sig_xt) in t) }
    }

    // ---------------------------------------------------------------- 유선 무손실 (docs/WIRED_LOSSLESS_PLAN.md 13.3)

    @Config(qualifiers = "ko-w411dp-h1500dp-420dpi")
    @Test fun wiredLosslessActs() = page("signal_path", lossless, "lossless") { act, t ->
        for (s in listOf(R.string.wired_lossless, R.string.sig_wl_through, R.string.sig_wired_rates)) assertTrue("${act.getString(s)} in $t", act.getString(s) in t)
        assertTrue("$t", "44.1kHz · 32bit로 열림" in t && act.getString(R.string.sig_failed) !in t)
    }

    @Config(qualifiers = "ko-w411dp-h1500dp-420dpi")
    @Test fun wiredLosslessFailed() = page("signal_path", failed, "lossless_failed") { act, t ->
        assertTrue("$t", act.getString(R.string.sig_wl_failed) in t && act.getString(R.string.sig_failed) in t && "요청 44.1kHz · 32bit, 열린 것 384kHz · 32bit" in t)
    }

    /** docs/SOLOIST_PHONE_SIREN_PLAN.md 4.5 */
    @Config(qualifiers = "ko-w411dp-h1500dp-420dpi")
    @Test fun spotifysLosslessSound() = page("signal_path", lossless.copy(song = SignalFacts.Song.SPOTIFY, quality = Quality("FLAC", 0, 24, 44.1f),
        came = SignalFacts.Opened(44_100, AudioFormat.ENCODING_PCM_FLOAT, 2)), "lossless_spotify") { act, t ->
        assertTrue("$t", act.getString(R.string.wired_lossless) in t && "FLAC · 44.1kHz / 24bit" in t && act.getString(R.string.sig_wl_through) in t)
        assertTrue("$t", t.none { "Soloist" in it })
    }

    @Config(qualifiers = "en-w411dp-h1500dp-420dpi")
    @Test fun wiredLosslessInEnglish() = page("signal_path", lossless, "lossless_en") { _, t -> assertTrue("$t", "Wired lossless" in t && "Opened at 44.1kHz · 32bit" in t) }

    @Config(qualifiers = "ja-w411dp-h1500dp-420dpi")
    @Test fun wiredLosslessFailedInJapanese() = page("signal_path", failed, "lossless_failed_ja") { _, t -> assertTrue("$t", "要求 44.1kHz · 32bit、実際 384kHz · 32bit" in t) }

    /** The switch: off at first; on with a USB device there, what it turns off says so and keeps its settings. */
    @Config(qualifiers = "ko-w411dp-h1100dp-420dpi")
    @Test fun theSwitchOnTheSoundPage() {
        val off = "유선 무손실 중에는 꺼짐"
        val fake = FakeWired(usb = 7)
        FakeWired.start(fake, on = false)
        page("sound", null, "sound_wired_off") { act, t ->
            assertTrue("$t", act.getString(R.string.wired_lossless) in t && act.getString(R.string.wired_lossless_note) in t)
            assertFalse(off in t)
        }
        WiredLossless.set(true)
        HardwareOut.io.submit {}.get()
        page("sound", null, "sound_wired") { act, t ->
            assertTrue("$t", off in t)
            press(act, act.getString(R.string.bpa_dsp_section))
            assertEquals("its page still opens: other songs use it", Route.Settings("sound_dsp"), model.stack().last())
        }
        WiredLossless.spotify(true)
        page("sound", null, "sound_wired_spotify") { act, t -> assertTrue("$t", act.getString(R.string.wired_lossless_note_spotify) in t && act.getString(R.string.wired_lossless_note) !in t) }
        WiredLossless.spotify(false)
        page("sound_dsp", null, "sound_wired_dsp") { _, t -> assertEquals("ReplayGain and balance", 2, t.count { it == off }) }
        page("playback", null, "sound_wired_playback") { _, t -> assertEquals("crossfade, fade and ReplayGain", 3, t.count { it == off }) }
        // the switch on and nothing plugged in: all is as ever
        fake.usb = null
        fake.moved()
        HardwareOut.io.submit {}.get()
        page("sound", null) { _, t -> assertFalse(off in t) }
    }

    @Config(sdk = [33], qualifiers = "ko-w411dp-h1100dp-420dpi")
    @Test fun beforeAndroid14TheSwitchIsNotThere() = page("sound", null, "sound_wired_old") { act, t ->
        assertTrue("$t", act.getString(R.string.wired_lossless_old) in t)
        val row = nodes(act).first { it.config.getOrNull(SemanticsProperties.TestTag) == "wired_lossless" }
        assertTrue("nothing to press", all(row).none { it.config.getOrNull(SemanticsProperties.ToggleableState) != null || it.config.getOrNull(SemanticsActions.OnClick) != null })
    }
}
