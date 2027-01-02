package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.design.TAG_FILM
import com.oneuibook.siren.next.desktop.frame.TAG_LEAVE
import com.oneuibook.siren.next.desktop.frame.WindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowTop
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE_ROW
import com.oneuibook.siren.next.desktop.shell.TAG_LYRICS
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.TAG_SUNG
import com.oneuibook.siren.next.desktop.shell.TAG_VIDEO_CHIP
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE_CLOSE
import com.oneuibook.siren.next.desktop.shell.WholeSpot
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ytm.YtmPlayer
import java.awt.Color
import java.awt.EventQueue
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The player with songs that are videos; those are made up ([FakeFilm]): all green, their still pictures red. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
abstract class SongVideoRig : PcWindowRig() {
    protected lateinit var film: FakeFilm
    protected lateinit var videos: SongVideos

    override fun before() { MediaClips.rest = false }
    @After fun rest() { MediaClips.rest = false; MediaClips.film = false }

    protected fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    protected fun start(w: Int = 1280, h: Int = 720, words: Boolean = false) {
        val red = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = Color(230, 0, 0); fillRect(0, 0, w, h); dispose() } }
        film = FakeFilm(app, w, h, red, FakeFilm.of(GREEN))
        ui {
            videos = film.into()
            if (words) app.lyrics = LyricsStore(File(dir, "lyrics"), Executors.newSingleThreadExecutor(), { _, _ -> Lyrics(List(40) { Line(it * 5000L, it * 5000L + 5000, "노래하는 줄 $it") }, true, "test") })
        }
    }
    protected fun play(id: String, playing: Boolean = true) = ui {
        app.store.update { it.copy(track = film.song(id), upNext = emptyList(), playback = it.playback.copy(playing = playing, positionMs = 0, reportedAtMs = android.os.SystemClock.elapsedRealtime())) }
    }
    /** Drawn until [there] is so, 20 s at the most; two pictures at a time, for this machine draws each for a tenth of a second. */
    protected fun until(what: String, there: () -> Boolean) {
        val until = System.nanoTime() + 20_000_000_000
        do { go(0.067f); if (there()) return } while (System.nanoTime() < until)
        throw AssertionError(what)
    }
    /** [seconds] go by, and [f] looks at what the window shows then. (Its pixels are let go at once: a test draws hundreds, and the collector does not see them.) */
    protected fun <T> look(name: String, seconds: Float, f: (Bitmap) -> T): T = shot(name, seconds).use(f)
    protected fun go(seconds: Float) = look("video_go", seconds) {}
    protected fun shown() = findAll(TAG_FILM)
    protected fun Bitmap.colour(x: Float, y: Float) = Color(getColor(x.toInt(), y.toInt()))
    protected fun Color.green() = green > 180 && red < 60
    protected fun moves(): Boolean = look("video_moves", 0.034f) { b -> val a = shown(); a.size == 1 && b.colour(a[0].center.x, a[0].top + 60f).green() }
    protected fun near(what: String, want: Float, got: Float, by: Float = 1f) = assertEquals(what, want, got, by)
    /** Over the whole window with nothing beside it. */
    protected fun alone() = ui { app.shell.whole(true); app.shell.wholeTab?.let(app.shell::wholeShow) }
    /** The row is seen: the darker foot under it, and not the video as it is. */
    protected fun card(): Boolean = find(TAG_WHOLE_ROW).let { c -> !look("video_card", 0.034f) { it.colour(c.center.x, c.bottom - 8f).green() } }

    protected companion object { val GREEN = Color(0, 220, 0).rgb }
}

