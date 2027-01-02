package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.OutputDevice
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siren 링크 between whole PC apps ([TwoSirens]). */
class LinkTest : TwoSirens() {
    @Test fun `a code shown on one is typed on the other, and only that one opens a port`() {
        ui { desk.link.startPairing() }
        val code = (desk.link.core.now().pairing as Pairing.Showing).code
        assertEquals(1, wifi.announced(Service.PAIRING).size)
        ui { assertFalse("not six digits", laptop.link.join("12")); laptop.link.join(if (code == "123456") "654321" else "123456") }
        until("a wrong code is refused on both") { laptop.link.pairing.value == Pairing.Failed && desk.link.pairing.value == Pairing.Failed }
        assertFalse(laptop.link.paired())
        pair()
        assertEquals("desk" to "PC", peer(laptop)!!.let { it.name to it.form })
        assertEquals("laptop" to "PC", peer(desk)!!.let { it.name to it.form })
        assertEquals("the laptop is not to be dialled", listOf(desk.link.myId), wifi.announced(Service.SIREN).map { it.substringAfterLast('-') })
        assertTrue("its id is the lowest", laptop.link.myId.startsWith("0000"))
    }

    @Test fun `what plays is handed over, driven from here and taken back`() {
        pair()
        laptop.playFiles()
        until("it plays here") { laptop.sounds }
        ui { laptop.link.hand(peer(laptop)!!) }
        until("it goes on there") { desk.sounds && laptop.link.remote.on }
        assertEquals("노래 1", desk.now)
        until("and is shown here") { laptop.now == "노래 1" && laptop.store.value.output.kind == OutputDevice.Kind.SIREN }
        until("nothing sounds here any more") { !laptop.store.value.playback.playing || !heard(laptop) }
        assertFalse(heard(laptop))
        assertTrue(heard(desk))
        assertEquals("desk", laptop.store.value.output.name)
        assertEquals("its own song, not a server's", desk.library.songs.first { it.title == "노래 1" }.trackId, desk.store.value.track!!.id)
        until("it says how loud it is") { laptop.loud.level() == desk.loud.own }
        val own = laptop.loud.own
        ui { laptop.loud.set(0.2f, true); assertEquals("at once", 0.2f, laptop.loud.level(), 0.001f); assertEquals(0, laptop.queueLeft()) }
        until("so loud there") { desk.loud.own == 0.2f }
        ui { desk.loud.set(0.6f, true) }
        until("and moved there, it moves here") { laptop.loud.level() == 0.6f }
        assertEquals("its own stays", own, laptop.loud.own, 0f)

        ui { laptop.toggle() }
        until("paused there") { !desk.store.value.playback.playing && !laptop.store.value.playback.playing }
        ui { laptop.toggle() }
        until("on again") { desk.sounds && laptop.store.value.playback.playing }
        ui { laptop.play.next() }
        until("the next one") { desk.now == "노래 2" && laptop.now == "노래 2" }
        ui { laptop.play.playLocal(laptop.library.songs.sortedBy { it.title }, 3) }
        until("a song picked here plays there") { desk.now == "노래 4" && laptop.now == "노래 4" }
        assertFalse(heard(laptop))

        ui { laptop.toThisPc() }
        until("back here") { laptop.sounds && !laptop.link.remote.on }
        until("and stops there") { !desk.store.value.playback.playing }
        assertEquals("노래 4", laptop.now)
        assertFalse(laptop.store.value.output.remote)
    }

    @Test fun `a song handed over while it is still opening does not sound here too`() {
        pair()
        ui { laptop.play.playLocal(laptop.library.songs.sortedBy { it.title }, 0); laptop.link.hand(peer(laptop)!!) }
        until("it goes on there") { desk.sounds && laptop.link.remote.on }
        Thread.sleep(500)
        assertFalse(heard(laptop))
        assertTrue(heard(desk))
    }

