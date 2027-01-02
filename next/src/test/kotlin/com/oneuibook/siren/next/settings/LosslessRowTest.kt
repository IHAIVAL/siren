package com.oneuibook.siren.next.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.spotify.soloist.LosslessHint
import com.oneuibook.siren.next.spotify.soloist.LosslessPlayer
import com.oneuibook.siren.next.spotify.soloist.PhoneRig
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import com.oneuibook.siren.next.spotify.soloist.SpotifyLossless
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * "Spotify 무손실" in 설정 > 소리 (docs/SOLOIST_PHONE_SIREN_PLAN.md 8.5) on the app's own page, with a made-up phone for the program:
 * when it is not to be had, what it says while it is, and what it says by itself. Pictures: build/outputs/ui-screens/lossless_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-420dpi")
class LosslessRowTest : PhoneRig() {
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val prefs = app.getSharedPreferences("lossless_row", Context.MODE_PRIVATE)
    private val fixtures = Fixtures("lossless_row_page")
    private var model = fixtures.model
    private val used = mutableListOf<Boolean>()
    private val here = object : LosslessPlayer {
        override val soloist get() = this@LosslessRowTest.soloist
        override fun use(on: Boolean) { used += on; soloist.turn(on) }
        override fun even(on: Boolean) { WiredLossless.evened(on); soloist.even(on) }
        override fun erase() = soloist.erase()
    }
    private val actions = object : com.oneuibook.siren.next.browse.BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    @Before fun first() {
        com.oneuibook.siren.next.ui.Frames.firstPicture(); com.oneuibook.siren.next.ui.Frames.fresh()
        app.lossless = SpotifyLossless(prefs, offered = true, sdk = 36)
        app.lossless.player = here
        phone.built = "${LocalDate.now()}"
    }
    @After fun end() { WiredLossless.evened(false); soloist.close(); app.lossless = SpotifyLossless(prefs) }

    private fun load(on: Boolean) { var there = false; soloist.load(on) { there = true }; window.wait("the look at what is here") { there } }
    private fun playing(tier: String = "lossless", song: String = "a") { step(Step.READY); player.plays(song, tier = tier); window.wait("its quality") { soloist.quality?.lossless == (tier == "lossless") } }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes(act: ComponentActivity) = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    private fun texts(act: ComponentActivity) = nodes(act).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    private fun page(name: String? = null, page: String = "sound", dark: Boolean = false, then: (ComponentActivity, List<String>) -> Unit) {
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
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "lossless_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        try { then(act, texts(act)) } finally { act.finish(); ShadowLooper.idleMainLooper() }
    }

