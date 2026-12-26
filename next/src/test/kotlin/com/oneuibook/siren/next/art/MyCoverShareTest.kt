package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.oneuibook.siren.next.core.ffi.Cover
import com.oneuibook.siren.next.core.ffi.CoverCrop
import com.oneuibook.siren.next.core.ffi.CoverPhoto
import com.oneuibook.siren.next.core.ffi.GivenCover
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
import java.nio.file.Files

/**
 * C7 (docs/CUSTOM_MOTION_PLAN.md; user card 12-19 18:47 KST "다음 빌드에 넣기"): the user's own covers the same on two of the
 * user's devices. What the core carries between them (core/siren-link, tests/share.rs) is done here by hand.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MyCoverShareTest {
    private class Phone(var now: Long = 1_000L) {
        val root: File = Files.createTempDirectory("covershare").toFile()
        val dir = File(root, "my_motion")
        val covers = File(root, "covers")
        var ms = 10_000L
        var songs = emptyList<LocalSong>()
        val told = ArrayList<String>()
        lateinit var store: MyMotionStore
        lateinit var share: MyCoverShare

        init { open() }

        /** The app is opened (again). */
        fun open() {
            store = MyMotionStore(dir, covers, File(root, "keep/my_motion.json"), { it.run() },
                probe = { MyMotionGate.Probe("video/avc", 1080, 1080, ms, (ms * 30 / 1000).toInt(), false) },
                strip = { s, d -> s.copyTo(d, true); intArrayOf(1080, 1080) },
                firstPicture = { _, d, _ -> d.writeBytes(byteArrayOf(1, 2)); true },
                judge = { null },
                clock = { now })
            store.tidy()
            store.localAlbum = { t -> songs.firstOrNull { it.trackId == t.id }?.albumKey }
            store.localNames = { k -> songs.filter { it.albumKey == k }.map { it.artist to it.album } }
            share = MyCoverShare(store) { songs }
            store.told = { k -> share.portable(k)?.let { told += it } }
        }

        fun video(vararg b: Byte) = store.stage { b.inputStream() }

        /** The files it wants from [o]; how many came. */
        fun fetch(o: Phone): Int {
            var n = 0
            while (true) {
                val name = share.wanted().firstOrNull { o.share.file(it) != null } ?: return n
                assertTrue("over and over: $name", ++n < 20)
                val f = File(root, "part")
                o.share.file(name)!!.copyTo(f, true)
                share.came(name, f)
                f.delete()
            }
        }

        /** As the core: what [o] has later than this. */
        fun hear(o: Phone) {
            for (k in o.share.keys()) {
                val c = o.share.cover(k)!!
                if (c.at > (share.cover(k)?.at ?: 0L)) share.put(k, c)
            }
        }
        fun meet(o: Phone) { hear(o); o.hear(this); fetch(o); o.fetch(this) }
    }

    private fun same(a: Phone, b: Phone) = assertEquals(a.share.keys().associateWith { a.share.cover(it) }, b.share.keys().associateWith { b.share.cover(it) })

    private fun track(source: Source, id: String, title: String = "Lemon", artist: String = "米津玄師", album: String = "STRAY SHEEP", art: String? = null) =
        Track(TrackId.of(source, id), title, artist, album, 255_000, artUrl = art)

    private fun song(id: Long, albumId: Long, artist: String, title: String = "S$id", album: String = "밤 편지") =
        LocalSong(id, "content://media/$id", title, artist, album, albumId, 255_000, 0, 1, 1, "lalbum:$albumId")

    private fun png(w: Int, h: Int): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).drawColor(Color.RED)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @Test fun aVideoGivenOnOneShowsOnTheOther() {
        val a = Phone(); val b = Phone()
        val t = track(Source.SPOTIFY, "x")
        a.store.bindSong(t, a.video(1, 2, 3))
        b.meet(a)
        val c = b.store.clipFor(t)!!
        assertTrue(c.onCover)
        assertEquals(listOf<Byte>(1, 2, 3), c.file.readBytes().toList())
        assertNotNull(b.store.coverKey(t))
        assertNotNull(c.still)
        same(a, b)
        assertEquals("one row for the song", 1, b.store.list().size)
        assertEquals(MyCoverShare.Waiting(), b.share.waiting.value)
        // (told, for a third device that asked for the file while it wasn't here)
        assertEquals(a.share.keys().toSet(), b.told.toSet())
        // the same after both were closed
        a.open(); b.open()
        same(a, b)
        assertNotNull(b.store.clipFor(t))
    }

    @Test fun theOldCoverStaysUntilTheNewOneIsWhole() {
        val a = Phone(); val b = Phone()
        val t = track(Source.SPOTIFY, "x")
        b.store.bindSong(t, b.video(9))
        val old = b.store.coverKey(t)
        a.now = 2_000
        a.store.bindSong(t, a.video(1, 2, 3))
        b.hear(a)
        assertEquals(old, b.store.coverKey(t))
        assertEquals(1, b.share.waiting.value.coming)
        // (closed meanwhile)
        b.open()
        assertEquals(old, b.store.coverKey(t))
        assertEquals(1, b.fetch(a))
        assertNotEquals(old, b.store.coverKey(t))
        assertEquals("the old one's files went", 2, b.dir.listFiles { f -> f.isFile }!!.size)
        same(a, b)
        // taken off there: gone here at once, though its file was only coming
        a.now = 3_000
        a.store.bindSong(t, a.video(5))
        b.hear(a)
        a.now = 4_000
        a.store.unbindSong(t)
        b.meet(a)
        assertNull(b.store.coverKey(t))
        assertTrue(b.share.wanted().isEmpty())
        same(a, b)
    }

    @Test fun aChangeHereIsLaterThanOneOfADeviceWhoseClockIsAhead() {
        val a = Phone(now = 9_000_000); val b = Phone(now = 1_000)
        val t = track(Source.SPOTIFY, "x")
        a.store.bindSong(t, a.video(1))
        b.meet(a)
        b.store.unbindSong(t)
        a.meet(b)
        assertNull(a.store.clipFor(t))
        same(a, b)
        b.store.bindSong(t, b.video(2))
        a.meet(b)
        assertEquals(listOf<Byte>(2), a.store.clipFor(t)!!.file.readBytes().toList())
    }

    @Test fun aPhotosCropsComeAndThenItsPhoto() {
        val a = Phone(); val b = Phone()
        val t = track(Source.SPOTIFY, "x")
        val st = a.store.stagePhoto { png(3000, 4000).inputStream() }
        val box = CropMath.fit(st.w, st.h, 3f / 4f)
        val alt = CropMath.fit(st.w, st.h, 9f / 16f, cx = 0.3f)
        assertEquals(MyMotionStore.Put.OK, a.store.putPhotoSong(t, st.src!!, box, alt))
        b.hear(a)
        assertEquals("the crop, its square, the narrow one", 3, b.share.wanted().size)
        assertEquals("and the photo", 4, b.fetch(a))
        val clip = b.store.clipFor(t)!!
        assertTrue(clip.stillOnly)
        assertEquals(a.store.clipFor(t)!!.let { it.w to it.h }, clip.let { it.w to it.h })
        b.store.narrow = true; a.store.narrow = true
        assertEquals(a.store.clipFor(t)!!.let { it.w to it.h }, b.store.clipFor(t)!!.let { it.w to it.h })
        assertNotNull(b.store.coverKey(t))
        assertEquals(st.src, b.store.photoOf(t, t.artist, t.album, false)!!.src)
        same(a, b)
        a.open(); b.open()
        same(a, b)
        // cropped again there: the photo is there already
        b.now = 5_000
        assertEquals(MyMotionStore.Put.OK, b.store.putPhotoSong(t, st.src!!, CropMath.fit(st.w, st.h, 1f)))
        a.hear(b)
        assertEquals(1, a.fetch(b))
        assertEquals(b.store.coverKey(t)!!.substringAfter("?v="), a.store.coverKey(t)!!.substringAfter("?v="))
        same(a, b)
    }

    @Test fun whatThisDeviceCannotPlayIsNotTakenNorAskedForAgain() {
        val a = Phone(); val b = Phone().apply { ms = 52_000 }
        val t = track(Source.SPOTIFY, "x")
        a.store.bindSong(t, a.video(1))
        b.meet(a)
        assertNull(b.store.clipFor(t))
        assertEquals(MyCoverShare.Waiting(refused = 1), b.share.waiting.value)
        assertTrue(b.share.wanted().isEmpty())
        assertEquals("from another device: lines: length", b.store.lastRefusal)
        // (it still knows of it, so nothing is sent back and forth)
        same(a, b)
        b.open()
        assertTrue(b.share.wanted().isEmpty())
        // another one there: this one plays
        b.ms = 10_000; a.now = 2_000
        a.store.bindSong(t, a.video(2))
        b.meet(a)
        assertNotNull(b.store.clipFor(t))
    }

    @Test fun aFileThatIsNotTheOneNamedIsNotTaken() {
        val a = Phone(); val b = Phone()
        val t = track(Source.SPOTIFY, "x")
        a.store.bindSong(t, a.video(1))
        b.hear(a)
        val f = File(b.root, "part").apply { writeBytes(byteArrayOf(7)) }
        b.share.came(b.share.wanted().single(), f)
        assertNull(b.store.clipFor(t))
        assertEquals(1, b.share.waiting.value.refused)
    }

    @Test fun anAlbumOfFilesIsTheSameAlbumOnBoth() {
        val a = Phone(); val b = Phone()
        a.songs = listOf(song(1, 10, "아이유"), song(2, 10, "아이유, Someone"), song(3, 10, "Another"), song(4, 11, "Other"))
        // (its number is another there, and one song is missing)
        b.songs = listOf(song(71, 77, "아이유"), song(73, 77, "Another"), song(74, 78, "Other"))
        val art = MyMotionStore.Keys.local("lalbum:10")
        a.store.bindAlbum("아이유", "밤 편지", a.video(1), local = "lalbum:10")
        assertEquals(listOf("d:아이유|밤편지"), a.share.keys())
        b.meet(a)
        assertNotNull(b.store.localCover("lalbum:77", emptyList()))
        assertNull(b.store.localCover("lalbum:78", emptyList()))
        // taken off on b
        b.now = 2_000
        b.store.unbindAlbum("아이유", "밤 편지", "lalbum:77")
        a.hear(b)
        assertNull(a.store.localCover("lalbum:10", emptyList()))
        assertFalse(a.store.list().any { it.key == art })
        // no such album on c, and its songs not read on d: no place for it
        a.now = 3_000
        a.store.bindAlbum("아이유", "밤 편지", a.video(1), local = "lalbum:10")
        val c = Phone().apply { songs = listOf(song(5, 10, "Nobody", album = "밤 편지")) }
        for (p in listOf(c, Phone())) assertFalse(p.share.put("d:아이유|밤편지", a.share.cover("d:아이유|밤편지")!!))
        // a's songs aren't read yet: it says nothing of it
        a.songs = emptyList()
        assertTrue(a.share.keys().none { it.startsWith("d:") || it.startsWith("l:") })
    }

    @Test fun aSongFileGoesByItsName() {
        val a = Phone(); val b = Phone()
        val here = track(Source.LOCAL, "5"); val there = track(Source.LOCAL, "805")
        a.store.bindSong(here, a.video(1))
        assertEquals("its number is this device's only", listOf(MyMotionStore.Keys.name(here)), a.share.keys())
        b.meet(a)
        assertNotNull(b.store.clipFor(there))
        val row = b.store.list().single()
        assertEquals("Lemon · 米津玄師", row.label)
        // the ✕ there: gone from the file it was given to, too
        b.now = 2_000
        b.store.remove(row.key)
        a.meet(b)
        assertNull(a.store.clipFor(here))
        assertTrue(a.store.list().isEmpty() && a.dir.listFiles { f -> f.isFile }!!.isEmpty())
        same(a, b)
        // given again there: the file's own older one does not stay in front
        a.now = 3_000
        a.store.bindSong(here, a.video(1)); b.meet(a)
        b.now = 4_000
        b.store.bindSong(there, b.video(2)); a.meet(b)
        assertEquals(listOf<Byte>(2), a.store.clipFor(here)!!.file.readBytes().toList())
    }

    @Test fun anAlbumsCoverComesWithTheListsPictures() {
        val a = Phone(); val b = Phone()
        val url = "https://i.scdn.co/image/ab67616d00001e02" + "a".repeat(24)
        a.store.bindAlbum("米津玄師", "STRAY SHEEP", a.video(1), url)
        b.meet(a)
        assertNotNull(b.store.albumCover(url))
        same(a, b)
    }

    @Test fun withoutRoomNothingIsFetched() {
        val b = Phone()
        val big = Cover(5, GivenCover("0".repeat(24), "Lemon", 0, MyMotionGate.TOTAL_CAP + 1, null), emptyList())
        assertTrue(b.share.put("t:spotify:x", big))
        assertTrue(b.share.wanted().isEmpty())
        assertEquals(MyCoverShare.Waiting(full = 1), b.share.waiting.value)
    }

    @Test fun onlyWhatIsACoverHereIsGivenOut() {
        val a = Phone()
        a.store.bindSong(track(Source.SPOTIFY, "x"), a.video(1))
        for (n in listOf("my_motion.json", "in.mp4", "../keep/my_motion.json", "my_.jpg", "coming", "")) assertNull(n, a.share.file(n))
        // nor is a thing of a newer Siren, or a device's own number, taken for one
        val id = "0".repeat(24)
        val odd = CoverPhoto("round", id, CoverCrop(0, 0, 1_000_000, 1_000_000, 500_000), null)
        assertFalse(a.share.put("t:spotify:y", Cover(5, GivenCover(id, "", 0, 1, odd), emptyList())))
        for (k in listOf("t:local:5", "l:lalbum:5", "d:x", "zz")) assertFalse(k, a.share.put(k, Cover(5, null, emptyList())))
    }

    /** A cover of a song in a PC's own folder stays on that PC; a music server's song is the same song on every device. */
    @Test fun aPcFoldersSongDoesNotTravel() {
        assertTrue(MyCoverShare.travels("t:local:net.0a1b2c3d.77"))
        assertFalse(MyCoverShare.travels("t:local:net.00000000.77"))
        assertFalse(MyCoverShare.travels("t:local:12"))
    }
}
