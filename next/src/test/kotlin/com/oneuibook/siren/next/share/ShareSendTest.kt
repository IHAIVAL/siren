package com.oneuibook.siren.next.share

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.oneuibook.siren.next.ShareProvider
import com.oneuibook.siren.next.browse.ShareLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A picture to share handed to another app (from [ShareCardTest], whose other tests run on the PC's half too). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShareSendTest {
    @Test fun thePictureIsWrittenAndOnlyPlainNamesInItsFolderAreServed() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val b = ShareCard.draw(ShareCard.plan(ShareCard.Look.GLASS, ShareCard.Size.CARD, ShareCard.Words("Paper Moon", "Made Up Band", listOf(ShareLine("one line of it", "그 한 줄")))), null)
        val f = ShareCard.write(ctx, b, "lyrics")
        assertNotNull(f)
        assertTrue(f!!.length() > 0)
        assertTrue(BitmapFactory.decodeFile(f.path).let { it.width == b.width && it.height == b.height })
        val sp = ShareProvider
        assertEquals(f.canonicalFile, sp.fileFor(ctx, sp.uriFor(ctx, "lyrics.png")))
        assertNull(sp.fileFor(ctx, Uri.parse("content://" + sp.authority(ctx) + "/..%2Fprefs.xml")))
        assertNull(sp.fileFor(ctx, Uri.parse("content://" + sp.authority(ctx) + "/a/lyrics.png")))
        assertNull(sp.fileFor(ctx, sp.uriFor(ctx, "nothing.png")))
        // a film goes the same way; one not whole yet, or anything else in the folder, is not served
        for (n in listOf("lyrics.mp4", "lyrics.part", "lyrics.txt")) java.io.File(sp.dir(ctx), n).writeText("x")
        assertNotNull(sp.fileFor(ctx, sp.uriFor(ctx, "lyrics.mp4")))
        for (n in listOf("lyrics.part", "lyrics.txt")) assertNull(n, sp.fileFor(ctx, sp.uriFor(ctx, n)))
        assertEquals(listOf("image/png", "video/mp4", "application/zip"), listOf("lyrics.png", "lyrics.mp4", "a.zip").map { n -> ShareProvider().getType(sp.uriFor(ctx, n)) })
        assertEquals("video/mp4", ShareCard.intent(ctx, java.io.File(sp.dir(ctx), "lyrics.mp4"), "", "").getParcelableExtra(android.content.Intent.EXTRA_INTENT, android.content.Intent::class.java)!!.type)
    }

    private class Of(private val b: ByteArray, private val stop: Int = Int.MAX_VALUE, override val size: Long = b.size.toLong()) : SongBytes {
        var closed = false
        override fun read(at: Long, n: Int): ByteArray { if (at >= stop) throw java.io.IOException("gone"); return b.copyOfRange(at.toInt().coerceAtMost(b.size), (at + n).toInt().coerceAtMost(b.size)) }
        override fun close() { closed = true }
    }

    /** docs/SHARE_SOUND_PLAN.md 6: the user's own song file goes as a copy under its artist and title; the provider hands out that copy and nothing beside it. */
    @Test fun aSongFileGoesUnderItsOwnName() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val sp = ShareProvider
        val b = ByteArray(700_001) { (it * 31).toByte() }
        val told = ArrayList<Float>()
        val f = ShareCard.song(ctx, Of(b), SongKind.FLAC, "Vaundy - 怪獣の花唄.flac") { told += it }
        assertEquals("audio.flac", f.name)
        org.junit.Assert.assertArrayEquals(b, f.readBytes())
        assertEquals(1f, told.last(), 0f); assertEquals(told.sorted(), told)
        val uri = sp.uriFor(ctx, f.name)
        val p = ShareProvider().apply { attachInfo(ctx, android.content.pm.ProviderInfo().also { it.authority = sp.authority(ctx); it.grantUriPermissions = true }) }
        assertEquals("audio/flac", p.getType(uri))
        p.query(uri, null, null, null, null)!!.use { it.moveToFirst(); assertEquals("Vaundy - 怪獣の花唄.flac" to b.size, it.getString(0) to it.getInt(1)) }
        p.openFile(uri, "r").use { assertEquals(b.size.toLong(), it.statSize) }
        // the note of its name, one not whole, and paths out of the folder are not served
        java.io.File(sp.dir(ctx), "audio.part").writeText("x")
        for (n in listOf(sp.SONG_NAME, "audio.part")) assertNull(n, sp.fileFor(ctx, sp.uriFor(ctx, n)))
        java.io.File(ctx.cacheDir, "outside.flac").writeText("x")
        for (n in listOf("..%2Foutside.flac", "%2e%2e/outside.flac")) assertNull(n, sp.fileFor(ctx, Uri.parse("content://" + sp.authority(ctx) + "/" + n)))
        // the next one takes its place
        val g = ShareCard.song(ctx, Of(b.copyOf(10)), SongKind.MP3, "x.mp3")
        assertEquals(listOf("audio.mp3", "audio.name"), sp.dir(ctx).list()!!.filter { it.startsWith("audio") }.sorted())
        assertEquals(10L, g.length())
        // no room, a file that ends early or can't be read any more, stopped: nothing half there
        fun left() = sp.dir(ctx).list()!!.filter { it.startsWith("audio.") && it != "audio.name" }
        assertTrue(runCatching { ShareCard.song(ctx, Of(b), SongKind.MP3, "x.mp3", room = { b.size + 1_000L }) }.exceptionOrNull() is NoRoom)
        assertEquals(emptyList<String>(), left())
        for (s in listOf(Of(b, stop = 300_000), Of(b, size = b.size + 5L))) { assertTrue(runCatching { ShareCard.song(ctx, s, SongKind.MP3, "x.mp3") }.exceptionOrNull() is java.io.IOException); assertEquals(emptyList<String>(), left()) }
        assertTrue(runCatching { ShareCard.song(ctx, Of(b), SongKind.MP3, "x.mp3") { throw java.util.concurrent.CancellationException() } }.isFailure)
        assertEquals(emptyList<String>(), left())
    }
}
