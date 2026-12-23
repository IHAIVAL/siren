package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.core.view.WindowCompat
import com.oneuibook.siren.next.MainActivity
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.widget.WidgetOpen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executors

/**
 * 3.8.1 b170 on the 폴드 울트라 (12-22): [StatusInk] said light icons over a dark song, ⋮ was white, and the status bar's
 * icons were black all the same on the inner screen. The edge-to-edge helper sets the icons by the phone's theme again on
 * every configuration change (unfolding, turning), and nothing wrote ours after it. So these read the colour the real
 * activity's window ends up with, not the one we meant.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StatusInkWindowTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private lateinit var shown: ActivityController<MainActivity>

    @Before fun fresh() { Frames.pace(); Frames.fresh(); Frames.alone(); forget() }
    @After fun close() { if (::shown.isInitialized) shown.pause().stop().destroy(); WidgetOpen.taken(); forget() }

    private fun forget() { StatusInk.player = null; StatusInk.page = null; StatusInk.theme = null }

    private fun settle() { Frames.run(1500); Frames.work(6); Frames.run(500) }

    private fun play(name: String, color: Int) {
        val png = java.io.ByteArrayOutputStream().also {
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        app.art = TrackArtStore(File(app.cacheDir, "inkWindow-$name").apply { deleteRecursively(); mkdirs() }, Executors.newSingleThreadExecutor()) { png }
        val t = Track(TrackId("spotify:$name"), name, "Artist", "Album", 210_000, artUrl = "https://example.invalid/$name.png")
        app.store.update { it.copy(track = t, playback = Playback(playing = false, positionMs = 12_000, durationMs = 210_000)) }
        app.art.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.art.ready.value[t.id]?.whole != true && System.currentTimeMillis() < until) { Thread.sleep(10); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
    }

    /** The app open on its player over a song of [color], light theme. */
    private fun open(color: Int) {
        app.noSession = true
        play("song", color)
        shown = Robolectric.buildActivity(MainActivity::class.java).setup()
        WidgetOpen.ask(WidgetOpen.Target.PLAYER)
        settle()
    }

    /** The device folded, unfolded or turned: the activity stays (its manifest takes these) and gets the new size. */
    private fun resize(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        shown.configurationChange(RuntimeEnvironment.getApplication().resources.configuration)
        settle()
    }

    /** A configuration change alone, looked at before the next frame: the wrong colour is not shown for a moment either. */
    private fun again() = shown.get().run { window.decorView.dispatchConfigurationChanged(resources.configuration) }

    private fun windowDark(): Boolean = shown.get().window.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars }
    private fun windowNavDark(): Boolean = shown.get().window.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightNavigationBars }

    private fun check(what: String, dark: Boolean) {
        // (failed twice in CI, runs 186 and 189, and never here: what each says, should it come again)
        val said = "player ${StatusInk.player}, page ${StatusInk.page}, theme ${StatusInk.theme}, asked ${WidgetOpen.asked.value}, song ${app.store.value.track?.title}, " +
            "cover whole ${app.store.value.track?.let { app.art.ready.value[it.id]?.whole }}, screens ${Frames.standing()}"
        assertEquals("$what: the icons we mean are dark ($said)", dark, StatusInk.darkIcons())
        assertEquals("$what: the window's icons are dark", dark, windowDark())
        assertEquals("$what: the navigation bar's follow the theme", StatusInk.theme, windowNavDark())
    }

    @Config(sdk = [35], qualifiers = "w411dp-h960dp-notnight-xhdpi") @Test fun unfoldedOverADarkSong() {
        open(DARK)
        val a = shown.get()
        check("cover screen", false)
        again()
        check("told again", false)
        resize(INNER)
        check("unfolded", false)
        resize(TURNED)
        check("turned", false)
        resize(COVER)
        // (folded from the split view the light pages stand alone, the player a bar at their foot; then it is opened again)
        check("folded again", true)
        WidgetOpen.ask(WidgetOpen.Target.PLAYER)
        settle()
        check("the player on the cover screen again", false)
        assertEquals("one activity all along", a, shown.get())
    }

    @Config(sdk = [35], qualifiers = "w411dp-h960dp-night-xhdpi") @Test fun unfoldedOverALightSongInTheDarkTheme() {
        open(LIGHT)
        check("cover screen", true)
        again()
        check("told again", true)
        resize("w411dp-h891dp-night")
        check("another size", true)
    }

    private companion object {
        const val DARK = 0xFF301060.toInt()
        const val LIGHT = 0xFFF6F4F0.toInt()
        const val COVER = "w411dp-h960dp-port-notnight"
        const val INNER = "w750dp-h872dp-port-notnight"
        const val TURNED = "w872dp-h750dp-land-notnight"
    }
}