/** A song's own video in the player where docs/PC_FEATURES_PLAN.md 6.4 puts it. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class SongVideoTest : SongVideoRig() {
    @Test fun `all of it stands as large as there is room, in the cover's place beside the lyrics`() {
        // (the numbers of docs/PC_FEATURES_PLAN.md 6.4)
        for ((w, h, want) in listOf(Triple(1186f, 754f, (490f to 275f) to (1186f to 667f)), Triple(1280f, 672f, (437f to 246f) to (1117f to 628f)))) {
            val beside = WholeSpot(w, h, true); val alone = WholeSpot(w, h, false)
            beside.film(16f / 9).let {
                near("width", want.first.first, it.w); near("height", want.first.second, it.h)
                near("across", beside.square.left + beside.cover / 2, it.left + it.w / 2); near("down", beside.square.top + beside.cover / 2, it.top + it.h / 2)
            }
            alone.film(16f / 9).let {
                near("width", want.second.first, it.w); near("height", want.second.second, it.h)
                near("across", w / 2, it.left + it.w / 2); near("down", 44f + (h - 44f) / 2, it.top + it.h / 2)
            }
            // (upright, or nearly square: all of it too, within the cover's place)
            for (shape in listOf(9f / 16, 1f, 4f / 3)) for (at in listOf(beside, alone)) at.film(shape).let {
                near("shape", shape, it.w / it.h, 0.01f)
                assertTrue("$shape: ${it.w} x ${it.h}", if (at === beside) at.square.let { c -> it.w <= c.w + 0.1f && it.top >= c.top - 0.1f && it.top + it.h <= c.top + c.h + 0.1f } else it.top >= 43.9f && it.top + it.h <= h + 0.1f && it.w <= w + 0.1f)
            }
        }
        // (over the whole screen it has the upper row's room too)
        WholeSpot(1920f, 1080f, false, full = true).film(16f / 9).let { near("width", 1920f, it.w); near("top", 0f, it.top); near("height", 1080f, it.h) }
    }

    @Test fun `the button is on songs that are videos alone, off at first, and kept`() {
        start()
        ui { app.shell.whole(true) }
        play("a1")
        look("video_none", 0.6f) {}
        assertTrue(findAll(TAG_VIDEO_CHIP).isEmpty())
        play("v1")
        until("no button") { findAll(TAG_VIDEO_CHIP).size == 1 }
        val card = find(TAG_WHOLE_ROW)
        val chip = find(TAG_VIDEO_CHIP)
        assertTrue("$chip in $card", chip.right < card.center.x && chip.top >= card.top && chip.bottom <= card.bottom)
        assertTrue(shown().isEmpty() && film.opened.get() == 0)
        press(TAG_VIDEO_CHIP)
        until("no video") { moves() }
        assertTrue(app.prefs.getBoolean(SongVideos.PREF_ON, false))
        play("a1")
        until("it stays with a song that has none") { shown().isEmpty() && film.open.get() == 0 }
        assertTrue(findAll(TAG_VIDEO_CHIP).isEmpty())
        play("v2")
        until("the next video does not come by itself") { moves() }
        press(TAG_VIDEO_CHIP)
        until("it does not go") { shown().isEmpty() && film.open.get() == 0 }
        assertFalse(app.prefs.getBoolean(SongVideos.PREF_ON, true))
        assertTrue("${film.said}", film.said.isEmpty())
    }

    @Test fun `row and lyrics stay where they are, and the video is as wide as the cover`() {
        start(words = true)
        ui { app.shell.whole(true) }
        play("v1")
        until("no lyrics") { findAll(TAG_LYRICS).isNotEmpty() && findAll(TAG_VIDEO_CHIP).isNotEmpty() }
        look("video_before", 0.6f) {}
        val card = find(TAG_WHOLE_ROW); val words = find(TAG_LYRICS)
        ui { videos.show(true) }
        until("no video") { moves() }
        val at = WholeSpot(1280f, 720f, true).film(16f / 9)
        // (all of it, from side to side, and nothing of it beyond)
        look("video_beside", 0.6f) { b ->
            for (x in listOf(at.left + 4, at.left + at.w - 4)) assertTrue("cut at $x", b.colour(x, at.top + 60f).green())
            assertFalse("on under the lyrics", b.colour(at.left + at.w + 6, at.top + 60f).green())
        }
        shown()[0].let { near("left", at.left, it.left); near("top", at.top, it.top); near("width", at.w, it.width); near("height", at.h, it.height); near("the cover's width", WholeSpot(1280f, 720f, true).cover, it.width) }
        assertEquals(card, find(TAG_WHOLE_ROW)); assertEquals(words, find(TAG_LYRICS))
        assertTrue("a sung line beside the lyrics", findAll(TAG_SUNG).isEmpty())
        // (fetched and drawn no larger than it stands)
        assertTrue("${film.wants}", film.wants.all { it.width <= at.w + 1 && it.height <= at.h + 1 })
        film.sizes.last().let { near("drawn wide", at.w, it.first.toFloat(), 2f); near("drawn high", at.h, it.second.toFloat(), 2f) }
        // with the lyrics shut it fills the window, and the row is where it is without a video
        alone()
        until("it does not grow") { shown().size == 1 && shown()[0].width > 1190f }
        look("video_alone", 0.6f) {}
        val large = WholeSpot(1280f, 720f, false).film(16f / 9)
        shown()[0].let { near("width", large.w, it.width); near("top", 44f, it.top); near("foot", 720f, it.bottom) }
        val middle = find(TAG_WHOLE_ROW)
        near("middle", 640f, middle.center.x)
        ui { videos.show(false) }
        until("it does not go") { shown().isEmpty() }
        assertEquals(middle, find(TAG_WHOLE_ROW))
    }

    @Test fun `in the panel it stands whole in the cover's place, and nothing below it moves`() {
        start()
        ui { app.shell.open(PanelTab.NOW) }
        play("v1")
        until("no button") { findAll(TAG_VIDEO_CHIP).size == 1 }
        look("video_panel_before", 0.6f) {}
        val panel = find(TAG_PANEL)
        fun name() = find(words = "노래 v1") { it.boundsInRoot.left >= panel.left }
        val name = name(); val chip = find(TAG_VIDEO_CHIP)
        press(TAG_VIDEO_CHIP)
        until("no video") { moves() }
        go(0.6f)
        val at = shown()[0]
        near("middle", panel.center.x, at.center.x); assertTrue("$at in $panel", at.width in panel.width * 0.8f..panel.width - 15f); near("whole", at.width * 9 / 16, at.height)
        assertEquals(name, name()); assertEquals(chip, find(TAG_VIDEO_CHIP))
        // (its mirror over and under it, of its still picture)
        look("video_panel", 0.034f) { b -> for (y in listOf(at.top - 12f, at.bottom + 12f)) b.colour(at.center.x, y).let { assertTrue("$it at $y", it.red > 120 && it.green < 60) } }
    }

    @Test fun `the panel and the whole window have one between them, and none is left when neither shows`() {
        start()
        ui { videos.show(true); app.shell.open(PanelTab.NOW) }
        play("v1")
        until("no video in the panel") { moves() }
        look("video_small", 0.6f) {}
        val small = film.sizes.last()
        assertTrue("${film.wants} for $small", film.wants.single().width <= small.first + 1)
        ui { app.shell.whole(true) }
        until("none over the whole window") { film.sizes.last().first > small.first && film.open.get() == 1 }
        ui { app.shell.whole(false) }
        until("it is not small again") { film.sizes.last() == small }
        assertEquals(1, film.opened.get())
        assertTrue("nobody asks whether it is seen", MediaClips.film)
        ui { app.shell.open(PanelTab.QUEUE) }
        until("it plays on unseen") { film.open.get() == 0 && !MediaClips.film }
    }

    @Test fun `one that does not come leaves the cover, and only who pressed is told`() {
        start()
        film.broken = true
        ui { videos.show(true); app.shell.whole(true) }
        play("v1")
        until("it is still waited for") { film.wants.isNotEmpty() && shown().isEmpty() }
        assertTrue("${film.said}", film.said.isEmpty())
        press(TAG_VIDEO_CHIP)
        until("nothing is said") { film.said.toList() == listOf(R.string.video_failed) && shown().isEmpty() }
        // (and the next one is asked for all the same)
        film.broken = false
        play("v2")
        until("the next one does not come") { moves() }
    }

    /** (user 2027-01-02 17:45 KST "있음-1분만 됨") */
    @Test fun `one that breaks off gives the cover back and the song plays on`() {
        start()
        ui { videos.show(true); app.shell.whole(true) }
        play("v1")
        until("the video does not come") { moves() }
        val before = app.store.value.playback
        film.broken = true; film.cut = true
        until("the cover does not come back") { shown().isEmpty() && film.open.get() == 0 }
        val now = app.store.value
        assertEquals("v1", now.track?.id?.local)
        assertEquals("the song knows nothing of it", before, now.playback)
        assertTrue("nothing is said of a button pressed long ago: ${film.said}", film.said.isEmpty())
        assertTrue("${YtmPlayer.notes.lines()}", YtmPlayer.notes.lines().last().let { "made up: HTTP 403" in it && "stopped at " in it })
    }

    @Test fun `cover and video become each other without a jump or a flash`() {
        start()
        ui { app.shell.whole(true); app.shell.open(PanelTab.NOW) }
        play("v1")
        until("no cover") { app.art.ready.value.values.any { it.sheet != null } && findAll(TAG_VIDEO_CHIP).isNotEmpty() }
        for (place in listOf("panel", "beside the lyrics", "whole window")) {
            ui { app.shell.whole(place != "panel"); videos.show(false) }
            if (place == "whole window") alone()
            look("video_frames", 0.6f) {}
            val spot = if (place == "panel") find(TAG_PANEL).let { it.center.x to it.top + 190f } else WholeSpot(1280f, 720f, place != "whole window").square.box.let { it.cx to it.cy }
            for (on in listOf(true, false)) {
                ui { videos.show(on) }
                val f = List(24) { look("video_frame", 0.034f) { it.colour(spot.first, spot.second) } }
                val told = "$place, ${if (on) "to the video" else "back"}: " + f.joinToString { "%d+%d".format(it.red, it.green) }
                // (the still picture is as red as the cover, the video green)
                assertTrue("what is behind them flashes, $told", f.all { it.red / 230f + it.green / 220f > 0.75f })
                assertTrue("it does not get there, $told", if (on) f.last().green() else f.last().red > 200 && f.last().green < 30)
            }
        }
    }
}

