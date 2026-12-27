package com.oneuibook.siren.next.settings

import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.core.ffi.Passing
import com.oneuibook.siren.next.core.ffi.Taking
import com.oneuibook.siren.next.core.ffi.pairCodeShown
import com.oneuibook.siren.next.link.Handover.Trip
import com.oneuibook.siren.next.lyrics.MachineTranslate
import com.oneuibook.siren.next.ui.Frames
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The two pages of a handover of sign-ins on the phone (docs/ACCOUNT_HANDOVER_PLAN.md 4). Every value is made up, and none leaves the test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HandoverSettingsTest {
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val h get() = app.link.handover
    private lateinit var act: ComponentActivity

    @Before fun firstPicture() { Frames.firstPicture(); Frames.fresh(); app.onScreen = true }
    @After fun off() { app.onScreen = false; h.stopGiving(); h.stopTaking(); app.link.setOn(false); app.auth.logout() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun settle(times: Int = 20) = repeat(times) { Snapshot.sendApplyNotifications(); Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }

    private fun show(page: @Composable () -> Unit) {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { page() } }
        settle()
    }

    private fun seen(id: Int, vararg of: Any) {
        val want = app.getString(id, *of)
        var tries = 0
        while (tries++ < 40 && want !in texts()) settle(4)
        assertTrue("\"$want\" in ${texts()} at ${h.trip.value}, ${h.passing.value::class.simpleName}, ${h.taking.value::class.simpleName}", want in texts())
    }

    private fun tap(id: Int) {
        val text = app.getString(id)
        fun has(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || n.children.any { has(it) }
        val row = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && has(it) }.minByOrNull { all(it).size } ?: error("no \"$text\" to tap: ${texts()}")
        row.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    private fun key() = assertTrue(SecureVault.put(app.browse.prefs, MachineTranslate.KEY_DEEPL, "deepl-made-up"))

    @Test fun theyAreFoundAmongTheAccountsAndSayWhatComesFirst() {
        show { AccountsPage(app.browse, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }) }
        seen(R.string.handover_give); seen(R.string.handover_take)
        tap(R.string.handover_take)
        assertEquals(Route.Settings(TAKE), app.browse.stack().last())
        // (not connected with another device: the way there, and nothing to send or to type)
        for (page in listOf<@Composable () -> Unit>({ HandoverGivePage(app.browse) }, { HandoverTakePage(app.browse) })) {
            show(page)
            seen(R.string.handover_link_first)
            assertFalse(app.getString(R.string.handover_send) in texts() || app.getString(R.string.handover_get) in texts())
        }
    }

    @Test fun aCodeIsShownForWhatWasPickedAndGoesWithThePage() {
        app.link.newGroup()
        show { HandoverGivePage(app.browse) }
        seen(R.string.handover_nothing)
        key()
        show { HandoverGivePage(app.browse) }
        seen(R.string.handover_translate); seen(R.string.handover_not_these)
        assertFalse("not signed in to Spotify", app.getString(R.string.handover_spotify) in texts())
        tap(R.string.handover_send)
        seen(R.string.handover_code_never)
        val code = (h.passing.value as Passing.Showing).code
        assertTrue("${texts()}", pairCodeShown(code) in texts())
        assertNull("nothing is asked of Spotify for it", shadowOf(app).nextStartedActivity)
        act.setContent { }
        settle()
        assertEquals(Passing.Idle, h.passing.value)
    }

    @Test fun forSpotifyItsPageIsOpenedOnceMoreAndANoThereSendsNothing() {
        app.link.newGroup()
        val prefs = app.browse.prefs
        app.auth.switchClient("0123456789abcdef0123456789abcdef")
        assertTrue(SecureVault.put(prefs, "refresh_token", "own-made-up"))
        show { HandoverGivePage(app.browse) }
        seen(R.string.handover_spotify_trip)
        tap(R.string.handover_send)
        assertEquals(Trip.AT_SPOTIFY, h.trip.value)
        seen(R.string.handover_at_spotify)
        val i = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, i.action)
        assertEquals("accounts.spotify.com", i.data!!.host)
        val state = i.data!!.getQueryParameter("state")
        // (the browser is in front meanwhile: the page of Siren's may go, what is on its way does not)
        h.leave()
        assertEquals(Trip.AT_SPOTIFY, h.trip.value)
        assertFalse("this device's own sign-in is none of its business", h.returned(Uri.parse("sirenmusic://callback?code=C&state=0123456789abcdef")))
        assertTrue(h.returned(Uri.parse("sirenmusic://callback?error=access_denied&state=$state")))
        seen(R.string.handover_denied)
        assertEquals(Passing.Idle, h.passing.value)
        assertEquals("own-made-up", SecureVault.get(prefs, "refresh_token"))
        // (what comes when nobody waits is dropped)
        assertTrue(h.returned(Uri.parse("sirenmusic://callback?code=C&state=$state")))
        settle()
        assertEquals(Passing.Idle, h.passing.value)
    }

    @Test fun aCodeIsTakenOnlyWhenItIsOne() {
        app.link.newGroup()
        show { HandoverTakePage(app.browse) }
        seen(R.string.handover_get); seen(R.string.handover_replaces)
        for (no in listOf("", "12345", "1234567", "12a456")) assertFalse(no, h.take(no))
        assertEquals(Taking.Idle, h.taking.value)
        assertTrue(h.take("123 456"))
        seen(R.string.handover_looking)
        h.stopTaking()
        seen(R.string.handover_get)
        assertEquals(Taking.Idle, h.taking.value)
    }

    @Test fun theReportSaysHowOftenAndNothingElse() = assertEquals("sign-in handover: sent 0, taken 0", h.line())
}
