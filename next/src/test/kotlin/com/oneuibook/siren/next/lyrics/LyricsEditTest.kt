package com.oneuibook.siren.next.lyrics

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
import java.nio.file.Files
import java.util.concurrent.Executors

/** Lyrics written by hand and the lyrics card (old UpstreamA1Test "1. lyrics written by hand", LyricsCard). */
@RunWith(RobolectricTestRunner::class)
class LyricsEditTest {
    private val t = Track(TrackId("spotify:edit1"), "Paper Moon", "Made Up Band", "album", 180_000)

    @Test fun editorTextReadsSyncedLinesTranslationsAndOffset() {
        val r = LyricsEdit.parse("[ti:Paper Moon]\n[offset:+500]\n[00:12.50] first line || 첫 줄\n\n[00:20.00][01:05.00] chorus\nnot timed")
        assertNotNull(r)
        r!!
        assertTrue(r.synced)
        assertEquals(listOf(12000L, 19500L, 64500L), r.lines.map { it.startMs })
        assertEquals("first line", r.lines[0].text)
        assertEquals("첫 줄", r.lines[0].trans)
        assertEquals("chorus", r.lines[2].text)
        assertNull(r.lines[1].trans)
    }

    @Test fun editorTextWithoutTagsIsPlainLyrics() {
        val r = LyricsEdit.parse("one\n\ntwo || 둘\n")!!
        assertFalse(r.synced)
        assertEquals(listOf("one", "two"), r.lines.map { it.text })
        assertEquals("둘", r.lines[1].trans)
        assertNull(LyricsEdit.parse("  \n [ar:Someone]\n"))
    }

    @Test fun lyricsBackToEditorTextAndAgain() {
        val r = LyricsEdit.parse("[00:01.00] a || 가\n[01:02.34] b")!!
        val text = LyricsEdit.toText(r)
        assertEquals("[00:01.00] a || 가\n[01:02.34] b", text)
        val again = LyricsEdit.parse(text)!!
        assertEquals(r.lines.map { it.startMs }, again.lines.map { it.startMs })
    }

    @Test fun aFileInEucKrReadsToo() {
        assertEquals("가사 한 줄", LyricsEdit.decode("가사 한 줄".toByteArray(charset("EUC-KR"))))
        assertEquals("歌詞", LyricsEdit.decode("歌詞".toByteArray()))
    }

    private fun rig(): Pair<LyricsLink, LyricsPins> {
        val pins = LyricsPins(Files.createTempDirectory("pins").toFile())
        val http = LyricsHttp { _, _, _ -> null }
        val link = LyricsLink(pins, emptyList(), Namuwiki(http, null), Genius(http), http, Executors.newFixedThreadPool(1),
            auto = { null }, wantKo = { true }, changed = { })
        return link to pins
    }

    @Test fun savedLyricsWinOverEverySourceUntilDeleted() {
        val (link, pins) = rig()
        assertTrue(link.saveLocal(t, "[00:05.00] my own line || 내 줄\n[00:10.00] second", "직접 입력"))
        assertNotNull(link.local(t))
        val r = (pins.shown(t.id.value) as? LyricsFor.Found)?.lyrics
        assertNotNull(r)
        assertEquals("my own line", r!!.lines[0].text)
        assertEquals("내 줄", r.lines[0].trans)
        assertTrue(r.synced)
        assertEquals("직접 입력", r.source)
        assertEquals("직접 입력" to null, link.picked(t))
        link.backToAutomatic(t)
        assertNull(link.local(t))
        assertNull(pins.shown(t.id.value))
    }

    @Test fun nothingToSaveSavesNothing() {
        val (link, _) = rig()
        assertFalse(link.saveLocal(t, "   ", "직접 입력"))
        assertNull(link.local(t))
    }

    @Test fun aCardTakesThePickedLineAndAFewAfterItBlankOnesSkipped() {
        val all = listOf("a", "", "b", "c", " ", "d", "e", "f")
        assertEquals(listOf("b", "c", "d", "e"), LyricsCard.pick(all, 2))
        assertEquals(listOf("e", "f"), LyricsCard.pick(all, 6))
        // the sheet starts two lines before the sung one, labels cut at 48
        val long = "x".repeat(60)
        val rows = LyricsCard.rows(listOf("one", "two", "three", long), 3)
        assertEquals(listOf(1, 2, 3), rows.map { it.first })
        assertEquals(48, rows.last().second.length)
        // the borrowed-timing note never goes on a card
        val r = Lyrics(listOf(Line(0, 0, "note", note = true), Line(1000, 0, "sung")), true)
        assertEquals(listOf("", "sung"), LyricsCard.texts(r))
    }

    @Test fun theCardIsDrawnAndOnlyPlainNamesInItsFolderAreServed() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication() as android.content.Context
        val f = LyricsCard.write(ctx, "Paper Moon", "Made Up Band", null, listOf("first", "second"))
        assertNotNull(f)
        assertTrue(f!!.length() > 0)
        val sp = com.oneuibook.siren.next.ShareProvider
        assertEquals(f.canonicalFile, sp.fileFor(ctx, sp.uriFor(ctx, "lyrics.png")))
        assertNull(sp.fileFor(ctx, android.net.Uri.parse("content://" + sp.authority(ctx) + "/..%2Fprefs.xml")))
        assertNull(sp.fileFor(ctx, android.net.Uri.parse("content://" + sp.authority(ctx) + "/a/lyrics.png")))
        assertNull(sp.fileFor(ctx, sp.uriFor(ctx, "nothing.png")))
    }
}
