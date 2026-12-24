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
import com.oneuibook.siren.next.output.SignalFacts
import com.oneuibook.siren.next.output.SignalFacts.Offer
import com.oneuibook.siren.next.output.SignalFacts.Out
import com.oneuibook.siren.next.output.SignalFacts.Wired
import com.oneuibook.siren.next.output.SignalProbe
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

    private val model = Fixtures("signal_page").model
    private val actions = object : com.oneuibook.siren.next.browse.BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    @Before fun first() = com.oneuibook.siren.next.ui.Frames.firstPicture()
    @After fun end() { SignalProbe.test = null }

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
    @Test fun itReadsByItself() = page("signal_path", null) { act, t ->
        assertTrue("$t", act.getString(R.string.sig_none) in t && act.getString(R.string.sig_wired_empty) in t)
        assertFalse("no steps without a song", act.getString(R.string.sig_steps) in t)
    }
}