    @Test fun `with nothing here the other's song is only driven, and nothing moves`() {
        pair()
        desk.playFiles(1)
        until("its song is told here") { peer(laptop)?.title == "노래 2" }
        ui { laptop.link.attach(peer(laptop)!!) }
        until("the remote of it") { laptop.link.remote.on && laptop.now == "노래 2" }
        assertTrue(desk.sounds)
        ui { laptop.toggle() }
        until("paused there") { !desk.store.value.playback.playing }
    }

    /**
     * As on the phone (user 01-02, a YouTube Music song tapped on the phone while the tablet's Spotify player had the song: refused
     * as for a speaker, "왜이래"): the other Siren's Spotify player is followed by Spotify Connect, a file is picked here, and it
     * plays there, this one its remote. A Connect device no Siren owns is left alone.
     */
    @Test fun `a song that is not Spotify's picked while the other Siren's Spotify player is followed plays there`() {
        pair()
        // (Spotify's song: one of the desk's own would be followed over the link already)
        ui { desk.store.update { it.copy(track = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("spotify:track:idea"), "イデア", "Vaundy"), playback = it.playback.copy(playing = true)) } }
        until("its song is told here") { peer(laptop)?.title == "イデア" }
        val actions = com.oneuibook.siren.next.desktop.shell.PcActions(laptop, {}, {})
        fun follows(id: String, name: String) = laptop.store.update { it.copy(playback = it.playback.copy(playing = true), output = OutputDevice(id, name, OutputDevice.Kind.CONNECT, "Computer")) }
        val songs = laptop.library.songs.sortedBy { it.title }.map { it.trackId.value }
        ui {
            follows("s000", "거실 스피커")
            assertNull(laptop.link.ownerThere())
            assertFalse(laptop.link.joinOwner())
            val p = peer(laptop)!!
            follows(p.spotifyDevice.ifEmpty { "s987" }, p.spotifyName.ifEmpty { com.oneuibook.siren.next.spotify.DeviceNames.pcConnectName("desk") })
            assertEquals("desk", laptop.link.ownerThere()?.name)
            assertFalse("following by Spotify Connect is not being its remote", laptop.link.remote.on)
            actions.playLocal(songs, 3, null, null, false)
        }
        until("it plays there, and this is its remote") { laptop.link.remote.on && desk.now == "노래 4" && laptop.now == "노래 4" }
        assertFalse(heard(laptop))
    }

    /** User 01-02: "탭에서 로컬 틀다 … 같이 따라올것이지 왜 지 혼자 남아있냐고": one playback, and what played here before can be had back. */
    @Test fun `the PC that began last is followed by the one that played, which has its own song kept`() {
        pair()
        desk.playFiles(1)
        until("the laptop shows it") { laptop.link.remote.byItself && laptop.now == "노래 2" }
        laptop.playFiles(3)
        until("the desk follows the laptop") { desk.link.remote.byItself && desk.now == "노래 4" && laptop.now == "노래 4" && !laptop.link.remote.on }
        assertTrue(heard(laptop) && !heard(desk))
        assertEquals("노래 2", desk.link.kept)
        assertEquals("", laptop.link.kept)
        ui { desk.link.ownAgain() }
        until("and the other way round") { desk.now == "노래 2" && !desk.link.remote.on && laptop.link.remote.byItself && laptop.now == "노래 2" }
        assertTrue(heard(desk) && !heard(laptop))
        assertEquals("노래 4", laptop.link.kept)
    }

    /** 01-02 (the spec's 13.1): the other device said it and the remote in the user's hand did not. */
    @Test fun `a song the other can't play is said on its remote, and the other plays on as it did`() {
        pair()
        desk.playFiles(1)
        until("its song is told here") { peer(laptop)?.title == "노래 2" }
        ui { laptop.link.attach(peer(laptop)!!) }
        until("the remote of it") { laptop.link.remote.on && laptop.now == "노래 2" }
        // (a file of a device that is not there)
        ui { laptop.play.playLocal(listOf(LocalSong.lent("net.link.x1x1x1x1x1.5", "노래 9", "없는 가수", "", 60_000, "")!!), 0) }
        // (and the remote names that one, not the one playing)
        until("said here") { laptop.getString(R.string.link_song_away, laptop.getString(R.string.sig_away_other)) in told }
        assertTrue(laptop.link.remote.on && desk.sounds)
        assertEquals("노래 2", desk.now)
    }

    /** 01-02: "다음에 재생" on a remote was refused; it goes into the queue of the PC that plays, and the remote says that it did. */
    @Test fun `a song put next on a remote is in the queue of the PC that plays`() {
        pair()
        desk.playFiles(1)
        until("its song is told here") { peer(laptop)?.title == "노래 2" }
        ui { laptop.link.attach(peer(laptop)!!) }
        until("the remote of it") { laptop.link.remote.on && laptop.now == "노래 2" }
        val idol = com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry(com.oneuibook.siren.next.playlist.UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        ui { assertEquals(com.oneuibook.siren.next.core.ffi.Added.THERE, laptop.play.enqueue(idol, true)) }
        until("in its queue") { desk.store.value.upNext.firstOrNull()?.title == "Idol" }
        until("said here") { laptop.getString(R.string.play_next_added) in told }
        until("and shown here") { laptop.store.value.upNext.firstOrNull()?.title == "Idol" }
        assertTrue(laptop.link.remote.on && desk.sounds)
        assertEquals("노래 2", desk.now)
    }

    /**
     * As on the phone (user 01-02 "리모콘 띄우고 플리 재생을 누르면 … 랜덤노래"): a list of the library started on a remote went over as
     * the liked songs from that song, or as the one song alone. The list itself goes, from the song picked, and nothing sounds here.
     */
    @Test fun `a list started on a remote is that list on the PC that plays`() {
        pair()
        desk.playFiles(1)
        until("its song is told here") { peer(laptop)?.title == "노래 2" }
        ui { laptop.link.attach(peer(laptop)!!) }
        until("the remote of it") { laptop.link.remote.on && laptop.now == "노래 2" }
        val actions = com.oneuibook.siren.next.desktop.shell.PcActions(laptop, {}, {})
        val list = laptop.library.songs.sortedBy { it.title }.map { com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromTrack(it.track(), it.uri)!! }
        ui { actions.playSongs(list, 2, "siren:list:x", "목록", false) }
        until("the song picked plays there, the rest of the list after it") { desk.now == "노래 3" && desk.store.value.upNext.firstOrNull()?.title == "노래 4" }
        ui { actions.playSongs(list, 0, "siren:list:x", "목록", false) }
        until("the play button: from its first song") { desk.now == "노래 1" && desk.store.value.upNext.firstOrNull()?.title == "노래 2" }
        // and that list is driven from here, and shown here as it is there: the song, what comes next, repeat, shuffle
        until("shown here") { laptop.now == "노래 1" && laptop.store.value.upNext.firstOrNull()?.title == "노래 2" }
        ui { laptop.play.next() }
        until("next") { desk.now == "노래 2" && laptop.now == "노래 2" && laptop.store.value.upNext.firstOrNull()?.title == "노래 3" }
        ui { laptop.play.next(); }
        until("and again") { desk.now == "노래 3" && laptop.now == "노래 3" }
        ui { laptop.play.previous() }
        until("previous") { desk.now == "노래 2" && laptop.now == "노래 2" }
        ui { laptop.play.seek(20_000) }
        until("seek") { desk.store.value.playback.positionMs >= 20_000 && laptop.store.value.playback.positionMs >= 20_000 }
        val repeat = desk.store.value.repeat
        ui { laptop.play.cycleRepeat() }
        until("repeat") { desk.store.value.repeat != repeat && laptop.store.value.repeat == desk.store.value.repeat }
        ui { laptop.play.toggleShuffle() }
        until("shuffle") { desk.store.value.shuffle && laptop.store.value.shuffle }
        assertEquals("the song stays through it", "노래 2", desk.now)
        assertTrue(laptop.link.remote.on && desk.sounds)
        assertFalse(heard(laptop))
    }

    /** As on the phone (user 12-23 "탭이 안꺼짐?"): a remote whose device went away says so, and is its remote again once it is back (the spec of 01-02). */
    @Test fun `a cut connection is made again, the remote is one again by itself, and play goes on here when the other stays away`() {
        pair()
        desk.playFiles()
        until("its song is told here") { peer(laptop)?.title == "노래 1" }
        ui { laptop.link.attach(peer(laptop)!!) }
        until("the remote of it") { laptop.link.remote.on && laptop.now == "노래 1" }
        val ways = wifi.made
        wifi.cut()
        until("said as away") { laptop.link.remote.lost && laptop.link.remote.left.value && told.contains(laptop.getString(R.string.link_lost, "desk")) }
        assertFalse("shown as standing still", laptop.store.value.playback.playing)
        until("another way was made", 40) { wifi.made > ways && peer(laptop) != null && peer(desk) != null }
        assertTrue("it never stopped there", desk.sounds && heard(desk))
        until("its remote again") { laptop.link.remote.on && !laptop.link.remote.lost && laptop.store.value.playback.playing }
        ui { laptop.toggle() }
        until("and driven") { !desk.store.value.playback.playing }

        told.clear()
        wifi.shut = true
        wifi.cut()
        until("away again", 60) { laptop.link.remote.lost && told.contains(laptop.getString(R.string.link_lost, "desk")) }
        ui { laptop.toggle() }
        until("▶ goes on here", 30) { laptop.sounds }
        assertEquals("노래 1", laptop.now)
        assertFalse(laptop.store.value.output.remote)
    }

    @Test fun `two PCs that nobody can dial do not find each other until one lets them`() {
        pair()
        ui { desk.prefs.edit().putBoolean(PcLink.LISTEN, false).apply(); desk.link.again() }
        until("out of reach") { peer(laptop) == null && peer(desk) == null }
        assertEquals(emptyList<String>(), wifi.announced(Service.SIREN))
        ui { laptop.prefs.edit().putBoolean(PcLink.LISTEN, true).apply(); laptop.link.again() }
        until("in reach again, whichever it is") { peer(laptop) != null && peer(desk) != null }
        ui { laptop.link.setOn(false) }
        until("off is off at once") { peer(desk) == null }
        assertTrue(wifi.announced(Service.SIREN).isEmpty())
    }

    @Test fun `a like and a playlist go to the other, a file of one's own by its name`() {
        pair()
        val song = laptop.library.songs.first { it.title == "노래 3" }
        ui { laptop.playlists.create("같이 듣기", null)!!.let { p -> laptop.playlists.addEntries(p.id, listOf(AppLike.entryOf(laptop, song.track())!!)) } }
        fun there() = desk.playlists.list().firstOrNull { it.name == "같이 듣기" }
        until("the playlist came", 40) { there()?.tracks?.size == 1 }
        val e: UnifiedPlaylists.Entry = there()!!.tracks.single()
        assertEquals("노래 3", e.title)
        assertNotNull("and is found among the files here", desk.folders.song("local:" + e.id) ?: desk.library.songs.firstOrNull { it.uri == e.uri })
        assertNull(desk.link.problem.ifEmpty { null })
    }

    /** What is in [f]. One the app is just writing is tried again: Windows lets nobody else at it meanwhile, and then it has another name. */
    private fun written(f: File): String {
        repeat(100) {
            if (!f.isFile) return ""
            try { return f.readText(Charsets.ISO_8859_1) } catch (_: java.io.IOException) { Thread.sleep(20) }
        }
        return if (f.isFile) f.readText(Charsets.ISO_8859_1) else ""
    }

    @Test fun `a music server goes to the other without its password, and the folders of a PC never do`() {
        pair()
        val nas = NetServer("0a1b2c3d", NetServer.SMB, "서재 NAS", "127.0.0.1", 9, "share", listOf("Music"), "me")
        ui { assertTrue(laptop.net.save(nas, "a password")) }
        until("the server came", 40) { desk.net.sources.list().isNotEmpty() }
        val came = desk.net.sources.list().single()
        assertEquals(nas.name to nas.host, came.name to came.host)
        assertFalse("the password stayed where it was typed", File(dir, "desk").walk().any { "a password" in written(it) })
        ui { desk.net.remove(nas.id) }
        until("and it is gone on both", 40) { laptop.net.sources.list().isEmpty() }
    }
}
