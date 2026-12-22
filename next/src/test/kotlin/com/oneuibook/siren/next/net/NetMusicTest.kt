package com.oneuibook.siren.next.net

import android.content.Context
import android.database.MatrixCursor
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalPlayback
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.util.concurrent.Executor

/**
 * A music server inside 내 기기 음악 (plan 4.3, NS0): added, scanned, its songs among the phone's, played from its bytes,
 * taken away with what was kept of it.
 */
@RunWith(RobolectricTestRunner::class)
class NetMusicTest {
    private val app = RuntimeEnvironment.getApplication() as Context
    private val prefs = app.getSharedPreferences("net_music_test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    private val now = Executor { it.run() }
    private val fs = FakeFs().apply {
        put("Music/Band/LP/01 - One.flac", ByteArray(3000) { it.toByte() }, modified = 5)
        put("Music/Band/LP/02 - Two.flac", ByteArray(2000), modified = 5)
    }
    private var connects = 0
    private var givenPassword: String? = null

    private val phone = MatrixCursor(LocalLibrary.COLUMNS).apply {
        addRow(arrayOf<Any?>(7L, "Phone song", "Me", "Mine", 70L, 1000L, 9_999_999_999L, 1, null))
    }
    private val lib = LocalLibrary(app, now, prefs, rows = { phone }, permitted = { true })
    private val net = NetMusic(app, prefs, lib, connect = { _, pw -> connects++; givenPassword = pw; fs },
        tags = { _, e -> NetTags(title = "Tag " + e.name.substringBefore('.'), artist = "Band", album = "LP", albumArtist = "Band", durationMs = 1000) },
        picture = { _, _ -> null }, scanIo = now, fetch = now, clock = { 50_000_000L }, cacheIo = now, reachIo = now, probe = { _, _ -> !fs.down })
    private val server = NetServer("0a1b2c3d", NetServer.SMB, "PC", "pc", 445, "Music", listOf("Music"), "me")

    @Test fun aServersSongsJoinThePhones() {
        lib.load()
        assertTrue(net.save(server, "pw"))
        assertEquals("pw", givenPassword)
        val songs = lib.songs
        assertEquals(3, songs.size)
        assertEquals("Phone song", songs[0].title)   // newest first: the phone's song was added later
        val netSongs = songs.filter { it.net != null }
        assertEquals(setOf("Tag 01 - One", "Tag 02 - Two"), netSongs.map { it.title }.toSet())
        assertEquals(1, netSongs.map { it.albumKey }.toSet().size)
        assertTrue(netSongs.all { it.art.startsWith("file://") && it.art.contains("/netart/0a1b2c3d/") })
        // (the album page finds them by their album key)
        assertEquals(netSongs[0].albumKey, lib.albumKeyOf(netSongs[0].trackId))
        assertEquals(2, lib.tracksFor(netSongs[0].albumKey).size)
        val st = net.status.value.getValue(server.id)
        assertFalse(st.scanning); assertEquals(2, st.found); assertEquals(2, st.tagged); assertNull(st.error)
        // (the scan is kept on the phone, without the password)
        val kept = File(File(File(app.filesDir, "net"), server.id), "index.json")
        assertTrue(kept.exists())
        assertFalse(kept.readText().contains("pw\""))
    }

    @Test fun songsPlayFromTheServersBytes() {
        lib.load(); net.save(server, "pw")
        val one = lib.songs.first { it.title == "Tag 01 - One" }
        val ds = net.dataSource(one.net!!)
        assertNotNull(ds)
        assertEquals(3000L, ds!!.size)
        val b = ByteArray(100)
        assertEquals(100, ds.readAt(1000, b, 0, 100))
        assertArrayEquals(ByteArray(100) { (1000 + it).toByte() }, b)
        assertArrayEquals(ByteArray(10) { (2990 + it).toByte() }, net.part(one.net!!, 2990, 50))
        assertEquals(3000L, net.size(one.net!!))
        assertNull(net.dataSource("0a1b2c3d.ffffffffffffffff"))
        assertNull(net.dataSource("deadbeef.00"))
    }

    @Test fun aServerThatCannotBeReachedSaysSo() {
        fs.down = true
        lib.load(); net.save(server, "pw")
        assertEquals(NetError.UNREACHABLE, net.status.value.getValue(server.id).error)
        assertEquals(1, lib.songs.size)
        assertEquals(NetError.UNREACHABLE, net.check(server, "pw"))
        fs.down = false
        assertNull(net.check(server, "pw"))
    }

    @Test fun keptScansShowAtTheNextStart() {
        lib.load(); net.save(server, "pw")
        val lib2 = LocalLibrary(app, now, prefs, rows = { MatrixCursor(LocalLibrary.COLUMNS) }, permitted = { true })
        val net2 = NetMusic(app, prefs, lib2, connect = { _, _ -> fs }, tags = { _, _ -> null }, picture = { _, _ -> null },
            scanIo = now, fetch = now, clock = { 50_000_000L + 1000 })
        var ready = false
        net2.start { ready = true; lib2.load() }
        assertTrue(ready)
        assertEquals(2, lib2.songs.size)
        // (scanned less than a day ago: not again)
        assertEquals(1, connects)
    }

    @Test fun takingAServerAwayTakesItsSongsAndFiles() {
        lib.load(); net.save(server, "pw")
        val pic = File(File(File(app.filesDir, NetArt.DIR), server.id), "x.jpg").apply { parentFile!!.mkdirs(); writeText("x") }
        net.remove(server.id)
        assertEquals(1, lib.songs.size)
        assertFalse(File(File(app.filesDir, "net"), server.id).exists())
        assertFalse(pic.exists())
        assertNull(net.sources.password(server.id))
        assertTrue(fs.closed)
    }

    @Test fun theKeptQueueFindsServerSongsAgain() {
        lib.load(); net.save(server, "pw")
        val l = lib.songs
        val ids = LocalPlayback.idList(l, 0)
        assertTrue(ids.contains("n:0a1b2c3d."))
        val back = LocalPlayback.fromIds(ids, l.filter { it.net == null }.associateBy { it.id }, emptyMap(), l.filter { it.net != null }.associateBy { it.net!! })
        assertEquals(l.map { it.trackId }, back.map { it.trackId })
    }

    @Test fun anAlbumWithNoPictureIsNotAskedAgain() {
        lib.load(); net.save(server, "pw")
        val f = NetArt.file(app.filesDir, lib.songs.first { it.net != null }.albumKey)!!
        assertFalse(net.makeArt(f))
        val reads = fs.reads
        assertFalse(net.makeArt(f))
        assertEquals(reads, fs.reads)
    }

    /** NS3: a song played is kept; away from home it still plays, the others are dimmed until the server is back. */
    @Test fun awayFromHomeOnlyTheKeptSongsPlay() {
        lib.load(); net.save(server, "pw")
        val one = lib.songs.first { it.title == "Tag 01 - One" }.net!!
        val two = lib.songs.first { it.title == "Tag 02 - Two" }.net!!
        net.onNetwork("wifi", true)
        net.playing(one, null)
        assertTrue(net.playable(one)); assertTrue(net.playable(two))
        fs.down = true
        net.onNetwork("cell", false)
        assertTrue(net.playable(one)); assertFalse(net.playable(two))
        val b = ByteArray(100)
        assertEquals(100, net.dataSource(one)!!.readAt(1000, b, 0, 100))
        assertArrayEquals(ByteArray(100) { (1000 + it).toByte() }, b)
        assertArrayEquals(ByteArray(10) { (2990 + it).toByte() }, net.part(one, 2990, 50))
        fs.down = false
        net.onNetwork("wifi", true)
        assertTrue(net.playable(two))
        // (the server's songs leave the phone with it)
        net.remove(server.id)
        assertEquals(0L, net.cache.used())
    }

    @Test fun aCacheSwitchedOffKeepsNothing() {
        prefs.edit().putInt(NetCache.PREF, 0).commit()
        lib.load(); net.save(server, "pw")
        net.playing(lib.songs.first { it.net != null }.net, null)
        assertEquals(0L, net.cache.used())
    }

    /** 3.8.0: the test app does not go to sleep in a scan the user asked for; the app's own daily one holds nothing. */
    @Test fun aScanTheUserAskedForIsToldApart() {
        lib.load(); net.save(server, "pw")
        assertFalse(net.scanningForUser)
        val jobs = ArrayDeque<Runnable>()
        val slow = NetMusic(app, prefs, lib, connect = { _, _ -> fs }, tags = { _, _ -> null }, picture = { _, _ -> null },
            scanIo = Executor { jobs.addLast(it) }, fetch = now, cacheIo = now, reachIo = now, probe = { _, _ -> true })
        slow.scan(server.id, byUser = false)
        assertFalse(slow.scanningForUser)
        slow.scan(server.id)
        assertTrue(slow.scanningForUser)
        while (jobs.isNotEmpty()) jobs.removeFirst().run()
        assertFalse(slow.scanningForUser)
    }

    /** 3.8.0: the app ended while the tags were read: the next start reads the rest, not a day later. */
    @Test fun aScanCutShortGoesOnAtTheNextStart() {
        lib.load(); net.save(server, "pw")
        val f = File(File(File(app.filesDir, "net"), server.id), "index.json")
        val i = NetIndex.load(f)
        NetIndex.save(f, i.copy(files = i.files.map { it.copy(tagged = false, title = "") }))
        var read = 0
        val again = NetMusic(app, prefs, lib, connect = { _, _ -> fs }, tags = { _, _ -> read++; NetTags(title = "T") }, picture = { _, _ -> null },
            scanIo = now, fetch = now, clock = { 50_000_100L }, cacheIo = now, reachIo = now, probe = { _, _ -> true })
        again.start()
        assertEquals(2, read)
        assertTrue(NetIndex.load(f).files.all { it.tagged })
    }
}
