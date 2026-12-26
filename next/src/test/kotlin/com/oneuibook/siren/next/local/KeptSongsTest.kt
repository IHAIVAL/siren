package com.oneuibook.siren.next.local

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore.MediaColumns
import com.oneuibook.siren.next.core.ffi.KeptFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.util.concurrent.Executor

/** User 12-26 "로컬곡 사이렌 링크로 보내는건": a song file another of the user's devices sent is among the phone's music from then on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeptSongsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val app = RuntimeEnvironment.getApplication()
    private val media = Media()
    private val library = PhoneLibrary(app, Executor { it.run() }, app.getSharedPreferences("kept", 0), permitted = { true }, rows = {
        MatrixCursor(PhoneLibrary.COLUMNS).apply {
            for ((id, row) in media.rows) if (row.getAsInteger(MediaColumns.IS_PENDING) == 0)
                addRow(arrayOf<Any?>(id, row.getAsString(MediaColumns.DISPLAY_NAME).substringBeforeLast('.'), "가수", "앨범", 7L, 200_000L, 300L, id.toInt(), "가수"))
        }
    })
    private val kept = KeptSongs(app, library)

    /** The phone's media store, as far as a song that is put there needs it. */
    private inner class Media : ContentProvider() {
        val rows = LinkedHashMap<Long, ContentValues>()
        var full = false
        fun file(id: Long) = File(tmp.root, "media$id")
        override fun onCreate() = true
        override fun getType(u: Uri): String? = null
        override fun insert(u: Uri, v: ContentValues?): Uri {
            val id = rows.size + 1L
            rows[id] = ContentValues(v)
            return ContentUris.withAppendedId(u, id)
        }
        override fun openFile(u: Uri, mode: String): ParcelFileDescriptor {
            if (full && "w" in mode) throw java.io.FileNotFoundException("no space")
            return ParcelFileDescriptor.open(file(ContentUris.parseId(u)), if ("w" in mode) ParcelFileDescriptor.parseMode("rwt") else ParcelFileDescriptor.MODE_READ_ONLY)
        }
        override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int { rows[ContentUris.parseId(u)]!!.putAll(v); return 1 }
        override fun delete(u: Uri, s: String?, a: Array<out String>?) = if (rows.remove(ContentUris.parseId(u)) != null) 1 else 0
        override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = MatrixCursor(p).apply {
            val id = ContentUris.parseId(u)
            rows[id]?.let { r -> addRow(p!!.map { if (it == MediaColumns.SIZE) file(id).length() else r.get(it) }) }
        }
    }

    @Before fun store() {
        media.attachInfo(app, ProviderInfo().apply { authority = "media"; exported = true })
        ShadowContentResolver.registerProviderInternal("media", media)
    }

    private fun came(name: String, bytes: ByteArray, words: String? = null, art: ByteArray? = null) = KeptFile(
        file = tmp.newFile().apply { writeBytes(bytes) }.path, name = name, folders = listOf("가수", "앨범"), title = name.substringBeforeLast('.'),
        artist = "가수", album = "앨범", durationMs = 200_000, art = art, words = words)

    @Test fun `it stands in Music Siren under its artist and album, with its words and picture`() {
        val song = ByteArray(700_000) { it.toByte() }
        val picture = byteArrayOf(-1, -40, 1, 2, 3)
        assertTrue(kept.keep(came("01 - 하나.flac", song, words = "[00:01.00]첫 줄", art = picture)))
        assertTrue(kept.keep(came("02 - 둘.opus", song.copyOf(10))))
        val row = media.rows.getValue(1)
        assertEquals("Music/Siren/가수/앨범", row.getAsString(MediaColumns.RELATIVE_PATH))
        assertEquals("01 - 하나.flac", row.getAsString(MediaColumns.DISPLAY_NAME))
        assertTrue("${media.rows}", media.rows.values.all { it.getAsString(MediaColumns.MIME_TYPE).startsWith("audio/") && it.getAsInteger(MediaColumns.IS_PENDING) == 0 })
        assertArrayEquals(song, media.file(1).readBytes())

        kept.read()
        assertEquals(listOf("01 - 하나", "02 - 둘"), library.songs.map { it.title }.sorted())
        assertEquals("[00:01.00]첫 줄", kept.words("local:1"))
        assertNull("the other came without", kept.words("local:2"))
        val key = library.songs.first().albumKey
        assertTrue(library.hasCover(key))
        assertArrayEquals("the picture it came with", picture, LocalArt.coverFile(app.filesDir, key).readBytes())
        assertTrue(library.songs.all { it.own })
    }

    @Test fun `a number the system gave away again has no other song's words`() {
        assertTrue(kept.keep(came("01 - 하나.mp3", ByteArray(10), words = "[00:01.00]첫 줄")))
        media.rows[1] = ContentValues(media.rows[1]).apply { put(MediaColumns.DISPLAY_NAME, "다른 곡.mp3") }
        assertNull(kept.words("local:1"))
    }

    @Test fun `what could not be written leaves nothing behind`() {
        media.full = true
        assertFalse(kept.keep(came("01 - 하나.mp3", ByteArray(10), words = "[00:01.00]첫 줄")))
        assertTrue(media.rows.isEmpty())
    }
}
