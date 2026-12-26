@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.TinyFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executors

/**
 * docs/STUTTER_ROUND3_PLAN.md U1 (3.18.0's frame record: 29 to 39 % of the refreshes missed while the lyrics came and went,
 * 5.5 ms of each frame in composition): the whole player was composed anew on every frame of the lyrics', the panel's and the
 * full window's ways, some 350 to 500 composables each. Moving, it composes nothing; what turns on the way (a target reached,
 * a part that comes in or is gone) does so once.
 */
abstract class ComposedRig : PlayerRig() {
    private var count = 0
    private var on = false

    /** Composables a frame of the way [run] starts, from its first frame to well before its end. */
    private fun composed(run: () -> Unit): List<Int> {
        run()
        val n = List(40) { count = 0; on = true; step(); on = false; count }
        settle(60)
        return n.subList(0, 23)
    }

    /**
     * Way by way, there and back. The first round makes what is made once; a way is looked at again while what the lyrics
     * library makes beside the screen's thread (its lines' pictures) still comes in on it. [most]: a frame's, in the middle of them.
     */
    protected fun ways(vararg ways: Pair<String, () -> Unit>, most: Int = MOST) {
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = on
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { count++ }
            override fun traceEventEnd() {}
        })
        rest()
        ways.forEach { (_, run) -> composed(run) }
        val left = LinkedHashMap<String, List<Int>>()
        for (round in 1..ROUNDS) {
            rest(); left.clear()
            ways.forEach { (name, run) -> composed(run).let { n -> println("$name $n"); if (n.sorted()[n.size / 2] > most || n.max() > LUMP) left[name] = n } }
            if (left.isEmpty()) return
        }
        fail(left.entries.joinToString("\n") { (name, n) -> "$name composes $n a frame" })
    }

    /** Forty lines of a minute each: the sung line stays the same one while the ways are looked at. */
    protected fun song(w: Float, h: Float, density: Float = 2.5f) = open(40, w, h, density, at = 20 * 60_000L + 2_000, ms = 40 * 60_000L)

    protected fun everyWay(): Array<Pair<String, () -> Unit>> = arrayOf(
        "lyrics open" to { motion.toggleLyrics() }, "lyrics close" to { motion.toggleLyrics() },
        "sheet up" to { motion.toggleSheet() }, "sheet down" to { motion.toggleSheet() },
        "player close" to { motion.run(motion.open, 0f) }, "player open" to { motion.run(motion.open, 1f) })

    private companion object { const val MOST = 4; const val LUMP = 300; const val ROUNDS = 3 }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionComposedCoverTest : ComposedRig() {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun movingThePlayerComposesNothing() { drawn = false; song(391f, 960f); ways(*everyWay()) }
}

/** The same in fonts of the user's for the app and the lyrics, with larger letters and heavier lines ([Fonts]): no more is composed than in the device's font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionComposedFontTest : ComposedRig() {
    private val prefs by lazy { org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("fonts", android.content.Context.MODE_PRIVATE) }
    @org.junit.After fun fontsBack() = Fonts.reset(prefs)

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun movingThePlayerComposesNothing() {
        Fonts.load(prefs, File(org.robolectric.RuntimeEnvironment.getApplication().filesDir, "fonts_composed"))
        for (slot in Fonts.Slot.entries) assertTrue(kotlinx.coroutines.runBlocking { Fonts.take(prefs, slot, "f.ttf") { TinyFont.of(('!'..'~').joinToString("") + "곡가수앨범夜の向こうへ").inputStream() } })
        Fonts.setScale(prefs, 115); Fonts.setWeight(prefs, Fonts.Weight.HEAVY); Fonts.setCaption(prefs, Fonts.Caption.LARGE)
        drawn = false; song(391f, 960f); ways(*everyWay())
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionComposedSplitTest : ComposedRig() {
    @Config(sdk = [35], qualifiers = "ko-w800dp-h900dp-400dpi")
    @Test fun besideThePagesAndOverTheWholeWindow() {
        drawn = false; song(800f, 900f)
        ways(*everyWay(), "to the full window" to { motion.run(motion.expand, 1f) }, "back beside the pages" to { motion.run(motion.expand, 0f) })
    }
}

/**
 * The tablet on its side: the player goes from a third of the window to two as its lyrics open. Until 12-26 the share of the
 * moment was read where the player is composed: some 640 composables a frame, and 47 on the full window's way.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionComposedTabletTest : ComposedRig() {
    @Config(sdk = [35], qualifiers = "ko-w1280dp-h800dp-land-320dpi")
    @Test fun thePaneGrowing() {
        drawn = false; song(1280f, 800f, 2f)
        ways("lyrics open" to { motion.toggleLyrics() }, "lyrics close" to { motion.toggleLyrics() },
            "to the full window" to { motion.run(motion.expand, 1f) }, "back beside the pages" to { motion.run(motion.expand, 0f) })
        // (the shade behind the lyric line goes with the line's own rise there, in a scope of its own: 12)
        ways("sheet up" to { motion.toggleSheet() }, "sheet down" to { motion.toggleSheet() }, most = 12)
    }
}

/**
 * What comes in for another song (12-26: QueueAheadTest found the whole player composed on a finger's first frames now and then,
 * as the next song's cover was ready): the player is composed for the song it shows.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-mdpi")
class CiderMotionComposedOthersTest : PlayerRig() {
    /** A cover whose address says so never comes. */
    override fun hook(dir: File) {
        val png = java.io.ByteArrayOutputStream().also { cover().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        app.art = TrackArtStore(File(dir, "art2").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { if ("never" in it) null else png }
        app.art.follow(app.store.value)
    }

    @Test fun anotherSongsCoverAndLyricsComposeNoPlayer() {
        drawn = false; open(40, 391f, 960f, 1f, at = 20 * 60_000L + 2_000, ms = 40 * 60_000L)
        rest()
        var player = 0; var on = false
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = on
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { if (".PlayerScreen (" in info) player++ }
            override fun traceEventEnd() {}
        })
        val cover = track(41, 200_000); val sung = track(42, 200_000)
        on = true
        app.art.want(cover)
        app.lyrics.follow(app.store.value.copy(upNext = listOf(sung)))
        val until = System.currentTimeMillis() + 10_000
        while ((cover.id !in app.art.ready.value || app.lyrics.lyrics.value[sung.id] !is LyricsFor.Found) && System.currentTimeMillis() < until) settle(5)
        settle(60)
        on = false
        assertTrue("they came", cover.id in app.art.ready.value && app.lyrics.lyrics.value[sung.id] is LyricsFor.Found)
        assertEquals("the player is composed for them", 0, player)
        // (and it is where its own song's change)
        on = true; app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(5); on = false
        assertTrue("the trace sees the player", player > 0)
    }

    /** The song is shown without its cover once the wait for that is over, though nothing else changes then. */
    @Test fun aCoverThatNeverComes() {
        drawn = false; open(40, 391f, 960f, 1f, at = 2_000, ms = 40 * 60_000L)
        rest()
        app.store.update { it.copy(track = track(7, 200_000).copy(title = "커버 없는 곡 7", artUrl = "https://example.invalid/never.png"), playback = it.playback.copy(playing = false)) }
        // (the window's clock first, the wall's after it: the wait is the latter's)
        settle(200); rest()
        val texts = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode)
            .flatMap { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }.orEmpty().map { it.text } }
        assertTrue("shown: $texts", "커버 없는 곡 7" in texts)
    }
}
