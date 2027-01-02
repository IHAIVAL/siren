package com.oneuibook.siren.next.net

import android.content.Context
import android.database.MatrixCursor
import com.oneuibook.siren.next.local.PhoneLibrary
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

    private val phone = MatrixCursor(PhoneLibrary.COLUMNS).apply {
        addRow(arrayOf<Any?>(7L, "Phone song", "Me", "Mine", 70L, 1000L, 9_999_999_999L, 1, null))
    }
    private val lib = PhoneLibrary(app, now, prefs, rows = { phone }, permitted = { true })
    private val net = NetMusic(app, prefs, lib, connect = { _, pw -> connects++; givenPassword = pw; fs },
        tags = { _, e -> NetTags(title = "Tag " + e.name.substringBefore('.'), artist = "Band", album = "LP", albumArtist = "Band", durationMs = 1000) },
        picture = { _, _ -> null }, scanIo = now, fetch = now, clock = { 50_000_000L }, cacheIo = now, reachIo = now, probe = { _, _ -> !fs.down }, keepIo = now)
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
        val lib2 = PhoneLibrary(app, now, prefs, rows = { MatrixCursor(PhoneLibrary.COLUMNS) }, permitted = { true })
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
        assertTrue(fs.closes())
    }

    @Test fun anAlbumWithNoPictureIsNotAskedAgain() {
        lib.load(); net.save(server, "pw")
        val f = NetArt.file(app.filesDir, lib.songs.first { it.net != null }.albumKey)!!
        assertFalse(net.makeArt(f))
        val reads = fs.reads
        assertFalse(net.makeArt(f))
        assertEquals(reads, fs.reads)
    }

    /** 12-25 (audit SRCB-2): a cover shown while the server was away is asked for again when it is back, with no scan. */
    @Test fun coversComeWhenTheServerIsBack() {
        fs.put("Music/Band/LP/cover.jpg")
        lib.load(); net.save(server, "pw")
        val f = NetArt.file(app.filesDir, lib.songs.first { it.net != null }.albumKey)!!
        val before = com.oneuibook.siren.next.browse.Images.version
        fs.down = true; net.check(again = true)
        val asked = fs.reads
        assertFalse(net.makeArt(f))
        assertEquals("an away server is not asked", asked, fs.reads)
        assertEquals(before, com.oneuibook.siren.next.browse.Images.version)
        fs.down = false; net.check(again = true)
        assertEquals("the pictures shown are asked for again", before + 1, com.oneuibook.siren.next.browse.Images.version)
        net.makeArt(f)
        assertTrue("and the server is", fs.reads > asked)
    }

    /** 12-25 (audit SRCB-5): the folder is there and shows no song: they stay, and the app says so. */
    @Test fun aFolderThatLooksEmptyKeepsItsSongs() {
        fs.put("Music/readme.txt")
        lib.load(); net.save(server, "pw")
        val songs = fs.files.keys.filter { it.endsWith(".flac") }.associateWith { fs.files.getValue(it) }
        songs.keys.forEach { fs.files.remove(it) }
        net.scan(server.id, byUser = false)
        assertEquals(2, lib.songs.count { it.net != null })
        assertEquals(NetError.EMPTIED, net.status.value.getValue(server.id).error)
        fs.files.putAll(songs); net.scan(server.id, byUser = false)
        assertNull(net.status.value.getValue(server.id).error)
        songs.keys.forEach { fs.files.remove(it) }
        net.scan(server.id); net.scan(server.id)
        assertEquals("the user says twice that they are gone", 0, lib.songs.count { it.net != null })
        assertNull(net.status.value.getValue(server.id).error)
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
        fun files() = org.json.JSONObject(f.readText()).let { o -> o to o.getJSONArray("files").let { l -> List(l.length(), l::getJSONObject) } }
        files().let { (o, l) -> l.forEach { it.put("tg", false).put("t", "") }; f.writeText(o.toString()) }
        var read = 0
        val again = NetMusic(app, prefs, lib, connect = { _, _ -> fs }, tags = { _, _ -> read++; NetTags(title = "T") }, picture = { _, _ -> null },
            scanIo = now, fetch = now, clock = { 50_000_100L }, cacheIo = now, reachIo = now, probe = { _, _ -> true })
        again.start()
        assertEquals(2, read)
        assertTrue(files().second.let { l -> l.size == 2 && l.all { it.getBoolean("tg") } })
    }

    /** "기기에 저장" (plan 6): a picked song plays with no server, stays when the server drops it, and goes when it is taken off. */
    @Test fun aPickedSongStaysOnThePhone() {
        fs.put("Music/Band/LP/01 - One.lrc", "[00:01.00]가사".toByteArray(NetText.KOREAN!!), modified = 5)
        lib.load(); net.save(server, "pw")
        val one = lib.songs.first { it.title == "Tag 01 - One" }.net!!
        net.keepSongs(listOf(one), true)
        assertTrue(net.keep.has(one))
        assertEquals(NetKeep.State(1, 1), net.keep.state.value)
        assertEquals("[00:01.00]가사", net.words(one))
        // away, on mobile data
        fs.down = true; net.onNetwork("cell", false)
        assertTrue(net.playable(one))
        val b = ByteArray(100)
        assertEquals(100, net.dataSource(one)!!.readAt(1000, b, 0, 100))
        assertArrayEquals(ByteArray(100) { (1000 + it).toByte() }, b)
        assertEquals("[00:01.00]가사", net.words(one))
        // the server no longer has it: still a song of the library
        fs.down = false; net.onNetwork("wifi", true)
        fs.files.remove("Music/Band/LP/01 - One.flac")
        net.scan(server.id)
        assertEquals(setOf("Tag 01 - One", "Tag 02 - Two"), lib.songs.filter { it.net != null }.map { it.title }.toSet())
        assertNotNull(net.dataSource(one))
        // at the next start too
        val lib2 = PhoneLibrary(app, now, prefs, rows = { MatrixCursor(PhoneLibrary.COLUMNS) }, permitted = { true })
        val net2 = NetMusic(app, prefs, lib2, connect = { _, _ -> fs }, tags = { _, _ -> null }, picture = { _, _ -> null },
            scanIo = now, fetch = now, clock = { 50_000_001L }, cacheIo = now, reachIo = now, probe = { _, _ -> true }, keepIo = now)
        net2.start(); lib2.load()
        assertTrue(net2.playable(one)); assertEquals(2, lib2.songs.size)
        net.keepSongs(listOf(one), false)
        assertFalse(net.keep.has(one)); assertEquals(0L, net.keep.used())
        assertEquals(1, lib.songs.count { it.net != null })
    }

    /** On mobile data alone nothing is asked of a server, unless the user wants it (plan Q10); nothing is copied there. */
    @Test fun mobileDataOnlyWhenTheUserSaysSo() {
        lib.load(); net.save(server, "pw")
        val one = lib.songs.first { it.net != null }.net!!
        net.onNetwork("cell", false)
        assertFalse(net.playable(one))
        net.mobile = true
        assertTrue(net.playable(one))
        net.playing(one, null); net.keepSongs(listOf(one), true)
        assertEquals(0L, net.cache.used()); assertFalse(net.keep.has(one))
        assertEquals(NetKeep.Stuck.AWAY, net.keep.state.value.stuck)
        net.onNetwork("wifi", true)
        assertTrue(net.keep.has(one))
        net.mobile = false
        net.onNetwork("cell2", false)
        assertFalse(net.playable(lib.songs.last { it.net != null }.net!!) && net.playable(lib.songs.first { it.net != null }.net!!))
    }

    /** Another way to the same server (encryption on, its certificate trusted) keeps what was found; another server's address does not. */
    @Test fun whatWasFoundStaysWithTheServer() {
        lib.load(); net.save(server, "pw")
        val key = lib.songs.first { it.title == "Tag 01 - One" }.net!!
        net.keepSongs(listOf(key), true)
        net.save(server.copy(pin = "ab", port = 4450, name = "Desk"), null)
        assertTrue(fs.closes()); assertTrue(net.keep.has(key))
        net.save(server.copy(host = "other"), null)
        assertFalse(net.keep.has(key))
    }

    /** Q8: a server from another of the user's devices: known at once, asked only once its password was typed here; a password never follows the server to another place. */
    @Test fun aServerFromAnotherDevice() {
        val told = ArrayList<String>(); net.changed = { told += it }
        var asked = 0
        lib.load()
        val mine = server.copy(user = "me")
        net.shared.put(mine, 77)
        assertEquals(77L, kotlin.math.abs(net.shared.stamps().getValue(server.id)))
        assertEquals(0, lib.songs.count { it.net != null })
        assertEquals(NetError.NO_PASSWORD, net.status.value.getValue(server.id).error)
        assertFalse(net.selfTest().single().ok)
        net.scan(server.id)
        assertEquals("still not asked", 0, fs.reads + asked)
        assertTrue("came from there: not told back", told.isEmpty())
        net.save(mine, "pw")
        assertEquals(2, lib.songs.count { it.net != null })
        assertEquals(listOf(server.id), told); assertEquals(50_000_000L, kotlin.math.abs(net.shared.stamps().getValue(server.id)))
        // (renamed there: the password and the trusted certificate stay)
        net.save(mine.copy(pin = "ab"), null)
        net.shared.put(mine.copy(name = "Desk"), 60_000_000)
        assertEquals("pw", net.sources.password(server.id)); assertEquals("ab", net.sources.get(server.id)!!.pin)
        assertEquals(2, lib.songs.count { it.net != null })
        net.shared.put(mine.copy(host = "elsewhere"), 60_000_001)
        assertNull(net.sources.password(server.id)); assertEquals("", net.sources.get(server.id)!!.pin)
        assertEquals(NetError.NO_PASSWORD, net.status.value.getValue(server.id).error)
        net.shared.drop(server.id, 60_000_002)
        assertTrue(net.sources.list().isEmpty()); assertEquals(setOf(server.id), net.shared.stamps().filterValues { it < 0 }.keys)
        // (that device's clock is ahead of this one's: what is done here after its last word is later all the same)
        net.save(server, "pw"); net.remove(server.id)
        assertEquals(listOf(server.id), net.shared.stamps().filterValues { it < 0 }.keys.toList()); assertEquals(60_000_004L, kotlin.math.abs(net.shared.stamps().getValue(server.id)))
    }

    /** The self-test's line says how the server does and nothing of where or whose it is. */
    @Test fun theSelfTestTriesEachServer() {
        lib.load(); net.save(server.copy(user = "someone"), "pw")
        val r = net.selfTest().single()
        assertTrue(r.detail, r.ok && "Mbit/s" in r.summary && "a jump in it" in r.detail)
        for (x in listOf("someone", server.host, "pw\n", "Music", "One")) assertFalse(r.detail, x in r.detail)
        fs.down = true
        assertEquals(NetError.UNREACHABLE, net.selfTest().single().summary)
    }
}
