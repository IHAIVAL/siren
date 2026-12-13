package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files
import java.util.concurrent.Executors

/** "가사 출처" (b42 feedback 14): the lines of the source sheet and its "다시 찾기". */
@RunWith(RobolectricTestRunner::class)
class LyricsInfoTest {
    private fun lyr(source: String, trans: Boolean) =
        Lyrics(listOf(Line(1000, 3000, "夜に駆ける", trans = if (trans) "밤을 달리다" else null)), true, source, 180_000)

    @Test
    fun theTranslationIsNamedByThePageThatFilledItIn() {
        assertEquals("Namuwiki", LyricsInfo.translationSource(lyr("Namuwiki · NetEase", true)))
        assertEquals("Web", LyricsInfo.translationSource(lyr("Web · LRCLIB", true)))
        assertEquals("YouTube", LyricsInfo.translationSource(lyr("YouTube · Kugou", true)))
        assertEquals("Genius", LyricsInfo.translationSource(lyr("Genius · LRCLIB", true)))
        assertEquals("Bugs", LyricsInfo.translationSource(lyr("Bugs · LRCLIB", true)))
        // (the provider's own Korean lines: the lyrics' source)
        assertEquals("NetEase", LyricsInfo.translationSource(lyr("NetEase", true)))
        assertNull(LyricsInfo.translationSource(lyr("Namuwiki · NetEase", false)))
    }

    @Test
    fun theSheetNamesLyricsTranslationAndWhatWasLinkedByHand() {
        val i = LyricsInfo.of(lyr("Namuwiki · NetEase", true), "NetEase · 夜に駆ける" to "Namuwiki · 夜に駆ける")
        assertEquals("Namuwiki · NetEase", i.lyrics)
        assertEquals("Namuwiki", i.translation)
        assertEquals("NetEase · 夜に駆ける / Namuwiki · 夜に駆ける", i.linked)
        assertNull(LyricsInfo.of(lyr("NetEase", false), null to null).linked)
        assertEquals("Song / A\n가사: NetEase\n번역: 없음\n", LyricsInfo.text("Song", "A", listOf("가사: NetEase", "번역: 없음")))
    }

    /** A plain re-read takes the kept answer; "다시 찾기" throws it away, forgets the misses and asks the sources again. */
    @Test
    fun searchAgainAsksTheSourcesAgain() {
        val io = Executors.newSingleThreadExecutor()
        val t = Track(TrackId.of(Source.SPOTIFY, "1"), "Song", "A", durationMs = 180_000)
        val s = PlayerState().withTrack(t, PlayerState().palette, upNext = emptyList())
        val root = Files.createTempDirectory("lyr_again").toFile()
        var asked = 0
        val forgotten = ArrayList<String>()
        val store = LyricsStore(root, io, { _, _ -> asked++; lyr("NetEase #$asked", false) }, forget = { forgotten += it })
        fun shown(): String? { io.submit {}.get(); return (store.lyrics.value[t.id] as? LyricsFor.Found)?.lyrics?.source }
        store.follow(s)
        assertEquals("NetEase #1", shown())
        store.again(t)
        assertEquals("the kept answer is read", "NetEase #1", shown())
        assertEquals(1, asked)
        assertTrue(forgotten.isEmpty())
        store.searchAgain(t)
        assertEquals("NetEase #2", shown())
        assertEquals(2, asked)
        assertEquals(listOf(t.id.value), forgotten)
        io.shutdown()
        root.deleteRecursively()
    }
}
