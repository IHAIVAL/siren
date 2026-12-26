package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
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
import java.io.File
import java.nio.file.Files

/**
 * 3.2.0 C1 (docs/CUSTOM_MOTION_PLAN.md 4): the user's own moving covers bound, changed and taken off; one file per video;
 * files no bind uses cleared; kept over a restart; album keys with Hangul and kana; the same song by name within 3 s.
 */
@RunWith(RobolectricTestRunner::class)
class MyMotionStoreTest {
    private class Rig(val root: File = Files.createTempDirectory("mymotion").toFile()) {
        val dir = File(root, "my_motion")
        val covers = File(root, "covers")
        val record = File(root, "keep/my_motion.json")
        var now = 1_000L
        var w = 1080; var h = 1080; var ms = 10_000L; var mime = "video/avc"
        var pics = 0
        var judging: () -> Unit = {}
        fun store() = MyMotionStore(dir, covers, record, { it.run() },
            probe = { MyMotionGate.Probe(mime, w, h, ms, (ms * 30 / 1000).toInt(), false) },
            strip = { s, d -> s.copyTo(d, true); intArrayOf(w, h) },
            firstPicture = { _, d, _ -> pics++; d.writeBytes(byteArrayOf(1, 2)); true },
            judge = { judging(); null },
            clock = { now })
        val store = store()
        fun stage(bytes: ByteArray) = store.stage { bytes.inputStream() }
    }

    private fun sp(x: String, title: String = "Lemon", artist: String = "米津玄師", album: String = "STRAY SHEEP", ms: Long = 255_000) =
        Track(TrackId.of(Source.SPOTIFY, x), title, artist, album, ms)
    private fun local(x: String, title: String = "Lemon", artist: String = "米津玄師", album: String = "STRAY SHEEP", ms: Long = 256_500) =
        Track(TrackId.of(Source.LOCAL, x), title, artist, album, ms)

    @Test fun aSquareBoundToASongIsItsClipOnTheCoverWithItsCover() {
        val r = Rig()
        val st = r.stage(byteArrayOf(1, 2, 3))
        assertTrue(st.ok)
        assertEquals(MyMotionStore.Put.OK, r.store.bindSong(sp("a"), st))
        val c = r.store.clipFor(sp("a"))!!
        assertTrue(c.onCover)
        assertTrue(c.file.isFile); assertEquals(c.file.parentFile, r.dir)
        assertNotNull(c.still)
        val key = r.store.coverKey(sp("a"))!!
        assertTrue(key.startsWith("file://" + r.covers.path + "/mm_"))
        // (nothing of the stage is left)
        assertEquals(listOf("${c.file.nameWithoutExtension}.jpg", c.file.name).sorted(), r.dir.list()!!.sorted())
        r.store.follow(PlayerState(track = sp("a"), upNext = listOf(sp("b", title = "other"))))
        assertEquals(setOf(sp("a").id), r.store.ready.value.keys)
    }

