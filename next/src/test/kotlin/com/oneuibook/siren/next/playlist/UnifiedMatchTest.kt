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
}
