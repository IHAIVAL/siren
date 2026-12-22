package com.oneuibook.siren.next.watch

import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 나우바: the watch is told a song's start, change, pause and end, and nothing in between but a sign of life. */
class WatchNewsTest {
    private val said = ArrayList<WatchPlaying?>()
    private var at = 1000L
    private val news = WatchNews(object : WatchNews.Port {
        override fun put(p: WatchPlaying) { said += p }
        override fun remove() { said += null }
    }) { at }
    private fun state(k: String, playing: Boolean, pos: Long = 0) = PlayerState(track = Track(TrackId("ytm:$k"), "T-$k", "Artist", "Album", 200_000), playback = Playback(playing = playing, positionMs = pos))

    @Test fun oneWordForEachChange() {
        news.on(PlayerState(), false); news.on(state("a", false), true)
        assertTrue("a song that only lies there after the start", said.isEmpty())
        news.on(state("a", true), true)
        assertEquals(WatchPlaying("ytm:a", "T-a", "Artist", playing = true, session = true, at = 1000), said.single())
        for (i in 1..50) { at += 1000; news.on(state("a", true, i * 1000L), true) }
        assertEquals(1, said.size)
        news.on(state("b", true), true); news.on(state("b", false), true); news.on(state("b", false, 5), true)
        assertEquals(listOf("ytm:a true", "ytm:b true", "ytm:b false"), said.map { it!!.key + " " + it.playing })
        news.on(PlayerState(), false); news.on(PlayerState(), false)
        assertEquals(4, said.size); assertEquals(null, said.last())
    }

    @Test fun aLongSongIsToldAgainBeforeTheWatchGivesItUp() {
        news.on(state("a", true), true)
        at += WatchPlaying.AGAIN_MS; news.on(state("a", true), true)
        assertEquals(2, said.size); assertTrue(WatchPlaying.LIFE_MS > 2 * WatchPlaying.AGAIN_MS)
        news.on(state("a", false), true); at += 10 * WatchPlaying.AGAIN_MS; news.on(state("a", false), true)
        assertEquals(3, said.size)
        // the phone is the remote of another device now: it shows no player itself
        news.on(state("a", false), false); assertEquals(false, said.last()!!.session)
    }
}
