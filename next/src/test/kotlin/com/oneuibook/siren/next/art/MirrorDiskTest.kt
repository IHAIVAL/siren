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
 * cover is out before its full mirror is made — with the quick mirror made with it, never alone (0.0.15 b65 G11).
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
        // (only the full sheet is held up: the quick one is made with the cover, b65 G11)
        val store = TrackArtStore(dir, mirrors, covers, build = { c, cell ->
            if (cell == MirrorCanvas.CELL) { building.countDown(); letGo.await(20, TimeUnit.SECONDS) }
            MirrorCanvas.build(c, cell)
        }) { bytes }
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
            assertNotNull("it comes with a mirror of its own (b65 G11: never a cover alone)", second.sheet)
            val one = store.ready.value.getValue(t("1").id)
            assertFalse("the first song still waits for its full mirror", one.whole)
            assertNotNull("but it has its quick mirror", one.sheet)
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
        first = TrackArtStore(dir, direct, build = { c, cell ->
            if (cell == MirrorCanvas.CELL) { builds++; seenAtBuild = first.ready.value[t("1").id] }
            MirrorCanvas.build(c, cell)
        }) { bytes }
        first.follow(PlayerState(track = t("1")))
        val made = first.ready.value.getValue(t("1").id)
        assertTrue("whole, with its mirror", made.whole && made.sheet != null)
        assertEquals(1, builds)
        // the cover was out before the full mirror was made, with its quick mirror (b65 G11)
        assertNotNull("the cover first", seenAtBuild)
        assertFalse(seenAtBuild!!.whole)
        assertNotNull("with a mirror of its own", seenAtBuild!!.sheet)
        assertEquals("the quick one", MirrorCanvas.QUICK_CELL, seenAtBuild!!.sheet!!.cell)
        val files = File(dir, TrackArtStore.SHEET_DIR).listFiles()!!.filter { it.name.endsWith(".png") }
        assertEquals("on disk", 1, files.size)

        // another start of the app: read, not made
        val again = TrackArtStore(dir, direct, build = { c, cell -> if (cell == MirrorCanvas.CELL) builds++; MirrorCanvas.build(c, cell) }) { bytes }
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

    /**
     * 0.0.15 b65 G11 (recording `c6bbf3b8`, user "미러가 커버와 같이 안 움직임", a repeat report): no [Art] is ever
     * published without a mirror; the song ⏭ brings in ([TrackArtStore.want]) goes to the head of the full sheets'
     * queue; and a song that has fallen out of the playing one and the two ahead has no full sheet made for it.
     */
    @Test fun aSkipsSongJumpsTheQueueAndDroppedSongsAreNotMade() {
        val dir = java.nio.file.Files.createTempDirectory("art").toFile()
        val bytes = cover()
        val queued = ArrayList<Runnable>()
        val held = object : AbstractExecutorService() {
            override fun execute(command: Runnable) { queued += command }
            override fun shutdown() {}
            override fun shutdownNow() = mutableListOf<Runnable>()
            override fun isShutdown() = false
            override fun isTerminated() = false
            override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
        }
        val full = ArrayList<Int>()
        val store = TrackArtStore(dir, held, direct, build = { c, cell -> if (cell == MirrorCanvas.CELL) full += c.width; MirrorCanvas.build(c, cell) }) { bytes }
        store.follow(PlayerState(track = t("1"), upNext = listOf(t("2"), t("3"))))
        for (i in 1..3) {
            val a = store.ready.value.getValue(t("$i").id)
            assertNotNull("song $i: a mirror with its cover", a.sheet)
            assertFalse("song $i: the full sheet is still to come", a.whole)
        }
        assertEquals(listOf(t("1").id, t("2").id, t("3").id), store.waiting())
        store.want(t("4"))
        assertEquals("the song ⏭ brings in is made first", t("4").id, store.waiting().first())
        assertNotNull("and it has its mirror at once", store.ready.value.getValue(t("4").id).sheet)
        // the queue moves on: songs 2 and 3 are behind now, song 4 plays with song 1 ahead
        store.follow(PlayerState(track = t("4"), upNext = listOf(t("1"))))
        var n = 0
        while (n < queued.size && n < 64) queued[n++].run()
        assertEquals("only the two songs still needed get a full sheet", 2, full.size)
        assertTrue(store.ready.value.getValue(t("4").id).whole && store.ready.value.getValue(t("1").id).whole)
        assertFalse("the dropped song keeps its quick mirror only", store.ready.value.getValue(t("3").id).whole)
        assertNotNull(store.ready.value.getValue(t("3").id).sheet)
    }

    /**
     * 2.8.7 (user 12-13 "계속 재생중에 있는거정도는 좋아요 아니어도 미러 미리 처리해"): the songs of 이어서 재생 after the
     * ones made ready get their whole sheet onto the disk, nearest first, none of them liked; nothing of them in
     * memory; one already there is not made again; a list that changed drops what is no longer ahead; and when one of
     * them comes near, its cover comes out whole at once, read not made.
     */
    @Test fun theSongsFurtherAheadGetTheirSheetOntoTheDisk() {
        val dir = java.nio.file.Files.createTempDirectory("art").toFile()
        val bytes = cover()
        val asked = ArrayList<String>()
        var full = 0
        val queued = ArrayList<Runnable>()
        val held = object : AbstractExecutorService() {
            override fun execute(command: Runnable) { queued += command }
            override fun shutdown() {}
            override fun shutdownNow() = mutableListOf<Runnable>()
            override fun isShutdown() = false
            override fun isTerminated() = false
            override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
        }
        val store = TrackArtStore(dir, direct, build = { c, cell -> if (cell == MirrorCanvas.CELL) full++; MirrorCanvas.build(c, cell) }) { url -> asked += url; bytes }
        store.farIo = held
        store.farGapMs = 0
        val sheets = File(dir, TrackArtStore.SHEET_DIR)
        fun onDisk() = sheets.listFiles()?.count { it.name.endsWith(".png") } ?: 0

        val ahead = (4..30).map { t("$it") }
        store.followFar(ahead)
        assertEquals("one run for the whole list", 1, queued.size)
        // (the list changes before the run: the songs skipped past are not made)
        store.followFar(ahead.drop(2))
        assertEquals("still the one run", 1, queued.size)
        queued.removeAt(0).run()
        assertEquals("the nearest " + TrackArtStore.FAR_MAX + ", no more", TrackArtStore.FAR_MAX, onDisk())
        assertEquals(TrackArtStore.FAR_MAX, full)
        assertEquals(TrackArtStore.FAR_MAX, store.farMade)
        assertEquals("nearest first", "https://i.scdn.co/image/6", asked.first())
        assertFalse("a song skipped past was not asked for", asked.any { it.endsWith("/4") || it.endsWith("/5") })
        assertTrue(store.hasSheet(t("6").artUrl!!) && store.hasSheet(t("25").artUrl!!))
        assertFalse("past the " + TrackArtStore.FAR_MAX, store.hasSheet(t("26").artUrl!!))
        assertTrue("nothing of them in memory", store.ready.value.isEmpty())
        assertTrue("no half-written file left", sheets.listFiles()!!.none { it.name.endsWith(".tmp") })

        // the same list again: nothing; the list one song on: only the one new song is made
        store.followFar(ahead.drop(2))
        assertTrue(queued.isEmpty())
        store.followFar(ahead.drop(3))
        queued.removeAt(0).run()
        assertEquals("one more made, the rest found on the disk", TrackArtStore.FAR_MAX + 1, full)

        // one of them comes near: whole at once, read from the disk
        store.follow(PlayerState(track = t("7")))
        assertTrue(store.ready.value.getValue(t("7").id).whole)
        assertEquals("not made again", TrackArtStore.FAR_MAX + 1, full)

        // a song without a cover, or a cover that does not come: passed over, the next ones still made
        val other = TrackArtStore(java.nio.file.Files.createTempDirectory("art").toFile(), direct) { url -> if (url.endsWith("/2")) null else bytes }
        other.farIo = direct; other.farGapMs = 0
        other.followFar(listOf(Track(TrackId("spotify:1"), "T1", "A"), t("2"), t("3")))
        assertFalse(other.hasSheet(t("2").artUrl!!))
        assertTrue(other.hasSheet(t("3").artUrl!!))
    }
}
