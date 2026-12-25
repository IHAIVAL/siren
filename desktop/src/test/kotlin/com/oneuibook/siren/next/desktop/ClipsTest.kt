package com.oneuibook.siren.next.desktop

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.oneuibook.siren.next.art.ClipProbe
import com.oneuibook.siren.next.art.ClipStrip
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipStats
import com.oneuibook.siren.next.playback.MediaClips
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The clips' player and the place it draws into, with a decoder made up ([FakeClips]). */
@OptIn(InternalComposeUiApi::class)
class ClipsTest {
    private val dir = Files.createTempDirectory("siren-clips").toFile()
    private val file = File(dir, "a.mp4").apply { writeText("a clip") }
    private var there by mutableStateOf(true)
    private var side by mutableStateOf(100)
    private val told = CopyOnWriteArrayList<String>()
    private lateinit var player: ClipPlayer
    private var view: TextureView? = null
    private var firsts = 0
    private lateinit var scene: ImageComposeScene
    private var clock = 0L

    @Before fun before() { Libraries.find(); MediaClips.rest = false }

    @After fun after() {
        EventQueue.invokeAndWait { scene.close() }
        val left = MediaClips.open.size
        MediaClips.engine = null
        MediaClips.rest = false
        dir.deleteRecursively()
        assertEquals("a clip plays on", 0, left)
    }

