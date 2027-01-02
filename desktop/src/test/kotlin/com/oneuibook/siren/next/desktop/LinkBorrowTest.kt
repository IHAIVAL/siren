package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.SharedPages
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * User 01-02 "파일이 없는 기기에서": a shared playlist's song plays on a device that has not its file, started there, with
 * nothing handed over. [laptop], a PC that opens no port, has songs 1 to 3; [desk], which is found as a phone is, 2 and 4.
 */
class LinkBorrowTest : TwoSirens() {
    override fun write() {
        fun song(at: String, n: Int) = File(dir, "$at files/가수/앨범/0$n - 노래 $n.wav").apply { parentFile.mkdirs() }.writeBytes(silence(n))
        for (n in 1..3) song("laptop", n)
        for (n in listOf(2, 4)) song("desk", n)
    }
    override fun music(name: String) = File(dir, "$name files") to if (name == "laptop") 3 else 2

    private val PcApp.track get() = store.value.track!!.id.value
    private fun songs(app: PcApp) = app.library.songs.sortedBy { it.title }.map { Entry.fromItem(LocalLibrary.item(it))!! }
    private fun rows(app: PcApp, id: String) = app.playlists.get(id)?.tracks.orEmpty()
    private fun greyed(app: PcApp, id: String) = app.library.state.value.let { l -> UnifiedPlaylists.unplayable(rows(app, id), l.permitted, l.loaded, l.songs.mapTo(HashSet()) { it.id.toString() }, l.songs.mapTo(HashSet()) { it.uri }) }
    private fun PcApp.start(id: String, i: Int, shuffle: Boolean = false) = ui { PcActions(this, {}, {}).playShared(id, i, shuffle) }
    private fun soundsAt(app: PcApp) = assertTrue("heard: ${app.store.value.playback} $told", (1..30).any { heard(app) })

    /** The list "같이" on both: 노래 1, 2, 3 of [laptop]'s and 4 of [desk]'s. */
    private fun together(): String {
        pair()
        val id = laptop.playlists.create("같이", "")!!.id
        ui { laptop.playlists.addEntries(id, songs(laptop)) }
        until("the list is there too") { rows(desk, id).size == 3 }
        ui { desk.playlists.addEntries(id, songs(desk).takeLast(1)) }
        until("with the song put in there") { rows(laptop, id).size == 4 }
        return id
    }

    @Test fun `a row whose file is only on the other device plays here from there, both ways, and the queue goes on`() {
        val id = together()
        assertEquals("no row is greyed", emptySet<Int>() to emptySet<Int>(), greyed(desk, id) to greyed(laptop, id))
        assertTrue("with the picture's place", SharedPages.asHere(rows(desk, id), desk.library.songs) { LocalSong.of(desk.net.lent(it.core())) }[0].art.startsWith("file://"))

        // (the PC has no port: it dials when it is told to)
        desk.start(id, 0)
        until("the laptop's file plays on the desk: ${told.toList()}") { desk.sounds && desk.now == "노래 1" }
        soundsAt(desk)
        assertEquals(laptop.link.myId, LocalSong.lender(desk.track))
        assertTrue("it plays here, not there", !laptop.sounds && !desk.link.remote.on && !heard(laptop))
        // (with nothing of its own on, the laptop shows what the desk plays: the one playback of 01-02)
        until("the laptop shows it, and only that") { laptop.link.remote.byItself && laptop.now == "노래 1" }
        assertTrue("and stays silent", !laptop.sounds && !heard(laptop) && desk.sounds)
        assertEquals("laptop", desk.link.lenderName(desk.folders.song(desk.track)!!))
        ui { desk.play.next() }
        until("its own file") { desk.sounds && desk.now == "노래 2" && LocalSong.lender(desk.track) == null }
        ui { desk.play.next() }
        until("the laptop's again") { desk.sounds && desk.now == "노래 3" }
        assertEquals(laptop.link.myId, LocalSong.lender(desk.track))
        ui { desk.play.toggle() }

        laptop.start(id, 3)
        until("the desk's file plays on the laptop: ${told.toList()}") { laptop.sounds && laptop.now == "노래 4" }
        soundsAt(laptop)
        assertEquals(desk.link.myId, LocalSong.lender(laptop.track))
        assertEquals("nothing had to be said", emptyList<String>(), told.filter { it == desk.getString(R.string.upl_not_found) || it == desk.getString(R.string.upl_fallback_ytm) })
    }

    @Test fun `a row whose device is away is said to be there, no other song plays, and shuffle takes what is here`() {
        val id = together()
        ui { laptop.link.setOn(false) }
        until("out of reach") { peer(desk) == null }
        told.clear()
        desk.start(id, 0)
        until("said with its name") { desk.getString(R.string.link_song_away, "laptop") in told }
        assertTrue("nothing plays in its place", !desk.sounds)
        assertTrue("one word is enough: $told", desk.getString(R.string.upl_not_found) !in told)
        desk.start(id, 0, shuffle = true)
        until("one that is here") { desk.sounds }
        assertNull(LocalSong.lender(desk.track))
        ui { laptop.link.setOn(true) }
        until("back", 40) { peer(desk) != null }
        desk.start(id, 0)
        until("and it plays") { desk.sounds && desk.now == "노래 1" }
    }

    /** The queue begun by itself goes on on the other device, where the song is its own file. */
    @Test fun `what plays from the other device's file is handed to that device as its own file`() {
        val id = together()
        desk.start(id, 0)
        until("it plays here") { desk.sounds && desk.now == "노래 1" }
        ui { desk.link.hand(peer(desk)!!) }
        until("it goes on there") { laptop.sounds && laptop.now == "노래 1" }
        assertNull("its own file", LocalSong.lender(laptop.track))
        assertEquals(listOf("노래 2", "노래 3", "노래 4"), laptop.store.value.upNext.map { it.title })
        assertEquals("nothing is missing", 0, told.count { it == laptop.getString(R.string.link_songs_missing, 1) })
    }
}
