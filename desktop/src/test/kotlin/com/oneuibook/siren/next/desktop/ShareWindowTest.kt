package com.oneuibook.siren.next.desktop

import android.content.Context
import android.widget.Toast
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.browse.ShareSung
import com.oneuibook.siren.next.core.ffi.MotionFile
import com.oneuibook.siren.next.desktop.app.FileWindows
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.share.FilmEngine
import com.oneuibook.siren.next.desktop.share.FilmStrip
import com.oneuibook.siren.next.desktop.share.ShareOut
import com.oneuibook.siren.next.desktop.share.TAG_SHARE_FILE
import com.oneuibook.siren.next.desktop.share.TAG_SHARE_ROW
import com.oneuibook.siren.next.desktop.share.TAG_SHARE_SOUND
import com.oneuibook.siren.next.desktop.share.TAG_SHARE_WINDOW
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_LYRICS
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.share.ClipTimes
import com.oneuibook.siren.next.share.FilmSound
import com.oneuibook.siren.next.share.ShareCard
import com.oneuibook.siren.next.share.Stretch
import com.oneuibook.siren.next.share.TAG_SHARE_SHOT
import com.oneuibook.siren.next.state.Track
import com.sun.jna.Pointer
import java.awt.EventQueue
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import org.jetbrains.skia.Bitmap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lyrics and songs shared from the PC (docs/PC_FEATURES_PLAN.md 5.7): from where, what is chosen, and what comes out at the other end. */
class ShareWindowTest : PcWindowRig() {
    /** Windows' encoder made up: what was asked for and the times of the pictures. Its files are their times. */
    private class Films(private val slow: Long = 0) : FilmEngine {
        val asked = CopyOnWriteArrayList<List<Int>>()
        /** What each was to sound with; null: nothing. */
        val sounds = CopyOnWriteArrayList<FilmSound?>()
        val times = CopyOnWriteArrayList<Long>()
        /** The colour of each picture at [spot]. */
        val colours = CopyOnWriteArrayList<Int>()
        @Volatile var spot = 540 to 100
        @Volatile var broken = false
        override fun start(to: File, w: Int, h: Int, fps: Int, bits: Int, whole: Int, sound: FilmSound?): FilmStrip {
            if (broken) throw IOException("no encoder")
            asked += listOf(w, h, fps, bits, whole)
            sounds += sound
            times.clear(); colours.clear()
            to.writeText("")
            return object : FilmStrip {
                override fun add(at: Long, pitch: Int, us: Long, forUs: Long) {
                    if (slow > 0) Thread.sleep(slow)
                    times += us
                    colours += Pointer(at).getInt(spot.second.toLong() * pitch + spot.first * 4L)
                }
                override fun end() = to.writeText("film of ${times.size}")
                override fun close() {}
            }
        }
    }

    private val films = Films()
    private val clips = FakeClips()
    private val given = CopyOnWriteArrayList<Transferable>()
    private val saves = CopyOnWriteArrayList<String>()
    /** Where the user says to save; null: they shut that window. */
    @Volatile private var to: File? = null

