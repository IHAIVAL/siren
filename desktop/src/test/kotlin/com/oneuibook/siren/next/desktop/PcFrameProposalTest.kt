package com.oneuibook.siren.next.desktop

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.look.MirrorCanvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.util.Locale

/**
 * The new PC frame (docs/PC_FOUNDATION_PLAN.md 4.5, 4.6) drawn before it is built ([PcFrame]), at the user's two windows:
 * the Galaxy Book's (1483 × 942 px at 125 %) and the ROG Ally's (1920 × 1008 px at 150 %, the screen less the taskbar).
 * Only runs when asked: PC_AUDIT=<folder of covers> (png), PC_AUDIT_OUT=<folder>, PC_AUDIT_WIN=<name> for one picture.
 */
class PcFrameProposalTest {
    private val coverDir = System.getenv("PC_AUDIT")?.let(::File)
    private val out = File(System.getenv("PC_AUDIT_OUT") ?: "build/outputs/pc-frame")
    private val locale = Locale.getDefault()
    private var clock = 0L

    @Before fun open() {
        assumeTrue(coverDir != null)
        Libraries.find()
        Locale.setDefault(Locale.KOREA)
        val covers = coverDir!!.listFiles { f -> f.name.endsWith(".png") }!!.sortedBy { it.name }.map { it.readBytes() }
        Images.fetch = { u -> covers[Regex("c(\\d+)$").find(u)!!.groupValues[1].toInt() % covers.size] }
        fun bitmap(i: Int): Bitmap = covers[i].let { BitmapFactory.decodeByteArray(it, 0, it.size)!! }
        Frame.colours = listOf(Frame.playing.cover, Frame.LIST_COVER).associateWith { CoverPalette.corners(bitmap(it)).take(3) }
        val playing = bitmap(Frame.playing.cover)
        Frame.sheet = MirrorCanvas.build(playing)
        // (the album's ground: the cover halved until a few px are left, drawn over the window with filtering)
        var small = playing
        while (small.width > 12) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
        Frame.ground = small.asImageBitmap()
    }

    @After fun close() { Images.fetch = null; Locale.setDefault(locale) }

    /** One picture: the window [w] × [h] px at [scale], as [set] leaves the frame; [after] once it has been laid out. */
    private fun draw(name: String, w: Int, h: Int, scale: Float, after: () -> Unit = {}, set: () -> Unit) {
        System.getenv("PC_AUDIT_WIN")?.let { if (it != name && !name.startsWith("${it}_")) return }
        lateinit var scene: ImageComposeScene
        EventQueue.invokeAndWait {
            Frame.page = FramePage.HOME; Frame.tab = null; Frame.dark = false; Frame.whole = false; Frame.devices = false
            Frame.hover = -1; Frame.card = -1; Frame.picked = emptySet(); Frame.mouse = null; Frame.deviceAt = Rect.Zero
            set()
            scene = ImageComposeScene(w, h, Density(scale)) { PcFrame() }
        }
        var last: Image? = null
        fun frames(n: Int) = repeat(n) {
            EventQueue.invokeAndWait { clock += 50_000_000; last?.close(); last = scene.render(clock) }
            Thread.sleep(12)
        }
        frames(30)
        EventQueue.invokeAndWait(after)
        frames(6)
        out.mkdirs()
        File(out, "$name.png").writeBytes(last!!.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        EventQueue.invokeAndWait { last?.close(); scene.close() }
    }

    @Test fun frame() {
        // the Galaxy Book's window
        val gw = 1483; val gh = 942; val gs = 1.25f
        draw("gb_home", gw, gh, gs) { Frame.card = 1; Frame.mouse = Offset(594f, 436f) }
        draw("gb_playlist", gw, gh, gs) { Frame.page = FramePage.PLAYLIST; Frame.tab = FrameTab.NOW; Frame.hover = 4; Frame.mouse = Offset(470f, 424f) }
        draw("gb_whole", gw, gh, gs) { Frame.whole = true }
        draw("gb_thispc", gw, gh, gs, after = {
            val at = Frame.deviceAt
            Frame.mouse = Offset(at.center.x / gs + 30f, at.top / gs - 8f - 186f)
        }) { Frame.page = FramePage.THIS_PC; Frame.devices = true }
        draw("gb_home_dark", gw, gh, gs) { Frame.dark = true }
        draw("gb_playlist_dark", gw, gh, gs) { Frame.dark = true; Frame.page = FramePage.PLAYLIST; Frame.tab = FrameTab.QUEUE; Frame.picked = setOf(6, 7); Frame.hover = 7; Frame.mouse = Offset(470f, 544f) }
        draw("gb_narrow", 1250, 900, gs) { Frame.page = FramePage.PLAYLIST }
        // the ROG Ally's: the whole screen less the taskbar
        val aw = 1920; val ah = 1008; val az = 1.5f
        draw("ally_home", aw, ah, az) { }
        draw("ally_playlist", aw, ah, az) { Frame.page = FramePage.PLAYLIST; Frame.tab = FrameTab.LYRICS }
        draw("ally_whole", aw, ah, az) { Frame.whole = true }
        draw("ally_thispc_dark", aw, ah, az) { Frame.dark = true; Frame.page = FramePage.THIS_PC; Frame.tab = FrameTab.NOW }
    }
}
