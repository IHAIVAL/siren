package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.util.Calendar

/** N10: the app's own play history (old Recap) and Spotify's recap playlists. */
@RunWith(RobolectricTestRunner::class)
class RecapTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private fun at(y: Int, mo: Int, d: Int = 10) = Calendar.getInstance().apply { set(y, mo - 1, d, 12, 0) }.timeInMillis
    private var clock = at(2026, 12, 5)
    private fun sp(id: String, title: String, artist: String, album: String = "A") = Track(TrackId.of(Source.SPOTIFY, id), title, artist, album, 200_000)
    private fun local(id: String, title: String, artist: String, album: String = "L") = Track(TrackId.of(Source.LOCAL, id), title, artist, album, 240_000)

    @Before fun setUp() {
        File(ctx.filesDir, RecapStore.FILE).delete()
        RecapStore.reset()
        RecapStore.now = { clock }
    }
    @After fun tearDown() { RecapStore.now = System::currentTimeMillis }

    @Test fun playsAreCountedBySongAndMonthAndKept() {
        val a = local("a", "Song A", "Artist 1")
        RecapStore.record(ctx, a, at(2026, 11, 3))
        RecapStore.record(ctx, a)
        RecapStore.record(ctx, a)
        RecapStore.record(ctx, local("b", "Song B", "Artist 1", "L2"))
        RecapStore.reset() // read again from the file
        val month = RecapStore.summary(ctx, RecapStore.Period.MONTH, localOnly = true)
        assertEquals(3, month.totalPlays)
        assertEquals("Song A", month.topTracks.first().name)
        assertEquals(2, month.topTracks.first().plays)
        assertEquals("one artist, all their plays", listOf("Artist 1" to 3), month.topArtists.map { it.name to it.plays })
        assertEquals(4, RecapStore.summary(ctx, RecapStore.Period.ALL, true).totalPlays)
        assertEquals(3 * 240_000L, month.totalMs)
        assertEquals("local:a", month.topTracks.first().uri)
    }

    @Test fun theLocalRecapLeavesSpotifyOutAndTheYearIsThisYear() {
        RecapStore.record(ctx, sp("s1", "Spot", "IVE"))
        RecapStore.record(ctx, local("l1", "Mine", "Me"))
        RecapStore.record(ctx, local("l0", "Old", "Me"), at(2025, 12, 31))
        val loc = RecapStore.summary(ctx, RecapStore.Period.YEAR, true)
        assertEquals(listOf("Mine"), loc.topTracks.map { it.name })
        val all = RecapStore.summary(ctx, RecapStore.Period.ALL, false)
        assertEquals(3, all.totalPlays)
        assertEquals("spotify:track:s1", all.topTracks.first { it.name == "Spot" }.uri)
    }

    @Test fun aSongIsCountedOnceWhenItStartsPlaying() {
        val t = sp("s1", "Spot", "IVE")
        RecapStore.onState(ctx, t, playing = false)
        repeat(5) { RecapStore.onState(ctx, t, playing = true) }
        RecapStore.onState(ctx, sp("s2", "Next", "IVE"), true)
        RecapStore.onState(ctx, t, true)
        Thread.sleep(300)
        val s = RecapStore.summary(ctx, RecapStore.Period.ALL, false)
        assertEquals(3, s.totalPlays)
        assertEquals(2, s.topTracks.first { it.name == "Spot" }.plays)
    }

    /** 2.0.0 item 10, T3: the limit raised from 600 / 500 (a full store written at once: 6000 single plays are slow). */
    @Test fun theStoreKeepsTheLatestOnesOnceOverItsLimit() {
        assertEquals(6000, RecapStore.MAX)
        assertEquals(5000, RecapStore.KEEP)
        val a = JSONArray()
        for (i in 0 until RecapStore.MAX) a.put(JSONObject().put("id", "local:x$i").put("uri", "local:x$i").put("name", "S$i").put("artist", "A")
            .put("album", "L").put("art", "").put("dur", 240_000).put("plays", 1).put("ms", 240_000).put("ts", clock + i).put("ym", "2026-12"))
        File(ctx.filesDir, RecapStore.FILE).writeText(a.toString())
        RecapStore.reset()
        assertEquals("not trimmed below the limit", RecapStore.MAX, RecapStore.summary(ctx, RecapStore.Period.ALL, true).topTracks.size)
        RecapStore.record(ctx, local("new", "Snew", "A"), clock + RecapStore.MAX + 1)
        RecapStore.reset()
        val s = RecapStore.summary(ctx, RecapStore.Period.ALL, true)
        assertEquals(RecapStore.KEEP, s.topTracks.size)
        assertTrue("the newest stay", s.topTracks.any { it.name == "Snew" } && s.topTracks.any { it.name == "S${RecapStore.MAX - 1}" })
        assertTrue("the oldest go", s.topTracks.none { it.name == "S0" })
    }

    @Test fun oneSongsHistoryForTheInfoPanel() {
        val a = sp("s1", "Spot", "IVE", "Album")
        RecapStore.record(ctx, a, at(2026, 2, 1))
        RecapStore.record(ctx, a); RecapStore.record(ctx, a)
        RecapStore.record(ctx, sp("s2", "Other", "IVE", "Album"))
        RecapStore.record(ctx, sp("s3", "Third", "aespa"))
        val st = RecapStore.statsFor(ctx, a)
        assertEquals(3, st.plays)
        assertEquals("2026-02", st.firstYm)
        assertEquals(2, st.months[11]); assertEquals(1, st.months[1])
        assertEquals(1, st.rankMonth); assertEquals(1, st.artistRankYear)
        assertEquals(listOf("Spot", "Other"), st.artistTop.map { it.name })
        assertEquals(mapOf("spot" to 3, "other" to 1), st.albumPlays)
    }

    @Test fun spotifysOwnRecapPlaylistsOnly() {
        fun pl(name: String, owner: String) = JSONObject().put("type", "playlist").put("id", name).put("uri", "spotify:playlist:$name")
            .put("name", name).put("owner", JSONObject().put("id", owner))
        val l = RecapSpotify.official(JSONArray(listOf(pl("Your Top Songs 2025", "spotify"), pl("On Repeat", "spotify"), pl("내 인기곡", "spotify"),
            pl("Today's Top Hits", "spotify"), pl("Top Songs copy", "me"))))
        assertEquals(listOf("Your Top Songs 2025", "On Repeat", "내 인기곡"), l.map { it.title })
        assertTrue(l.all { it.subtitle == "Spotify" })
    }
}
