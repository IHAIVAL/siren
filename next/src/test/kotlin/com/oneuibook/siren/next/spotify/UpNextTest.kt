package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 이어서 재생 keeps its list (b30, user "플레이리스트에서 틀었는데 대기 하나도 안나옴"; diff item 32, old loadQueue /
 * activeQueue): the songs up to a new one go at once, a failed or empty answer keeps what is shown, Spotify's list
 * is cut where it starts over and at 35.
 */
@RunWith(RobolectricTestRunner::class)
class UpNextTest {
    private fun t(n: Int) = Track(TrackId("spotify:t$n"), "Song $n", "A")
    private fun q(vararg n: Int) = JSONObject().put("queue", org.json.JSONArray().apply {
        for (i in n) put(JSONObject().put("id", "t$i").put("uri", "spotify:track:t$i").put("name", "Song $i").put("duration_ms", 1000)
            .put("artists", org.json.JSONArray().put(JSONObject().put("name", "A"))).put("album", JSONObject().put("name", "B").put("images", org.json.JSONArray())))
    })

    private var answer: () -> JSONObject = { throw RuntimeException("429") }
    private val store = PlayerStore()
    private val up = UpNext(store, { answer() }, { _, _, _ -> null }, { null }, { it() }, { _, f -> f() }, { 0L })

    @Test fun keepsTheListWhenSpotifyFailsAndDropsPlayedSongs() {
        answer = { q(2, 3, 4) }
        store.update { it.copy(track = t(1), context = PlayContext(ContextKind.PLAYLIST, "P", null, "spotify:playlist:p")) }
        up.follow(store.value)
        assertEquals(listOf("Song 2", "Song 3", "Song 4"), store.value.upNext.map { it.title })
        // the next song: the list moves on at once, and Spotify failing keeps it
        answer = { throw RuntimeException("429") }
        store.update { it.copy(track = t(2)) }
        up.follow(store.value)
        assertEquals(listOf("Song 3", "Song 4"), store.value.upNext.map { it.title })
        // an empty answer keeps it too
        answer = { JSONObject().put("queue", org.json.JSONArray()) }
        up.load()
        assertEquals(listOf("Song 3", "Song 4"), store.value.upNext.map { it.title })
    }

    /** API diet A4: the next song with five or more still listed asks nothing; fewer, a new order, or an add asks again. */
    @Test fun asksOnlyWhenTheListRunsShortOrChanges() {
        var asked = 0
        answer = { asked++; q(2, 3, 4, 5, 6, 7, 8) }
        store.update { it.copy(track = t(1), context = PlayContext(ContextKind.PLAYLIST, "P", null, "spotify:playlist:p")) }
        up.follow(store.value)
        assertEquals(1, asked)
        store.update { it.copy(track = t(2)) }; up.follow(store.value)
        store.update { it.copy(track = t(3)) }; up.follow(store.value)
        assertEquals("six then five left: not asked", 1, asked)
        assertEquals(listOf("Song 4", "Song 5", "Song 6", "Song 7", "Song 8"), store.value.upNext.map { it.title })
        answer = { asked++; q(5, 6, 7, 8, 9, 10) }
        store.update { it.copy(track = t(4)) }; up.follow(store.value)
        assertEquals("four would be left: asked", 2, asked)
        store.update { it.copy(track = t(5)) }; up.follow(store.value)
        assertEquals(2, asked)
        store.update { it.copy(shuffle = true) }; up.follow(store.value)
        assertEquals("shuffle: asked", 3, asked)
        up.changed()
        assertEquals("a song added: asked", 4, asked)
    }