    /** As the shared screens put a clip on the screen (browse/AlbumMotion.kt). */
    private fun put(engine: FakeClips?, play: Boolean = true) = EventQueue.invokeAndWait {
        MediaClips.engine = engine
        player = MediaClips.make()
        scene = ImageComposeScene(300, 300, Density(1f), coroutineContext = Dispatchers.Main) {
            CompositionLocalProvider(LocalContext provides Context(dir)) {
            if (there) AndroidView({ c: Context ->
                TextureView(c).apply {
                    view = this
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { told += "there $w x $h"; player.open(file, Surface(st)) { firsts++ }; player.play(play) }
                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { told += "now $w x $h" }
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { told += "gone"; player.release(); return true }
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) { updated++ }
                    }
                }
            }, Modifier.offset(50.dp, 50.dp).size(side.dp))
            }
        }
    }
    private var updated = 0

    private fun picture(): Bitmap {
        var b: Bitmap? = null
        EventQueue.invokeAndWait { clock += 16_000_000; scene.render(clock).use { b = Bitmap.makeFromImage(it) } }
        return b!!
    }

    /** Which pictures of the clip are seen one after another while [ms] go by. */
    private fun seen(ms: Long): List<Int> {
        val l = ArrayList<Int>()
        val until = System.nanoTime() + ms * 1_000_000
        while (System.nanoTime() < until) { FakeClips.number(picture().getColor(100, 100)).let { if (it != l.lastOrNull()) l += it }; Thread.sleep(4) }
        return l.filter { it >= 0 }
    }

    private fun until(what: String, is_: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!is_()) { check(System.nanoTime() < end) { "not $what" }; picture(); Thread.sleep(5) }
    }

    /** (an artist's moving photo: from its address, and never kept) */
    @Test fun aClipFromAnAddressPlaysAndLeavesNoFile() {
        val e = FakeClips()
        put(e)
        until("playing") { firsts == 1 }
        val was = MediaClips.fetch
        val files = CopyOnWriteArrayList<File>()
        try {
            MediaClips.fetch = { u, to -> files += to; to.writeText(u); if ("fault" in u) error("no answer"); u.endsWith(".mp4") }
            var came = false
            val place = SurfaceTexture()
            EventQueue.invokeAndWait { player.openUrl("https://made.up/photo.mp4", Surface(place)) { came = true } }
            until("the photo moves") { came && player.positionMs > 0 }
            assertFalse("what was fetched stays beside its copy", files.single().exists())
            val copy = File(files[0].parentFile, e.opened.last())
            assertTrue(copy.exists())
            EventQueue.invokeAndWait { player.release(); place.release() }
            until("its file is gone") { !copy.exists() }
            // (one that is not to be had leaves the still photo and nothing behind, and is no fault; a fault is tried again)
            for ((address, tries) in listOf("https://made.up/photo.m3u8" to 1, "https://made.up/fault.mp4" to 3)) {
                came = false
                files.clear()
                val before = ClipStats.errors
                EventQueue.invokeAndWait { player.openUrl(address, Surface(SurfaceTexture())) { came = true } }
                until("$tries for $address") { files.size == tries && files.none { it.exists() } }
                seen(300)
                assertEquals(tries, files.size)
                assertFalse(came)
                assertEquals(if (tries == 1) 0 else tries, ClipStats.errors - before)
            }
        } finally { MediaClips.fetch = was }
    }

    private fun drawnAnew(): Boolean { var r = false; EventQueue.invokeAndWait { r = scene.hasInvalidations() }; return r }

    @Test fun aClipPlaysInItsPlaceInOrderRoundAndRound() {
        val e = FakeClips()
        put(e)
        val l = seen(1500)
        assertEquals("the place was told once", listOf("there 100 x 100"), told.toList())
        assertEquals(1, firsts)
        // (a slow machine may miss one, but none comes before its turn)
        assertTrue("only $l", l.size > 12)
        assertTrue("out of order: $l", l.zipWithNext().all { (a, b) -> (b - a).mod(e.count) in 1..3 })
        assertTrue("$l", l.zipWithNext().count { (a, b) -> b < a } >= 3)
        // (drawn as large as it stands there and no larger, and only there)
        assertEquals(setOf(100 to 100), e.sizes.toSet())
        val p = picture()
        assertEquals(0, p.getColor(45, 100))
        assertEquals(0, p.getColor(155, 100))
        assertTrue(updated > 12)
        assertEquals(200L, player.durationMs)
        assertEquals(100, view!!.bitmap!!.width)
        assertTrue(FakeClips.number(view!!.getBitmap(30, 60)!!.getPixel(10, 50)) >= 0)
    }

    @Test fun pausedOrUnseenItStandsStillAndCostsNothing() {
        val e = FakeClips()
        // (paused from the start: its first picture shows all the same)
        put(e, play = false)
        until("there") { firsts == 1 }
        assertEquals(listOf(0), seen(300))
        fun still(why: String) {
            Thread.sleep(150); picture(); picture()
            val (read, shown) = e.read.get() to MediaClips.pictures
            repeat(20) { Thread.sleep(15); assertFalse("$why: drawn anew", drawnAnew()) }
            assertEquals(why, read to shown, e.read.get() to MediaClips.pictures)
        }
        still("paused")
        assertFalse(MediaClips.wanted)
        EventQueue.invokeAndWait { player.play(true) }
        assertTrue(MediaClips.wanted)
        assertTrue(seen(500).size > 4)
        MediaClips.rest = true
        still("nobody sees it")
        assertTrue("it would play", MediaClips.wanted)
        MediaClips.rest = false
        assertTrue(seen(500).size > 4)
    }

    @Test fun itIsLetGoWithItsPlace() {
        val e = FakeClips()
        put(e)
        until("there") { firsts == 1 }
        EventQueue.invokeAndWait { there = false }
        until("gone") { e.open.get() == 0 }
        assertEquals("gone", told.last())
        assertTrue(MediaClips.open.isEmpty())
        // (and comes back as if it had never been there)
        EventQueue.invokeAndWait { there = true }
        until("back") { firsts == 2 }
        assertEquals(1, e.open.get())
    }

    @Test fun inAnotherSizeItIsDrawnInThatSizeButNeverLargerThanItIs() {
        val e = FakeClips(w = 120, h = 160)
        put(e)
        until("there") { firsts == 1 }
        EventQueue.invokeAndWait { side = 140 }
        until("larger") { (120 to 140) in e.sizes }
        assertEquals("now 140 x 140", told.last())
        assertTrue(e.sizes.none { it.first > 120 || it.second > 160 })
    }

    @Test fun aClipThatDoesNotOpenAtOnceIsTriedAgainAndThenLeft() {
        val e = FakeClips().apply { broken.set(2) }
        put(e)
        until("there") { firsts == 1 }
        assertEquals(3, e.opened.size)
        assertEquals("broken", ClipStats.lastError)
        EventQueue.invokeAndWait { scene.close() }
        MediaClips.engine = null
        // (one that never does: nothing in its place, and nobody tries for ever)
        told.clear(); firsts = 0
        val never = FakeClips().apply { broken.set(99) }
        put(never)
        assertEquals(emptyList<Int>(), seen(1500))
        assertEquals(3, never.opened.size)
        assertEquals(0, firsts)
    }

    @Test fun withoutADecoderNothingHappens() {
        put(null)
        assertEquals(emptyList<Int>(), seen(200))
        assertEquals(0, firsts)
        assertFalse(ClipStrip.firstPicture(file, File(dir, "still.jpg")))
        assertNull(ClipStrip.videoOnly(file, File(dir, "bare.mp4")))
        assertNull(ClipProbe.read(file))
        assertNull(MediaClips.frames(file, 500, 18, 32))
    }

    @Test fun onlyOnePictureStands() {
        val e = FakeClips(count = 1)
        put(e)
        until("there") { firsts == 1 }
        assertEquals(listOf(0), seen(300))
        assertTrue("read ${e.read.get()} times", e.read.get() <= 2)
    }

    @Test fun aPlaceThatGoesAndComesBackKeepsThePicture() {
        val e = FakeClips()
        put(e, play = false)
        until("there") { firsts == 1 }
        val other = SurfaceTexture()
        EventQueue.invokeAndWait {
            player.attach(null)
            assertNull(view!!.bitmap)
            player.attach(Surface(other))
            assertNotNull(other.target.picture)
        }
        assertEquals(1, e.opened.size)
        other.release()
    }

    @Test fun aStillATinyFrameAndWhatAFileIs() {
        scene = ImageComposeScene(1, 1) {}
        val e = FakeClips(w = 1080, h = 1920, count = 50)
        MediaClips.engine = e
        val still = File(dir, "still.jpg")
        assertTrue(ClipStrip.firstPicture(file, still))
        val i = Image.makeFromEncoded(still.readBytes())
        assertEquals(405 to 720, i.width to i.height)
        assertArrayEquals(intArrayOf(1080, 1920), ClipStrip.videoOnly(file, File(dir, "bare.mp4"))!!)
        val p = ClipProbe.read(file)!!
        assertEquals(listOf("video/avc", 1080, 1920, 2000L, 50, false), listOf(p.mime, p.w, p.h, p.ms, p.frames, p.hdr))
        val tiny = MediaClips.frames(file, 500, 18, 32)!!
        assertEquals(4, tiny.size)
        assertTrue(tiny.all { f -> f.size == 18 * 32 && f.all { it == FakeClips.colour(0) } })
        assertEquals("all let go", 0, e.open.get())
    }

    @Test fun theBandsReaderGoesThroughAClipOnce() {
        scene = ImageComposeScene(1, 1) {}
        val e = FakeClips(w = 90, h = 160, count = 5, every = 100)
        MediaClips.engine = e
        val r = MediaMetadataRetriever()
        r.setDataSource(file.path)
        assertEquals("500", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))
        val l = (0L..400L step 100).map { FakeClips.number(r.getScaledFrameAtTime(it * 1000, MediaMetadataRetriever.OPTION_CLOSEST, 9, 16)!!.getPixel(4, 8)) }
        assertEquals(listOf(0, 1, 2, 3, 4), l)
        assertEquals(5, e.read.get())
        // (between two: the nearer one)
        assertEquals(2, FakeClips.number(r.getScaledFrameAtTime(160_000, MediaMetadataRetriever.OPTION_CLOSEST, 9, 16)!!.getPixel(0, 0)))
        r.release()
        assertEquals(0, e.open.get())
    }

    private fun assertArrayEquals(a: IntArray, b: IntArray) = assertEquals(a.toList(), b.toList())
}
