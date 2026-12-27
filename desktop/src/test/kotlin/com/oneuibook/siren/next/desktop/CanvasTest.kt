package com.oneuibook.siren.next.desktop

import android.content.Context
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.CanvasRecord
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipBands
import com.oneuibook.siren.next.art.ClipColors
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.core.ffi.MotionFile
import com.oneuibook.siren.next.desktop.design.ClipFit
import com.oneuibook.siren.next.desktop.design.TAG_MOVING
import com.oneuibook.siren.next.desktop.design.TAG_TALL
import com.oneuibook.siren.next.desktop.design.pressed
import com.oneuibook.siren.next.desktop.design.songClip
import com.oneuibook.siren.next.desktop.screens.settings.CoverRows
import com.oneuibook.siren.next.desktop.screens.settings.Setting
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_CARD_PLAYER
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.WholeSpot
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.awt.Color
import java.awt.EventQueue
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.jetbrains.skia.Bitmap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spotify's Canvas in the place the user chose (docs/PC_FEATURES_PLAN.md 6), kept from an earlier start; the decoder is made up ([FakeClips]). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class CanvasTest : PcWindowRig() {
    private val clips = FakeClips(270, 480)

    /** "t1" has a clip whose first picture is blue at its left, red at its right; "t2" has none, "t3" one of Apple's too. */
    override fun before() {
        MediaClips.engine = clips
        MediaClips.rest = false
        val c = Context(File(dir, "app/app"))
        val kept = File(c.cacheDir, CanvasStore.DIR).apply { mkdirs() }
        val now = System.currentTimeMillis()
        val record = CanvasRecord(File(c.filesDir, CanvasStore.RECORD).apply { parentFile.mkdirs() })
        for (id in listOf("t1", "t3", "t4")) {
            File(kept, "$id.mp4").writeText("a clip")
            ImageIO.write(sides(270, 480), "jpg", File(kept, "$id.jpg"))
            record.put(id, CanvasStore.Rec(true, 270, 480, now, 0, 0, "none", ClipBands.RULES))
        }
        record.none("t2", now)
        val moving = File(c.cacheDir, MotionStore.DIR).apply { mkdirs() }
        File(moving, "77.mp4").writeText("a clip")
        ImageIO.write(sides(200, 200), "jpg", File(moving, "77.jpg"))
        MotionFile.open(File(c.filesDir, MotionStore.RECORD).path).use { it.putAlbumOf(TrackId.of(Source.SPOTIFY, "t3").value, "77", now); it.putCover("77", 200, 200, now) }
    }

    private fun sides(w: Int, h: Int) = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
        createGraphics().run { color = Color(20, 40, 220); fillRect(0, 0, w / 2, h); color = Color(220, 30, 20); fillRect(w / 2, 0, w - w / 2, h); dispose() }
    }

    @After fun noClips() { MediaClips.engine = null; MediaClips.rest = false }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun song(id: String) = Track(TrackId.of(Source.SPOTIFY, id), "노래 $id", "가수", "앨범", 200_000)
    private fun play(id: String) = ui { app.store.update { it.copy(track = song(id), upNext = emptyList(), playback = it.playback.copy(playing = true)) } }
    private fun Bitmap.clipAt(at: Rect) = FakeClips.number(getColor(at.center.x.toInt(), at.center.y.toInt()))
    private fun until(what: String, there: () -> Boolean) { shotUntil("canvas_wait", there); assertTrue("$what: ${MediaClips.report()}, ${app.canvas.lastSkip}", there()) }
    private fun tall() = findAll(TAG_TALL)
    private fun near(what: String, want: Float, got: Float) = assertEquals(what, want, got, 1f)

    @Test fun `it stands as high as the window under the upper row, on the cover's axis`() {
        // (the numbers the user saw: docs/PC_FEATURES_PLAN.md 6.1)
        for ((w, h, clip) in listOf(Triple(1186f, 754f, 399f to 710f), Triple(1280f, 672f, 353f to 628f))) for (side in listOf(true, false)) {
            val at = WholeSpot(w, h, side)
            val t = at.tall(9f / 16f)
            near("width", clip.first, t.w); near("height", clip.second, t.h); near("top", 44f, t.top)
            near("axis", at.left + at.cover / 2, t.left + t.w / 2)
            if (!side) near("middle", w / 2, t.left + t.w / 2)
            // (a wide one as far as the card, a longer one no narrower)
            near("wide", at.card, at.tall(1f).w); near("long", t.w, at.tall(9f / 20f).w)
        }
    }

    @Test fun `it fills its place, what is too much cut alike and the file's black bands outside`() {
        fun fit(c: Clip, w: Float, h: Float) = ClipFit(c, w, h).let { listOf(it.left, it.top, it.w, it.h) }
        val f = File("x")
        assertEquals(listOf(0f, 0f, 360f, 640f), fit(Clip(f, 720, 1280), 360f, 640f))
        assertEquals(listOf(-140f, 0f, 640f, 640f), fit(Clip(f, 100, 100), 360f, 640f))
        assertEquals(listOf(0f, -80f, 360f, 800f), fit(Clip(f, 720, 1600), 360f, 640f))
        assertEquals(listOf(0f, -100f, 400f, 800f), fit(Clip(f, 400, 800, ClipBands.Cut(100, 100)), 400f, 600f))
    }

    @Test fun `the phone's order holds`() {
        val id = TrackId.of(Source.SPOTIFY, "a")
        val canvas = Clip(File("c"), 9, 16); val apple = Clip(File("a"), 1, 1, onCover = true); val mine = Clip(File("m"), 1, 1, onCover = true)
        fun of(c: Clip) = mapOf(id to c)
        fun shown(m: Map<TrackId, Clip> = emptyMap(), hide: Set<TrackId> = emptySet(), covered: Set<TrackId> = emptySet()) = songClip(id, of(canvas), of(apple), m, hide, covered)
        assertSame(canvas, shown())
        assertSame(mine, shown(of(mine)))
        assertNull(shown(hide = setOf(id)))
        assertNull(shown(of(mine), covered = setOf(id)))
        ui { Looks.setCanvas(app.prefs, CanvasStore.Mode.OFF) }
        assertSame(apple, shown())
        ui { Looks.setCanvas(app.prefs, CanvasStore.DEFAULT) }
    }

    @Test fun `over the whole window it stands behind the card, which stays where it was`() {
        ui { app.shell.whole(true) }
        play("t2")
        shot("canvas_none", 1.5f)
        assertTrue(tall().isEmpty())
        val card = find(TAG_CARD_PLAYER)
        play("t1")
        until("no clip over the whole window") { tall().size == 1 && shot("canvas_whole", 0.6f).clipAt(tall()[0]) >= 0 }
        val at = tall()[0]
        near("top", 44f, at.top); near("foot", 720f, at.bottom); near("width", 676f * 9 / 16, at.width)
        assertEquals("the card moved", card, find(TAG_CARD_PLAYER))
        near("not over the card's middle", card.center.x, at.center.x)
        // (its mirror: at its left the left edge goes on, blue, at its right the right one, red)
        until("no mirror") { shot("canvas_mirror", 0.2f).run { Color(getColor((at.left - 5).toInt(), 300)).let { it.blue > 2 * it.red && it.blue > 2 * it.green } && Color(getColor((at.right + 5).toInt(), 300)).let { it.red > 2 * it.blue && it.red > 2 * it.green } } }
        // drawn no larger than it stands
        assertTrue("${clips.sizes.distinct()}", clips.sizes.all { it.first <= 270 && it.second <= 480 })
        // the next song has none: the cover is back, and nothing moved
        play("t2")
        until("it stays") { tall().isEmpty() }
        assertEquals(card, find(TAG_CARD_PLAYER))
        until("it plays on") { clips.open.get() == 0 }
    }

    @Test fun `with the lyrics shut it stands in the middle of the window`() {
        ui { app.shell.whole(true); app.shell.wholeTab?.let(app.shell::wholeShow) }
        play("t1")
        until("no clip") { tall().size == 1 }
        near("middle", 640f, tall()[0].center.x)
        near("height", 676f, tall()[0].height)
    }

    @Test fun `in the panel it is as wide as that, and what comes next goes on under it`() {
        ui { app.shell.open(PanelTab.NOW) }
        play("t2")
        shot("canvas_panel_none", 1f)
        val panel = find(TAG_PANEL)
        val title = find(words = "노래 t2") { it.boundsInRoot.left >= panel.left }
        play("t1")
        until("no clip in the panel") { tall().size == 1 && shot("canvas_panel", 0.6f).clipAt(tall()[0]) >= 0 }
        val at = tall()[0]
        near("width", panel.width - 24f, at.width)
        assertTrue("$at", at.height > at.width && at.height < at.width * 16 / 9 + 1f)
        // (its names stand right under it, as under a cover)
        val name = find(words = "노래 t1") { it.boundsInRoot.left >= panel.left }
        assertTrue("$name under $at", name.top - at.bottom in 8f..16f)
        near("the names' left", title.left, name.left)
        assertTrue(name.top > title.top)
        // (under the whole window's it stands still)
        ui { app.shell.whole(true) }
        until("not one alone moves") { MediaClips.open.count { it.on } == 1 }
        ui { app.shell.whole(false) }
        play("t2")
        until("it stays") { tall().isEmpty() }
        shot("canvas_panel_back", 0.5f)
        assertEquals("the names are not back", title, find(words = "노래 t2") { it.boundsInRoot.left >= panel.left })
    }

    /** What stands at [x], [y] in every frame of [seconds]: how much of the cover's red and of the clip's green, 0 to 1. */
    private fun frames(seconds: Float, x: Float, y: Float, each: () -> Unit = {}): List<Pair<Float, Float>> = List((seconds * 30).toInt()) {
        val c = Color(shot("canvas_frame", 0.034f).getColor(x.toInt(), y.toInt()))
        each()
        c.red / 230f to c.green / 220f
    }

    @Test fun `cover and clip become each other without a jump or a flash`() {
        clips.still = true
        val red = File(dir, "red.png").also { ImageIO.write(BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = Color(230, 0, 0); fillRect(0, 0, 64, 64); dispose() } }, "png", it) }
        fun turn(cover: Boolean) = ui { app.canvas.showCover(TrackId.of(Source.SPOTIFY, "t1"), cover) }
        fun smooth(where: String, f: List<Pair<Float, Float>>, toClip: Boolean) {
            val told = "$where, ${if (toClip) "to the clip" else "to the cover"}: " + f.joinToString { "%.2f+%.2f".format(it.first, it.second) }
            val (going, coming) = f.map { if (toClip) it.first else it.second } to f.map { if (toClip) it.second else it.first }
            assertTrue("it does not get there, $told", going.last() < 0.05f && coming.last() > 0.9f)
            assertTrue("it turns back, $told", going.zipWithNext().all { (a, b) -> b <= a + 0.03f } && coming.zipWithNext().all { (a, b) -> b >= a - 0.03f })
            assertTrue("it jumps, $told", coming.zipWithNext().all { (a, b) -> b - a < 0.4f })
            assertTrue("what is behind them flashes, $told", f.all { (r, g) -> r + g > 0.75f })
        }
        ui { app.store.update { it.copy(track = song("t1").copy(artUrl = red.toURI().toString().replace("file:/", "file:///")), playback = it.playback.copy(playing = true)) } }
        ui { app.shell.open(PanelTab.NOW) }
        until("no cover") { app.art.ready.value[TrackId.of(Source.SPOTIFY, "t1")]?.sheet != null && tall().size == 1 }
        shot("canvas_frames", 1f)
        val panel = find(TAG_PANEL)
        val names = ArrayList<Float>()
        val name = { names += find(words = "노래 t1") { it.boundsInRoot.left >= panel.left }.top; Unit }
        for (whole in listOf(false, true)) {
            ui { app.shell.whole(whole) }
            shot("canvas_frames", 1f)
            val at = tall().last()
            val x = at.center.x; val y = at.top + 120f
            val where = if (whole) "over the whole window" else "in the panel"
            for (cover in listOf(true, false)) {
                names.clear()
                turn(cover)
                smooth(where, frames(1f, x, y) { if (!whole) name() }, !cover)
                if (!whole) {
                    val far = kotlin.math.abs(names.last() - names.first())
                    val steps = names.zipWithNext { a, b -> if (cover) a - b else b - a }
                    assertTrue("the names jump: $names", far > 100f && steps.all { it > -1f && it < far * 0.4f })
                }
            }
        }
    }

    @Test fun `its names are seen under it in a window of any height, and stand alike for every title`() {
        for (tall in listOf(480, 672, 989)) {
            ui { runCatching { scene.close() }; scene = window(1280, tall); app.shell.open(PanelTab.NOW) }
            play("t1")
            until("no clip in the panel") { tall().size == 1 }
            shot("canvas_low", 0.6f)
            val panel = find(TAG_PANEL)
            fun name(words: String) = find(words = words) { it.boundsInRoot.left >= panel.left }
            fun quality() = findAll(words = "Spotify").first { it.left >= panel.left }
            val at = tall()[0]
            val one = name("노래 t1")
            assertTrue("$one under $at", one.top - at.bottom in 8f..16f)
            // (the window's own bounds are cut to what is seen: all of the line is)
            assertTrue("${quality()} in $panel", quality().bottom < panel.bottom && quality().height > 10f)
            near("the clip's middle", panel.center.x, at.center.x)
            // whole where there is room, else cut at head and foot, no wider than 3:4
            if (tall == 989) near("whole", at.width * 16 / 9, at.height) else assertTrue("$at", at.width / at.height < 0.76f)
            val long = "아주 긴 제목이라 두 줄이 되는 노래 하나 그리고 조금 더"
            ui { app.store.update { it.copy(track = song("t1").copy(title = long)) } }
            shot("canvas_low_long", 0.6f)
            assertEquals("a long title moves the clip", at, tall()[0])
            near("nor itself", one.top, name(long).top)
            assertTrue("${name(long)} is of one line", name(long).height > one.height * 1.5f)
            assertTrue("${quality()} in $panel", quality().bottom < panel.bottom && quality().height > 10f)
        }
    }

    @Test fun `the menu shows this song's cover and the switch everybody's`() {
        ui { app.shell.whole(true) }
        play("t1")
        until("no clip") { tall().size == 1 }
        val colours = app.store.value.palette
        val more = app.getString(R.string.pc_more)
        fun choose(entry: Int) {
            // (the card's own ⋯)
            val card = find(TAG_CARD_PLAYER)
            findAll(words = more).first { it.center.y in card.top..card.bottom }.center.let { click(it.x, it.y) }
            shot("canvas_menu", 0.5f)
            press(words = app.getString(entry))
            shot("canvas_menu", 0.6f)
        }
        choose(R.string.canvas_show_cover)
        until("the cover is not shown") { tall().isEmpty() }
        play("t3")
        until("the next song has it too") { tall().size == 1 }
        play("t1")
        until("it does not stay with the song") { tall().isEmpty() }
        choose(R.string.canvas_show_clip)
        until("nor back") { tall().size == 1 }
        val switch = CoverRows(app).single().all.first { it.name == R.string.pc_canvas } as Setting.Turn
        assertTrue(switch.on())
        ui { switch.turn(false) }
        until("the switch does nothing") { tall().isEmpty() }
        assertFalse(switch.on())
        // (an artist's moving photo goes by it too, whatever the covers do)
        assertTrue(Looks.appleMotion)
        assertFalse(MediaClips.fetch("https://mvod.itunes.apple.com/itunes-assets/photo.mp4", File(dir, "photo.mp4")))
        // (a song that came meanwhile has its clip as soon as it is on again)
        play("t4")
        shot("canvas_off", 0.5f)
        assertTrue(tall().isEmpty())
        ui { switch.turn(true) }
        until("nor on") { tall().size == 1 }
        play("t1")
        until("nor for the first") { tall().size == 1 }
        assertEquals(colours, app.store.value.palette)
    }

    @Test fun `where both are there it is the Canvas, and without it Apple's in the cover's place`() {
        ui { app.shell.whole(true) }
        play("t3")
        until("neither") { app.motion.ready.value.isNotEmpty() && tall().size == 1 }
        shot("canvas_both", 0.5f)
        assertTrue(findAll(TAG_MOVING).isEmpty())
        // (the colours are its pictures', all made into one, as on the phone)
        until("no colours of its own") { app.store.value.palette == ClipColors.ready.value[File(app.cacheDir, "${CanvasStore.DIR}/t3.mp4").path] }
        ui { Looks.setCanvas(app.prefs, CanvasStore.Mode.OFF) }
        until("Apple's does not come in its stead") { tall().isEmpty() && findAll(TAG_MOVING).size == 1 }
        ui { Looks.setCanvas(app.prefs, CanvasStore.DEFAULT) }
    }

    @Test fun `its mirror is made of what is seen of it`() {
        val f = File(dir, "m.jpg")
        ImageIO.write(sides(200, 400), "jpg", f)
        val c = Clip(File(dir, "m.mp4"), 200, 400, ClipBands.Cut(50, 50))
        val all = pressed(c, 1f, 1f)!!
        assertEquals(all.width, all.height)
        assertTrue(Color(all.getPixel(5, 5)).blue > 180 && Color(all.getPixel(all.width - 5, 5)).red > 180)
        assertNotEquals(0, all.getPixel(5, all.height - 1))
        assertFalse(pressed(Clip(File(dir, "none.mp4"), 200, 400), 1f, 1f) != null)
    }
}
