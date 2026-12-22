package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Progress
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executors

/**
 * 3.8.1 (user 12-22, 폴드 울트라 split view: black status bar icons and a black ⋮ on a deep purple player, light theme): on
 * the real player screen both follow what is behind them, not the theme, and follow it from song to song.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TopLightShotTest {
    @Before fun pace() { Frames.pace(); Frames.fresh(); others(); StatusInk.player = null; StatusInk.page = null; StatusInk.theme = null }
    @After fun clear() { close(); StatusInk.player = null; StatusInk.page = null; StatusInk.theme = null }

    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private lateinit var act: ComponentActivity
    private var shown: org.robolectric.android.controller.ActivityController<ComponentActivity>? = null
    private lateinit var win: WindowSpec
    private lateinit var motion: PlayerMotion

    private fun track(name: String) = Track(TrackId("spotify:$name"), name, "Artist", "Album", 210_000, artUrl = "https://example.invalid/$name.png")

    private fun png(paint: (Canvas) -> Unit) = java.io.ByteArrayOutputStream().also {
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { paint(Canvas(this)) }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private val covers = mapOf(
        "purple" to png { it.drawColor(0xFF5A1FC0.toInt()) },
        "white" to png { it.drawColor(0xFFF6F4F0.toInt()) },
        // (dark at its middle, light at its top: the cover's mean is not what is behind the icons)
        "lightTop" to png { c -> c.drawColor(0xFF101010.toInt()); c.drawRect(0f, 0f, 64f, 26f, android.graphics.Paint().apply { color = 0xFFFFFFFF.toInt() }) },
    )

    private fun play(name: String) {
        val t = track(name)
        app.store.update { it.copy(track = t, playback = Playback(playing = false, positionMs = 12_000, durationMs = 210_000)) }
        app.art.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.art.ready.value[t.id]?.whole != true && System.currentTimeMillis() < until) { Thread.sleep(10); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
        if (::act.isInitialized) settle()
    }

    /** The song's change runs out and the background, made off the main thread, is there. */
    private fun settle() { Frames.run(1000); Frames.work(6); Frames.run(500) }

    /**
     * The screen goes away with its test. One left standing speaks again when its background, made off the main thread,
     * comes late on a busy machine, and [StatusInk] is one for all: CI run 169 read an earlier test's dark cover here.
     */
    private fun close() { shown?.pause()?.stop()?.destroy(); shown = null }

    /** Another class's screens left standing: their backgrounds on the way come in now, not in the middle of a test. */
    private fun others() {
        val work = com.oneuibook.siren.next.look.MusicBackgroundEffect::class.java.getDeclaredField("WORK").apply { isAccessible = true }.get(null)
        (work as java.util.concurrent.ExecutorService).submit { }.get(20, java.util.concurrent.TimeUnit.SECONDS)
        Frames.run(200)
    }

    private fun start(name: String, w: Float, h: Float, expand: Float, dark: Boolean = false, lyrics: Float = 0f) {
        app.noSession = true
        val dir = File(app.cacheDir, "topLight").apply { deleteRecursively(); mkdirs() }
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { u -> covers.getValue(u.substringAfterLast('/').removeSuffix(".png")) }
        play(name)
        win = WindowSpec(w, h, Insets(top = 24f, bottom = 16f))
        motion = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = true)
        runBlocking { motion.expand.snapTo(expand); motion.lyrics.snapTo(lyrics) }
        close()
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().also { shown = it }.get()
        StatusInk.theme = !dark
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark, Color(0xFF7A4FD0))) {
                PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ -> Box(mod.background(if (dark) Color(0xFF101014) else PAGES)) }
            }
        }
        settle()
    }

    private fun picture(): Bitmap {
        val d = act.resources.displayMetrics.density
        val b = Bitmap.createBitmap((win.w * d).toInt(), (win.h * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(b))
        System.getenv("TOP_LIGHT_OUT")?.let { o -> File(o, "${app.store.value.track?.title}-${win.w.toInt()}-${motion.expand.value}-${StatusInk.theme}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return b
    }

    private fun light(c: Int) = ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3

    /** ⋮'s ink as drawn: the middle dot's middle, against what is beside it. */
    private fun moreWhite(b: Bitmap): Boolean {
        val d = act.resources.displayMetrics.density
        val m = Layout.compute(win, Progress(open = 1f, expand = motion.expand.value, lyrics = motion.lyrics.value)).more
        val dot = light(b.getPixel((m.cx * d).toInt(), (m.cy * d).toInt()))
        val by = light(b.getPixel(((m.cx - m.w * 0.22f) * d).toInt(), (m.cy * d).toInt()))
        assertTrue("⋮ is seen on what is behind it: dot $dot, beside it $by", kotlin.math.abs(dot - by) > 70)
        return dot > by
    }

    private fun checkInk(what: String, darkIcons: Boolean, moreWhite: Boolean = !darkIcons): Bitmap {
        val b = picture()
        assertEquals("$what: the status bar's icons dark", darkIcons, StatusInk.darkIcons())
        assertEquals("$what: ⋮ white", moreWhite, moreWhite(b))
        return b
    }

    @Config(sdk = [35], qualifiers = "w750dp-h872dp-xhdpi") @Test fun splitViewOnAPurpleCover() {
        start("purple", 750f, 872f, 0f)
        val b = checkInk("the user's picture, split view, light theme", darkIcons = false)
        // the pages at the left are light: a veil behind the bar's own icons there, none below it
        val at = light(b.getPixel(200, 24)); val below = light(b.getPixel(200, 200))
        assertTrue("the light pages under the light icons are veiled: $at against $below", at < below * 0.8f)
        assertEquals("not below the bar", light(PAGES_ARGB), below)
    }

    @Config(sdk = [35], qualifiers = "w750dp-h872dp-xhdpi") @Test fun splitViewOnALightCover() {
        start("white", 750f, 872f, 0f)
        val b = checkInk("both panes light", darkIcons = true)
        assertEquals("no veil", light(PAGES_ARGB), light(b.getPixel(200, 24)))
    }

    /** Dark pages, a light cover: dark icons would be lost on the pages; light ones stay, with the veil on the player. */
    @Config(sdk = [35], qualifiers = "w750dp-h872dp-xhdpi") @Test fun splitViewInTheDarkTheme() {
        start("white", 750f, 872f, 0f, dark = true)
        checkInk("dark pages beside a light cover", darkIcons = false, moreWhite = false)
    }

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi") @Test fun phoneFromSongToSong() {
        start("purple", 411f, 891f, 0f)
        checkInk("purple", darkIcons = false)
        play("white")
        checkInk("then white", darkIcons = true)
        play("purple")
        checkInk("and purple again", darkIcons = false)
        play("lightTop")
        assertEquals("a dark cover with a light top: its top counts", true, StatusInk.darkIcons())
    }

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi") @Test fun aLightCoverInTheDarkTheme() {
        start("white", 411f, 891f, 0f, dark = true)
        checkInk("white icons on a white cover were lost too", darkIcons = true)
    }

    @Config(sdk = [35], qualifiers = "w750dp-h872dp-xhdpi") @Test fun fullWindow() {
        start("purple", 750f, 872f, 1f)
        checkInk("the whole window", darkIcons = false)
        play("white")
        checkInk("the whole window, then white", darkIcons = true)
    }

    /** A clip counts as it stands, over the cover: a light Canvas over a purple cover, and only where it stands. */
    @Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi") @Test fun aClipOverTheCover() {
        start("purple", 411f, 891f, 0f)
        val art = app.art.ready.value.getValue(track("purple").id)
        val white = Bitmap.createBitmap(9, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        fun b(l: Float, t: Float, r: Float, b: Float) = com.oneuibook.siren.next.layout.Box(l, t, r, b)
        val all = b(0f, 0f, 411f, 891f); val bar = b(0f, 0f, 411f, 24f)
        fun mean(clip: Bitmap?, at: com.oneuibook.siren.next.layout.Box) = TopLight().mean(
            TopLight.Scene(art, all, b(0f, 60f, 411f, 471f), true, 1f, false, 0f, b(0f, 0f, 0f, 0f), 0f, 1f, null, clip = clip, clipFile = at, clipPic = at), bar, 2f)
        assertTrue("the cover alone", !TopLight.isLight(mean(null, all)))
        assertTrue("the clip under the bar", TopLight.isLight(mean(white, all)))
        assertTrue("the clip below the bar", !TopLight.isLight(mean(white, b(0f, 100f, 411f, 891f))))
    }

    private companion object {
        val PAGES = Color(0xFFD8C8F0)
        const val PAGES_ARGB = 0xFFD8C8F0.toInt()
    }
}
