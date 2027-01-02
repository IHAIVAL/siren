package com.oneuibook.siren.next.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_SETUP_KEY
import com.oneuibook.siren.next.browse.TAG_SETUP_STEP
import com.oneuibook.siren.next.settings.TAG_LOSSLESS
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.soloist.FakePhone
import com.oneuibook.siren.next.spotify.soloist.LosslessPlayer
import com.oneuibook.siren.next.spotify.soloist.SoloistTimes
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import com.oneuibook.siren.next.spotify.soloist.SpotifyLossless
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The first setup of Spotify 무손실 (docs/SOLOIST_PHONE_SIREN_PLAN.md 8.5) over the whole app: switched on in 설정 > 소리 it leads
 * through its four steps, one at a time, by itself. The program, its server and Spotify's app are made up ([FakePhone]).
 * Pictures: build/outputs/ui-screens/lossless_step*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LosslessSetupTest : BehaviourRig() {
    override val likedIo = java.util.concurrent.Executor { }
    @Before fun fresh() = Frames.fresh()
    @After fun end() { if (::soloist.isInitialized) soloist.close() }

    private val phone = FakePhone().apply { built = "${LocalDate.now()}" }
    private lateinit var soloist: SpotifySoloist
    private val key = "sol_Ab3dEf6hIj9kLmN0pQr5tUvW"

    /** The app with 설정 > 소리 open and a program that is not there yet. */
    private fun sound() {
        app = RuntimeEnvironment.getApplication() as SirenApp
        soloist = SpotifySoloist(phone, { listOf(Device("sol_1", phone.connectName, "Speaker")) }, { true }, { ms, f -> app.main.postDelayed(f, ms) },
            // (the test's clock runs ahead of the threads')
            SoloistTimes(start = 3_000_000, login = 60, looks = listOf(10, 10), looksLater = 30))
        app.lossless = SpotifyLossless(app.getSharedPreferences("lossless_setup", android.content.Context.MODE_PRIVATE), offered = true, sdk = 36)
        app.lossless.player = object : LosslessPlayer {
            override fun even(on: Boolean) {}
            override val soloist get() = this@LosslessSetupTest.soloist
            override fun use(on: Boolean) = soloist.turn(on)
            override fun erase() = soloist.erase()
        }
        boot(391f, 960f)
        soloist.load(false) {}
        app.browse.open(Route.Settings("sound"))
        settle(1500)
    }

    private fun written(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
    private fun said() = nodes().flatMap(::written)
    private fun has(id: Int, vararg with: Any) = act.getString(id, *with) in said()
    private fun until(what: String, ok: () -> Boolean) { var n = 0; while (!ok()) { assertTrue("still waiting for $what: ${said()}", n++ < 100); Thread.sleep(20); settle(100) } }
    private fun press(id: Int) { val (x, y) = textAt(act.getString(id)) ?: error("${act.getString(id)} is not in ${said()}"); tap(x, y) }
    private fun switch() = nodes().last { n -> n.config.getOrNull(SemanticsProperties.ToggleableState) != null &&
        generateSequence(n) { it.parent }.any { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_LOSSLESS } }.boundsInRoot.center.let { c -> act.resources.displayMetrics.density.let { d -> tap(c.x / d, c.y / d) } }
    /** The step to be done, from 1; 0: the sheet is not up. */
    private fun at() = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SETUP_STEP }.indexOfFirst { it.config.getOrNull(SemanticsProperties.Selected) == true } + 1
    private fun picture(name: String) = File(File("build/outputs/ui-screens").apply { mkdirs() }, "lossless_$name.png").outputStream().use { shot().compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun setClip(text: String) = act.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", text))

    private fun through(l: String) {
        sound()
        switch()
        until("the sheet") { at() == 1 }
        assertTrue(soloist.on)
        assertTrue(has(R.string.sol_s1_note))
        assertFalse("nothing is fetched before the button", "fetch" in phone.did)
        picture("step1_$l")
        val rest = CountDownLatch(1)
        phone.gives = { rest.await(30, TimeUnit.SECONDS); null }
        press(R.string.sol_fetch)
        until("half of it") { has(R.string.sol_fetching, "50%") }
        picture("step1_going_$l")
        rest.countDown()

        until("the key's step") { at() == 2 && soloist.job == null }
        settle(500)
        for (r in listOf(R.string.sol_s1_note, R.string.sol_s3_note)) assertFalse("one thing to do at a time", has(r, phone.connectName))
        picture("step2_$l")
        setClip("not a key")
        press(R.string.sol_key_paste)
        until("its no") { has(R.string.sol_key_bad) }
        setClip(" $key\n")
        settle(500)
        assertNull("the clipboard is read at a press only", phone.key)
        press(R.string.sol_key_paste)

        until("the connection's step") { at() == 3 && soloist.step == Step.PAIRING && soloist.job == null }
        assertEquals(key, phone.key!!.trim())
        assertTrue("wiped", phone.keyBytes!!.all { it == 0.toByte() })
        until("its words") { has(R.string.sol_s3_note, phone.connectName) }
        picture("step3_$l")
        phone.player!!.picked()

        until("the last step") { at() == 4 }
        settle(500)
        assertTrue(has(R.string.sol_s4_note, phone.connectName))
        picture("step4_$l")
        phone.player!!.plays("a")
        until("the good news") { has(R.string.sol_done, "24bit/44.1kHz") }
        picture("step4_done_$l")
        press(R.string.close)
        until("its end") { at() == 0 }
        assertFalse(app.lossless.setup)
        assertTrue(has(R.string.sol_now, "24bit/44.1kHz"))
        nowhere()
    }

    /** The key is on no node of the screen and in no line of the log. */
    private fun nowhere() {
        assertEquals(emptyList<String>(), nodes().flatMap { n -> n.config.filter { (_, v) -> key in "$v" }.map { it.key.name } })
        assertTrue(ShadowLog.getLogs().none { key in "${it.msg} ${it.throwable}" })
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi") @Test fun korean() = through("ko")
    @Config(sdk = [35], qualifiers = "en-w391dp-h960dp-night-400dpi") @Test fun english() = through("en")
    @Config(sdk = [35], qualifiers = "ja-w391dp-h960dp-night-400dpi") @Test fun japanese() = through("ja")

    /** Closed and opened again it is at the step it was at; a step done can be gone back to. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi")
    @Test fun closedAndOpenedAgain() {
        phone.hasProgram = true
        sound()
        switch()
        until("the key's step") { at() == 2 }
        act.onBackPressedDispatcher.onBackPressed()
        until("its end") { at() == 0 }
        assertTrue("the switch stays, and says what is left", soloist.on && has(R.string.sol_left))
        press(R.string.sol_go_on)
        until("the same step") { at() == 2 }
        press(R.string.sol_s1)
        until("the step before") { at() == 1 }
        assertTrue(has(R.string.sol_fetch_new))
        press(R.string.sol_s2)
        until("the way on") { at() == 2 }
    }

    /** Another account, from 자세히: the third step waits for it, and gives up when it is told to. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi")
    @Test fun anotherAccount() {
        phone.hasProgram = true; phone.hasKey = true; phone.hasAccount = true; phone.waits = true
        sound()
        switch()
        until("its start") { soloist.step == Step.READY && has(R.string.sol_on) }
        assertFalse("nothing is left to set up", app.lossless.setup)
        press(R.string.sol_more)
        until("the page") { has(R.string.sol_pair_other) }
        press(R.string.sol_pair_other)
        until("the wait") { at() == 3 && "wait" in phone.did && has(R.string.sol_waiting) }
        picture("step3_other")
        press(R.string.sol_stop_wait)
        until("all as before") { soloist.job == null && soloist.step == Step.READY }
    }

    /** What did not come says why, on its step, and is asked for again. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi")
    @Test fun aFileThatDidNotCome() {
        sound()
        switch()
        until("the sheet") { at() == 1 }
        phone.gives = { SoloistTrouble(SoloistTrouble.Kind.NO_ANSWER) }
        press(R.string.sol_fetch)
        until("why") { has(R.string.sol_fetch_net) }
        assertEquals(1, at())
        picture("step1_failed")
        phone.gives = { null }
        press(R.string.retry)
        until("the next step") { at() == 2 }
    }

    /** Typed by hand it is dots from the first letter to the last, for the screen, a screen reader, the keyboard and the autofill service. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi")
    @Test fun theTypedKeyIsNeverSeen() {
        phone.hasProgram = true
        sound()
        switch()
        until("the key's step") { at() == 2 }
        val view = root(act.window.decorView) as View
        assertTrue("the service may look at the app", view.isImportantForAutofill)
        press(R.string.sol_key_type)
        fun field() = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SETUP_KEY }
        until("the field") { nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SETUP_KEY } }
        assertFalse("but not while the key is typed", view.isImportantForAutofill)
        Frames.front(act.window.decorView); settle(200)
        field().config[SemanticsActions.RequestFocus].action!!.invoke(); settle(300)
        field().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(key)); settle(300)
        picture("step2_typed")
        nowhere()
        assertTrue("no eye", nodes().none { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(act.getString(R.string.field_show)) == true })
        val how = EditorInfo()
        view.onCreateInputConnection(how)
        assertEquals("a password's keyboard", InputType.TYPE_TEXT_VARIATION_PASSWORD, how.inputType and InputType.TYPE_MASK_VARIATION)
        press(R.string.sol_key_save)
        until("the next step") { at() == 3 }
        assertEquals(key, phone.key!!.trim())
        nowhere()
        assertTrue("as it was", view.isImportantForAutofill)
    }
}
