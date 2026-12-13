package com.oneuibook.siren.next.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same song across sources for shared playlists (old UnifiedMatchTest, 0.20.0, moved as it was). */
class UnifiedMatchTest {
    @Test fun titlesLoseBracketsFeatAndRemasterTails() {
        assertEquals("hero", UnifiedPlaylists.norm("Hero (feat. Someone)"))
        assertEquals("hero", UnifiedPlaylists.norm("HERO - 2020 Remaster"))
        assertEquals("hero", UnifiedPlaylists.norm("Hero [Live]"))
        assertEquals("怪獣の花唄", UnifiedPlaylists.norm("怪獣の花唄"))
    }

    @Test fun sameTitleAndFirstArtistIsTheSameSong() {
        assertTrue(UnifiedPlaylists.sameSong("Hero", "Vaundy", "Hero (Remastered)", "Vaundy, Someone"))
        assertTrue(UnifiedPlaylists.sameSong("踊り子", "Vaundy", "踊り子", "vaundy"))
        assertFalse(UnifiedPlaylists.sameSong("Hero", "Vaundy", "Hero", "Mariah Carey"))
        assertFalse(UnifiedPlaylists.sameSong("Hero", "Vaundy", "Heroes", "Vaundy"))
        assertFalse(UnifiedPlaylists.sameSong("Hero", "", "Hero", "Vaundy"))
    }

    // ------------------------------------------------------------------ roadmap P3: ISRC vs. name, and the length check

    private fun sp(id: String, title: String, artist: String, isrc: String = "", ms: Long = 0) =
        UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, id, "spotify:track:$id", title, artist, isrc = isrc, durationMs = ms)

    @Test fun theSameIsrcIsTheSameRecordingWhateverTheName() {
        val want = sp("a", "Hero", "Vaundy", "JPU901234567", 200_000)
        assertEquals(UnifiedPlaylists.Match.ISRC, UnifiedPlaylists.match(want, sp("b", "HERO (TV size)", "ヴァウンディ", "jpu901234567", 90_000)))
    }

    @Test fun aNameMatchNeedsCloseLengthsWhenBothAreKnown() {
        val want = sp("a", "Hero", "Vaundy", ms = 200_000)
        assertEquals(UnifiedPlaylists.Match.NAME, UnifiedPlaylists.match(want, sp("b", "Hero", "Vaundy", ms = 214_000)))
        assertEquals("a live take", UnifiedPlaylists.Match.NONE, UnifiedPlaylists.match(want, sp("c", "Hero (Live)", "Vaundy", ms = 260_000)))
        assertEquals("length unknown", UnifiedPlaylists.Match.NAME, UnifiedPlaylists.match(want, sp("d", "Hero", "Vaundy")))
        assertEquals(UnifiedPlaylists.Match.NONE, UnifiedPlaylists.match(want, sp("e", "Hero", "Mariah Carey", ms = 200_000)))
    }

    @Test fun anotherIsrcFallsBackToTheNameMatch() {
        val want = sp("a", "Hero", "Vaundy", "JPU901234567", 200_000)
        assertEquals("a single and its album release", UnifiedPlaylists.Match.NAME,
            UnifiedPlaylists.match(want, sp("b", "Hero", "Vaundy", "JPU909999999", 201_000)))
    }

    @Test fun theBestStandInIsAnIsrcMatchEvenWhenANameMatchComesFirst() {
        val want = sp("a", "Hero", "Vaundy", "JPU901234567", 200_000)
        val name = sp("n", "Hero", "Vaundy", ms = 199_000)
        val exact = sp("x", "Hero - 2024 Remaster", "Vaundy", "JPU901234567", 200_500)
        assertEquals(exact, UnifiedPlaylists.best(want, listOf(sp("o", "Other", "Other"), name, exact)))
        assertEquals(name, UnifiedPlaylists.best(want, listOf(sp("o", "Other", "Other"), name)))
        assertEquals(null, UnifiedPlaylists.best(want, listOf(sp("l", "Hero (Live)", "Vaundy", ms = 300_000))))
    }
}