    /**
     * API_MIN_PLAN C10: not shuffled, from a playlist: the list is worked out from the kept playlist, Spotify not asked;
     * shuffled, the next song asks nothing (the player's own next two stand in); opening the queue asks, kept 60 s.
     */
    @Test fun theListComesFromThePlaceItPlaysFromWithoutAsking() {
        var asked = 0
        var now = 0L
        answer = { asked++; q(9, 8, 7) }
        val place = (2..12).map { t(it) }
        val u = UpNext(store, { answer() }, { _, id, _ -> place.dropWhile { it.id.local != id }.drop(1).ifEmpty { place } }, { "P" to 12 },
            { it() }, { _, f -> f() }, { now })
        store.update { it.copy(track = t(1), context = PlayContext(ContextKind.PLAYLIST, "", null, "spotify:playlist:p")) }
        u.follow(store.value)
        assertEquals((2..12).map { "Song $it" }, store.value.upNext.map { it.title })
        assertEquals("P", store.value.context.name)
        for (n in 2..9) { store.update { it.copy(track = t(n)) }; u.follow(store.value) }
        assertEquals("never asked", 0, asked)
        assertEquals(listOf("Song 10", "Song 11", "Song 12"), store.value.upNext.map { it.title })
        // shuffle on: asked once for the new order; the next songs then ask nothing
        store.update { it.copy(shuffle = true) }; u.follow(store.value)
        assertEquals(1, asked)
        store.update { it.copy(track = t(9)) }; u.follow(store.value)
        store.update { it.copy(track = t(8)) }; u.follow(store.value)
        assertEquals(1, asked)
        // the queue opened: asked when the last answer is over 60 s old
        u.shown()
        assertEquals(1, asked)
        now += UpNext.KEEP_MS + 1
        u.shown()
        assertEquals(2, asked)
        u.shown()
        assertEquals(2, asked)
    }

    /**
     * 0.0.14 b63 "렉 시발 미러 시발" (recording: ⏭ brought the next ROW's cover, Caramel Pain, held it up to 3 s, then the
     * song that really played, HELP!!, came without its mirror): the list worked out from the playlist's order had pushed
     * the in-app player's own next songs out. They stay at the head; when they disagree with the order Spotify is asked.
     */
    @Test fun thePlayersNextSongsStayFirstOverThePlaylistsOrder() {
        var asked = 0
        answer = { asked++; q(4, 2, 3) }
        val place = (1..4).map { t(it) }
        val u = UpNext(store, { answer() }, { _, id, _ -> place.dropWhile { it.id.local != id }.drop(1) }, { "P" to 4 },
            { it() }, { _, f -> f() }, { 0L })
        store.update { it.copy(track = t(1), context = PlayContext(ContextKind.PLAYLIST, "P", null, "spotify:playlist:p")) }
        u.fromPlayer(t(1).id, listOf(t(4), t(2)))
        u.follow(store.value)
        assertEquals("the player's own next songs first, after the settle too", listOf("Song 4", "Song 2"), store.value.upNext.take(2).map { it.title })
        assertEquals("the order disagreed: Spotify asked once", 1, asked)
        assertEquals(listOf("Song 4", "Song 2", "Song 3"), store.value.upNext.map { it.title })
        // where they agree with the order, nothing is asked
        store.update { it.copy(track = t(2), upNext = emptyList()) }
        u.fromPlayer(t(2).id, listOf(t(3), t(4)))
        u.follow(store.value)
        assertEquals(listOf("Song 3", "Song 4"), store.value.upNext.map { it.title })
        assertEquals(1, asked)
    }

    /**
     * 0.0.14 b63, user "다음곡은 랜덤재생이 제일 문제지": shuffled, the next song is never guessed from the place's order;
     * the in-app player's own next songs lead, song after song, and only turning shuffle on asks Spotify.
     */
    @Test fun shuffledTheNextSongIsThePlayersNeverThePlacesOrder() {
        var asked = 0
        answer = { asked++; q(5, 3, 6, 2, 4) }
        val place = (1..6).map { t(it) }
        val u = UpNext(store, { answer() }, { _, id, _ -> place.dropWhile { it.id.local != id }.drop(1) }, { "P" to 6 },
            { it() }, { _, f -> f() }, { 0L })
        store.update { it.copy(track = t(1), shuffle = true, context = PlayContext(ContextKind.PLAYLIST, "P", null, "spotify:playlist:p")) }
        u.fromPlayer(t(1).id, listOf(t(5), t(3)))
        u.follow(store.value)
        assertEquals("shuffle on: Spotify's order asked once", 1, asked)
        assertEquals(listOf("Song 5", "Song 3"), store.value.upNext.take(2).map { it.title })
        // ⏭: song 5 plays, the player names 2 and 6 next; the place's order (6 after 5) is not used, nothing asked
        store.update { it.copy(track = t(5)) }
        u.fromPlayer(t(5).id, listOf(t(2), t(6)))
        u.follow(store.value)
        assertEquals(listOf("Song 2", "Song 6"), store.value.upNext.take(2).map { it.title })
        store.update { it.copy(track = t(2)) }
        u.follow(store.value)
        u.fromPlayer(t(2).id, listOf(t(4), t(6)))
        assertEquals("the player's next songs, whichever comes first", listOf("Song 4", "Song 6"), store.value.upNext.take(2).map { it.title })
        assertEquals(1, asked)
    }

