package com.oneuibook.siren.next.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What a song file is called when it is sent (docs/SHARE_SOUND_PLAN.md 6). */
class SongKindTest {
    private val media = File("../core/siren-audio/tests/media").also { assertTrue(it.absolutePath, it.isDirectory) }
    private fun of(b: ByteArray) = SongKind.of { at, n -> b.copyOfRange(at.toInt().coerceAtMost(b.size), (at.toInt() + n).coerceAtMost(b.size)) }
    /** An ID3 tag of [n] bytes. */
    private fun id3(n: Int, foot: Boolean = false) = byteArrayOf(0x49, 0x44, 0x33, 4, 0, if (foot) 0x10 else 0, (n shr 21 and 0x7f).toByte(), (n shr 14 and 0x7f).toByte(), (n shr 7 and 0x7f).toByte(), (n and 0x7f).toByte()) +
        ByteArray(n + if (foot) 10 else 0)

    @Test fun itsKindIsToldFromItsBytes() {
        val want = mapOf("aac.aac" to "aac", "aac.m4a" to "m4a", "alac.m4a" to "m4a", "cbr.mp3" to "mp3", "vbr.mp3" to "mp3", "flac16.flac" to "flac", "mono.flac" to "flac",
            "fragments.m4a" to "m4a", "half.m4a" to "m4a", "opus.opus" to "opus", "opus.webm" to "mka", "pcm24.wav" to "wav", "vorbis.ogg" to "ogg")
        for ((name, ext) in want) assertEquals(name, ext, of(File(media, name).readBytes())?.ext)
        // a large picture in the tags before it, two tags, a foot
        for (n in listOf("cbr.mp3" to "mp3", "aac.aac" to "aac", "flac16.flac" to "flac", "pcm24.wav" to "wav")) {
            val b = File(media, n.first).readBytes()
            for (tags in listOf(id3(300), id3(700_000), id3(100) + id3(9_000, foot = true))) assertEquals(n.first, n.second, of(tags + b)?.ext)
        }
        // empty bytes before the first frame
        assertEquals("mp3", of(ByteArray(3_000) + File(media, "cbr.mp3").readBytes().let { b -> b.copyOfRange(b.indices.first { i -> b[i] == 0xff.toByte() && b[i + 1].toInt() and 0xf6 == 0xf2 }, b.size) })?.ext)
        assertEquals(listOf("3gp", "wma", "dsf", "ape", "aiff"), listOf("\u0000\u0000\u0000\u0020ftyp3gp4", "0&\u00b2u\u008e", "DSD \u001c", "MAC \u0096", "FORM\u0000\u0000\u0000\u0000AIFC")
            .map { s -> of(ByteArray(64).also { b -> s.forEachIndexed { i, c -> b[i] = c.code.toByte() } })?.ext })
        // nothing known: no file goes out under a made-up name
        for (b in listOf(ByteArray(0), ByteArray(9_000), "just some words, \u00ff\u00e0 and more of them ".repeat(400).toByteArray(Charsets.ISO_8859_1), id3(50)))
            assertNull(of(b))
        assertTrue(SongKind.entries.all { it.mime.startsWith("audio/") } && SongKind.entries.map { it.ext }.distinct().size == SongKind.entries.size)
    }

    @Test fun itIsCalledByWhoSingsAndWhat() {
        assertEquals("Vaundy - 怪獣の花唄", SongKind.name("怪獣の花唄", "Vaundy"))
        assertEquals("AC DC - What Is It", SongKind.name("What\nIs: It?", "AC/DC"))
        assertEquals("Song", SongKind.name("Song", ""))
        assertEquals("Siren", SongKind.name("...", ""))
        assertEquals("Siren", SongKind.name("", " "))
        assertTrue(SongKind.name("x".repeat(400), "y").length <= 100)
        // (no path of the phone's or a server's can be in it)
        assertTrue(listOf("/", "\\", ":").none { it in SongKind.name("../../secret", "smb://nas/music") })
    }
}