    /** Presses the row that holds [text]; null: nothing there can be pressed. */
    private fun press(act: ComponentActivity, text: String): Unit? {
        var n: SemanticsNode? = nodes(act).first { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }
        while (n != null && n.config.getOrNull(SemanticsActions.OnClick) == null) n = n.parent
        n?.config?.get(SemanticsActions.OnClick)?.action?.invoke()
        ShadowLooper.idleMainLooper()
        return n?.let { }
    }
    private fun switches(act: ComponentActivity) = nodes(act).filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_LOSSLESS }
        .flatMap { all(it) }.count { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }

    // ---- when it is not to be had

    @Test fun anOldAndroidSaysSo() {
        app.lossless = SpotifyLossless(prefs, offered = true, sdk = 33).also { it.player = here }
        page("no_android") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_needs_14) in t)
            assertEquals("no switch", 0, switches(act))
            assertNull("nothing to press", press(act, act.getString(R.string.sol_title)))
        }
    }

    @Test fun aBuildWithoutThePlayerSaysSo() {
        app.lossless.player = null
        page("no_build") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_not_in_build) in t)
            assertEquals("no switch", 0, switches(act))
        }
    }

    @Test fun signedOutItLeadsToTheAccount() {
        model = BrowseModel(fixtures.spotify, fixtures.prefs, { false }, fixtures.now)
        signed = false
        load(false)
        page("no_account") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_need_siren) in t)
            assertEquals("no switch", 0, switches(act))
            press(act, act.getString(R.string.sol_title))
            assertEquals(Route.Settings("account"), model.stack().last())
        }
    }

    @Test fun anOfficialBuildHasNoRow() {
        app.lossless = SpotifyLossless(prefs, offered = false, sdk = 36).also { it.player = here }
        page { act, t -> assertFalse("$t", act.getString(R.string.sol_title) in t) }
        page(page = PAGE_LOSSLESS) { act, t -> assertFalse("$t", act.getString(R.string.sol_erase) in t) }
    }

    // ---- while it is

    @Test fun offItIsOneRow() {
        load(false)
        page("off") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_off) in t)
            assertEquals(1, switches(act))
            for (r in listOf(R.string.sol_more, R.string.sol_go_on, R.string.sol_fetch, R.string.sol_how_open)) assertFalse("$t", act.getString(r) in t)
        }
        assertEquals("nothing is fetched or started", listOf("begin"), phone.did)
    }

    @Test fun leftHalfwayItLeadsBackToTheSetup() {
        load(true)
        page("left") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_left) in t)
            press(act, act.getString(R.string.sol_go_on))
            assertTrue(app.lossless.setup)
        }
    }

    /** What it says every day names neither the program nor the web player, and is the row and 자세히. */
    @Test fun onAndPlaying() {
        set(); load(true); step(Step.READY)
        page("on") { act, t -> assertTrue("$t", act.getString(R.string.sol_on) in t); plain(t) }
        playing()
        page("playing") { act, t -> assertTrue("$t", act.getString(R.string.sol_now, "24bit/44.1kHz") in t); plain(t); assertFalse(act.getString(R.string.sol_how_open) in t) }
        page("playing_dark", dark = true) { act, _ -> press(act, act.getString(R.string.sol_more)); assertEquals(Route.Settings(PAGE_LOSSLESS), model.stack().last()) }
        page("more", page = PAGE_LOSSLESS) { act, t ->
            for (r in listOf(R.string.sol_program, R.string.sol_fetch_new, R.string.sol_pair_other, R.string.sol_erase, R.string.sol_notices, R.string.sol_net_note)) assertTrue("${act.getString(r)} in $t", act.getString(r) in t)
            press(act, act.getString(R.string.sol_erase))
            assertTrue("asked first", soloist.hasFile && soloist.on)
            model.menu.answer(true)
            step(Step.OFF)
            assertFalse(soloist.on || soloist.hasFile || soloist.hasKey)
        }
    }
    private fun plain(t: List<String>) = assertTrue("$t", t.none { "Soloist" in it || "웹 플레이어" in it })

    /** It gave up: why, in one line that names no program, and one row that tries again. */
    @Test fun itGaveUp() {
        set(); phone.ends = 7; load(true); step(Step.FAILED)
        page("failed") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_ended, "7") in t); plain(t)
            phone.ends = null
            press(act, act.getString(R.string.retry))
            step(Step.READY)
        }
    }

    @Test fun itsDaysAreOver_nothingIsFetchedUntilTheRowIsPressed() {
        set(); phone.ends = com.oneuibook.siren.next.spotify.soloist.SoloistText.OLD; load(true); step(Step.FAILED)
        assertEquals(SoloistTrouble.Kind.OLD, soloist.trouble?.kind)
        page("old") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_old_line) in t); plain(t)
            assertEquals("one way to a new one", 1, t.count { it == act.getString(R.string.sol_fetch_new) })
            assertFalse("${phone.did}", "fetch" in phone.did)
            phone.ends = null
            press(act, act.getString(R.string.sol_fetch_new))
            window.wait("the file") { "swap" in phone.did.drop(1) }
            assertEquals(1, phone.did.count { it == "fetch" })
        }
    }

    // ---- what it says by itself

    @Test fun theWayToLosslessAfterTwoSongsInLess() {
        val h = LosslessHint(prefs)
        h.heard("a", null); h.heard("a", false); h.heard("a", false)
        assertFalse("one song says nothing", h.due)
        h.heard("b", false)
        assertTrue(h.due)
        h.heard("c", true)
        assertFalse(h.due)
        val later = LosslessHint(prefs)
        later.heard("d", false); later.heard("e", false)
        assertFalse("it came once: never again, over the app's ends too", later.due)
    }

    @Test fun theHintIsUnderTheRow() {
        set(); load(true); playing("very_high")
        app.lossless.hint.heard("a", false); app.lossless.hint.heard("b", false)
        page("hint") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_not_lossless) in t); plain(t)
            press(act, act.getString(R.string.sol_how_open))
            assertTrue(app.lossless.setup)
        }
    }

    @Test fun aFewDaysAreLeft() {
        phone.built = "${LocalDate.now().minusDays(80)}"
        set(); load(true); step(Step.READY)
        window.wait("its version") { soloist.version != null }
        val said = app.lossless.tellAge()!!
        assertEquals(R.string.sol_say_soon, said.id)
        assertEquals(listOf<Any>(10), said.with)
        assertNull("once a day", app.lossless.tellAge())
        page("soon") { act, t ->
            assertTrue("$t", act.getString(R.string.sol_soon, 10) in t); plain(t)
            assertFalse("nothing is fetched by itself", "fetch" in phone.did)
            press(act, act.getString(R.string.sol_fetch_new))
            window.wait("the file") { "take" in phone.did }
        }
    }

    private fun evens(act: ComponentActivity) = nodes(act).filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_EVEN }
        .flatMap { all(it) }.mapNotNull { it.config.getOrNull(SemanticsProperties.ToggleableState) }

    @Test fun theLoudnessHasASwitchOfItsOwnThatIsOffAtFirst() {
        page { act, _ -> assertEquals("nothing is set up", 0, evens(act).size) }
        set(); load(true); playing()
        page("even") { act, t ->
            assertTrue("$t", "Spotify 무손실 음량 평준화" in t)
            assertEquals(listOf(ToggleableState.Off), evens(act))
            touch(act, nodes(act).filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_EVEN }.flatMap { all(it) }.first { it.config.getOrNull(SemanticsProperties.ToggleableState) != null })
            assertEquals(listOf(ToggleableState.On), evens(act))
        }
        window.wait("the player begun anew") { phone.evened == listOf(false, true) && soloist.ready }
        soloist.turn(false); window.pass(50)
        page { act, _ -> assertEquals("with lossless off there is nothing to even out", 0, evens(act).size) }
    }

    /** YouTube Music's own stands beside it, whatever becomes of Spotify's (FULL_SPEC_PLAN A5). */
    @Test fun youTubeMusicsLoudnessHasASwitchTooOffAtFirst() {
        page("ytm_even") { act, t ->
            assertTrue("$t", "YouTube Music 음량 평준화" in t)
            fun row() = nodes(act).filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_YTM_EVEN }.flatMap { all(it) }.first { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }
            assertEquals(ToggleableState.Off, row().config[SemanticsProperties.ToggleableState])
            touch(act, row())
            assertEquals(ToggleableState.On, row().config[SemanticsProperties.ToggleableState])
            assertTrue(model.prefs.getBoolean(com.oneuibook.siren.next.local.LocalSound.PREF_YTM_EVEN, false))
            touch(act, row())
            assertFalse(com.oneuibook.siren.next.local.LocalSound.ytmEven(model.prefs))
        }
    }
    private fun touch(act: ComponentActivity, n: SemanticsNode) {
        val at = n.boundsInRoot.center
        for (what in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
            act.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(1_000, if (what == android.view.MotionEvent.ACTION_DOWN) 1_000 else 1_050, what, at.x, at.y, 0))
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
        }
        repeat(6) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }
    }

    @Test fun itsLastDaysAreToldOnceADay() {
        val today = LocalDate.now()
        val l = app.lossless
        set(); load(false); window.pass(50)
        assertNull("off, nothing is told", l.tellAge())
        soloist.turn(true); step(Step.READY)
        window.wait("its version") { soloist.version != null }
        assertNull("a new one says nothing", l.tellAge(today))
        soloist.turn(false); phone.ends = com.oneuibook.siren.next.spotify.soloist.SoloistText.OLD; soloist.turn(true); step(Step.FAILED)
        assertEquals(R.string.sol_say_old, l.tellAge(today.plusDays(1))?.id)
        assertNull("once a day", l.tellAge(today.plusDays(1)))
        assertEquals("and the next day again", R.string.sol_say_old, l.tellAge(today.plusDays(2))?.id)
        assertFalse("nothing is fetched by itself", "fetch" in phone.did)
        for (k in listOf(SpotifyLossless.TOLD, SpotifyLossless.CAME, com.oneuibook.siren.next.spotify.soloist.PhoneLossless.PREF, com.oneuibook.siren.next.spotify.soloist.PhoneLossless.PREF_ID, com.oneuibook.siren.next.spotify.soloist.PhoneLossless.PREF_EVEN)) assertFalse("$k is this phone's own", SettingsBackup.allowed(k, "x"))
    }
}
