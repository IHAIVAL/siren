package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 2.0.0 b68 item 10, T2 (user "스포티파이 공식 청취통계 못가져오나", "그래 그것도 좋지"): Spotify's own history files read
 * on the phone, brought into the play history; a song's month counted on one side only.
 */
@RunWith(RobolectricTestRunner::class)
class SpotifyHistoryTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val zone = TimeZone.getDefault()

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"))
        File(ctx.filesDir, RecapStore.FILE).delete()
        File(ctx.filesDir, RecapStore.IMPORT_FILE).delete()
        RecapStore.reset()
        RecapStore.now = { at(2026, 12, 5) }
    }
    @After fun tearDown() { RecapStore.now = System::currentTimeMillis; TimeZone.setDefault(zone); RecapStore.reset() }

    private fun at(y: Int, mo: Int, d: Int = 10) = Calendar.getInstance().apply { set(y, mo - 1, d, 12, 0, 0) }.timeInMillis

    private fun ext(ts: String, ms: Long, id: String?, name: String?, artist: String = "IVE", album: String = "Album") =
        """{"ts":"$ts","platform":"android","ms_played":$ms,"conn_country":"KR","master_metadata_track_name":${name?.let { "\"$it\"" } ?: "null"},""" +
            """"master_metadata_album_artist_name":"$artist","master_metadata_album_album_name":"$album",""" +
            """"spotify_track_uri":${id?.let { "\"spotify:track:$it\"" } ?: "null"},"episode_name":null,"skipped":false}"""

    private val extended = "[" + listOf(
        ext("2025-03-01T10:00:00Z", 200_000, "a1", "Song A"),
        ext("2025-03-02T10:00:00Z", 190_000, "a1", "Song A"),
        ext("2025-03-02T11:00:00Z", 5_000, "a1", "Song A"),          // a skip: time, not a play
        ext("2026-12-01T10:00:00Z", 180_000, "b2", "Song B", "aespa"),
        ext("2026-12-02T10:00:00Z", 60_000, null, null),              // a podcast: left out
    ).joinToString(",") + "]"

    private val short = """[{"endTime":"2025-03-03 09:00","artistName":"IVE","trackName":"Song A","msPlayed":210000},
        {"endTime":"2025-04-03 09:00","artistName":"Nobody","trackName":"Only Named","msPlayed":150000}]"""

    private fun read(name: String, text: String) = SpotifyHistory.readJson(name, ByteArrayInputStream(text.toByteArray()))

    @Test fun theExtendedHistoryIsRead() {
        val r = read("Streaming_History_Audio_2025-2026_0.json", extended)
        assertEquals(4, r.plays.size)
        val p = r.plays.first()
        assertEquals("spotify:a1", p.id)
        assertEquals("spotify:track:a1", p.uri)
        assertEquals("Song A", p.name); assertEquals("IVE", p.artist); assertEquals("Album", p.album)
        assertEquals(java.time.Instant.parse("2025-03-01T10:00:00Z").toEpochMilli(), p.at)
        assertEquals("video history is left alone", 0, read("Streaming_History_Video_2025.json", extended).plays.size)
    }

    @Test fun theShortHistoryTakesTheIdOfTheSameSongNamedElsewhere() {
        val r = SpotifyHistory.merge(listOf(read("Streaming_History_Audio_0.json", extended), read("StreamingHistory_music_0.json", short)))
        val named = r.plays.filter { it.name == "Song A" }
        assertTrue(named.all { it.id == "spotify:a1" })
        assertEquals(SpotifyHistory.NAME_PREFIX + "Nobody — Only Named", r.plays.single { it.name == "Only Named" }.id)
        // the same file twice: each play once
        val twice = SpotifyHistory.merge(listOf(read("a.json", extended), read("b.json", extended)))
        assertEquals(4, twice.plays.size)
    }

    /** Item 9, F7: the account data's YourLibrary.json gives the saved songs (their ✓ at once); other entries are left. */
    @Test fun theLibraryFileGivesTheSavedSongs() {
        val lib = """{"tracks":[{"artist":"IVE","album":"Album","track":"Song A","uri":"spotify:track:a1"},
            {"artist":"aespa","album":"B","track":"Song B","uri":"spotify:track:b2"},{"artist":"x","track":"local","uri":"spotify:local:x"}],
            "albums":[{"artist":"IVE","album":"Album","uri":"spotify:album:al1"}],"shows":[],"episodes":[],"bannedTracks":[],"artists":[],"other":[]}"""
        val r = SpotifyHistory.merge(listOf(read("YourLibrary.json", lib), read("Streaming_History_Audio_0.json", extended)))
        assertEquals(listOf("a1", "b2"), r.liked)
        assertEquals(4, r.plays.size)
    }

    @Test fun aZipAsSpotifyMailsIt() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { z ->
            for ((n, t) in listOf("Spotify Extended Streaming History/Streaming_History_Audio_2025_0.json" to extended,
                    "Spotify Extended Streaming History/Streaming_History_Video_2025.json" to extended,
                    "Spotify Extended Streaming History/ReadMeFirst_ExtendedStreamingHistory.pdf" to "%PDF")) {
                z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry()
            }
        }
        val r = SpotifyHistory.readZip(ByteArrayInputStream(bytes.toByteArray()))
        assertEquals(4, r.plays.size)
        assertEquals(1, r.files)
    }

    /** Audit SYNC-5: the account data (a year, by names only) alone: a song Siren counted too stood in two lines, its plays twice. */
    @Test fun theAccountDataIsCountedOnceBesideSirensOwn() {
        fun heard(d: Int) = RecapStore.record(ctx, Track(TrackId.of(Source.SPOTIFY, "a1"), "Song A", "IVE, aespa", "Album", 200_000), at(2026, 12, d))
        for (d in 1..3) heard(d)
        val year = (1..5).joinToString(",", "[", "]") { """{"endTime":"2026-12-0$it 03:00","artistName":"IVE","trackName":"Song A","msPlayed":200000}""" }
        RecapStore.importHistory(ctx, SpotifyHistory.merge(listOf(read("StreamingHistory_music_0.json", year))).plays)
        RecapStore.reset()
        val month = RecapStore.history(ctx, "2026-12")
        assertEquals(5, month.totalPlays)
        assertEquals(listOf("Song A" to 5), month.topTracks.map { it.name to it.plays })
        assertEquals(listOf("IVE, aespa" to 5), month.topArtists.map { it.name to it.plays })
        assertEquals(5, RecapStore.statsFor(ctx, Track(TrackId.of(Source.SPOTIFY, "a1"), "Song A", "IVE, aespa", "Album", 200_000)).plays)
    }

    @Test fun theHistoryIsBroughtInAndCountedOnce() {
        val plays = read("x.json", extended).plays
        assertEquals("plays of 30 s or more", 3, RecapStore.importHistory(ctx, plays))
        // Siren counted Song B this month too (it is in Spotify's history as well): the larger side only
        RecapStore.record(ctx, Track(TrackId.of(Source.SPOTIFY, "b2"), "Song B", "aespa", "Album", 180_000, artUrl = "https://i.scdn.co/image/b2"), at(2026, 12, 3))
        RecapStore.reset() // read again from the files
        val all = RecapStore.history(ctx, null)
        assertEquals(3, all.totalPlays)
        assertEquals(listOf("Song A" to 2, "Song B" to 1), all.topTracks.map { it.name to it.plays })
        assertEquals("the skip's time is listened time", 200_000L + 190_000 + 5_000 + 180_000, all.totalMs)
        assertEquals("Siren's art kept", "https://i.scdn.co/image/b2", all.topTracks[1].art)
        assertEquals(listOf("2026", "2025"), RecapStore.historyYears(ctx))
        assertEquals(2, RecapStore.history(ctx, "2025").totalPlays)
        assertEquals(1, RecapStore.history(ctx, "2026-12").totalPlays)
        // a song's history in the info panel has the imported plays; the local recap has none of them
        val st = RecapStore.statsFor(ctx, Track(TrackId.of(Source.SPOTIFY, "a1"), "Song A", "IVE", "Album", 200_000))
        assertEquals(2, st.plays); assertEquals("2025-03", st.firstYm)
        assertEquals(0, RecapStore.summary(ctx, RecapStore.Period.ALL, localOnly = true).totalPlays)
        val info = RecapStore.importInfo(ctx)!!
        assertEquals(3, info.plays)
        // brought in again: replaces, not added
        RecapStore.importHistory(ctx, plays)
        assertEquals(3, RecapStore.history(ctx, null).totalPlays)
        RecapStore.clearImport(ctx)
        assertNull(RecapStore.importInfo(ctx))
        assertEquals("Siren's own play stays", 1, RecapStore.history(ctx, null).totalPlays)
    }
}
