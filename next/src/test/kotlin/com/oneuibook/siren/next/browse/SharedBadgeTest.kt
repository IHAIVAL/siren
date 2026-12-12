package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Companion.SRC_LOCAL
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Companion.SRC_SPOTIFY
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Companion.SRC_YTM
import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Test

/** User 12-12 "위에건 유튜브 뮤직인데 스포티 로고로 뜸": a shared playlist's YouTube Music song wears YouTube Music's badge. */
class SharedBadgeTest {
    private fun e(src: String) = UnifiedPlaylists.Entry(source = src, id = "x", uri = "u:$src")

    @Test fun eachSongWearsItsOwnSourcesBadge() {
        assertEquals(Source.YTM, SharedPages.badgeOf(e(SRC_YTM)))
        assertEquals(Source.LOCAL, SharedPages.badgeOf(e(SRC_LOCAL)))
        assertEquals(Source.SPOTIFY, SharedPages.badgeOf(e(SRC_SPOTIFY)))
    }

    @Test fun theCountLineCountsYouTubeMusicApartFromSpotify() {
        val p = UnifiedPlaylists.Playlist("p", "괴꽃", tracks = listOf(e(SRC_YTM), e(SRC_SPOTIFY), e(SRC_SPOTIFY), e(SRC_LOCAL)))
        assertEquals("Spotify 2 · YouTube Music 1 · 이 기기 1", SharedPages.counts(p, "이 기기"))
    }
}
