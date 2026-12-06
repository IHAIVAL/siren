package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * b42 (user "미러 기능 한번 만든건 전부 캐시하는거 아니었어?"; old MirrorDiskTest): every mirror sheet made is kept on
 * disk and read back as it was made, never made twice; the ones longest unused are deleted past the cap; and a song's
 * cover is out before its mirror is made.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MirrorDiskTest {
    private val direct = object : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() {}
        override fun shutdownNow() = mutableListOf<Runnable>()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    private fun cover(): ByteArray {
        val b = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        Canvas(b).drawRect(0f, 0f, 200f, 200f, Paint().apply { shader = LinearGradient(0f, 0f, 200f, 200f, 0xFFE04060.toInt(), 0xFF3050C0.toInt(), Shader.TileMode.CLAMP) })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun t(id: String) = Track(TrackId("spotify:$id"), "T$id", "A", artUrl = "https://i.scdn.co/image/$id")

    /**
     * (0.0.7 check on a slow device: ⏭ soon after a start showed a dim square, then a black cover) a song's cover is
     * read while another song's mirror is still being made: covers have their own threads.
     */
    @Test fun aCoverDoesNotWaitForAnotherSongsMirror() {
        val dir = java.nio.file.Files.createTempDirectory("art").toFile()
        val bytes = cover()
        val building = java.util.concurrent.CountDownLatch(1)
        val letGo = java.util.concurrent.CountDownLatch(1)
        val mirrors = java.util.concurrent.Executors.newSingleThreadExecutor()
        val covers = java.util.concurrent.Executors.newFixedThreadPool(2)
        val store = TrackArtStore(dir, mirrors, covers, build = { c -> building.countDown(); letGo.await(20, TimeUnit.SECONDS); MirrorCanvas.build(c) }) { bytes }
        try {
            store.follow(PlayerState(track = t("1")))
            assertTrue("the first song's mirror is being made", building.await(10, TimeUnit.SECONDS))
            // the next song is asked for while that mirror is not done: its cover comes without waiting for it
            store.want(t("2"))
            val until = System.currentTimeMillis() + 5000
            while (store.ready.value[t("2").id] == null && System.currentTimeMillis() < until) Thread.sleep(10)
            val second = store.ready.value[t("2").id]
            assertNotNull("the second song's cover while the first mirror is still being made", second)
            assertFalse(second!!.whole)
            assertFalse("the first song still has its cover only", store.ready.value.getValue(t("1").id).whole)
            letGo.countDown()
            val end = System.currentTimeMillis() + 10000
            while (store.ready.value.values.count { it.whole } < 2 && System.currentTimeMillis() < end) Thread.sleep(10)
            assertTrue("both songs get their mirrors", store.ready.value.getValue(t("1").id).whole && store.ready.value.getValue(t("2").id).whole)
        } finally { letGo.countDown(); mirrors.shutdownNow(); covers.shutdownNow() }
    }

    @Test fun aMirrorIsMadeOnceAndReadBackAsMade() {
        val dir = java.nio.file.Files.createTempDirectory("art").toFile()
        val bytes = cover()
        var builds = 0
        var seenAtBuild: Art? = null
        lateinit var first: TrackArtStore
        first = TrackArtStore(dir, direct, build = { c -> builds++; seenAtBuild = first.ready.value[t("1").id]; MirrorCanvas.build(c) }) { bytes }
        first.follow(PlayerState(track = t("1")))
        val made = first.ready.value.getValue(t("1").id)
        assertTrue("whole, with its mirror", made.whole && made.sheet != null)
        assertEquals(1, builds)
        // the cover was out before the mirror was made
        assertNotNull("the cover first", seenAtBuild)
        assertFalse(seenAtBuild!!.whole); assertNull(seenAtBuild!!.sheet)
        val files = File(dir, TrackArtStore.SHEET_DIR).listFiles()!!.filter { it.name.endsWith(".png") }
        assertEquals("on disk", 1, files.size)

        // another start of the app: read, not made
        val again = TrackArtStore(dir, direct, build = { c -> builds++; MirrorCanvas.build(c) }) { bytes }
        again.follow(PlayerState(track = t("1")))
        val read = again.ready.value.getValue(t("1").id)
        assertEquals("not made again", 1, builds)
        assertTrue(read.whole)
        val a = made.sheet!!; val b = read.sheet!!
        assertEquals(a.cell, b.cell); assertEquals(a.margin, b.margin); assertEquals(a.bitmap.width, b.bitmap.width)
        // as it was made: colour and the melt's alpha, to the rounding of a stored pixel
        var worst = 0
        var y = 0
        while (y < a.bitmap.height) {
            var x = 0
            while (x < a.bitmap.width) {
                val p = a.bitmap.getPixel(x, y); val q = b.bitmap.getPixel(x, y)
                for (sh in intArrayOf(24, 16, 8, 0)) worst = maxOf(worst, abs((p ushr sh and 255) - (q ushr sh and 255)))
                x += 7
            }
            y += 7
        }
        assertTrue("read back as made (most off by $worst)", worst <= 2)
    }

    @Test fun theOnesLongestUnusedAreDeleted() {
        val dir = java.nio.file.Files.createTempDirectory("art").toFile()
        val sheets = File(dir, TrackArtStore.SHEET_DIR).apply { mkdirs() }
        val now = System.currentTimeMillis()
        for (i in 0 until TrackArtStore.MAX_SHEETS + 2) File(sheets, "old$i.png").apply { writeBytes(byteArrayOf(1)); setLastModified(now - 1_000_000L + i * 1000L) }
        val bytes = cover()
        TrackArtStore(dir, direct) { bytes }.follow(PlayerState(track = t("1")))
        val left = sheets.listFiles()!!.map { it.name }
        assertEquals(TrackArtStore.MAX_SHEETS, left.size)
        assertFalse("the oldest went", "old0.png" in left || "old1.png" in left || "old2.png" in left)
        assertTrue("the newest stay", "old${TrackArtStore.MAX_SHEETS + 1}.png" in left && left.any { !it.startsWith("old") })
    }
}
