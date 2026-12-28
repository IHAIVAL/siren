package com.oneuibook.siren.next.desktop

import android.content.Context
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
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
import com.oneuibook.siren.next.desktop.design.songClip
import com.oneuibook.siren.next.desktop.screens.settings.CoverRows
import com.oneuibook.siren.next.desktop.screens.settings.Setting
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_CANVAS_CHIP
import com.oneuibook.siren.next.desktop.shell.CardFace
import com.oneuibook.siren.next.desktop.shell.TAG_CARD_PLAYER
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.WholeSpot
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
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

    /** The windows the player was drawn at, dp: the user's, a notebook's, the ROG Ally's, a screen without scaling, a square one, the smallest. */
    private val windows = listOf(1280f to 720f, 1186f to 754f, 1280f to 672f, 1920f to 1080f, 900f to 900f, 760f to 560f)

    @Test fun `picture and card fill the pane in every window`() {
        for ((w, h) in windows) for (side in listOf(true, false)) {
            val at = WholeSpot(w, h, side)
            val told = "$w x $h, beside $side"
            val t = at.tall
            near("$told: the clip's height", h, t.h); near("$told: its top", 0f, t.top); near("$told: its width", at.pane, t.w)
            near("$told: the cover's top", 0f, at.square.top); near("$told: square", at.square.w, at.square.h)
            assertTrue("$told: all of the cover", at.square.left >= -0.1f && at.square.w <= w + 0.1f && at.square.h <= h + 0.1f)
            // (the card: the same small edge at both sides and under it, and what is on it as large as that lets it be)
            for ((what, edge) in listOf("left" to at.cardLeft - t.left, "right" to t.left + t.w - at.cardLeft - at.card, "foot" to h - at.cardTop - at.cardH)) near("$told: the card's $what", 16f, edge)
            assertTrue("$told: ${at.card} x ${at.cardH} at ${at.scale}", at.card / at.scale >= WholeSpot.CARD_MIN && (at.scale == WholeSpot.SCALE_MOST || at.card / at.scale <= WholeSpot.CARD_AT + 0.1f))
            at.print.let { assertTrue("$told: a record ${it.top} to ${it.top + it.h}", it.top >= 43.9f && it.top + it.h <= at.cardTop + 0.1f && it.w > 200f) }
            if (side) {
                near("$told: from the window's side", 0f, t.left); near("$told: the cover's width", at.pane, at.square.w)
                assertTrue("$told: ${at.wordsW} for the lyrics", at.words > at.pane && at.wordsW > 240f && at.words + at.wordsW < w)
            } else near("$told: the middle", w / 2, t.left + t.w / 2)
        }
        // (the user's own window: the numbers they were shown)
        WholeSpot(1280f, 720f, true).let { near("pane", 576f, it.pane); near("card", 544f, it.card); near("card's height", 205f, it.cardH) }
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
        near("left", 0f, at.left); near("top", 0f, at.top); near("foot", 720f, at.bottom); near("width", 576f, at.width)
        assertEquals("the card moved", card, find(TAG_CARD_PLAYER))
        near("not over the card's middle", card.center.x, at.center.x)
        near("nor from its side to its side", at.width - 32f, card.width)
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
        near("height", 720f, tall()[0].height)
    }

    @Test fun `the cover's mirror is under it alone, and nothing is said over it`() {
        val red = File(dir, "red.png").also { ImageIO.write(BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = Color(230, 0, 0); fillRect(0, 0, 64, 64); dispose() } }, "png", it) }
        ui { app.shell.whole(true) }
        ui { app.store.update { it.copy(track = song("t2").copy(artUrl = red.toURI().toString().replace("file:/", "file:///")), playback = it.playback.copy(playing = true)) } }
        until("no cover") { app.art.ready.value[TrackId.of(Source.SPOTIFY, "t2")]?.sheet != null }
        val spot = WholeSpot(1280f, 720f, true)
        val at = spot.square
        // (up to where its last stretch melts into the ground: below)
        val whole = spot.pane - spot.melt - 4
        shot("canvas_cover", 1f).run {
            fun red(x: Float, y: Float) = Color(getColor(x.toInt(), y.toInt())).let { it.red > 215 && it.green < 12 && it.blue < 12 }
            for (y in listOf(200f, 400f)) { assertTrue("the cover at $y", red(whole, y) && red(4f, y)); assertFalse("a mirror beside it at $y", red(at.w + 6, y)) }
            assertTrue("none under it", red(6f, at.h + 12)); assertFalse("a mirror beside that", red(at.w + 6, at.h + 12))
        }
        // (user 12-27: a bubble stood over the cover for as long as the mouse did)
        mouse(PointerEventType.Move, at.w / 2, 300f)
        shot("canvas_cover_rests", 0.9f)
        Thread.sleep(300)
        shot("canvas_cover_rests", 0.3f)
        assertTrue("something is said over the cover", findAll(PcDesk.TAG_TIP).isEmpty())
    }

    /** How bright the row at [y] is, from before the picture melts to past its pane's edge: 0 to 255. */
    private fun Bitmap.row(at: WholeSpot, y: Int) = ((at.pane - at.melt).toInt() - 12..(at.pane + 24).toInt()).map { getColor(it, y) shr 16 and 255 }

    @Test fun `beside the lyrics or the queue the picture melts into their ground, and its edge is no line`() {
        clips.all = Color.WHITE.rgb
        // (white where it melts, black elsewhere: its ground is darker there than it is itself)
        val half = File(dir, "half.png").also { ImageIO.write(BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = Color.WHITE; fillRect(120, 0, 80, 200); dispose() } }, "png", it) }
        fun cover(id: String) = ui { app.store.update { it.copy(track = song(id).copy(artUrl = half.toURI().toString().replace("file:/", "file:///")), playback = it.playback.copy(playing = true)) } }
        val at = WholeSpot(1280f, 720f, true)
        assertTrue("${at.melt}", at.melt > 120f && at.words > at.pane + 40f)
        fun melts(what: String, b: Bitmap) {
            // (also under the darker strip of the upper row, which ends with the picture)
            for (y in listOf(30, 300)) {
                val row = b.row(at, y); val told = "$what at $y: $row"
                if (y == 300) assertTrue(told, row.first() > 240 && row.first() - row.last() > 40)
                assertTrue("a step, $told", row.zipWithNext().all { (l, r) -> kotlin.math.abs(l - r) < 8 })
                // (nothing of it is left at its pane's edge: from there on it is the blurred ground alone)
                assertTrue("a line, $told", row.takeLast(28).zipWithNext().all { (l, r) -> kotlin.math.abs(l - r) <= 2 })
            }
        }
        ui { app.shell.whole(true) }
        for (tab in listOf(PanelTab.LYRICS, PanelTab.QUEUE)) {
            ui { if (app.shell.wholeTab != tab) app.shell.wholeShow(tab) }
            assertEquals(tab, app.shell.wholeTab)
            cover("t2")
            until("no cover") { tall().isEmpty() && app.art.ready.value[TrackId.of(Source.SPOTIFY, "t2")]?.sheet != null }
            melts("the cover beside $tab", shot("canvas_melt_cover_$tab", 1.2f))
            cover("t1")
            until("no clip") { tall().size == 1 }
            melts("the Canvas beside $tab", shot("canvas_melt_clip_$tab", 1.2f))
        }
        ui { Looks.setCanvas(app.prefs, CanvasStore.Mode.OFF) }
        cover("t3")
        until("no moving cover") { findAll(TAG_MOVING).size == 1 }
        melts("the moving cover", shot("canvas_melt_moving", 1.2f))
        // (with nothing beside it the cover is whole from side to side)
        cover("t2")
        ui { app.shell.wholeTab?.let(app.shell::wholeShow) }
        val alone = WholeSpot(1280f, 720f, false).square
        shot("canvas_melt_none", 1.5f).run { fun at(x: Float) = getColor(x.toInt(), 300) shr 16 and 255; assertTrue("${at(alone.left + 4)} ${at(alone.left + alone.w - 4)}", at(alone.left + 4) < 40 && at(alone.left + alone.w - 4) > 240) }
        ui { Looks.setCanvas(app.prefs, CanvasStore.DEFAULT) }
    }

    @Test fun `with its button on the card and a long title the figures are all there, whatever the device's name`() {
        ui { app.shell.whole(true) }
        play("t1")
        until("no clip") { tall().size == 1 }
        val q = Quality("FLAC", 0, 24, 44.1f)
        for (name in listOf("승원의 Tab S10+", "승원의 갤럭시 북4 프로 360 (거실)")) {
            val long = song("t1").copy(title = "ポップス (Prod. n-buna from ヨルシカ)", artist = "Jeremy Quartus, n-buna", album = "ポップス (Prod. n-buna from ヨルシカ)")
            ui { Quality.ofSpotify = { q }; app.store.update { it.copy(track = long, fileQuality = q, output = OutputDevice("b", name, OutputDevice.Kind.SIREN)) } }
            for ((w, h) in listOf(1920 to 1028, 1186 to 754, 853 to 480)) {
                ui { runCatching { scene.close() }; scene = window(w, h) }
                shot("canvas_card_$w", 0.8f)
                val card = find(TAG_CARD_PLAYER); val all = parts(TAG_CARD_PLAYER)
                assertEquals("$w $name", listOf("FLAC 24bit/44.1kHz"), all.map { it.first }.filter { "FLAC" in it })
                assertEquals("$w $name", 1, findAll(TAG_CANVAS_CHIP).size)
                assertTrue("$w $name: $all", all.all { it.second.left >= card.left && it.second.right <= card.right && it.second.bottom <= card.bottom })
                for ((i, a) in all.withIndex()) for (b in all.drop(i + 1)) a.second.intersect(b.second).let { x -> assertFalse("$w $name: $a over $b", x.width > 1f && x.height > 1f) }
            }
        }
    }

    @Test fun `soft words are read on both glasses over a white Canvas`() {
        clips.all = Color.WHITE.rgb
        ui { app.shell.whole(true) }
        play("t1")
        until("no clip") { tall().size == 1 && shot("canvas_white", 0.6f).getColor(200, 200) == Color.WHITE.rgb }
        for (f in listOf(CardFace.GLASS, CardFace.GLOW)) {
            ui { CardFace.set(app.prefs, f) }
            val read = softest(shot("canvas_white_${f.key}", 0.8f), find(TAG_CARD_PLAYER))
            println("glass: Canvas $f $read")
            assertTrue("$f: $read", read >= 4.5)
        }
        ui { CardFace.set(app.prefs, CardFace.GLASS) }
    }

    @Test fun `the button on the card and in the panel turns every song's Canvas off and on`() {
        ui { app.shell.whole(true) }
        play("t2")
        shot("canvas_chip_none", 0.6f)
        assertTrue("on a song that has none", findAll(TAG_CANVAS_CHIP).isEmpty())
        play("t1")
        until("no clip") { tall().size == 1 && findAll(TAG_CANVAS_CHIP).size == 1 }
        val card = find(TAG_CARD_PLAYER)
        assertTrue("${find(TAG_CANVAS_CHIP)} in $card", find(TAG_CANVAS_CHIP).let { it.left > card.center.x && it.bottom < card.center.y })
        press(TAG_CANVAS_CHIP)
        until("it does not go") { tall().isEmpty() }
        assertEquals(CanvasStore.Mode.OFF, Looks.canvas)
        assertEquals("the card moved", card, find(TAG_CARD_PLAYER))
        // (nobody asks now whether a new song has one: the way back is there all the same, but not where it is known to have none)
        play("t4")
        until("no way back") { findAll(TAG_CANVAS_CHIP).size == 1 }
        play("t2")
        until("one for a song without") { findAll(TAG_CANVAS_CHIP).isEmpty() }
        play("t1")
        ui { app.shell.whole(false); app.shell.open(PanelTab.NOW) }
        until("none in the panel") { findAll(TAG_CANVAS_CHIP).size == 1 }
        press(TAG_CANVAS_CHIP)
        until("it does not come back") { tall().size == 1 }
        assertEquals(CanvasStore.DEFAULT, Looks.canvas)
        // (one song's cover shown instead: the button brings its clip back)
        ui { app.canvas.showCover(TrackId.of(Source.SPOTIFY, "t1"), true) }
        until("the cover is not shown") { tall().isEmpty() }
        press(TAG_CANVAS_CHIP)
        until("nor back by the button") { tall().size == 1 }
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
}
