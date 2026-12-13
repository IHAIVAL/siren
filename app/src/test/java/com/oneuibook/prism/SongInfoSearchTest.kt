package com.oneuibook.prism

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Song info looks a song up on Spotify by a cleaned title (user 2026-12-02: "逆光 - replica -" found nothing). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SongInfoSearchTest {
    @Test fun versionNotesAreLeftOut() {
        assertEquals("逆光", SongInfoPanel.searchTitle("逆光 - replica -"))
        assertEquals("Song", SongInfoPanel.searchTitle("Song (Live) [Remastered 2011]"))
        assertEquals("Song", SongInfoPanel.searchTitle("Song feat. Someone"))
        assertEquals("Dance with Me", SongInfoPanel.searchTitle("Dance with Me"))
        assertEquals("(Untitled)", SongInfoPanel.searchTitle("(Untitled)"))
    }
}