/** What lies over a video that fills the window: there while somebody is, read on glass, gone with nobody at the mouse. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class SongVideoRestTest : SongVideoRig() {
    @Test fun `with nobody at the mouse the row goes, and it is back at the first touch of anything`() {
        start(words = true)
        ui { videos.show(true) }
        alone()
        play("v1")
        until("no video") { moves() }
        until("no sung line") { findAll(TAG_SUNG).size == 1 }
        // (the way there took its time)
        mouse(PointerEventType.Move, 300f, 300f)
        look("video_line", 0.5f) {}
        assertTrue(card())
        val card = find(TAG_WHOLE_ROW)
        find(TAG_SUNG).let { near("over the row", card.top, it.bottom); near("in the middle", 640f, it.center.x) }
        until("it stays") { !card() }
        look("video_still", 0.5f) {}
        near("the line does not come down", card.bottom - 20f, find(TAG_SUNG).bottom)
        // the mouse, a key, a finger
        for (wake in listOf<() -> Unit>({ mouse(PointerEventType.Move, 320f, 300f) }, { key(Key.ShiftLeft) }, { tap(300f, 200f) })) {
            wake()
            until("it does not come back") { card() }
            until("it does not go again") { !card() }
        }
        // a press on what is not seen only brings it back
        val chip = find(TAG_VIDEO_CHIP).center
        tap(chip.x, chip.y)
        until("nor by a press on it") { card() }
        assertTrue("the hidden button was pressed", videos.on)
        tap(chip.x, chip.y)
        until("the button is dead") { !videos.on }
    }

    @Test fun `it stays while the song stands, beside the lyrics and under an open menu`() {
        start(words = true)
        ui { videos.show(true) }
        alone()
        fun stays(why: String) { look("video_held", 0.3f) {}; Thread.sleep(3000); look("video_held", 0.8f) {}; assertTrue(why, card()) }
        play("v1", playing = false)
        until("no video") { shown().size == 1 }
        stays("gone while the song stands")
        play("v1")
        look("video_held", 0.3f) {}
        val card = find(TAG_WHOLE_ROW)
        findAll(words = app.getString(R.string.pc_more)).first { it.center.y in card.top..card.bottom }.center.let { click(it.x, it.y) }
        until("no menu") { menus.open }
        stays("gone from under its menu")
        key(Key.Escape)
        ui { app.shell.wholeShow(PanelTab.LYRICS) }
        stays("gone beside the lyrics")
    }
}

/** The same over the whole screen, and what it is seen through. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class SongVideoFullTest : SongVideoRig() {
    @Test fun `on the whole screen it has all of it, and both ways out work over it`() {
        var left = false
        ui {
            runCatching { scene.close() }
            val frame = WindowFrame()
            scene = ImageComposeScene(1280, 720, Density(1f), coroutineContext = Dispatchers.Main) {
                PcShell(app, full = true, menus = remember { MenuHost().also { menus = it } }) { WindowTop(frame, filled = false, covers = true, leave = { left = true }) {} }
            }
        }
        start()
        ui { videos.show(true) }
        alone()
        play("v1")
        until("no video") { moves() }
        until("it does not fill the screen") { shown()[0] == Rect(0f, 0f, 1280f, 720f) }
        // (the way there may have taken longer than the card stays: seen at the mouse's moving, and only then gone)
        mouse(PointerEventType.Move, 640f, 300f)
        go(0.5f)
        assertTrue(card())
        until("the card stays") { !card() }
        // (at the video's very top nothing is darker any more)
        assertTrue(look("video_full", 0.4f) { it.colour(640f, 3f).green() })
        for (tag in listOf(TAG_LEAVE, TAG_WHOLE_CLOSE)) {
            find(tag).center.let { at -> mouse(PointerEventType.Move, at.x - 20f, at.y + 20f); look("video_full_near", 0.2f) {}; click(at.x, at.y) }
            look("video_full_left", 0.1f) {}
            assertEquals(tag, true to (tag == TAG_LEAVE), left to app.shell.whole)
        }
    }

    @Test fun `the glass under the sung line follows the moving picture`() {
        start(words = true)
        val bright = Color(240, 240, 240).rgb; val dark = Color(10, 10, 10).rgb
        film = FakeFilm(app, 1280, 720, BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB)) { w, h, ms -> IntArray(w * h) { if (ms % 2000 < 1000) bright else dark } }
        ui { videos = film.into(); videos.show(true) }
        alone()
        play("v1")
        until("no video") { shown().size == 1 && film.sizes.isNotEmpty() }
        // (come in whole: while it fades in, its glass does too, and may be one picture behind)
        go(0.6f)
        until("no sung line") { findAll(TAG_SUNG).size == 1 }
        // (beside its words, within its round end)
        val seen = List(80) { ui { app.shortcuts.heard() }; look("video_glass", 0.034f) { b -> b.colour(200f, 300f).green to find(TAG_SUNG).let { b.colour(it.left + 8f, it.center.y).green } } }
        val light = seen.filter { it.first > 200 }.map { it.second }; val night = seen.filter { it.first < 40 }.map { it.second }
        assertTrue("$seen", light.size > 5 && night.size > 5)
        // (white words are read on it: no lighter than a mid grey)
        assertTrue("$seen", light.all { it in 40..110 } && night.all { it < 25 })
    }

    @Test fun `soft words are read in the row, over and under a white video, a white cover and a yellow one`() {
        for ((name, c) in listOf("white" to Color.WHITE, "yellow" to Color(255, 235, 40))) {
            val still = BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = c; fillRect(0, 0, 1280, 720); dispose() } }
            film = FakeFilm(app, 1280, 720, still, FakeFilm.of(c.rgb))
            ui { videos = film.into(); videos.show(true); app.shell.whole(true) }
            // ("a…" is no video: its cover stands there)
            for (id in listOf("v$name", "a$name")) {
                play(id)
                until("no cover") { app.art.ready.value[app.store.value.track!!.id]?.sheet != null }
                if (id[0] == 'v') until("no video") { shown().size == 1 && film.sizes.isNotEmpty() } else until("the video stays") { shown().isEmpty() }
                for (tab in listOf(PanelTab.LYRICS, null)) {
                    ui { if (app.shell.wholeTab != tab) app.shell.wholeShow(PanelTab.LYRICS) }
                    // (somebody is there: with nobody the row goes)
                    repeat(3) { ui { app.shortcuts.heard() }; go(0.4f) }
                    ui { app.shortcuts.heard() }
                    val read = look("video_read_${id}_$tab", 0.1f) { softest(it, find(TAG_WHOLE_ROW)) }
                    assertTrue("$id beside $tab: $read", read >= 4.5)
                }
                ui { if (app.shell.wholeTab == null) app.shell.wholeShow(PanelTab.LYRICS) }
            }
        }
    }
}
