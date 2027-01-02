package com.oneuibook.siren.next.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/** Spec of 01-02, 11.3: what Spotify is asked for a playlist to become what the user made of it, and how two changes of it are put together. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaylistWayTest {
    private fun slots(l: List<Int>): List<Slot> {
        val uris = l.map(SpotifyListFake::uri)
        val keys = PlaylistNow.keys(uris)
        return l.mapIndexed { i, n -> Slot(uris[i], if (n == 0) null else BrowseItem("track", "s$n", uris[i], "곡 $n"), keys[i]) }
    }
    private fun numbers(l: List<Slot>) = l.map { s -> if (s.uri.isEmpty()) 0 else if (s.file) -s.uri.split(':')[4].drop(1).toInt() else s.uri.substringAfterLast(":s").toInt() }

    /** What is asked to get from [there] to [want]; Spotify ends up with it, and each step was foreseen. */
    private fun way(there: List<Slot>, want: List<Slot>): List<String> {
        val fake = SpotifyListFake("p", numbers(there))
        var now = there
        while (true) {
            val s = PlaylistWay.next(now, want) ?: break
            val r = fake.answer(s.method, "/playlists/p/items", s.body.toString())!!
            assertEquals(r.body, 200, r.code)
            assertEquals("after ${fake.changes.last()}", fake.songs, numbers(s.then))
            now = s.then
            assertTrue("it ends: ${fake.changes}", fake.changes.size <= there.size + 1)
        }
        assertEquals(numbers(want), fake.songs)
        return fake.changes
    }

    @Test fun whatIsPickedTogetherGoesInOneRequest() {
        val l = slots((1..10).toList())
        fun at(vararg n: Int) = n.map { l[it - 1] }
        assertEquals("nothing to do", emptyList<String>(), way(l, l))
        assertEquals("one down", listOf("PUT 1+1>4"), way(l, at(1, 3, 4, 2, 5, 6, 7, 8, 9, 10)))
        assertEquals("one to the top", listOf("PUT 8+1>0"), way(l, at(9, 1, 2, 3, 4, 5, 6, 7, 8, 10)))
        assertEquals("one to the end", listOf("PUT 0+1>10"), way(l, at(2, 3, 4, 5, 6, 7, 8, 9, 10, 1)))
        assertEquals("three that stand together", listOf("PUT 6+3>1"), way(l, at(1, 7, 8, 9, 2, 3, 4, 5, 6, 10)))
        assertEquals("two that stand apart", 2, way(l, at(1, 7, 9, 2, 3, 4, 5, 6, 8, 10)).size)
        assertEquals("out, all at once", listOf("DELETE [s2, s5, s9]"), way(l, at(1, 3, 4, 6, 7, 8, 10)))
        assertEquals("out first, then the order", listOf("DELETE [s2]", "PUT 8+1>0"), way(l, at(10, 1, 3, 4, 5, 6, 7, 8, 9)))
        assertEquals("emptied", listOf("DELETE ${(1..10).map { "s$it" }}"), way(l, emptyList()))
    }

    @Test fun aHundredAreTheMostInOneRequest() {
        val l = slots((1..250).toList())
        assertEquals(3, way(l, l.take(1)).size)
    }

    @Test fun anyOrderIsReached() {
        val r = Random(7)
        repeat(300) {
            val n = r.nextInt(0, 30)
            // (songs that are there twice, ones Spotify doesn't describe, files)
            val l = slots(List(n) { if (r.nextInt(8) == 0) 0 else if (r.nextInt(8) == 0) -r.nextInt(1, 4) else r.nextInt(1, 25) })
            val out = l.filter { it.song != null && !it.file && r.nextInt(5) == 0 }.map { it.uri }.toSet()
            val left = l.filter { it.uri !in out }
            way(l, if (r.nextInt(4) == 0) left else left.shuffled(r))
        }
    }

    private fun merge(was: List<Int>, now: List<Int>, mine: (List<Slot>) -> List<Slot>): List<Int> {
        val a = slots(was)
        val m = PlaylistWay.merge(a, mine(a), slots(now))
        assertEquals("what Spotify has is known", now, numbers(m.there))
        assertEquals("no place is two", m.there.size, m.there.map { it.key }.toSet().size)
        way(m.there, m.want)
        return numbers(m.want)
    }

    @Test fun changesMadeElsewhereStay() {
        val l = (1..6).toList()
        assertEquals("added there, taken out here", listOf(1, 3, 4, 5, 6, 9), merge(l, l + 9) { s -> s.filter { it.uri != "spotify:track:s2" } })
        assertEquals("another order there, only taken out here: theirs", listOf(6, 5, 4, 3, 1), merge(l, l.reversed()) { s -> s.filter { it.uri != "spotify:track:s2" } })
        assertEquals("ordered here: the user's, and the new song after the one it follows", listOf(4, 1, 2, 9, 3, 5, 6), merge(l, listOf(1, 2, 9, 3, 4, 5, 6)) { s -> listOf(s[3]) + s.take(3) + s.drop(4) })
        assertEquals("new at the top there", listOf(9, 2, 1, 3, 4, 5, 6), merge(l, listOf(9) + l) { s -> listOf(s[1], s[0]) + s.drop(2) })
        assertEquals("taken out there", listOf(4, 1, 3, 6), merge(l, listOf(1, 3, 4, 6)) { s -> listOf(s[3]) + s.take(3) + s.drop(4) })
        assertEquals("the same song put in there again goes with the one taken out", listOf(1, 3, 4, 5, 6), merge(l, l + 2) { s -> s.filter { it.uri != "spotify:track:s2" } })
        assertEquals("a second one of a song that stays", listOf(2, 1, 3, 4, 5, 6, 1), merge(l, l + 1) { s -> listOf(s[1], s[0]) + s.drop(2) })
        assertEquals("nothing left there", emptyList<Int>(), merge(l, emptyList()) { s -> s.reversed() })
    }
}
