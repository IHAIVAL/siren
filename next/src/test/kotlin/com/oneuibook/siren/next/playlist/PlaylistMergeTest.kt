package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.playlist.PlaylistMerge.Doc
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Playlist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/**
 * Siren 링크 L3 (docs/SIREN_LINK_PLAN.md §7): two devices' copies of one shared playlist put together the same way
 * whichever comes first, again with the result changes nothing, and devices that change it at once end the same.
 */
@RunWith(RobolectricTestRunner::class)
class PlaylistMergeTest {
    private fun row(rid: String, song: String, at: Long) = Entry(UnifiedPlaylists.SRC_SPOTIFY, song, "spotify:track:$song", "T$song", "A", rid = rid, at = at)
    private fun pl(vararg rows: Entry, gone: Map<String, Long> = emptyMap(), orderAt: Long = 0, by: String = "", name: String = "Mix", nameAt: Long = 1) =
        Playlist("upl_x", name, "", rows.toList(), "", nameAt, 0, orderAt, by, gone)
    private fun doc(p: Playlist?, dropped: Long = 0) = Doc("upl_x", p, dropped)
    private fun rids(d: Doc) = d.playlist!!.tracks.map { it.rid }
    private fun same(a: Doc, b: Doc) = assertEquals(a.toJson().toString(), b.toJson().toString())

    @Test fun bothSidesNewRowsAreKeptAfterTheRowTheyFollow() {
        val base = arrayOf(row("r1", "1", 10), row("r2", "2", 10))
        val a = doc(pl(*base, row("a1", "3", 20)))
        val b = doc(pl(row("b0", "4", 21), *base))
        val m = PlaylistMerge.merge(a, b)
        assertEquals(listOf("b0", "r1", "r2", "a1"), rids(m))
        same(m, PlaylistMerge.merge(b, a))
    }

    @Test fun aRowTakenOutOnOneSideStaysOut() {
        val a = doc(pl(row("r1", "1", 10), row("r2", "2", 10)))
        val b = doc(pl(row("r1", "1", 10), gone = mapOf("r2" to 30)))
        val m = PlaylistMerge.merge(a, b)
        assertEquals(listOf("r1"), rids(m))
        assertEquals(30L, m.playlist!!.gone["r2"])
    }

    @Test fun theLaterOrderWinsAndTheOthersNewRowFollowsItsNeighbour() {
        val a = doc(pl(row("r3", "3", 10), row("r1", "1", 10), row("r2", "2", 10), orderAt = 50, by = "devA"))
        val b = doc(pl(row("r1", "1", 10), row("n", "9", 60), row("r2", "2", 10), row("r3", "3", 10)))
        val m = PlaylistMerge.merge(b, a)
        assertEquals(listOf("r3", "r1", "n", "r2"), rids(m))
        same(m, PlaylistMerge.merge(a, b))
    }

    @Test fun theNameSetLastWins() {
        val a = doc(pl(name = "Old", nameAt = 5))
        val b = doc(pl(name = "New", nameAt = 9))
        assertEquals("New", PlaylistMerge.merge(a, b).playlist!!.name)
        assertEquals("New", PlaylistMerge.merge(b, a).playlist!!.name)
    }

    @Test fun aDeletedPlaylistStaysDeletedUnlessChangedAfterwards() {
        val p = pl(row("r1", "1", 10))
        val gone = doc(null, dropped = 100)
        assertNull(PlaylistMerge.merge(doc(p), gone).playlist)
        assertNull(PlaylistMerge.merge(gone, doc(p)).playlist)
        val later = pl(row("r1", "1", 10), row("r2", "2", 150))
        val m = PlaylistMerge.merge(gone, doc(later))
        assertNotNull("a song added after the delete brings it back", m.playlist)
        assertEquals(100L, m.droppedAt)
    }

    @Test fun theSameSongLikedOnTwoDevicesIsLikedOnce() {
        fun liked(vararg r: Entry) = Doc(UnifiedPlaylists.LIKED_ID, Playlist(UnifiedPlaylists.LIKED_ID, "liked", tracks = r.toList()))
        val a = liked(row("aa", "1", 10), row("ab", "2", 11))
        val b = liked(row("ba", "1", 12))
        val m = PlaylistMerge.merge(a, b)
        assertEquals(listOf("aa", "ab"), rids(m))
        assertEquals("the other row is gone, so it can't come back", 12L, m.playlist!!.gone["ba"])
        same(m, PlaylistMerge.merge(b, a))
        // (taken back on b afterwards: it stays taken back on both)
        val unliked = PlaylistMerge.merge(m, liked(row("ab", "2", 11)).copy(playlist = Playlist(UnifiedPlaylists.LIKED_ID, "liked",
            tracks = listOf(row("ab", "2", 11)), gone = mapOf("aa" to 40, "ba" to 40))))
        assertEquals(listOf("ab"), rids(unliked))
    }