    @Test fun aTallClipIsNotOnTheCoverAndChangesNoCover() {
        val r = Rig(); r.w = 1080; r.h = 1920
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(9)))
        val c = r.store.clipFor(sp("a"))!!
        assertFalse(c.onCover)
        assertNull(r.store.coverKey(sp("a")))
    }

    /** The ✕ in Settings: the song's name keeps no cover either (it did: the player went on showing it). */
    @Test fun takenOffInSettingsTheSongHasNoneAnyMore() {
        val r = Rig()
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(1, 2, 3)))
        val row = r.store.list().single()
        r.store.remove(row.key)
        assertNull(r.store.clipFor(sp("a")))
        assertTrue(r.store.list().isEmpty())
        assertTrue(r.dir.list()!!.isEmpty())
    }

    @Test fun aRefusedFileIsNotKeptAndSaysWhy() {
        val r = Rig(); r.ms = 52_000
        val st = r.stage(byteArrayOf(1))
        assertFalse(st.ok)
        assertEquals(listOf(MyMotionGate.Rule.LENGTH), st.verdict!!.failed)
        assertEquals(MyMotionStore.Put.NOT_STAGED, r.store.bindSong(sp("a"), st))
        assertNull(r.store.clipFor(sp("a")))
        assertEquals("lines: length", r.store.lastRefusal)
        r.store.cancel()
        assertTrue(r.dir.list()!!.isEmpty())
        val empty = r.store.stage { ByteArray(0).inputStream() }
        assertEquals(MyMotionStore.Refusal.READ, empty.refused)
    }

    @Test fun theSameVideoIsKeptOnceAndGoesWithItsLastBind() {
        val r = Rig()
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(5, 5)))
        r.store.bindSong(sp("b", title = "Flamingo"), r.stage(byteArrayOf(5, 5)))
        assertEquals(1, r.dir.listFiles { f -> f.name.endsWith(".mp4") }!!.size)
        assertEquals(Triple(1, 2, 0), r.store.counts())
        r.store.unbindSong(sp("a"))
        assertNull(r.store.clipFor(sp("a")))
        assertNotNull(r.store.clipFor(sp("b", title = "Flamingo")))
        assertEquals(1, r.dir.listFiles { f -> f.name.endsWith(".mp4") }!!.size)
        r.store.unbindSong(sp("b", title = "Flamingo"))
        assertTrue(r.dir.list()!!.isEmpty())
        assertTrue(r.covers.list().orEmpty().isEmpty())
    }

    @Test fun changingASongsClipDropsTheOldFile() {
        val r = Rig()
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
        val first = r.store.clipFor(sp("a"))!!.file
        val n0 = r.store.changes.value
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(2)))
        val second = r.store.clipFor(sp("a"))!!.file
        assertFalse(first == second)
        assertFalse(first.exists())
        assertTrue(r.store.changes.value > n0)
    }

    @Test fun keptOverARestartAndOrphansCleared() {
        val r = Rig()
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
        File(r.dir, "stray.mp4").writeBytes(byteArrayOf(1))
        File(r.dir, "in.part").writeBytes(byteArrayOf(1))
        File(r.covers, "mm_dead.jpg").writeBytes(byteArrayOf(1))
        File(r.covers, "lalbum1.jpg").writeBytes(byteArrayOf(1)) // a local album's own cover: not ours
        val again = r.store()
        again.tidy()
        assertNotNull(again.clipFor(sp("a")))
        assertFalse(File(r.dir, "stray.mp4").exists())
        assertFalse(File(r.dir, "in.part").exists())
        assertFalse(File(r.covers, "mm_dead.jpg").exists())
        assertTrue(File(r.covers, "lalbum1.jpg").exists())
    }

    private val damages = listOf<(ByteArray) -> ByteArray>({ ByteArray(0) }, { ByteArray(it.size) }, { it.copyOf(it.size / 2) })
    private fun Rig.files() = (dir.list()!! + covers.list()!!).sorted()

    /** Audit 12-25 ART-5: a record that could not be read was taken for one of no covers, and every cover put in was deleted at the start. */
    @Test fun aDamagedRecordTakesNoCoverWithIt() {
        for (damage in damages) {
            val r = Rig()
            r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
            r.store.bindSong(sp("b", title = "Flamingo"), r.stage(byteArrayOf(2)))
            // the app is opened again, and one more is put in
            val second = r.store()
            second.tidy()
            second.bindSong(sp("c", title = "Loser"), second.stage { byteArrayOf(3).inputStream() })
            val files = r.files()
            assertEquals(9, files.size)
            val left = damage(r.record.readBytes())
            r.record.writeBytes(left)
            repeat(3) { run ->
                val s = r.store()
                s.tidy()
                assertEquals("start $run", files, (r.files()).filter { it in files })
                // those there at the last start are shown still
                assertNotNull(s.clipFor(sp("a")))
                assertNotNull(s.clipFor(sp("b", title = "Flamingo")))
                // (another is put in and taken off: the record is written anew)
                s.bindSong(sp("d", title = "Paprika"), s.stage { byteArrayOf(4).inputStream() })
                s.unbindSong(sp("d", title = "Paprika"))
            }
            assertEquals("the damaged one is kept", left.toList(), File(r.record.path + ".broken1").readBytes().toList())
            // the one put in after that start is not shown, but it is there: put in again it is the same file
            val s = r.store()
            s.bindSong(sp("c", title = "Loser"), s.stage { byteArrayOf(3).inputStream() })
            assertNotNull(s.clipFor(sp("c", title = "Loser")))
            assertEquals(files, r.files())
        }
    }

    @Test fun aRecordDamagedBeforeItWasEverReadTakesNoCoverWithIt() {
        for (damage in damages) {
            val r = Rig()
            r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
            val files = r.files()
            r.record.writeBytes(damage(r.record.readBytes()))
            repeat(2) { r.store().tidy() }
            assertEquals(files, r.files())
        }
    }

    @Test fun aRecordThatWasNotYetInItsPlaceIsRead() {
        for (first in listOf(null, ByteArray(0))) {
            val r = Rig()
            r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
            assertTrue(r.record.renameTo(File(r.record.path + ".tmp")))
            first?.let { r.record.writeBytes(it) }
            val s = r.store()
            s.tidy()
            assertNotNull(s.clipFor(sp("a")))
            assertNotNull("and at the next start", r.store().clipFor(sp("a")))
        }
    }

    @Test fun aRecordThatIsGoneTakesNoCoverWithIt() {
        val r = Rig()
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
        val second = r.store()
        second.tidy()
        second.bindSong(sp("b", title = "Flamingo"), second.stage { byteArrayOf(2).inputStream() })
        val files = r.files()
        assertTrue(r.record.delete())
        repeat(2) {
            val s = r.store()
            s.tidy()
            assertNotNull(s.clipFor(sp("a")))
            s.bindSong(sp("d", title = "Paprika"), s.stage { byteArrayOf(4).inputStream() })
            s.unbindSong(sp("d", title = "Paprika"))
        }
        assertEquals(files, r.files())
    }

    @Test fun theSameSongOnAnotherSourceByNameAndLength() {
        val r = Rig()
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
        assertNotNull(r.store.clipFor(local("content://media/1")))
        assertNull(r.store.clipFor(local("content://media/1", ms = 260_000)))
        assertNull(r.store.clipFor(local("content://media/1", title = "Flamingo")))
        // (a song's own clip comes before its album's)
        r.store.bindAlbum("米津玄師", "STRAY SHEEP", r.stage(byteArrayOf(2)))
        assertEquals(r.store.songClip(sp("a"))!!.file, r.store.clipFor(sp("a"))!!.file)
        assertEquals(r.store.albumClip("米津玄師", "STRAY SHEEP")!!.file, r.store.clipFor(sp("z", title = "感電"))!!.file)
    }

    @Test fun albumKeysKeepHangulAndKanaAndTakeTheFirstArtist() {
        assertEquals("a:아이유|꽃갈피", MyMotionStore.Keys.album("아이유", "꽃갈피"))
        assertEquals("a:ヨルシカ|だから僕は音楽を辞めた", MyMotionStore.Keys.album("ヨルシカ, suis", "だから僕は音楽を辞めた (Deluxe)"))
        assertNull(MyMotionStore.Keys.album("", "x"))
        val r = Rig()
        r.store.bindAlbum("아이유", "꽃갈피", r.stage(byteArrayOf(3)))
        assertNotNull(r.store.clipFor(sp("q", "나의 옛날이야기", "아이유", "꽃갈피 ")))
        assertNotNull(r.store.albumClip("아이유, 다른 가수", "꽃갈피"))
        assertEquals(1, r.store.list().size)
        assertTrue(r.store.list()[0].album)
    }

    @Test fun overTheTotalCapNothingIsKept() {
        val r = Rig()
        val big = ByteArray(1024)
        val st = r.stage(big)
        // (a stand-in of 1 GB already kept)
        java.io.RandomAccessFile(File(r.dir, "0000.mp4"), "rw").use { it.setLength(MyMotionGate.TOTAL_CAP) }
        assertEquals(MyMotionStore.Put.FULL, r.store.bindSong(sp("a"), st))
        assertNull(r.store.clipFor(sp("a")))
    }

    @Test fun takingOffASongLeavesItsAlbum() {
        val r = Rig()
        r.store.bindAlbum("米津玄師", "STRAY SHEEP", r.stage(byteArrayOf(2)))
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
        r.store.unbindSong(sp("a"))
        assertEquals(r.store.albumClip("米津玄師", "STRAY SHEEP")!!.file, r.store.clipFor(sp("a"))!!.file)
        r.store.unbindAlbum("米津玄師", "STRAY SHEEP")
        assertNull(r.store.clipFor(sp("a")))
    }

    /** C5: Settings' Canvas "보관한 영상" clearing (Canvas's and Apple's stores) leaves the user's own videos as they are. */
    @Test fun clearingCanvasAndAppleKeepsMine() {
        val r = Rig()
        val cache = File(r.root, "cache").apply { mkdirs() }
        r.store.bindSong(sp("a"), r.stage(byteArrayOf(1)))
        r.store.bindAlbum("아이유", "꽃갈피", r.stage(byteArrayOf(2)))
        val canvas = CanvasStore(File(cache, CanvasStore.DIR).apply { mkdirs() }, { it.run() }, { null }, { CanvasStore.Mode.ALWAYS }, { false },
            likedDir = File(r.root, CanvasStore.LIKED_DIR), recordFile = File(r.root, CanvasStore.RECORD))
        val motion = MotionStore(File(cache, MotionStore.DIR).apply { mkdirs() }, { it.run() }, { MotionStore.Look(null) }, { MotionStore.Look(null) },
            asking = { false }, recordFile = File(r.root, MotionStore.RECORD))
        val files = r.dir.list()!!.sorted()
        canvas.clear(); motion.clear()
        assertEquals(files, r.dir.list()!!.sorted())
        assertNotNull(r.store.clipFor(sp("a")))
        assertEquals(2, r.store.list().size)
        assertEquals("kept over a restart", 2, r.store().list().size)
    }

    /** The player follows its song on the main thread while a tall video is looked through, which takes seconds (audit ART-1). */
    @Test fun thePlayerDoesNotWaitWhileAVideoIsLookedThrough() {
        val r = Rig(); r.w = 1080; r.h = 1920
        val st = r.stage(byteArrayOf(9))
        val looking = java.util.concurrent.CountDownLatch(1)
        val seen = java.util.concurrent.CountDownLatch(1)
        r.judging = { looking.countDown(); seen.await() }
        val put = java.util.concurrent.FutureTask { r.store.bindSong(sp("a"), st) }
        Thread(put).start()
        looking.await()
        val follow = java.util.concurrent.FutureTask { r.store.follow(PlayerState(track = sp("a"))); r.store.keepBack(sp("b", title = "Flamingo")) }
        Thread(follow).start()
        // (long: a slow machine is not a lock)
        val free = runCatching { follow.get(20, java.util.concurrent.TimeUnit.SECONDS) }.isSuccess
        seen.countDown()
        assertEquals(MyMotionStore.Put.OK, put.get())
        assertTrue("the player waited for the video", free)
        assertEquals("and has it once it is in", setOf(sp("a").id), r.store.ready.value.keys)
        assertEquals("nothing of the stage is left", 2, r.dir.list()!!.size)
    }

    /** The sheet is closed while its video is looked through: nothing is bound, and nothing is left. */
    @Test fun aVideoLetGoOfWhileItIsLookedThroughIsNotPutIn() {
        val r = Rig(); r.w = 1080; r.h = 1920
        val st = r.stage(byteArrayOf(9))
        r.judging = { r.store.cancel() }
        assertEquals(MyMotionStore.Put.NOT_STAGED, r.store.bindSong(sp("a"), st))
        assertNull(r.store.clipFor(sp("a")))
        assertTrue(r.dir.list()!!.isEmpty())
    }
}
