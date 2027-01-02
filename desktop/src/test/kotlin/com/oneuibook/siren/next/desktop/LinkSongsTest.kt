package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.SharedPages
import com.oneuibook.siren.next.browse.nowPlaying
import com.oneuibook.siren.next.core.ffi.ParcelState
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.link.wordsOf
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The user's own files over Siren 링크 (user 12-26 "로컬곡 사이렌 링크로 보내는건"): [laptop] has three songs, [desk] the second of them. */
class LinkSongsTest : TwoSirens() {
    private val album get() = File(dir, "laptop files/가수/앨범")

    override fun write() {
        fun song(at: File, n: Int) = File(at, "0$n - 노래 $n.wav").apply { parentFile.mkdirs() }.writeBytes(silence(n))
        for (n in 1..3) song(album, n)
        song(File(dir, "desk files/가수/앨범"), 2)
        ImageIO.write(BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), "jpg", File(album, "cover.jpg"))
        File(album, "01 - 노래 1.lrc").writeText("[00:01.00]첫 줄\n[00:05.00]둘째 줄")
    }
    override fun music(name: String) = File(dir, "$name files") to if (name == "laptop") 3 else 1

    private val PcApp.track get() = store.value.track!!.id.value
    private val PcApp.sorted get() = library.songs.sortedBy { it.title }

    /** Heard there, once enough of it came over. */
    private fun soundsAt(app: PcApp) = assertTrue("heard: ${app.store.value.playback} $told", (1..30).any { heard(app) })
    /** The one parcel is over. */
    private fun sent() {
        val end = System.nanoTime() + 30_000_000_000
        while (laptop.link.parcels.value.singleOrNull()?.state != ParcelState.DONE) {
            assertTrue("${laptop.link.parcels.value} there: ${desk.link.parcels.value} $told", System.nanoTime() < end)
            Thread.sleep(50)
        }
    }

    @Test fun `a song whose file is only here plays there from here`() {
        pair()
        laptop.playFiles()
        until("it plays here") { laptop.sounds }
        ui { laptop.link.hand(peer(laptop)!!) }
        until("it goes on there") { desk.sounds && laptop.link.remote.on }
        soundsAt(desk)
        assertEquals(listOf("노래 1", laptop.link.myId), listOf(desk.now, LocalSong.lender(desk.track)))
        val song = desk.folders.song(desk.track)!!
        assertEquals("it is in none of the lists there", 1, desk.library.songs.size)
        assertEquals("laptop", desk.link.lenderName(song))
        assertTrue("with the words beside it", desk.net.words(song.net!!)!!.contains("둘째 줄"))
        assertNotNull("and its album's picture", desk.folders.picture(song.art, 64))
        assertEquals("the laptop shows its own song", laptop.sorted[0].trackId.value, laptop.track)

        ui { laptop.play.next() }
        until("the next one") { desk.now == "노래 2" }
        assertNull("a file it has itself is played from there", LocalSong.lender(desk.track))
        ui { laptop.play.next() }
        until("and the last one") { desk.now == "노래 3" && desk.sounds }
        assertEquals(laptop.link.myId, LocalSong.lender(desk.track))

        // (it comes back to the file it is)
        ui { laptop.toThisPc() }
        until("back here") { laptop.sounds && !laptop.link.remote.on }
        assertEquals(laptop.sorted[2].trackId.value, laptop.track)
    }

    /** User's PC 12-27: a shared list's song played from the phone's file, while its row stood there grey, without a picture or the mark. */
    @Test fun `the row of a shared playlist is the song that plays from the other device, and this one's file once it has it`() {
        pair()
        val id = laptop.playlists.create("같이", "")!!.id
        ui { laptop.playlists.addEntries(id, laptop.sorted.map { Entry.fromItem(LocalLibrary.item(it)) }) }
        fun rows() = desk.playlists.get(id)?.tracks.orEmpty()
        fun gone() = desk.library.state.value.let { l -> UnifiedPlaylists.unplayable(rows(), l.permitted, l.loaded, l.songs.mapTo(HashSet()) { it.id.toString() }, l.songs.mapTo(HashSet()) { it.uri }) }
        until("the list is there too") { rows().size == 3 && rows().map { LocalSong.lender(it.id) } == listOf(laptop.link.myId, null, laptop.link.myId) }
        assertEquals("they play from there: none is grey", emptySet<Int>(), gone())
        val here = SharedPages.asHere(rows(), desk.library.songs)[1]
        assertEquals("its own file with its own picture and album", desk.library.songs.single().let { listOf(it.art, it.albumKey) }, listOf(here.art, here.albumUri))

        ui { PcActions(laptop, {}, {}).playShared(id, 0, false) }
        until("it plays here") { laptop.sounds }
        ui { laptop.link.hand(peer(laptop)!!) }
        until("it goes on there") { desk.sounds }
        fun marked() = desk.store.value.track!!.let { t -> nowPlaying(null, t.id.value, true, null, t.artUrl)!! }.let { now -> now to rows().indices.filter { now.matches(rows()[it].toItem()) } }
        val (now, at) = marked()
        assertEquals(laptop.link.myId, LocalSong.lender(desk.track))
        assertEquals("the row of the song that plays, and no other", listOf(0), at)
        assertNotNull("with the picture that came with it", desk.folders.picture(now.lentArt!!, 64))

        // (the files come to stay, while the devices are together)
        ui { laptop.link.give(peer(laptop)!!, laptop.sorted) }
        sent()
        until("they are this device's own") { desk.library.songs.size == 3 && rows().none { LocalSong.lender(it.id) != null } && gone().isEmpty() }
        assertEquals("the list is as it was", laptop.sorted.map { "local:" + it.trackId.value.removePrefix("local:") }, laptop.playlists.get(id)!!.tracks.map { "local:" + it.id })
    }

    @Test fun `what is on a device that went away is said to be there, and plays again once it is back`() {
        pair()
        laptop.playFiles()
        until("it plays here") { laptop.sounds }
        ui { laptop.link.hand(peer(laptop)!!) }
        until("it goes on there") { desk.sounds }
        // (a song that never came over)
        val far = LocalSong.lent("net.link.${laptop.link.myId}.${laptop.sorted[2].net}x", "노래 9", "가수", "", 60_000, "")!!
        assertTrue(desk.net.playable(far.net!!))
        ui { desk.local.pauseNow(); laptop.link.setOn(false) }
        until("out of reach") { peer(desk) == null && !desk.net.playable(far.net!!) }
        ui { desk.play.playLocal(listOf(far), 0) }
        until("said with its name") { desk.getString(R.string.link_song_away, "laptop") in told }
        ui { laptop.link.setOn(true) }
        until("back", 40) { peer(desk) != null && desk.net.playable(far.net!!) }
    }

    /** User's spec 01-02: a song nobody could play was missing in the queue handed over. */
    @Test fun `a song of a device that is not there keeps its place in the queue handed over, and that is said once`() {
        pair()
        val far = LocalSong.lent("net.link.x1x1x1x1x1.5", "노래 9", "없는 가수", "", 60_000, "")!!
        ui { laptop.play.playLocal(listOf(laptop.sorted[0], far, laptop.sorted[2]), 0) }
        until("it plays here") { laptop.sounds }
        ui { laptop.link.hand(peer(laptop)!!) }
        until("it goes on there") { desk.sounds }
        assertEquals(listOf("노래 9", "노래 3"), desk.store.value.upNext.map { it.title })
        assertEquals("still that device's file", far.trackId, desk.store.value.upNext[0].id)
        assertFalse(desk.net.playable(far.net!!))
        val word = desk.getString(R.string.link_songs_missing, 1)
        until("said") { word in told }
        assertEquals(1, told.count { it == word })
        ui { desk.play.next() }
        until("it is passed over") { desk.now == "노래 3" && desk.sounds }
    }

    /** User's spec 01-02: a hand-over carried 200 songs, and the others were gone from both devices. */
    @Test fun `a long queue is all there on the other device, and one too long to be kept says how much of it went`() {
        pair()
        fun far(n: Int) = (1..n).map { LocalSong.lent("net.link.x1x1x1x1x1.$it", "먼 곡 $it", "없는 가수", "", 60_000, "")!! }
        fun songs(app: PcApp) = app.local.brain.phoneQueue().songs.map { it.title }
        for ((n, there) in listOf(450 to 450, 2_100 to 2_000)) {
            told.clear()
            val list = listOf(laptop.sorted[0]) + far(n - 1)
            ui { laptop.play.playLocal(list, 0) }
            until("it plays here") { laptop.sounds }
            ui { laptop.link.hand(peer(laptop)!!) }
            until("it goes on there") { desk.sounds }
            until("with all of them") { songs(desk).size == there }
            assertEquals(list.take(there).map { it.title }, songs(desk))
            val word = desk.getString(R.string.link_queue_cut, 2_000, 2_100)
            assertEquals(if (there < n) 1 else 0, told.count { it == word })
            ui { laptop.link.giveBack() }
            until("it is back") { !laptop.link.remote.on && laptop.sounds && songs(laptop).size == there }
        }
    }

    @Test fun `files sent there are kept there with their words and picture, one it has is not sent`() {
        pair()
        val mine = laptop.sorted
        ui { laptop.link.give(peer(laptop)!!, mine + LocalSong.lent("net.link.x1x1x1x1x1.5", "남의 곡", "", "", 1, "")!!) }
        sent()
        val p = laptop.link.parcels.value.single()
        assertEquals("only files of its own went", listOf(3u, 2u, 1u, 0u), listOf(p.total, p.done, p.had, p.failed))
        assertTrue(wordsOf(laptop, p) in told)
        until("among its songs") { desk.library.songs.size == 3 && desk.folders.scan.value.unread == null }
        assertTrue(desk.getString(R.string.give_came, "laptop", 2, 0) + " " + desk.getString(R.string.give_had, 1) in told)

        val there = File(dir, "desk/Music/Siren/가수/앨범")
        assertEquals(setOf("01 - 노래 1.wav", "01 - 노래 1.lrc", "03 - 노래 3.wav", "cover.jpg"), there.list()!!.toSet())
        assertTrue(File(album, "01 - 노래 1.wav").readBytes().contentEquals(File(there, "01 - 노래 1.wav").readBytes()))
        assertTrue("nothing half-fetched is left", File(desk.cacheDir, "link_songs").listFiles().orEmpty().isEmpty())
        assertTrue(desk.library.songs.all { it.own })
        assertEquals("its folder is the library's now", 2, desk.folders.scan.value.folders.size)

        // (the user saw it; again, and nothing more comes)
        ui { laptop.link.parcelsSeen(); laptop.link.give(peer(laptop)!!, mine) }
        sent()
        assertEquals(3u, laptop.link.parcels.value.single().had)
        // (one handed over now is the file there)
        laptop.playFiles()
        until("it plays here") { laptop.sounds }
        ui { laptop.link.hand(peer(laptop)!!) }
        until("it goes on there") { desk.sounds }
        assertNull(LocalSong.lender(desk.track))
        assertFalse(told.any { it == desk.getString(R.string.net_away) })
    }
}