    /** "Harbour" is album 77 of Apple's, whose cover moves; "雨の日" none of Apple's. */
    override fun before() {
        MediaClips.engine = clips
        val c = Context(File(dir, "app/app"))
        val kept = File(c.cacheDir, MotionStore.DIR).apply { mkdirs() }
        File(kept, "77.mp4").writeText("a clip")
        ImageIO.write(BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB), "jpg", File(kept, "77.jpg"))
        val now = System.currentTimeMillis()
        MotionFile.open(File(c.filesDir, MotionStore.RECORD).apply { parentFile.mkdirs() }.path).use { r ->
            r.putAlbumOf(MotionStore.pageKey(MotionStore.localAlbum("가수 2", "Harbour")), "77", now)
            r.putAlbumOf(MotionStore.pageKey(MotionStore.localAlbum("가수 3", "雨の日")), "", now)
            r.putCover("77", 200, 200, now)
        }
    }

    @After fun noClips() { MediaClips.engine = null; Toast.shown = {} }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun words(id: Int, vararg with: Any) = app.getString(id, *with)
    private fun until(what: String, there: () -> Boolean) { shotUntil("share_wait", there); assertTrue("$what: ${app.report().lines().filter { it.startsWith("share") }}", there()) }

    private fun ready(engine: FilmEngine? = films) {
        songs()
        ui {
            app.films = engine
            app.shareOut.clipboard = { given += it }
            app.windows = object : FileWindows {
                override fun open(title: String, kind: String, ends: List<String>, many: Boolean) = emptyList<File>()
                override fun save(title: String, name: String, kind: String, end: String): File? { saves += "$name|$end"; return to }
            }
        }
    }

    /** A song's lyrics to share, [n] lines of a second each, the third chosen. */
    private fun lyrics(n: Int = 10, of: String? = null, timed: Boolean = true) {
        val lines = List(n) { i -> ShareLine("노래의 ${i + 1}번째 줄", if (i % 2 == 0) "line ${i + 1}" else null, if (!timed) null else ShareSung(i * 1000L, listOf(LyricsTimeline.Span(4, i * 1000L, i * 1000L + 400), LyricsTimeline.Span(9, i * 1000L + 400, i * 1000L + 900)))) }
        val file = of?.let(::first)
        ui { app.sharing = ShareJob("노래: 하나", "가수", null, lines = lines, at = 2, song = file?.let(::track), file = file) }
        until("no pictures") { shown().isNotEmpty() && enabled(R.string.pc_share_save) }
    }
    private fun first(album: String) = app.library.songs.first { it.album == album }
    /** (which of an album's songs is the first is up to the scan) */
    private fun disk(s: LocalSong) = File(dir, "music").walk().first { it.name.endsWith(" ${s.title}.wav") }
    private fun track(s: LocalSong) = Track(com.oneuibook.siren.next.state.TrackId("local:${s.id}"), s.title, s.artist, s.album, s.durationMs)
    /** [own]: shared as the file it is. */
    private fun song(album: String, own: Boolean = false) {
        val s = first(album)
        ui { app.sharing = ShareJob(s.title, s.artist, null, link = "https://example.com/x", song = track(s), file = s.takeIf { own }) }
        until("no pictures") { shown().isNotEmpty() && enabled(R.string.pc_share_save) }
    }

    private fun shown() = ShareCard.Look.entries.filter { findAll("$TAG_SHARE_SHOT:${it.name.lowercase()}").isNotEmpty() }
    private fun look(l: ShareCard.Look) = "$TAG_SHARE_SHOT:${l.name.lowercase()}"
    private fun enabled(id: Int): Boolean {
        // (one that is off takes no press)
        return findAll(words = words(id)) { n -> n.parent?.config?.getOrNull(SemanticsActions.OnClick) != null }.isNotEmpty()
    }
    private fun selected(tag: String) = findAll(tag) { it.config.getOrNull(SemanticsProperties.Selected) == true }.isNotEmpty()
    private fun files(t: Transferable) = (t.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).map { it as File }
    private fun file(t: Transferable) = files(t).single()
    private fun boxes() = listOf(TAG_SHARE_SOUND, TAG_SHARE_FILE).filter { findAll(it).isNotEmpty() }
    private fun copied(n: Int): Transferable {
        until("nothing to copy") { enabled(R.string.pc_share_copy) }
        press(words = words(R.string.pc_share_copy))
        until("nothing on the clipboard") { given.size == n }
        return given[n - 1]
    }

    @Test fun `a song's own share opens it, with a picture and without a film where nothing moves`() {
        ready()
        song("雨の日")
        shot("share_song", 1f)
        assertEquals(1, findAll(TAG_DIALOG).size)
        assertTrue("lines of a song", findAll("$TAG_SHARE_ROW:0").isEmpty())
        assertTrue("a film of nothing", findAll(words = words(R.string.share_kind_video)).isEmpty())
        assertEquals("a song that is no file of the user's", emptyList<String>(), boxes())
        // the picture, as the file and as a picture
        press(words = words(R.string.pc_share_copy))
        until("nothing on the clipboard") { given.size == 1 }
        val f = file(given[0])
        assertEquals("가수 3 - ${app.library.songs.first { it.album == "雨の日" }.title}.png", f.name)
        val file = ImageIO.read(f)
        assertEquals(ShareCard.W, file.width)
        val seen = given[0].getTransferData(DataFlavor.imageFlavor) as BufferedImage
        assertEquals(file.width to file.height, seen.width to seen.height)
        assertFalse("see-through", seen.colorModel.hasAlpha())
        for (x in 0 until file.width step 97) for (y in 0 until file.height step 97) assertEquals(file.getRGB(x, y), seen.getRGB(x, y))
        assertEquals("the window stays", 1, findAll(TAG_DIALOG).size)
        click(20f, 360f)
        until("it does not shut") { app.sharing == null && findAll(TAG_DIALOG).isEmpty() }
    }

    @Test fun `a picture is saved where the user says, and nowhere if they do not`() {
        ready()
        lyrics()
        press(words = words(R.string.pc_share_save))
        until("not asked") { saves.size == 1 && enabled(R.string.pc_share_save) }
        // (Windows has no room for ":" in a name)
        assertEquals("가수 - 노래 하나.png|png", saves[0])
        val at = File(dir, "out.png").also { it.writeText("old") }
        to = at
        press(words = words(R.string.pc_share_save))
        until("not saved") { at.length() > 1000 && enabled(R.string.pc_share_save) }
        assertEquals(ShareCard.W, ImageIO.read(at).width)
        assertEquals(listOf("out.png"), dir.list()!!.filter { it.startsWith("out") })
        // a place that cannot be written says so
        to = File(at, "here.png")
        press(words = words(R.string.pc_share_save))
        until("said nothing") { app.shareOut.says.isNotEmpty() }
        assertFalse("a name in the report", "here.png" in app.report())
    }

    @Test fun `lines, look, shape and translation are chosen with everything in sight`() {
        ready()
        lyrics()
        shot("share_lyrics", 1f)
        assertTrue(selected("$TAG_SHARE_ROW:2"))
        press("$TAG_SHARE_ROW:3"); press("$TAG_SHARE_ROW:1")
        until("not chosen") { selected("$TAG_SHARE_ROW:1") && selected("$TAG_SHARE_ROW:3") }
        find(words = "3 / 8")
        for (i in listOf(0, 4, 5, 6, 7)) press("$TAG_SHARE_ROW:$i")
        until("eight are full") { findAll(words = "8 / 8").isNotEmpty() }
        assertNull("said before a ninth is asked for", app.said)
        // (as the app starts it: PcApp.begin)
        Toast.shown = { app.browse.menu.say(it) }
        press("$TAG_SHARE_ROW:8")
        val refused = words(R.string.share_lines_full, ShareJob.MOST)
        until("a ninth is not refused aloud") { app.said == refused && findAll(words = refused).isNotEmpty() }
        // (over the window, where it can be read)
        val said = findAll(words = refused).single()
        fun letters(b: Bitmap) = (said.left.toInt() until said.right.toInt()).flatMap { x -> (said.top.toInt() until said.bottom.toInt()).map { y -> b.getColor(x, y) } }
        val with = letters(shot("share_lyrics_full", 0.5f))
        Thread.sleep(2_100)
        val without = letters(shot("share_lyrics_after", 0.5f))
        assertTrue("under the window", with.zip(without).count { (a, b) -> a != b } > 200)
        assertFalse("a ninth line", selected("$TAG_SHARE_ROW:8"))
        until("no pictures of eight") { enabled(R.string.pc_share_copy) }
        val card = find(look(ShareCard.Look.GLASS))
        press(words = words(R.string.share_story))
        until("no story") { find(look(ShareCard.Look.GLASS)).let { it.height / it.width > card.height / card.width + 0.1f } && enabled(R.string.pc_share_copy) }
        press(look(ShareCard.Look.GLASS))
        shot("share_story", 0.6f)
        assertTrue(selected(look(ShareCard.Look.GLASS)))
        press(words = words(R.string.pc_share_copy))
        until("nothing on the clipboard") { given.size == 1 }
        assertEquals(ShareCard.STORY_H, ImageIO.read(file(given[0])).height)
        // with no line there is nothing to share
        for (i in 0..7) press("$TAG_SHARE_ROW:$i")
        until("shared without a line") { !enabled(R.string.pc_share_copy) }
        // the look is kept for the next time
        ui { app.sharing = null }
        shot("share_shut", 0.6f)
        lyrics()
        assertTrue(selected(look(ShareCard.Look.GLASS)))
    }

    @Test fun `a click with Shift takes all the lines from the one before it`() {
        ready()
        lyrics()
        fun on() = (0..8).filter { findAll("$TAG_SHARE_ROW:$it").isNotEmpty() && selected("$TAG_SHARE_ROW:$it") }
        fun shift(i: Int) = find("$TAG_SHARE_ROW:$i").center.let { click(it.x, it.y, shift = true) }
        // from the line it was opened with, then from the one clicked last, up or down
        shift(4); until("not the run") { on() == listOf(2, 3, 4) }
        shot("share_lyrics_run", 1f)
        press("$TAG_SHARE_ROW:3"); until("not off") { on() == listOf(2, 4) }
        shift(0); until("not upwards") { on() == listOf(0, 1, 2, 3, 4) }
        // no more than fit, the nearest first; that is said. The next click is one line again
        press("$TAG_SHARE_ROW:4"); press("$TAG_SHARE_ROW:0"); until("not off") { on() == listOf(1, 2, 3) }
        press("$TAG_SHARE_ROW:1"); press("$TAG_SHARE_ROW:0")
        shift(8); until("not eight") { on() == (0..7).toList() }
        until("not said") { app.said == words(R.string.share_lines_full, ShareJob.MOST) }
        press("$TAG_SHARE_ROW:7"); until("more than one") { on() == (0..6).toList() }
    }

    // (user 12-27 "가사 공유 새 창 엄청 버벅이네": three files at once after every line clicked, while the window was drawn)
    @Test fun `files for dragging wait until nothing is changed any more, and a copy does not wait for them`() {
        ready()
        fun made() = File(app.cacheDir, "share").walk().count { it.name.endsWith(".png") }
        ui { app.shareOut.settled = 600_000 }
        lyrics()
        for (i in listOf(3, 4, 5)) {
            press("$TAG_SHARE_ROW:$i")
            until("no pictures of it") { selected("$TAG_SHARE_ROW:$i") && enabled(R.string.pc_share_copy) }
        }
        shot("share_quick", 1f)
        assertEquals("made for nobody", 0, made())
        assertEquals(ShareCard.W, ImageIO.read(file(copied(1))).width)
        assertEquals("the one that is copied", 1, made())
        ui { app.shareOut.settled = 0 }
        press("$TAG_SHARE_ROW:6")
        until("not all of them can be dragged") { made() == 1 + shown().size }
        shot("share_quick_after", 0.6f)
        assertEquals("made once", 1 + shown().size, made())
    }

    @Test fun `films ask for a picture of the window when their next one is due, not at every one of the screen's`() {
        ready()
        lyrics()
        press(words = words(R.string.share_kind_video))
        until("no film to make") { enabled(R.string.pc_share_copy) }
        shot("share_films", 1.5f)
        fun asks(): Boolean { var on = false; repeat(3) { ui {} }; ui { on = scene.hasInvalidations() }; return on }
        // (the scene's time is not the clock's: now and then the next one is due at once)
        val again = (1..100).count {
            val until = System.nanoTime() + 1_000_000_000
            while (!asks()) { assertTrue("they stand still", System.nanoTime() < until); Thread.sleep(2) }
            pass(0.034f)
            asks()
        }
        assertTrue("asked for again at once: $again of 100", again < 50)
        // (and they do go on)
        val before = shot("share_films_one", 0.4f)
        val after = shot("share_films_two", 0.4f)
        val box = find(look(ShareCard.Look.GLASS))
        val differs = (box.left.toInt() until box.right.toInt() step 2).any { x -> (box.top.toInt() until box.bottom.toInt() step 2).any { y -> before.getColor(x, y) != after.getColor(x, y) } }
        assertTrue("they stand still", differs)
    }

    @Test fun `the lyrics become a silent film, made once`() {
        ready()
        lyrics()
        press(words = words(R.string.share_kind_video))
        until("no film to make") { enabled(R.string.pc_share_copy) }
        shot("share_film", 0.6f)
        press(words = words(R.string.pc_share_copy))
        until("no film") { given.size == 1 }
        val f = file(given[0])
        assertEquals("가수 - 노래 하나.mp4", f.name)
        assertEquals("film of ${films.times.size}", f.readText())
        assertFalse("a film is no picture", given[0].isDataFlavorSupported(DataFlavor.imageFlavor))
        val (w, h, fps, bits, whole) = films.asked.single()
        assertEquals(listOf(ShareCard.W, 0, 30, 4_000_000, 5), listOf(w, h % 2, fps, bits, whole))
        assertEquals(films.times.indices.map { it * 1_000_000L / 30 }, films.times.toList())
        // the one that was made is the one saved
        to = File(dir, "out.mp4")
        // (the buttons rest until the copy is all done, a moment after the clipboard has it)
        until("still at the copy") { enabled(R.string.pc_share_save) }
        press(words = words(R.string.pc_share_save))
        until("not saved") { to!!.isFile && enabled(R.string.pc_share_save) }
        assertEquals(1, films.asked.size)
        assertEquals(f.readText(), to!!.readText())
        // other lines, another film
        press("$TAG_SHARE_ROW:3")
        shot("share_film_two", 0.6f)
        until("no other film to make") { enabled(R.string.pc_share_copy) }
        press(words = words(R.string.pc_share_copy))
        until("no other film") { given.size == 2 }
        assertEquals(2, films.asked.size)
    }

    @Test fun `a film can be stopped, and one that fails says so`() {
        val slow = Films(slow = 20)
        ready(slow)
        lyrics()
        press(words = words(R.string.share_kind_video))
        until("no film to make") { enabled(R.string.pc_share_copy) }
        press(words = words(R.string.pc_share_copy))
        until("not started") { slow.times.size > 3 }
        shot("share_making", 0.2f)
        assertFalse(enabled(R.string.pc_share_copy))
        press(words = words(R.string.cancel))
        until("not stopped") { enabled(R.string.pc_share_copy) }
        val n = slow.times.size
        shot("share_stopped", 0.6f)
        assertTrue("goes on: $n, ${slow.times.size}", slow.times.size <= n + 1)
        assertTrue(given.isEmpty())
        assertTrue("half a film is left", File(app.cacheDir, "share").walk().none { it.name.endsWith(".mp4") })
        slow.broken = true
        press(words = words(R.string.pc_share_copy))
        until("said nothing") { "IOException" in app.report() && enabled(R.string.pc_share_copy) }
        assertTrue(given.isEmpty())
    }

    @Test fun `a song whose cover moves becomes a film of it`() {
        ready()
        song("Harbour")
        until("it does not move") { findAll(words = words(R.string.share_kind_video)).isNotEmpty() }
        press(words = words(R.string.share_kind_video))
        until("no film to make") { enabled(R.string.pc_share_copy) }
        press(look(ShareCard.Look.PAGE))
        shot("share_clip", 1f)
        // (the middle of the cover, at the left of a song's card)
        films.spot = 260 to 264
        press(words = words(R.string.pc_share_copy))
        until("no film") { given.size == 1 }
        val t = ClipTimes(0, 4 * 40_000L, 5)
        val (w, h, fps, bits, whole) = films.asked.single()
        assertEquals(listOf(ShareCard.W, 0, t.fps, 6_000_000, 2), listOf(w, h % 2, fps, bits, whole))
        assertEquals("the clip over and over", t.rounds * 5, films.times.size)
        assertTrue("as long as it is", films.times.last() < t.endUs && films.times.zipWithNext().all { (a, b) -> a < b })
        assertEquals("the clip's pictures one after another", List(films.colours.size) { it % 5 }, films.colours.map(FakeClips::number))
        assertEquals("the clip stays open", 0, clips.open.get() - MediaClips.open.size)
        // a chosen film is what the next song with one starts with
        ui { app.sharing = null }
        shot("share_shut", 0.6f)
        song("Harbour")
        until("not the last kind") { findAll(words = words(R.string.pc_share_drag_later)).isNotEmpty() }
    }

    @Test fun `a song file is heard in a film of its picture`() {
        ready()
        song("雨の日", own = true)
        assertEquals(listOf(TAG_SHARE_SOUND, TAG_SHARE_FILE), boxes())
        assertFalse("on by itself", selected(TAG_SHARE_SOUND) || selected(TAG_SHARE_FILE))
        press(TAG_SHARE_SOUND)
        until("not chosen") { selected(TAG_SHARE_SOUND) && enabled(R.string.pc_share_copy) }
        shot("share_sound", 1f)
        val f = file(copied(1))
        assertEquals("가수 3 - ${first("雨の日").title}.mp4", f.name)
        val s = films.sounds.single()!!
        assertEquals("all of a song of eight seconds", Stretch(0, 8000) to 44_100, s.at to s.rate)
        assertEquals(8 * 44_100 * 4, s.pcm.size)
        assertTrue("silence", s.pcm.any { it.toInt() !in -1..1 })
        assertTrue("as long as it sounds", films.times.last() in 7_900_000L until 8_000_000L)
        // it is what the next song starts with, and off is the picture again
        ui { app.sharing = null }
        shot("share_shut", 0.6f)
        song("새벽 산책", own = true)
        until("not kept") { selected(TAG_SHARE_SOUND) }
        press(TAG_SHARE_SOUND)
        until("still on") { !selected(TAG_SHARE_SOUND) }
        assertEquals("png", file(copied(2)).extension)
        assertEquals(1, films.sounds.size)
        // a song that is no file is not heard, whatever was chosen for the last one
        ui { app.sharing = null }
        shot("share_shut", 0.6f)
        song("雨の日", own = true)
        press(TAG_SHARE_SOUND)
        ui { app.sharing = null }
        shot("share_shut", 0.6f)
        song("雨の日")
        assertEquals(emptyList<String>(), boxes())
        assertEquals("png", file(copied(3)).extension)
    }

    @Test fun `the song file goes along as a copy, when it is asked for`() {
        ready()
        song("雨の日", own = true)
        press(TAG_SHARE_FILE)
        until("not chosen") { selected(TAG_SHARE_FILE) }
        shot("share_file", 1f)
        val (picture, sound) = files(copied(1))
        assertEquals("png", picture.extension)
        assertEquals("가수 3 - ${first("雨の日").title}.wav", sound.name)
        val own = disk(first("雨の日"))
        assertFalse("their own file", sound.canonicalPath == own.canonicalPath)
        assertTrue(own.readBytes().contentEquals(sound.readBytes()))
        assertFalse("a name in the report", first("雨の日").title in app.report())
        // what is saved is the picture alone, where the user says
        to = File(dir, "out.png")
        press(words = words(R.string.pc_share_save))
        until("not saved") { to!!.isFile && enabled(R.string.pc_share_save) }
        assertEquals(listOf("out.png"), dir.list()!!.filter { it.startsWith("out") })
        // it goes out only when it was asked for this time
        ui { app.sharing = null }
        shot("share_shut", 0.6f)
        song("雨の日", own = true)
        assertFalse(selected(TAG_SHARE_FILE))
        file(copied(2))
    }

    @Test fun `a song file that is gone says so and nothing else goes in its stead`() {
        ready()
        assertTrue(disk(first("雨の日")).delete())
        song("雨の日", own = true)
        press(TAG_SHARE_SOUND)
        until("said nothing") { findAll(words = words(R.string.share_sound_none)).isNotEmpty() }
        assertFalse(selected(TAG_SHARE_SOUND))
        press(TAG_SHARE_FILE)
        until("said nothing of the file") { findAll { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { words(R.string.share_file_none) in it.text } == true }.isNotEmpty() }
        assertFalse(selected(TAG_SHARE_FILE))
        assertTrue(films.asked.isEmpty())
        assertEquals("png", file(copied(1)).extension)
    }

    @Test fun `lines are sung over the song's own clip, and heard`() {
        ready()
        lyrics(of = "Harbour")
        assertEquals("a file of a song's lines", listOf(TAG_SHARE_SOUND), boxes())
        press(words = words(R.string.share_kind_video))
        until("no clip") { clips.opened.isNotEmpty() && enabled(R.string.pc_share_copy) }
        shot("share_lyrics_clip", 1f)
        press(look(ShareCard.Look.GLASS))
        shot("share_lyrics_glass", 0.6f)
        // (the middle of the small cover on the glass)
        films.spot = 190 to 190
        copied(1)
        assertNull("heard without being asked", films.sounds.single())
        val seen = films.colours.toList()
        assertEquals("the clip's pictures one after another, over and over", List(seen.size) { it % 5 }, seen.map(FakeClips::number))
        val long = films.times.last()
        press(TAG_SHARE_SOUND)
        until("not chosen") { selected(TAG_SHARE_SOUND) && enabled(R.string.pc_share_copy) }
        shot("share_lyrics_heard", 0.6f)
        copied(2)
        val s = films.sounds.last()!!
        assertTrue("the line at two seconds is not in ${s.at.fromMs} + ${s.at.lenMs}", s.at.fromMs <= 2000 && s.at.fromMs + s.at.lenMs >= 2900)
        assertEquals(s.at.lenMs, s.ms)
        assertTrue("$long, ${films.times.last()} for ${s.ms}", films.times.last() in (s.ms - 80) * 1000 until s.ms * 1000)
    }

    @Test fun `lines without times can't be heard, and that is said`() {
        ready()
        lyrics(of = "雨の日", timed = false)
        assertTrue(findAll(words = words(R.string.share_sound_no_times)).isNotEmpty())
        press(TAG_SHARE_SOUND)
        shot("share_no_times", 0.6f)
        assertFalse(selected(TAG_SHARE_SOUND))
    }

    @Test fun `where Windows has no encoder there is no film`() {
        ready(null)
        lyrics()
        assertTrue(findAll(words = words(R.string.share_kind_video)).isEmpty())
        ui { app.sharing = null }
        shot("share_shut", 0.6f)
        song("Harbour", own = true)
        shot("share_no_film", 1f)
        assertTrue(findAll(words = words(R.string.share_kind_video)).isEmpty())
        assertEquals("the file alone can go", listOf(TAG_SHARE_FILE), boxes())
    }

    @Test fun `a line of the lyrics is shared from its own menu`() {
        ready()
        val l = app.library.songs.filter { it.album == "雨の日" }.sortedBy { it.trackNo }
        ui {
            app.lyrics = LyricsStore(File(dir, "lyrics"), Executors.newSingleThreadExecutor(), { _, _ -> Lyrics(List(6) { Line(it * 3000L, it * 3000L + 2800, "本の一行 $it") }, true, "test") })
            app.voices.onNoOutput = {}
            app.play.playLocal(l, 0, l[0].albumKey, "雨の日")
            app.shell.open(PanelTab.LYRICS)
        }
        val name = words(R.string.lyrics_share)
        fun lines() = findAll { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && generateSequence(n.parent) { it.parent }.any { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_LYRICS } }.sortedBy { it.top }
        until("no lyrics") { lines().size > 2 }
        // (the first is where the lyrics are from)
        lines()[2].center.let { click(it.x, it.y, right = true) }
        until("no menu") { findAll(words = name).isNotEmpty() }
        shot("share_line_menu", 0.4f)
        assertNull(app.sharing)
        press(words = name)
        until("not shared") { app.sharing != null }
        assertEquals(1, app.sharing!!.at)
        assertEquals(6, app.sharing!!.lines.size)
        until("no window") { findAll(TAG_SHARE_WINDOW).isNotEmpty() && selected("$TAG_SHARE_ROW:1") }
    }

    @Test fun `all of it fits a small window`() {
        ready()
        for ((w, h) in listOf(960 to 600, 1280 to 672, 1920 to 1080)) {
            ui { scene.close(); scene = window(w, h) }
            lyrics(30)
            shot("share_${w}x$h", 1f)
            val d = find(TAG_DIALOG)
            assertTrue("$w: $d", d.top >= 0f && d.bottom <= h && d.left >= 0f && d.right <= w)
            for (id in listOf(R.string.pc_share_save, R.string.pc_share_copy)) find(words = words(id)).let { assertTrue("$w: $it in $d", it.bottom <= d.bottom && it.right <= d.right && it.width > 10f) }
            for (l in shown()) find(look(l)).let { assertTrue("$w $l: $it", it.width > 90f && it.right <= d.right) }
            ui { app.sharing = null }
            shot("share_shut", 0.6f)
        }
    }

    @Test fun `a name Windows takes`() {
        assertEquals("AC DC - What", ShareOut.name("What?", "AC/DC"))
        assertEquals("Song", ShareOut.name("Song...", " "))
        assertEquals("Siren", ShareOut.name("???", ""))
        assertTrue(ShareOut.name("긴".repeat(300), "a").length <= 100)
        val out = ShareOut(File(dir, "out"))
        val old = out.place("a.png").apply { writeText("x") }
        assertEquals("a.png", old.name)
        old.parentFile.setLastModified(System.currentTimeMillis() - 2 * 24 * 3600_000L)
        val new = out.place("a.png")
        assertFalse(old.exists())
        assertTrue(new.parentFile.isDirectory)
        assertNotNull(new)
    }
}