    /** 3.9.0: a music server's song has one id on every device: liked on two of them it is one song; a phone's own files are told apart by the device. */
    @Test fun aServersSongLikedOnTwoDevicesIsLikedOnce() {
        fun liked(vararg r: Entry) = Doc(UnifiedPlaylists.LIKED_ID, Playlist(UnifiedPlaylists.LIKED_ID, "liked", tracks = r.toList()))
        fun song(id: String, rid: String, dev: String) = Entry(UnifiedPlaylists.SRC_LOCAL, id, "u", "T", "A", rid = rid, at = 1, dev = dev)
        val net = "net.0a1b2c3d.0011223344556677"
        val m = PlaylistMerge.merge(liked(song(net, "r1", "phone"), song("12", "r2", "phone")), liked(song(net, "r3", "tablet"), song("12", "r4", "tablet")))
        assertEquals(listOf("r1", "r2", "r4"), rids(m).sorted())
        same(m, PlaylistMerge.merge(liked(song(net, "r3", "tablet"), song("12", "r4", "tablet")), liked(song(net, "r1", "phone"), song("12", "r2", "phone"))))
    }

    @Test fun theDocGoesThroughJson() {
        val d = Doc("upl_x", pl(row("r1", "1", 10), gone = mapOf("r0" to 5), orderAt = 7, by = "d"), 3, "spid")
        val back = Doc.fromJson(org.json.JSONObject(d.toJson().toString()))!!
        same(d, back)
        assertEquals("spid", back.spotify)
    }

    /** Random edits on three devices, synced pairwise in random order, then all together: all end the same. */
    @Test fun devicesEditingAtOnceEndTheSame() {
        repeat(40) { seed ->
            val r = Random(seed)
            var clock = 100L
            val devs = Array(3) { doc(pl(row("s1", "1", 1), row("s2", "2", 1))) }
            var n = 0
            repeat(60) {
                val i = r.nextInt(3)
                val d = devs[i]
                val p = d.playlist
                clock += r.nextLong(1, 5)
                when (r.nextInt(6)) {
                    0, 1 -> if (p != null) {
                        val e = row("n${n++}", "${r.nextInt(30)}", clock)
                        val t = p.tracks.toMutableList(); t.add(r.nextInt(t.size + 1), e)
                        devs[i] = d.copy(playlist = p.copy(tracks = t))
                    }
                    2 -> if (p != null && p.tracks.isNotEmpty()) {
                        val g = p.tracks[r.nextInt(p.tracks.size)]
                        devs[i] = d.copy(playlist = p.copy(tracks = p.tracks - g, gone = p.gone + (g.rid to clock)))
                    }
                    3 -> if (p != null && p.tracks.size > 1) {
                        val t = p.tracks.toMutableList(); t.add(r.nextInt(t.size), t.removeAt(r.nextInt(t.size)))
                        devs[i] = d.copy(playlist = p.copy(tracks = t, orderAt = clock, orderBy = "dev$i"))
                    }
                    4 -> if (p != null) devs[i] = d.copy(playlist = p.copy(name = "N$clock", nameAt = clock))
                    else -> { val j = r.nextInt(3); val m = PlaylistMerge.merge(devs[i], devs[j]); devs[i] = m; devs[j] = m }
                }
            }
            // (each syncs with the merged result, in turn, twice: as the Drive rounds do)
            repeat(2) { for (i in 0 until 3) for (j in 0 until 3) { val m = PlaylistMerge.merge(devs[i], devs[j]); devs[i] = m; devs[j] = m } }
            same(devs[0], devs[1]); same(devs[1], devs[2])
            // (idempotent and commutative on what they hold)
            same(devs[0], PlaylistMerge.merge(devs[0], devs[0]))
        }
    }

    @Test fun mergeIsCommutativeOnRandomPairs() {
        repeat(60) { seed ->
            val r = Random(seed)
            fun rnd(): Doc {
                val rows = (0 until r.nextInt(6)).map { row("r${r.nextInt(8)}", "${r.nextInt(5)}", r.nextLong(1, 50)) }.distinctBy { it.rid }
                val gone = (0 until r.nextInt(3)).associate { "r${r.nextInt(8)}" to r.nextLong(1, 50) }
                return doc(pl(*rows.toTypedArray(), gone = gone, orderAt = r.nextLong(0, 3), by = "d${r.nextInt(2)}", name = "n${r.nextInt(3)}", nameAt = r.nextLong(0, 3)))
            }
            val a = rnd(); val b = rnd()
            same(PlaylistMerge.merge(a, b), PlaylistMerge.merge(b, a))
            val m = PlaylistMerge.merge(a, b)
            same(m, PlaylistMerge.merge(m, b))
            same(m, PlaylistMerge.merge(a, m))
        }
    }
}
