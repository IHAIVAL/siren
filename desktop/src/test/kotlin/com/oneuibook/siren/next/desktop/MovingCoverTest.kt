package com.oneuibook.siren.next.desktop

import android.content.Context
import androidx.compose.ui.geometry.Rect
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.core.ffi.MotionFile
import com.oneuibook.siren.next.desktop.design.TAG_MOVING
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Track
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** An album's moving cover, kept from an earlier start, wherever the PC shows it; the decoder is made up ([FakeClips]). */
class MovingCoverTest : PcWindowRig() {
    private val clips = FakeClips()

    /** "Harbour" is album 77 of Apple's, whose cover moves; "雨の日" none of Apple's. Its first picture is blue. */
    override fun before() {
        MediaClips.engine = clips
        MediaClips.rest = false
        val c = Context(File(dir, "app/app"))
        val kept = File(c.cacheDir, MotionStore.DIR).apply { mkdirs() }
        File(kept, "77.mp4").writeText("a clip")
        val still = BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { color = Color(20, 40, 220); fillRect(0, 0, 200, 200); dispose() } }
        ImageIO.write(still, "jpg", File(kept, "77.jpg"))
        val now = System.currentTimeMillis()
        MotionFile.open(File(c.filesDir, MotionStore.RECORD).apply { parentFile.mkdirs() }.path).use { r ->
            r.putAlbumOf(MotionStore.pageKey(MotionStore.localAlbum("가수 2", "Harbour")), "77", now)
            r.putAlbumOf(MotionStore.pageKey(MotionStore.localAlbum("가수 3", "雨の日")), "", now)
            r.putCover("77", 200, 200, now)
        }
    }

    @After fun noClips() { MediaClips.engine = null; MediaClips.rest = false }

    private fun album(name: String) = app.library.songs.filter { it.album == name }.sortedBy { it.trackNo }
    private fun play(name: String = "Harbour", song: Int = 0) {
        val l = album(name)
        // (a machine without a sound output plays on, unheard)
        ui { app.voices.onNoOutput = {}; app.play.playLocal(l, song, l[0].albumKey, name) }
    }
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun track(): Track = app.store.value.track!!

    /** Which picture of the clip stands at the middle of [at]; -1: none. */
    private fun Bitmap.clipAt(at: Rect) = FakeClips.number(getColor(at.center.x.toInt(), at.center.y.toInt()))
    private fun moving() = findAll(TAG_MOVING)
    private fun until(what: String, there: () -> Boolean) { shotUntil("moving_wait", there); assertTrue("$what: ${MediaClips.report()}, playing ${app.store.value.playback.playing}, moving ${MediaClips.open.count { it.on }}", there()) }
    /** The pictures shown in half a second, by the clock on the wall. One is due every 40 ms. */
    private fun shown(): Long {
        val n = MediaClips.pictures
        val until = System.nanoTime() + 500_000_000
        while (System.nanoTime() < until) shot("moving_wait", 0.04f)
        return MediaClips.pictures - n
    }

    @Test fun `the cover moves with the song, over the whole window and in the panel`() {
        songs()
        ui { app.shell.open(PanelTab.NOW) }
        play()
        until("nothing moves in the panel") { moving().size == 1 && shot("moving_panel", 0.1f).clipAt(moving()[0]) >= 0 }
        assertTrue(shown() > 3)
        // (only what is seen of the two moves)
        ui { app.shell.whole(true) }
        until("nothing moves over the whole window") { moving().size == 1 && moving()[0].width > 250 && shot("moving_whole", 0.1f).clipAt(moving()[0]) >= 0 }
        assertEquals("the one under it goes on", 1, MediaClips.open.count { it.on })
        // paused it stands, and nothing is drawn or read for it
        ui { app.play.toggle() }
        shot("moving_paused", 0.5f)
        val read = clips.read.get()
        assertEquals(0L, shown())
        assertEquals(read, clips.read.get())
        assertTrue("its picture goes when it is paused", shot("moving_paused", 0.1f).clipAt(moving()[0]) >= 0)
        assertFalse("it is asked whether anybody sees it", MediaClips.wanted)
        ui { app.play.toggle() }
        assertTrue(shown() > 3)
        // the album's next song goes on with it, another album's has none
        val opened = clips.opened.size
        play(song = 1)
        shot("moving_next", 0.8f)
        assertEquals("opened again for a song of the same album", opened, clips.opened.size)
        play("雨の日")
        until("it stays over another album") { moving().isEmpty() }
        assertEquals(0, clips.open.get())
        assertEquals(0L, shown())
    }

    @Test fun `its mirror, ground and colours are its own first picture's`() {
        songs()
        play()
        val own by lazy { app.motionArt.ready.value[track().id] }
        until("no art of its own") { app.motionArt.ready.value[track().id]?.whole == true && app.store.value.palette == own?.palette }
        assertNotNull(own!!.sheet)
        assertNotEquals(app.art.ready.value[track().id]!!.palette, own!!.palette)
        ui { app.shell.whole(true) }
        shot("moving_mirror", 1.5f)
        val at = moving()[0]
        // (just left of the cover its edge goes on, blue)
        val c = Color(shot("moving_mirror", 0.1f).getColor((at.left - 4).toInt(), at.center.y.toInt()))
        assertTrue("$c", c.blue > 2 * c.red && c.blue > 2 * c.green)
        // switched off it is the album's own again
        ui { Looks.set(app.prefs, Looks.APPLE_MOTION, false) }
        until("the switch does not turn it off") { moving().isEmpty() && app.store.value.palette == app.art.ready.value[track().id]?.palette }
        ui { Looks.set(app.prefs, Looks.APPLE_MOTION, true); app.following.again() }
        until("nor on") { moving().size == 1 && app.store.value.palette == own!!.palette }
    }

    @Test fun `it rests while nobody sees the window`() {
        songs()
        ui { app.shell.open(PanelTab.NOW) }
        play()
        until("nothing moves") { shown() > 3 }
        ui { app.visible = false }
        shot("moving_hidden", 0.3f)
        assertEquals("in the tray", 0L, shown())
        ui { app.visible = true }
        until("back, and it stands") { shown() > 3 }
        // (another window over all of it: Windows is asked)
        app.clipRest.unseen = { "under another window" }
        until("under another window") { MediaClips.rest }
        shot("moving_covered", 0.2f)
        assertEquals(0L, shown())
        app.clipRest.unseen = { null }
        until("back in sight, and it stands") { shown() > 3 }
    }

    @Test fun `an album's page has it too, and lets go of it`() {
        songs()
        ui {
            val l = album("Harbour")
            app.browse.openItem(LocalLibrary.groupItem(l[0].albumKey, l, true), null)
        }
        until("nothing moves on the page") { shown() > 3 }
        assertEquals(listOf("77.mp4"), clips.opened.distinct())
        assertEquals("the page's place was told more than once", 1, clips.opened.size)
        val at = find("album_motion")
        assertTrue(shot("moving_album", 0.2f).clipAt(at) >= 0)
        // (what plays over the whole window covers it)
        play("雨の日")
        ui { app.shell.whole(true) }
        shot("moving_album_covered", 0.8f)
        assertEquals(0L, shown())
        ui { app.shell.whole(false); app.browse.back() }
        until("it plays on after its page") { clips.open.get() == 0 }
    }
}
