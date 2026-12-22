package com.oneuibook.siren.next.local

import android.content.Context
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.oneuibook.siren.next.art.CropMath
import com.oneuibook.siren.next.art.MyMotionGate
import com.oneuibook.siren.next.art.MyMotionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executor

/**
 * 3.6.0 item 3 (user 12-20 "커스텀 앨범 했는데 미리보기, 앨범 보기에선 안나옴"): a cover given to an on-device album in
 * "커버 편집" shows in its lists too (its songs' rows, its tile), for every song of it whatever artist each names; taken
 * off, the album's own picture is back; a 3.3.0 bind (by artist and name) is read still.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LocalAlbumCoverTest {
    private val app = RuntimeEnvironment.getApplication() as Context
    private val prefs = app.getSharedPreferences("local_album_cover_test", Context.MODE_PRIVATE)

    private class Rig(app: Context, prefs: android.content.SharedPreferences) {
        val root: File = Files.createTempDirectory("localcover").toFile()
        val store = MyMotionStore(File(root, "my_motion"), File(root, "covers"), File(root, "keep/my_motion.json"), { it.run() },
            probe = { MyMotionGate.Probe("video/avc", 1080, 1080, 10_000, 300, false) },
            strip = { s, d -> s.copyTo(d, true); intArrayOf(1080, 1080) },
            firstPicture = { _, d, _ -> d.writeBytes(byteArrayOf(1, 2)); true },
            judge = { null })
        // id, title, artist, album, album id, duration, added, track, album artist: "mp3" with no picture, its songs by two
        // artists; another album beside it
        val lib = PhoneLibrary(app, Executor { it.run() }, prefs, rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "One", "알 수 없는 아티스트", "mp3", 10L, 200_000L, 300L, 1, null))
            addRow(arrayOf<Any?>(2L, "Two", "Someone", "mp3", 10L, 200_000L, 300L, 2, null))
            addRow(arrayOf<Any?>(3L, "Solo", "Other", "Other", 12L, 90_000L, 100L, 1, null))
        } }, permitted = { true })
        val events = ArrayList<Pair<String, String>>()

        init {
            lib.load()
            // (as the app wires them)
            store.localAlbum = { t -> lib.albumKeyOf(t.id) }
            store.localNames = { k -> lib.tracksFor(k).map { it.artist to (it.albumGroup ?: it.album) }.distinct() }
            lib.myCover = { k, songs -> store.localCover(k, songs.map { it.artist to (it.albumGroup ?: it.album) }.distinct()) }
            lib.onArt = { k, a -> events += k to a }
            lib.remakeArt()
        }

        fun art(id: Long) = lib.songs.first { it.id == id }.art
        fun song(id: Long) = lib.songs.first { it.id == id }

        fun photo(): String {
            val b = Bitmap.createBitmap(1000, 1400, Bitmap.Config.ARGB_8888)
            Canvas(b).drawColor(Color.RED)
            val o = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.PNG, 100, o)
            return store.stagePhoto { o.toByteArray().inputStream() }.src!!
        }
    }

    @Test fun aPhotoGivenToADeviceAlbumIsEverySongsPictureAndItsTiles() {
        val r = Rig(app, prefs)
        val key = r.song(1).albumKey
        val own = r.art(1)
        assertTrue("its own picture first: MediaStore's ($own)", own.startsWith("content://"))
        // (from the player's ⋮ on the first song: the album, a tall crop)
        val t = r.song(1).track()
        val src = r.photo()
        assertEquals(MyMotionStore.Put.OK, r.store.putPhotoAlbum(t.artist, t.album, t.artUrl, src, CropMath.fit(1000, 1400, 1000f / 1400f), r.store.localAlbum(t)))
        r.lib.remakeArt()
        val sq = r.store.coverKey(t)
        assertNotNull(sq)
        assertTrue("the crop's 대표 네모 ($sq)", sq!!.startsWith("file://") && sq.contains(MyMotionStore.SQUARE_END))
        assertEquals("the song's row", sq, r.art(1))
        assertEquals("…and the other artist's song of it", sq, r.art(2))
        assertEquals("the player for that song too", sq, r.store.coverKey(r.song(2).track()))
        val tile = LocalLibrary.groupItem(key, r.lib.tracksFor(key), album = true)
        assertEquals("the album's tile", sq, tile.image)
        assertEquals("the other album is as it was", "Other", r.song(3).album)
        assertTrue(r.art(3).startsWith("content://"))
        assertEquals("told once, for that album", listOf(key to sq), r.events)
        // (taken off: its own picture again)
        r.store.unbindAlbum(t.artist, t.album, r.store.localAlbum(t))
        r.lib.remakeArt()
        assertEquals(own, r.art(1))
        assertEquals(own, r.art(2))
        assertEquals(key to own, r.events.last())
    }

    @Test fun aBindOf330ByArtistAndNameIsReadForTheWholeAlbum() {
        val r = Rig(app, prefs)
        val t = r.song(2).track()
        // (3.3.0 bound it by the playing song's artist and the album's name)
        assertEquals(MyMotionStore.Put.OK, r.store.putPhotoAlbum(t.artist, t.album, null, r.photo(), CropMath.fit(1000, 1400, 1000f / 1400f)))
        r.lib.remakeArt()
        val sq = r.store.coverKey(t)!!
        assertEquals(sq, r.art(1))
        assertEquals(sq, r.art(2))
        // ("원래 커버로" from the album page: by its key and by artist and name both)
        r.store.unbindAlbum(r.song(1).artist, t.album, r.song(1).albumKey)
        r.lib.remakeArt()
        assertFalse(r.art(2).startsWith("file://"))
    }
}
