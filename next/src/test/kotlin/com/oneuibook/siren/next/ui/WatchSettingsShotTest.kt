package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.core.ffi.WatchApp
import com.oneuibook.siren.next.core.ffi.WatchListener
import com.oneuibook.siren.next.core.ffi.WatchPut
import com.oneuibook.siren.next.core.ffi.WatchStep
import com.oneuibook.siren.next.core.ffi.WatchTrouble
import com.oneuibook.siren.next.watch.Watch
import com.oneuibook.siren.next.watch.WatchSaid
import com.oneuibook.siren.next.watch.WatchSeen
import com.oneuibook.siren.next.watch.WatchTold
import com.oneuibook.siren.next.watch.install.Place
import com.oneuibook.siren.next.watch.install.WatchAdb
import com.oneuibook.siren.next.watch.install.WatchApk
import com.oneuibook.siren.next.watch.install.WatchInstall
import com.oneuibook.siren.next.watch.install.WatchPlaces
import com.oneuibook.siren.next.watch.install.WatchUpdate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher

/**
 * Settings > 워치 in the app itself, driven through an install by its own rows with a made-up watch (docs/WATCH_INSTALL_PLAN.md 6):
 * each step says what it has to. Pictures in build/outputs/ui-screens/watch_<language>_<step>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatchSettingsShotTest : BehaviourRig() {
    override val likedIo = java.util.concurrent.Executor { }
    @Before fun fresh() = Frames.fresh()

    private class Places : WatchPlaces {
        override val pairing = MutableStateFlow<Place?>(null)
        override val ready = MutableStateFlow<Map<String, Place>>(emptyMap())
        override fun start() {}
        override fun stop() { pairing.value = null; ready.value = emptyMap() }
    }
    private val places = Places()
    private val said = MutableStateFlow<WatchSaid?>(null)
    private var build: Long? = null
    private var pairs: () -> String = { NAME }
    private var puts: (WatchListener) -> WatchPut = { WatchPut(null, true, true) }
    private var friend: String? = null
    private var updates = false
    private var arrives = CompletableDeferred<Boolean>()
    private fun watches() = listOf(WatchSeen("Galaxy Watch7 (K3VT)", build, updates, "n1"))

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
    @Test fun korean() = walk("ko", "dark")
    @Config(sdk = [35], qualifiers = "en-w391dp-h960dp-notnight-400dpi")
    @Test fun english() = walk("en", "light")
    @Config(sdk = [35], qualifiers = "ja-w391dp-h960dp-notnight-400dpi")
    @Test fun japanese() = walk("ja", "light")

    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun string(id: Int, vararg a: Any) = act.getString(id, *a)
    private fun press(text: String) {
        fun has(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || n.children.any { has(it) }
        val n = nodes().lastOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null && has(it) }
        assertTrue("a row \"$text\" to tap: ${texts()}", n != null)
        n!!.config[SemanticsActions.OnClick].action!!.invoke(); settle(600)
    }
    private fun type(s: String) { nodes().last { it.config.getOrNull(SemanticsActions.SetText) != null }.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(s)); settle(300) }

    private fun walk(lang: String, theme: String) {
        val apk = WatchApk(ByteArray(100), "p", com.oneuibook.siren.next.BuildConfig.VERSION_CODE.toLong())
        Watch.update = WatchUpdate(object : WatchUpdate.Way { override suspend fun send(node: String, path: String, apk: ByteArray) = arrives.await() },
            { true }, { apk to null }, { watches() }, { false }, apk.build, RuntimeEnvironment.getApplication().getSharedPreferences("watch", 0), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), Dispatchers.Main)
        boot(391f, 960f)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        app.browse.app.setTheme(theme)
        val mine = com.oneuibook.siren.next.BuildConfig.VERSION_CODE.toLong()
        Watch.install = WatchInstall(places, object : WatchAdb {
            override fun pair(at: Place, code: String) = pairs()
            override fun put(at: Place, app: WatchApp, heard: WatchListener) = puts(heard)
        }, { true }, { apk to null }, { watches() }, said,
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), Executors.newSingleThreadExecutor().asCoroutineDispatcher(), SystemClock::elapsedRealtime, { friend }, { friend = it })
        val d = act.resources.displayMetrics.density
        fun shot(name: String, vararg says: Int) {
            settle(500)
            val b = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "watch_${lang}_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val t = texts()
            for (s in says) assertTrue("$name says \"${string(s)}\": $t", t.contains(string(s)))
        }
        app.browse.select(Tab.HOME); app.browse.open(Route.Settings("main")); settle(700)
        shot("0settings", R.string.watch_title)
        press(string(R.string.watch_title))
        shot("1start", R.string.watch_state_none, R.string.watch_install)

        press(string(R.string.watch_install))
        shot("2steps", R.string.watch_steps, R.string.watch_step_pair, R.string.watch_looking, R.string.watch_switch_off)
        settle(21_000)
        shot("3notfound", R.string.watch_looking_help, R.string.watch_address)

        places.pairing.value = Place.of("192.168.0.12:37000")
        shot("4code", R.string.watch_found, R.string.watch_code_note)
        type("123456"); shot("4code_typed")
        pairs = { throw WatchTrouble.WrongCode() }
        press(string(R.string.watch_code_go))
        shot("4code_wrong", R.string.watch_wrong_code)
        pairs = { NAME }
        val go = CountDownLatch(1)
        puts = { heard ->
            heard.step(WatchStep.Connected); heard.step(WatchStep.Sent(43u)); go.await()
            heard.step(WatchStep.Installing); heard.step(WatchStep.Opening); heard.step(WatchStep.SwitchingOff)
            WatchPut(null, true, true)
        }
        type("123456"); press(string(R.string.watch_code_go))
        places.ready.value = mapOf(NAME to Place.of("192.168.0.12:41000")!!)
        Thread.sleep(100); shot("5sending")
        assertTrue("${texts()}", texts().contains(string(R.string.watch_sending, 43)))
        go.countDown(); Thread.sleep(100); shot("6waiting", R.string.watch_sent, R.string.watch_off_done)
        build = mine; said.value = WatchSaid(mine, SystemClock.elapsedRealtime())
        shot("7installed", R.string.watch_installed, R.string.watch_off_done, R.string.watch_state_current)

        // (back and in again: an older one is there, made elsewhere)
        back(); build = 0; press(string(R.string.watch_title))
        shot("8update", R.string.watch_state_old, R.string.watch_update)
        puts = { throw WatchTrouble.OtherKey() }
        press(string(R.string.watch_update)); places.ready.value = mapOf(NAME to Place.of("192.168.0.12:41000")!!)
        Thread.sleep(100); shot("9otherkey", R.string.watch_fail_other_key, R.string.watch_anew, R.string.watch_left_on)
        press(string(R.string.close))
        build = mine + 1; back(); press(string(R.string.watch_title))
        shot("10newer", R.string.watch_state_newer)
        assertEquals("nothing to install over a newer one", 0, texts().count { it in listOf(string(R.string.watch_install), string(R.string.watch_update), string(R.string.watch_reinstall)) })

        // (from the next version on it goes over Bluetooth, and the watch does it itself)
        updates = true; build = mine - 1; back(); press(string(R.string.watch_title))
        shot("11over", R.string.watch_state_old, R.string.watch_update, R.string.watch_over_note)
        assertFalse("${texts()}", texts().contains(string(R.string.watch_by_hand_note)))
        press(string(R.string.watch_update))
        shot("12over_sending", R.string.watch_over_sending, R.string.watch_over_sending_note)
        assertFalse("one at a time: ${texts()}", texts().contains(string(R.string.watch_update)))
        back(); press(string(R.string.watch_title))
        assertTrue("it goes on without the page", texts().contains(string(R.string.watch_over_sending)))
        arrives.complete(true); shot("13over_installing", R.string.watch_installing)
        fun says(how: WatchTold.How, b: Long = mine - 1, word: String = "") = Watch.update.told("n1", WatchTold(how, word), b)
        says(WatchTold.How.LATER); shot("14over_later", R.string.watch_over_later, R.string.watch_over_later_note)
        says(WatchTold.How.TAP); shot("15over_tap", R.string.watch_over_tap, R.string.watch_over_tap_note)
        says(WatchTold.How.REFUSED, word = "INSTALL_FAILED_VERIFICATION_FAILURE"); shot("16over_refused", R.string.watch_fail_refused, R.string.watch_again, R.string.watch_over_other)
        press(string(R.string.watch_again)); says(WatchTold.How.BARRED)
        shot("17over_byhand", R.string.watch_by_hand, R.string.watch_by_hand_note, R.string.watch_update, R.string.watch_install_note)
        back(); press(string(R.string.watch_title)); press(string(R.string.watch_update))
        build = mine; says(WatchTold.How.IN, mine)
        shot("18over_done", R.string.watch_over_done, R.string.watch_state_current)

        // (and what is said, wherever in the app, where it did not go by itself)
        app.getSharedPreferences("watch", 0).edit().clear().commit()
        back(); updates = false; build = mine - 1; Watch.update.follow(); settle(6_000)
        val d1 = ShadowAlertDialog.getLatestAlertDialog()
        assertEquals(string(R.string.watch_by_hand_ask), shadowOf(d1).message)
        d1.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); settle(700)
        shot("19byhand", R.string.watch_state_old, R.string.watch_update, R.string.watch_by_hand_note)
    }

    private companion object { const val NAME = "adb-R5MADEUP-x7Qw2e" }
}
