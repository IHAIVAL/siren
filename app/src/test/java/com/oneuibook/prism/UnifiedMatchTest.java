package com.oneuibook.prism;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The same song across sources for shared playlists (UnifiedPlaylist.sameSong, 2026-12-01). */
public class UnifiedMatchTest {
    @Test public void titlesLoseBracketsFeatAndRemasterTails() {
        assertEquals("hero", UnifiedPlaylist.norm("Hero (feat. Someone)"));
        assertEquals("hero", UnifiedPlaylist.norm("HERO - 2020 Remaster"));
        assertEquals("hero", UnifiedPlaylist.norm("Hero [Live]"));
        assertEquals("怪獣の花唄", UnifiedPlaylist.norm("怪獣の花唄"));
    }

    @Test public void sameTitleAndFirstArtistIsTheSameSong() {
        assertTrue(UnifiedPlaylist.sameSong("Hero", "Vaundy", "Hero (Remastered)", "Vaundy, Someone"));
        assertTrue(UnifiedPlaylist.sameSong("踊り子", "Vaundy", "踊り子", "vaundy"));
        assertFalse(UnifiedPlaylist.sameSong("Hero", "Vaundy", "Hero", "Mariah Carey"));
        assertFalse(UnifiedPlaylist.sameSong("Hero", "Vaundy", "Heroes", "Vaundy"));
        assertFalse(UnifiedPlaylist.sameSong("Hero", "", "Hero", "Vaundy"));
    }
}
