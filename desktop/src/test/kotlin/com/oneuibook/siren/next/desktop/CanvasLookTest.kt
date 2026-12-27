package com.oneuibook.siren.next.desktop

import android.content.Context
import com.oneuibook.siren.next.art.CanvasRecord
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.ClipBands
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.playback.ClipEngine
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.sun.jna.Pointer
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test

/** A song with a Canvas in the windows the user has ([PcDrawRig]): [PC_AUDIT_CLIP], a tall picture, stands for the clip. */
class CanvasLookTest : PcDrawRig() {
    private val picture by lazy { System.getenv("PC_AUDIT_CLIP")?.let { ImageIO.read(File(it)) } }

    private fun BufferedImage.at(w: Int, h: Int) = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).also {
        it.createGraphics().run { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(this@at, 0, 0, w, h, null); dispose() }
    }

    override fun before() {
        val pic = picture ?: return
        val made = FakeClips(720, 1280)
        MediaClips.engine = object : ClipEngine by made {
            override fun open(file: File): ClipPictures = object : ClipPictures by made.open(file) {
                private var last: IntArray? = null
                private var size = 0 to 0
                override fun draw(at: Long, pitch: Int, w: Int, h: Int) {
                    val px = last?.takeIf { size == w to h } ?: pic.at(w, h).getRGB(0, 0, w, h, null, 0, w).also { last = it; size = w to h }
                    for (y in 0 until h) Pointer(at).write(y.toLong() * pitch, px, y * w, w)
                }
            }
        }
        MediaClips.rest = false
        val c = Context(File(dir, "app/app"))
        val kept = File(c.cacheDir, CanvasStore.DIR).apply { mkdirs() }
        File(kept, "v3.mp4").writeText("a clip")
        ImageIO.write(pic.at(720, 1280), "jpg", File(kept, "v3.jpg"))
        CanvasRecord(File(c.filesDir, CanvasStore.RECORD).apply { parentFile.mkdirs() })
            .put("v3", CanvasStore.Rec(true, 720, 1280, System.currentTimeMillis(), 0, 0, "none", ClipBands.RULES))
    }

    @After fun noClips() { MediaClips.engine = null; MediaClips.rest = false }

    /** The cover of the user's own album (nothing answers for Spotify's here). */
    private val art by lazy { play(); pic("_", 0.5f); app.store.value.track!!.artUrl }

    private fun song(id: String) = art.let { art -> ui {
        app.store.update {
            it.copy(track = Track(TrackId.of(Source.SPOTIFY, id), "カーニバル", "Vaundy", "replica", 215_000, art), playback = it.playback.copy(playing = true),
                upNext = listOf(Track(TrackId.of(Source.SPOTIFY, "v4"), "踊り子", "Vaundy", "replica", 230_000, art)))
        }
    } }

    private fun walk(tag: String) {
        ui { app.browse.app.setTheme("light"); app.browse.select(Tab.HOME); app.shell.open(PanelTab.NOW) }
        song("v9")
        pic("${tag}_panel_none", 3f)
        song("v3")
        pic("${tag}_panel", 3f)
        ui { app.shell.whole(true) }
        pic("${tag}_whole", 3f)
        song("v9")
        pic("${tag}_whole_none", 2f)
        song("v3")
        pic("_", 0.1f)
        for (i in 1..4) pic("${tag}_change_$i", 0.05f)
        pic("_", 1f)
        ui { app.shell.wholeShow(PanelTab.LYRICS) }
        pic("${tag}_alone", 1.5f)
        song("v9")
        pic("${tag}_alone_none", 1.5f)
        ui { app.shell.wholeShow(PanelTab.LYRICS); app.shell.whole(false) }
    }

    @Test fun book() { only("book"); assumeTrue(picture != null); ready(); win(1186, 754, 1.25f); walk("book") }
    @Test fun ally() { only("ally"); assumeTrue(picture != null); ready(); win(1280, 672, 1.5f); walk("ally") }
    /** The window of the user's picture of 12-27, 2487 x 1484 px, at the two scales it may have. */
    @Test fun large() { only("large"); assumeTrue(picture != null); ready(); win(1658, 989, 1.5f); walk("large") }
    @Test fun near() { only("near"); assumeTrue(picture != null); ready(); win(1243, 742, 2f); walk("near") }
    @Test fun small() { only("small"); assumeTrue(picture != null); ready(); win(760, 560, 1.25f); walk("small") }
}
