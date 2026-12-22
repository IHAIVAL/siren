package com.oneuibook.siren.next.link

import android.content.Context
import com.oneuibook.siren.next.lyrics.LyricOffsets
import com.oneuibook.siren.next.lyrics.LyricsPins
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * Siren 링크 L3 / L3b over the link (user 12-14 "1": no Google Drive): two of the user's Sirens and the wire between them
 * (a queue). Shared playlists, the app's likes and the songs' lyric links and timing made on one show on the other when
 * they meet or right after a change; changes made on both while apart end the same on both.
 */
@RunWith(RobolectricTestRunner::class)
class LinkSyncTest {
    private class Msg(val from: String, val to: String, val kind: String, val body: String)

    private val wire = ArrayDeque<Msg>()
    private val devices = HashMap<String, Device>()
    private var sent = 0

    inner class Device(val name: String, val liked: String) {
        val dir = File(root, name).also { it.mkdirs() }
        var clock = 1_000L
        val pl = UnifiedPlaylists(dir, { liked }, now = { clock }).also { it.device = { name } }
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("link_$name", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
        val offsets = LyricOffsets(prefs)
        val pins = LyricsPins(File(dir, "pins"), now = { clock })
        val songsHere = ArrayList<Entry>()
        val shown = ArrayList<TrackId>()
        val lyricDocs = LyricDocs(pins, offsets, File(dir, "ly.json"), { it.run() }, { shown += it }, now = { clock })
        val docs = PlaylistDocs(pl, { name }, findHere = { e -> songsHere.firstOrNull { UnifiedPlaylists.sameSong(e.title, e.artist, it.title, it.artist) } }, hasNet = { id -> servers.any { it.id == id.split('.')[1] } })
        var servers = listOf<com.oneuibook.siren.next.net.NetServer>()
        val stamps = HashMap<String, Long>()
        val goneNets = HashSet<String>()
        val nets = NetDocs(object : NetDocs.Here {
            override fun servers() = servers
            override fun changedAt(id: String) = stamps[id] ?: 0L
            override fun gone() = goneNets
            override fun put(s: com.oneuibook.siren.next.net.NetServer, at: Long) { servers = servers.filter { it.id != s.id } + s; stamps[s.id] = at; goneNets -= s.id }
            override fun drop(id: String, at: Long) { servers = servers.filter { it.id != id }; stamps[id] = at; goneNets += id }
        })
        val sync = LinkSync(listOf(nets, docs, lyricDocs)) { to, kind, body -> sent++; wire.addLast(Msg(name, to, kind, body.toString())) }
        init {
            devices[name] = this
            pl.changed = { docs.changed(it) }
            pins.changed = { lyricDocs.pinChanged(it) }
            offsets.changed = { lyricDocs.offsetChanged(it) }
        }
        /** A change here goes to [to] (LinkShare does this a moment after the change). */
        fun push(vararg to: Device) { sync.push(to.map { it.name }); pump() }
    }

    /** Both come into reach of each other: digests, then whatever differs. */
    private fun meet(a: Device, b: Device) { a.sync.hello(b.name); b.sync.hello(a.name); pump() }

    private fun pump() {
        var n = 0
        while (wire.isNotEmpty()) {
            check(++n < 1_000) { "the two never settle" }
            val m = wire.removeFirst()
            val d = devices.getValue(m.to)
            val body = JSONObject(m.body)
            when (m.kind) {
                LinkWire.DIG -> d.sync.digest(m.from, body.optJSONObject("d"))
                LinkWire.DOC -> d.sync.doc(m.from, body)
            }
        }
    }

    private lateinit var root: File

    private fun sp(id: String) = Entry(UnifiedPlaylists.SRC_SPOTIFY, id, "spotify:track:$id", "T$id", "A$id", durationMs = 200_000)
    private fun file(n: String, title: String) = Entry(UnifiedPlaylists.SRC_LOCAL, n, "content://media/external/audio/media/$n", title, "Band", durationMs = 180_000)
    private fun songs(d: Device, id: String) = d.pl.get(id)!!.tracks.map { it.title }

    @Before fun setUp() {
        root = File(RuntimeEnvironment.getApplication().filesDir, "link_sync").also { it.deleteRecursively(); it.mkdirs() }
    }

    @Test fun aPlaylistAndLikesMadeOnOneShowOnTheOtherWhenTheyMeet() {
        val a = Device("devA", "좋아요"); val b = Device("devB", "Liked")
        val p = a.pl.create("Road trip", "summer")!!
        a.pl.addEntries(p.id, listOf(sp("1"), sp("2")))
        a.pl.toggleLiked(sp("9"))
        meet(a, b)
        assertEquals(listOf("T1", "T2"), songs(b, p.id))
        assertEquals("summer", b.pl.get(p.id)!!.desc)
        assertTrue(b.pl.isLiked(TrackId("spotify:9")))
        assertEquals("each device names the liked songs in its own language", "Liked", b.pl.liked(false)!!.name)
        assertEquals("좋아요", a.pl.liked(false)!!.name)
        // (they meet again with nothing changed: only the two digests go)
        sent = 0
        meet(a, b)
        assertEquals(2, sent)
    }

    @Test fun aChangeWhileTogetherGoesAcrossAtOnce() {
        val a = Device("devA", "Liked"); val b = Device("devB", "Liked")
        meet(a, b)
        val p = a.pl.create("Now", "")!!
        a.pl.addEntries(p.id, listOf(sp("1")))
        a.push(b)
        assertEquals(listOf("T1"), songs(b, p.id))
        b.clock = 2_000; b.pl.rename(p.id, "Later", null)
        b.push(a)
        assertEquals("Later", a.pl.get(p.id)!!.name)
        // (what was sent was forgotten: the next push sends nothing)
        sent = 0
        a.push(b); b.push(a)
        assertEquals(0, sent)
    }

    @Test fun changesOnBothWhileApartEndTheSame() {
        val a = Device("devA", "Liked"); val b = Device("devB", "Liked")
        val p = a.pl.create("Mix", "")!!
        a.pl.addEntries(p.id, listOf(sp("1"), sp("2"), sp("3")))
        meet(a, b)
        // (apart: a adds, b takes one out and moves another; nobody to push to)
        a.clock = 2_000; a.pl.addEntries(p.id, listOf(sp("4"))); a.push()
        b.clock = 2_100; b.pl.removeTrack(p.id, 1); b.pl.moveTrack(p.id, 1, 0); b.push()
        meet(a, b)
        // (b's order is the later one; a's new song stays right after the one it followed, T3)
        assertEquals(listOf("T3", "T4", "T1"), songs(a, p.id))
        assertEquals(songs(a, p.id), songs(b, p.id))
    }

    @Test fun theSameSongLikedOnBothBeforeTheyFirstMeetIsLikedOnce() {
        val a = Device("devA", "Liked"); val b = Device("devB", "Liked")
        a.pl.toggleLiked(sp("1")); a.pl.toggleLiked(sp("2"))
        b.pl.toggleLiked(sp("1"))
        meet(a, b)
        assertEquals(2, a.pl.liked(false)!!.tracks.size)
        assertEquals(2, b.pl.liked(false)!!.tracks.size)
        assertEquals(a.docs.local(UnifiedPlaylists.LIKED_ID).toString(), b.docs.local(UnifiedPlaylists.LIKED_ID).toString())
        // (taken back on b: gone on a too, not brought back by a's own row)
        b.clock = 5_000; b.pl.toggleLiked(sp("1"))
        b.push(a)
        assertFalse(a.pl.isLiked(TrackId("spotify:1")))
        meet(a, b)
        assertFalse(b.pl.isLiked(TrackId("spotify:1")))
    }

    @Test fun aDeletedPlaylistGoesEverywhere() {
        val a = Device("devA", "Liked"); val b = Device("devB", "Liked")
        val p = a.pl.create("Old", "")!!
        meet(a, b)
        assertNotNull(b.pl.get(p.id))
        b.clock = 3_000; b.pl.delete(p.id); b.push()
        meet(a, b)
        assertNull(a.pl.get(p.id))
        // (and it is not made again when they meet next)
        meet(a, b)
        assertNull(b.pl.get(p.id))
        assertNull(a.pl.get(p.id))
    }

    @Test fun anotherDevicesFileIsThisPhonesSameSongOrDimmed() {
        val a = Device("devA", "Liked"); val b = Device("devB", "Liked")
        val p = a.pl.create("Files", "")!!
        a.pl.addEntries(p.id, listOf(file("11", "Rain"), file("12", "Snow")))
        b.songsHere += file("905", "Rain")
        meet(a, b)
        val t = b.pl.get(p.id)!!.tracks
        assertEquals("b's own file of the same song", "905", t[0].id)
        assertEquals("content://media/external/audio/media/905", t[0].uri)
        assertTrue("no such file on b: a stand-in that plays nothing", t[1].id.startsWith("x"))
        assertEquals(setOf(1), UnifiedPlaylists.unplayable(t, true, true, setOf("905"), emptySet()))
        // (sent back as a's files: a's copy is unchanged)
        assertEquals(listOf("11", "12"), a.pl.get(p.id)!!.tracks.map { it.id })
        // (the song is copied onto b later: found when they next meet)
        b.songsHere += file("906", "Snow")
        meet(a, b)
        assertEquals("906", b.pl.get(p.id)!!.tracks[1].id)
        assertEquals(listOf("11", "12"), a.pl.get(p.id)!!.tracks.map { it.id })
    }

    /** 3.9.0: the music servers are the same list everywhere (the last change holds, a removal too); no password and no trusted certificate goes along. */
    @Test fun theMusicServersAreTheSameOnBoth() {
        val a = Device("devA", "Liked"); val b = Device("devB", "Liked")
        val s = com.oneuibook.siren.next.net.NetServer("0a1b2c3d", "ftp", "NAS", "nas.local", 21, "", listOf("Music"), "me", plain = true, pin = "ab".repeat(32))
        a.servers = listOf(s); a.stamps[s.id] = 5
        meet(a, b)
        assertEquals(listOf(s.copy(pin = "")), b.servers)
        assertFalse(a.nets.local(s.id).toString(), "pin" in a.nets.local(s.id).toString() || "password" in a.nets.local(s.id).toString())
        val before = a.sync.got + b.sync.got
        meet(a, b)
        assertEquals("nothing more to say", before, a.sync.got + b.sync.got)
        b.servers = listOf(s.copy(name = "거실")); b.stamps[s.id] = 9; b.nets.changed(s.id); b.push(a)
        assertEquals("거실", a.servers.single().name)
        a.servers = emptyList(); a.goneNets += s.id; a.stamps[s.id] = 12
        meet(a, b)
        assertTrue(b.servers.isEmpty())
        // (an older change of a third device does not bring it back)
        val c = Device("devC", "Liked"); c.servers = listOf(s); c.stamps[s.id] = 7
        meet(c, b)
        assertTrue(b.servers.isEmpty() && c.servers.isEmpty())
        assertNull("not a server's document", b.nets.keyOf(org.json.JSONObject("""{"key":"../x"}""")))
    }

    /** 3.9.0: a music server's song is the same row on every device; without the server, the device's own file of it plays. */
    @Test fun aServersSongIsTheSameOnBoth() {
        val a = Device("devA", "Liked"); val b = Device("devB", "Liked")
        val s = com.oneuibook.siren.next.net.NetServer("0a1b2c3d", "smb", "", "nas", 445, "music", listOf(""))
        fun net(n: Int, title: String) = Entry(UnifiedPlaylists.SRC_LOCAL, "net.0a1b2c3d.%016x".format(n), "siren-net://x/$n", title, "Band", durationMs = 180_000)
        a.servers = listOf(s); b.songsHere += file("905", "Rain")
        val p = a.pl.create("Files", "")!!
        a.pl.addEntries(p.id, listOf(net(1, "Rain"), net(2, "Snow")))
        assertEquals("", a.pl.get(p.id)!!.tracks[0].dev)
        a.sync.push(emptyList()) // (only the playlist this time)
        val doc = a.docs.local(p.id)!!
        b.sync.doc("devA", org.json.JSONObject().put("n", "pl_" + p.id).put("z", LinkSync.zip(doc.toString())))
        assertEquals(listOf("905", net(2, "").id), b.pl.get(p.id)!!.tracks.map { it.id })
        // (the server comes with the first meeting, its songs take the place of b's file at the next)
        meet(a, b)
        assertEquals(listOf(s), b.servers)
        meet(a, b)
        assertEquals("the server came along: its songs", listOf(net(1, "").id, net(2, "").id), b.pl.get(p.id)!!.tracks.map { it.id })
        assertEquals(a.docs.local(p.id).toString(), b.docs.local(p.id).toString())
    }

    @Test fun lyricLinksAndTimingGoAcross() {
        val a = Device("devA", "Liked"); val b = Device("devB", "Liked")
        val id = TrackId("spotify:abc")
        a.pins.writeNone(id.value)
        a.offsets.setShift(id, 750)
        meet(a, b)
        assertTrue("the link (here: no lyrics) came", b.pins.read(id.value)!!.none)
        assertEquals(listOf(id), b.shown)
        assertEquals(750L to -1L, b.offsets.kept(id))
        // (b puts the timing back later; a's link stays)
        b.clock = 9_000; b.offsets.setShift(id, 0)
        b.push(a)
        assertEquals(0L to -1L, a.offsets.kept(id))
        assertNotNull(a.pins.read(id.value))
        // (a takes the link back while apart)
        a.clock = 9_500; a.pins.remove(id.value); a.push()
        meet(a, b)
        assertNull(b.pins.read(id.value))
    }

    @Test fun aBrokenOrForeignDocumentIsDropped() {
        val a = Device("devA", "Liked")
        a.sync.doc("devX", JSONObject().put("n", "pl_upl_x").put("z", "not gzip"))
        a.sync.doc("devX", JSONObject().put("n", "pl_../../x").put("z", LinkSync.zip("{\"id\":\"../../x\"}")))
        a.sync.doc("devX", JSONObject().put("n", "pl_upl_y").put("z", LinkSync.zip("{\"id\":\"upl_z\",\"v\":1}")))
        assertEquals(0, a.sync.got)
        assertTrue(wire.isEmpty())
    }

    @Test fun anOldFileGetsRowIdsAndATombstoneItemIsSkippedByOldReaders() {
        val dir = File(root, "old").also { it.mkdirs() }
        File(dir, UnifiedPlaylists.FILE_NAME).writeText(org.json.JSONArray().put(JSONObject().put("id", "upl_a").put("name", "A")
            .put("tracks", org.json.JSONArray().put(sp("1").toJson()))).toString())
        val pl = UnifiedPlaylists(dir, { "Liked" })
        val rid = pl.get("upl_a")!!.tracks[0].rid
        assertEquals(10, rid.length)
        assertEquals("kept across a restart", rid, UnifiedPlaylists(dir, { "Liked" }).get("upl_a")!!.tracks[0].rid)
        pl.delete("upl_a")
        val a = org.json.JSONArray(File(dir, UnifiedPlaylists.FILE_NAME).readText())
        assertNull("an old Siren reads no playlist from the delete mark", UnifiedPlaylists.Playlist.fromJson(a.getJSONObject(0)))
        assertTrue(UnifiedPlaylists(dir, { "Liked" }).syncState("upl_a").second > 0)
    }
}
