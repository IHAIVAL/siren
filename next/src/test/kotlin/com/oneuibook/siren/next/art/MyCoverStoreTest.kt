package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files

/**
 * 3.3.0 E2 (docs/COVER_EDIT_PLAN.md 3, 5): the user's cover photos kept, cropped, cropped again and taken off; a tall
 * crop a still-only clip, a wide one its own sides; the album's lists; a 3.2.0 record read as it was.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MyCoverStoreTest {
    private class Rig(val root: File = Files.createTempDirectory("mycover").toFile()) {
        val dir = File(root, "my_motion")
        val covers = File(root, "covers")
        val record = File(root, "keep/my_motion.json")
        var now = 1_000L
        fun store() = MyMotionStore(dir, covers, record, { it.run() },
            probe = { MyMotionGate.Probe("video/avc", 1080, 1080, 10_000, 300, false) },
            strip = { s, d -> s.copyTo(d, true); intArrayOf(1080, 1080) },
            firstPicture = { _, d, _ -> d.writeBytes(byteArrayOf(1, 2)); true },
            judge = { null },
            clock = { now })
        var store = store()
        fun photo(bytes: ByteArray) = store.stagePhoto { bytes.inputStream() }
    }

    /** A [w] × [h] PNG: its top half red, its bottom half blue (a wide one: left red, right blue). */
    private fun png(w: Int, h: Int): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint()
        p.color = Color.RED
        if (h >= w) c.drawRect(0f, 0f, w.toFloat(), h / 2f, p) else c.drawRect(0f, 0f, w / 2f, h.toFloat(), p)
        p.color = Color.BLUE
        if (h >= w) c.drawRect(0f, h / 2f, w.toFloat(), h.toFloat(), p) else c.drawRect(w / 2f, 0f, w.toFloat(), h.toFloat(), p)
        val o = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.PNG, 100, o)
        return o.toByteArray()
    }

    private fun sp(x: String, title: String = "Lemon", artist: String = "米津玄師", album: String = "STRAY SHEEP", ms: Long = 255_000,
                   art: String? = null) = Track(TrackId.of(Source.SPOTIFY, x), title, artist, album, ms, artUrl = art)

    private fun fileOf(key: String) = File(key.substring(7).substringBefore('?'))

    private fun red(c: Int) = Color.red(c) > 200 && Color.blue(c) < 60
    private fun blue(c: Int) = Color.blue(c) > 200 && Color.red(c) < 60

    @Test fun aPhotoIsKeptUprightSmallerAndWithoutItsFile() {
        val r = Rig()
        val st = r.photo(png(3200, 1800))
        assertTrue(st.ok)
        assertEquals(2560, st.w); assertEquals(1440, st.h)
        val kept = File(r.dir, st.src + MyMotionStore.SRC_END)
        assertTrue(kept.isFile)
        // (a JPEG: written again, so nothing of the picked file's own data comes with it)
        val head = kept.readBytes().take(2)
        assertEquals(listOf(0xFF.toByte(), 0xD8.toByte()), head)
        assertEquals(listOf(kept.name), r.dir.list()!!.toList())
    }

    @Test fun aSquareCropIsTheCoverAndStandsForTheSong() {
        val r = Rig()
        val st = r.photo(png(2000, 3000))
        val box = CropMath.fit(st.w, st.h, 1f, cy = 0.25f)
        assertEquals(MyMotionStore.Put.OK, r.store.putPhotoSong(sp("a"), st.src!!, box))
        val key = r.store.coverKey(sp("a"))!!
        val f = fileOf(key)
        assertTrue(f.name.startsWith(MyMotionStore.PHOTO_PREFIX) && !f.name.endsWith(MyMotionStore.SQUARE_END))
        val b = BitmapFactory.decodeFile(f.path)
        assertEquals(b.width, b.height)
        assertTrue(b.width <= MyCoverGate.SQUARE_PX)
        assertTrue(red(b.getPixel(b.width / 2, 10)))
        assertNull(r.store.clipFor(sp("a")))
        r.store.follow(PlayerState(track = sp("a"), upNext = listOf(sp("b", title = "other"))))
        assertEquals(setOf(sp("a").id), r.store.hides.value)
        assertTrue(r.store.ready.value.isEmpty())
    }

    @Test fun aTallCropIsAStillClipWithItsChosenSquare() {
        val r = Rig()
        val st = r.photo(png(1800, 3200))
        // (the whole photo, 9:16; its 대표 네모 at the top: the red half)
        val box = CropMath.fit(st.w, st.h, 9f / 16f).copy(sq = 0f)
        assertEquals(MyMotionStore.Put.OK, r.store.putPhotoSong(sp("a"), st.src!!, box))
        val c = r.store.clipFor(sp("a"))!!
        assertTrue(c.stillOnly); assertFalse(c.onCover)
        assertEquals(c.file, c.still)
        assertTrue(c.h > c.w)
        val sq = BitmapFactory.decodeFile(fileOf(r.store.coverKey(sp("a"))!!).path)
        assertEquals(sq.width, sq.height)
        assertTrue(red(sq.getPixel(sq.width / 2, sq.height / 2)))
        // (moved to the foot: blue)
        val st2 = r.photo(png(1800, 3200))
        r.store.putPhotoSong(sp("a"), st2.src!!, box.copy(sq = 1f))
        val sq2 = BitmapFactory.decodeFile(fileOf(r.store.coverKey(sp("a"))!!).path)
        assertTrue(blue(sq2.getPixel(sq2.width / 2, sq2.height / 2)))
    }

    @Test fun aWideCropIsItsMiddleWithItsWholePictureForTheSides() {
        val r = Rig()
        val st = r.photo(png(3200, 1800))
        val box = CropMath.fit(st.w, st.h, 16f / 9f).copy(sq = 0f)
        r.store.putPhotoSong(sp("a"), st.src!!, box)
        assertNull(r.store.clipFor(sp("a")))
        val key = r.store.coverKey(sp("a"))!!
        assertTrue(key.contains(MyMotionStore.SQUARE_END))
        val whole = r.store.wideFile(key)!!
        val b = BitmapFactory.decodeFile(whole.path)
        assertTrue(b.width > b.height)
        // (a wide one's square is always its middle, whatever [sq] says: half red, half blue)
        val sq = BitmapFactory.decodeFile(fileOf(key).path)
        assertTrue(red(sq.getPixel(sq.width / 4, sq.height / 2)))
        assertTrue(blue(sq.getPixel(sq.width * 3 / 4, sq.height / 2)))
        assertNull(r.store.wideFile("file://" + r.covers.path + "/mm_x.jpg?v=x"))
    }

    @Test fun croppingAgainStartsFromTheBoxAndKeepsOnePhoto() {
        val r = Rig()
        val st = r.photo(png(2000, 3000))
        val box = CropMath.fit(st.w, st.h, 1f, cy = 0.25f)
        r.store.putPhotoSong(sp("a"), st.src!!, box)
        val was = fileOf(r.store.coverKey(sp("a"))!!)
        val of = r.store.photoOf(sp("a"), "", "", forAlbum = false)!!
        assertEquals(st.src, of.src)
        assertEquals(box, of.box)
        val box2 = CropMath.fit(st.w, st.h, 3f / 4f)
        assertEquals(MyMotionStore.Put.OK, r.store.putPhotoSong(sp("a"), of.src, box2))
        assertFalse(was.exists())
        assertEquals(1, r.store.photoCounts().first)
        assertEquals(1, r.dir.list()!!.count { it.endsWith(MyMotionStore.SRC_END) })
        r.store.unbindSong(sp("a"))
        assertEquals(0, r.store.photoCounts().first)
        assertTrue(r.dir.list()!!.isEmpty())
        assertTrue(r.covers.list()!!.isEmpty())
    }

    @Test fun aPickedPhotoNotPutInGoes() {
        val r = Rig()
        r.photo(png(1000, 1000))
        r.store.cancel()
        assertTrue(r.dir.list()!!.isEmpty())
    }

    @Test fun refusals() {
        val r = Rig()
        val notPicture = r.photo(byteArrayOf(1, 2, 3, 4))
        assertEquals(MyMotionStore.Refusal.NOT_PICTURE, notPicture.refused)
        val big = r.store.stagePhoto { object : InputStream() {
            var n = 0L
            override fun read(): Int = if (n++ < MyCoverGate.MAX_READ + 10) 0 else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (n > MyCoverGate.MAX_READ + 10) return -1
                n += len; return len
            }
        } }
        assertEquals(MyMotionStore.Refusal.TOO_LARGE, big.refused)
        assertTrue(r.dir.list()!!.isEmpty())
        // (a crop under 480 px on its short side is not put in)
        val st = r.photo(png(1000, 1000))
        assertEquals(MyMotionStore.Put.NOT_STAGED, r.store.putPhotoSong(sp("a"), st.src!!, CropBox(0f, 0f, 0.4f, 0.4f)))
    }

    @Test fun anAlbumsCoverShowsForEverySizeOfItsPicture() {
        val r = Rig()
        val st = r.photo(png(1000, 1000))
        val big = "https://i.scdn.co/image/ab67616d0000b273" + "0123456789abcdef01234567"
        val small = "https://i.scdn.co/image/ab67616d00001e02" + "0123456789abcdef01234567"
        r.store.putPhotoAlbum("米津玄師", "STRAY SHEEP", small, st.src!!, CropMath.fit(st.w, st.h, 1f))
        val key = r.store.albumCover(big)!!
        assertEquals(r.store.coverKey(sp("a")), key)
        assertNull(r.store.albumCover("https://i.scdn.co/image/ab67616d0000b273" + "ffffffffffffffffffffffff"))
        // (a song's own photo is not its album's)
        val r2 = Rig()
        val st2 = r2.photo(png(1000, 1000))
        r2.store.putPhotoSong(sp("a", art = big), st2.src!!, CropMath.fit(st2.w, st2.h, 1f))
        r2.store.follow(PlayerState(track = sp("a", art = big)))
        assertNull(r2.store.albumCover(big))
        // (an album's song played teaches its picture's address)
        val r3 = Rig()
        val st3 = r3.photo(png(1000, 1000))
        r3.store.putPhotoAlbum("米津玄師", "STRAY SHEEP", null, st3.src!!, CropMath.fit(st3.w, st3.h, 1f))
        assertNull(r3.store.albumCover(big))
        r3.store.follow(PlayerState(track = sp("a", art = big)))
        assertNotNull(r3.store.albumCover(small))
        // (taken off: not any more)
        r3.store.unbindAlbum("米津玄師", "STRAY SHEEP")
        assertNull(r3.store.albumCover(small))
    }

    @Test fun aRecordOf320IsReadAsItWas() {
        val r = Rig()
        r.dir.mkdirs(); r.covers.mkdirs()
        val id = "0123456789abcdef01234567"
        File(r.dir, "$id.mp4").writeBytes(byteArrayOf(1, 2, 3))
        File(r.dir, "$id.jpg").writeBytes(byteArrayOf(1))
        File(r.covers, "mm_$id.jpg").writeBytes(byteArrayOf(1))
        r.record.parentFile!!.mkdirs()
        r.record.writeText("""{"v":1,"clips":{"$id":{"s":"square","w":1080,"h":1080,"ms":10000,"b":3,"t":5}},""" +
            """"binds":{"t:spotify:a":{"c":"$id","t":5,"l":"Lemon · 米津玄師","ms":255000}},"gone":{}}""")
        r.store = r.store()
        val c = r.store.clipFor(sp("a"))!!
        assertTrue(c.onCover)
        assertTrue(r.store.coverKey(sp("a"))!!.contains("mm_$id"))
        assertEquals(1, r.store.list().size)
        // (a photo put in beside it: the video stays, and both read again after a restart)
        val st = r.photo(png(1000, 1000))
        r.store.putPhotoAlbum("米津玄師", "STRAY SHEEP", null, st.src!!, CropMath.fit(st.w, st.h, 1f))
        r.store.tidy()
        r.store = r.store()
        assertTrue(r.store.clipFor(sp("a"))!!.onCover)
        assertNotNull(r.store.coverKey(sp("b", title = "other")))
        assertEquals(2, r.store.list().size)
        assertTrue(File(r.dir, "$id.mp4").isFile)
    }

    @Test fun orphansOfPhotosAreClearedAtStart() {
        val r = Rig()
        val st = r.photo(png(1000, 1000))
        r.store.putPhotoSong(sp("a"), st.src!!, CropMath.fit(st.w, st.h, 1f))
        File(r.covers, "my_ffffffffffffffffffffffff.jpg").writeBytes(byteArrayOf(1))
        File(r.covers, "my_ffffffffffffffffffffffff_sq.jpg").writeBytes(byteArrayOf(1))
        File(r.dir, "eeeeeeeeeeeeeeeeeeeeeeee.src.jpg").writeBytes(byteArrayOf(1))
        File(r.covers, "12.jpg").writeBytes(byteArrayOf(1)) // a phone album's own cover: not ours
        r.store.tidy()
        assertEquals(listOf(st.src + MyMotionStore.SRC_END), r.dir.list()!!.toList())
        assertEquals(2, r.covers.list()!!.size)
        assertNotNull(r.store.coverKey(sp("a")))
    }

    @Test fun overTheTotalCapNoPhotoIsKept() {
        val r = Rig()
        r.dir.mkdirs()
        // (a kept video of almost 1 GB, as a sparse file)
        java.io.RandomAccessFile(File(r.dir, "0123456789abcdef01234567.mp4"), "rw").use { it.setLength(MyMotionGate.TOTAL_CAP - 10) }
        val st = r.photo(png(1000, 1000))
        assertEquals(MyMotionStore.Put.FULL, r.store.putPhotoSong(sp("a"), st.src!!, CropMath.fit(st.w, st.h, 1f)))
        assertNull(r.store.coverKey(sp("a")))
    }

    /**
     * 3.6.1 (user 12-20 "폴드 메인에선 3:4가, 커버에선 9:16이 더 잘받는데 이거까지 모두 고려한 커팅"): a tall photo keeps a
     * second crop for the narrow screens; the player on a phone or the cover screen gets that one, elsewhere the main one;
     * cropping again starts from both; the record keeps it and taking the cover off takes its file too.
     */
    @Test fun aTallPhotoKeepsANarrowCropForThePhoneAndTheCoverScreen() {
        val r = Rig()
        val st = r.photo(png(1800, 3600))
        val main = CropMath.fit(st.w, st.h, 3f / 4f)
        val narrow = CropMath.fit(st.w, st.h, 9f / 16f)
        assertEquals(MyMotionStore.Put.OK, r.store.putPhotoSong(sp("a"), st.src!!, main, narrow))
        val wide = r.store.clipFor(sp("a"))!!
        assertTrue(wide.stillOnly)
        assertEquals(3f / 4f, wide.w.toFloat() / wide.h, 0.01f)
        r.store.narrow = true
        val tall = r.store.clipFor(sp("a"))!!
        assertTrue(tall.file.name.endsWith(MyMotionStore.NARROW_END))
        assertEquals(9f / 16f, tall.w.toFloat() / tall.h, 0.01f)
        val b = BitmapFactory.decodeFile(tall.file.path)
        assertEquals(9f / 16f, b.width.toFloat() / b.height, 0.01f)
        // (the player's list follows the screen)
        r.store.follow(PlayerState(track = sp("a")))
        assertEquals(tall.file, r.store.ready.value[sp("a").id]!!.file)
        r.store.narrow = false
        assertEquals(wide.file, r.store.ready.value[sp("a").id]!!.file)
        // (kept: a new store over the same files reads both crops)
        r.store = r.store()
        val of = r.store.photoOf(sp("a"), "", "", forAlbum = false)!!
        assertEquals(narrow.t, of.alt!!.t, 0.001f); assertEquals(narrow.b, of.alt!!.b, 0.001f)
        r.store.narrow = true
        assertTrue(r.store.clipFor(sp("a"))!!.file.name.endsWith(MyMotionStore.NARROW_END))
        // (a square cover has none, whatever is asked)
        assertEquals(MyMotionStore.Put.OK, r.store.putPhotoSong(sp("b", title = "sq"), st.src!!, CropMath.fit(st.w, st.h, 1f), narrow))
        assertNull(r.store.photoOf(sp("b", title = "sq"), "", "", forAlbum = false)!!.alt)
        // (off: its narrow file goes with it)
        r.store.unbindSong(sp("a"))
        assertTrue(r.covers.listFiles()!!.none { it.name.endsWith(MyMotionStore.NARROW_END) })
    }
}