    @Test fun cutWhereItStartsOver() {
        answer = { q(2, 3, 1, 2, 3) }
        store.update { it.copy(track = t(1)) }
        up.follow(store.value)
        assertEquals(listOf("Song 2", "Song 3"), store.value.upNext.map { it.title })
    }

    @Test fun aRowPlayedLeavesTheRestForIt() {
        answer = { q(2, 3, 4) }
        store.update { it.copy(track = t(1)) }
        up.follow(store.value)
        up.playedFrom(1)
        assertEquals(listOf("Song 4"), store.value.upNext.map { it.title })
    }

    /**
     * 0.0.12 feedback C ("무한 재생 켜져있을때 다음곡 로딩이 바로 안되니까 한박자씩 느린듯"): with Spotify's queue held by a
     * wait (429) and nothing left in the place (autoplay), the in-app player's own next songs (the SDK's next_tracks, as
     * the page sends them) head the list at once without a request, so the next two are among the songs made ahead.
     */
    @Test fun thePlayersOwnNextSongsWithoutAskingSpotify() {
        var asked = 0
        answer = { asked++; throw RuntimeException("429") }
        val json = JSONObject().put("paused", false).put("position", 1000).put("duration", 200_000).put("id", "t1").put("uri", "spotify:track:t1")
            .put("name", "Song 1").put("artists", org.json.JSONArray().put(JSONObject().put("name", "A")))
            .put("next", org.json.JSONArray()
                .put(JSONObject().put("id", "t8").put("uri", "spotify:track:t8").put("name", "Autoplay 8").put("duration", 180_000)
                    .put("album_name", "X").put("images", org.json.JSONArray().put(JSONObject().put("url", "https://i.scdn.co/image/a8").put("width", 640)))
                    .put("artists", org.json.JSONArray().put(JSONObject().put("name", "B"))))
                .put(JSONObject().put("id", "t9").put("uri", "spotify:track:t9").put("name", "Autoplay 9").put("artists", org.json.JSONArray())))
        val sdk = SdkState.parse(json.toString())!!
        assertEquals(listOf("t8", "t9"), sdk.next.map { it.trackId })
        val now = SpotifyMapping.trackOf(sdk)!!
        store.update { it.copy(track = now) }
        up.fromPlayer(now.id, sdk.next.mapNotNull { SpotifyMapping.trackOf(it) })
        assertEquals(listOf("Autoplay 8", "Autoplay 9"), store.value.upNext.map { it.title })
        assertEquals("the cover to make ahead", "https://i.scdn.co/image/a8", store.value.upNext.first().artUrl)
        assertEquals("made ahead: this song and the next two", listOf("t1", "t8", "t9"), store.value.prebuild.map { it.id.local })
        assertEquals("no request", 0, asked)
        // Spotify's queue failing afterwards keeps them
        up.follow(store.value)
        assertEquals(listOf("Autoplay 8", "Autoplay 9"), store.value.upNext.map { it.title })
        // the same head again changes nothing; the song moving on drops the played one
        up.fromPlayer(now.id, sdk.next.mapNotNull { SpotifyMapping.trackOf(it) })
        assertEquals(2, store.value.upNext.size)
        store.update { it.copy(track = store.value.upNext.first()) }
        up.follow(store.value)
        assertEquals(listOf("Autoplay 9"), store.value.upNext.map { it.title })
    }
}
