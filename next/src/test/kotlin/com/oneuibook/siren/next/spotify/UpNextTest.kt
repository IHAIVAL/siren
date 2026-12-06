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
}
