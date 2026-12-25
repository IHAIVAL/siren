package com.oneuibook.siren.next.web

import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import com.oneuibook.siren.next.Sources
import com.oneuibook.siren.next.browse.LyricsBrowser
import com.oneuibook.siren.next.lyrics.LyricsLink
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.ytm.YtmLogin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.util.ReflectionHelpers
import java.time.Duration

/** The audit's SERVICES-2: Android ends the web engine when memory is short; the app stays, and each page's owner lets go of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PageClientTest {
    private val d = SpotifyWebDevice
    private val keep = listOf(d.listener, d.starter)
    private val act: Activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }

    @After fun down() {
        d.stop()
        @Suppress("UNCHECKED_CAST")
        run { d.listener = keep[0] as SpotifyWebDevice.Listener?; d.starter = keep[1] as (() -> Unit)? }
    }

    private fun engineGone(w: WebView): Boolean = shadowOf(w).webViewClient.onRenderProcessGone(w, null).also { shadowOf(Looper.getMainLooper()).idle() }
    private fun page(): WebView? = ReflectionHelpers.getField(d, "web")
    private fun pageIn(v: View): WebView? = v as? WebView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { pageIn(g.getChildAt(it)) } }

    @Test fun theSpotifyPlayerSaysWhereItsSongStoppedAndMakesANewPageForTheNextPlay() {
        java.io.File(act.cacheDir, "spotify_sdk.js").writeText("//".repeat(2000))
        d.stop()
        val said = ArrayList<SdkState>()
        val lost = ArrayList<String>()
        d.listener = object : SpotifyWebDevice.Listener {
            override fun onState(state: SdkState) { said += state }
            override fun onNotReady(deviceId: String) { lost += deviceId }
        }
        d.starter = { d.start(act) }
        d.start(act)
        ReflectionHelpers.setField(d, "deviceId", "here")
        val first = page()!!
        d.said(SdkState(false, 60_000, 200_000, false, 0, "", "id", "spotify:track:id", "Song", "Album", "", listOf("Artist"), emptyList(), emptyList()))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertTrue("the app stays", engineGone(first))
        assertFalse(d.running); assertFalse(d.ready)
        assertEquals("stopped, not played on", listOf(true), said.map { it.paused })
        assertTrue("where it was: ${said[0].positionMs}", said[0].positionMs in 65_000..65_500)
        assertEquals(listOf("here"), lost)
        // (▶)
        d.wake()
        assertTrue(d.running)
        assertNotSame(first, page())
    }

    @Test fun aSignInWindowClosesWithItsEngineAndOpensAgain() {
        val windows = listOf<Pair<String, () -> Unit>>("YouTube Music" to { YtmLogin.open(act) }, "Spotify" to { SpotifyOpen.signIn(act, null) })
        for ((name, open) in windows) repeat(2) {
            open()
            val dialog = ShadowDialog.getLatestDialog()
            assertTrue(name, dialog.isShowing)
            assertTrue(name, engineGone(pageIn(dialog.window!!.decorView)!!))
            assertFalse(name, dialog.isShowing)
        }
    }

    @Test fun theLyricsBrowserClosesWithItsEngine() {
        assertTrue(LyricsBrowser.open(act, "Song Artist", 0xFFFF0000.toInt(), { _, _ -> LyricsLink.Outcome.NOTHING }, {}))
        val o = LyricsBrowser.open!!
        assertTrue(engineGone(o.web))
        assertFalse(o.dialog.isShowing)
    }

    /** One page without it is enough to take the app down with the engine. */
    @Test fun noPageIsWithoutIt() {
        // (YouTube's own check page answers for its engine itself, on the PC too: ytm/YtmBotGuard.kt)
        val bare = Sources.all().filter { it.readText().contains(Regex("""object\s*:\s*WebViewClient\(\)|=\s*WebViewClient\(\)""")) }
        assertEquals(emptyList<String>(), bare.filterNot { it.readText().contains("onRenderProcessGone") }.map { it.name }.toList())
    }
}
