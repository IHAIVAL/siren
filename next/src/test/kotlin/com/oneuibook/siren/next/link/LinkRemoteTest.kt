package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Added
import com.oneuibook.siren.next.core.ffi.Far
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.link.old.LinkWire
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Siren 링크 §5: the router's third way, and this device shown as another's remote (the whole app, no network). */
@RunWith(RobolectricTestRunner::class)
class LinkRemoteTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    private class Fake : PlayRouter.Remote {
        override var on = true
        val log = ArrayList<String>()
        override fun far(what: Far) {
            log += when (what) {
                Far.Toggle -> "toggle 0"
                Far.Next -> "next 0"
                Far.Previous -> "prev 0"
                is Far.Seek -> "seek ${what.ms}"
                Far.Shuffle -> "shuffle 0"
                Far.Repeat -> "repeat 0"
                is Far.Spotify -> "spotify ${what.context} ${what.uris.size} ${what.index}"
                is Far.Phone -> "device ${what.list.size} ${what.index} ${what.title}"
                is Far.Radio -> "radio ${LocalSong.of(what.seed).ytm} ${what.name}"
                is Far.Queue -> "list ${what.songs.size} ${what.index} ${what.at.name}"
                is Far.Volume -> "volume ${what.pct}"
                is Far.Add -> "add ${what.songs.size} ${if (what.next) "next" else "last"}"
            }
        }
    }

    @Test fun whileARemoteEveryButtonAndPlayGoesThere() {
        val a = app
        val f = Fake()
        a.play.remote = f
        val before = a.store.value
        a.play.toggle(); a.play.next(); a.play.previous(); a.play.seek(42_000); a.play.toggleShuffle(); a.play.cycleRepeat()
        a.play.playContext("spotify:album:x", "spotify:track:b", listOf("spotify:track:a", "spotify:track:b"), 0)
        a.play.playUris(listOf("spotify:track:a"), 0)
        val ytm = LocalSong.ofYtm("abcdefghijk", "Idol", "YOASOBI", "", 213_000, "")
        a.play.playLocal(listOf(ytm, ytm), 1, null, "Mix")
        a.play.playYtmRadio(ytm, "Idol 라디오")
        a.mixed.play(List(3) { UnifiedPlaylists.Entry.fromTrack(ytm.track())!! }, PlayContext(ContextKind.ALBUM, "괴꽃"), 2, false)
        // (01-02: "다음에 재생" and "대기열에 추가" go there too, songs of every source; before, a remote was refused)
        assertEquals(Added.THERE, a.play.enqueue(UnifiedPlaylists.Entry.fromTrack(ytm.track())!!, true))
        val spot = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, "1f6xYh2HSx8ttCjl4Pckep", "spotify:track:1f6xYh2HSx8ttCjl4Pckep", "Mirror Ball", "A", durationMs = 244_000)
        assertEquals(Added.THERE, a.play.enqueueAll(listOf(UnifiedPlaylists.Entry.fromTrack(ytm.track())!!, spot), false))
        assertEquals(listOf("toggle 0", "next 0", "prev 0", "seek 42000", "shuffle 0", "repeat 0",
            "spotify spotify:album:x 2 1", "spotify null 1 0", "device 2 1 Mix", "radio abcdefghijk Idol 라디오", "list 3 2 괴꽃",
            "add 1 next", "add 2 last"), f.log)
        // (nothing started here)
        assertEquals(before.track, a.store.value.track)
        assertFalse(a.store.value.playback.playing)
        // off: the router is its own again
        f.on = false
        a.play.seek(1)
        assertEquals(13, f.log.size)
    }

    /** User 12-23: the other device's quality is shown, and goes with its song and with the device. */
    @Test fun theOtherDevicesQualityComesAndGoes() {
        val a = app
        val flac = com.oneuibook.siren.next.state.Quality("FLAC", 0, 24, 44.1f)
        fun shown() = com.oneuibook.siren.next.state.Quality.of(a.store.value)
        val others = OldSirens(a)
        val pc = others.device("bbbbbbbb2", "RogAlly", "PC")
        val tab = others.device("cccccccc3", "탭 S10+", "TABLET")
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000),
            LinkSong("ytm", "bbcdefghijk", "夜に駆ける", "YOASOBI", durationMs = 261_000)), playing = true, atMs = System.currentTimeMillis())
        // (handed over from here, where its figures are known: not shown for the other)
        val e = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        val pl = UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(e))
        assertTrue(a.mixed.restore(listOf("1", "p1", "0", "0", "0", e.uri).joinToString("\n"), pl))
        a.store.update { it.copy(fileQuality = com.oneuibook.siren.next.state.Quality("AAC", 130)) }
        a.link.hand(pc.row); others.pump()
        pc.hub.got(others.me, pc.lastHid); others.pump()
        assertEquals("Idol", a.store.value.track!!.title)
        assertEquals(null, shown())
        pc.says(s.copy(quality = flac))
        assertEquals(flac, shown())
        // this phone's own player writing does not show through
        a.store.update { it.copy(fileQuality = com.oneuibook.siren.next.state.Quality("MP3", 128)) }
        assertEquals(flac, shown())
        pc.says(s.copy(index = 1))
        assertEquals("the next song's is not known yet", null, shown())
        pc.says(s.copy(index = 1, quality = flac))
        // the song went on to the tablet: the PC's figures do not stay
        pc.hub.handTo(others.me, "cccccccc3", done = true); others.pump()
        assertEquals("탭 S10+", a.link.remote.peer!!.name)
        assertEquals(null, shown())
        tab.says(s.copy(quality = flac))
        a.link.remote.end(false)
        assertEquals(null, a.store.value.fileQuality)
    }

    @Test fun anotherDevicesStateIsShownAndItsButtonsAnswerAtOnce() {
        val a = app
        val tab = OldSirens(a).device("bbbbbbbb2", "탭 S10+", "TABLET")
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000),
            LinkSong("ytm", "bbcdefghijk", "夜に駆ける", "YOASOBI", durationMs = 261_000)), playing = true, atMs = System.currentTimeMillis())
        tab.shows(s)
        assertTrue(a.link.remote.on)
        assertEquals(OutputDevice.Kind.SIREN, a.store.value.output.kind)
        assertEquals("Idol", a.store.value.track!!.title)
        assertEquals(listOf("夜に駆ける"), a.store.value.upNext.map { it.title })
        assertTrue(a.store.value.playback.playing)
        // ⏸ on the remote: shown paused at once (the tablet answers with its own state)
        a.play.toggle()
        assertFalse(a.store.value.playback.playing)
        // this phone's own player writing does not show through
        a.store.update { it.copy(track = null) }
        assertEquals("Idol", a.store.value.track!!.title)
        a.link.remote.end(false)
        assertFalse(a.link.remote.on)
        assertEquals(OutputDevice.Kind.THIS_PHONE, a.store.value.output.kind)
    }

    /**
     * User 01-02: "탭에서 로컬 틀다 잠깐 폰으로 스포티 가면 같이 따라올것이지 왜 지 혼자 남아있냐고". The one that began last is shown on
     * this device too, which stops, whatever each of them plays; what played here is kept, and can be had back in the device list.
     */
    @Test fun whatBeginsOnAnotherSirenIsFollowed_andTheOwnSongIsKept() {
        val a = app
        val others = OldSirens(a)
        val phone = others.device("bbbbbbbb2", "S20", "PHONE")
        val e = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "bbcdefghijk", "ytm:bbcdefghijk", "夜に駆ける", "YOASOBI", durationMs = 261_000)
        assertTrue(a.mixed.restore(listOf("1", "p1", "0", "0", "0", e.uri).joinToString("\n"), UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(e))))
        a.store.update { it.copy(playback = it.playback.copy(playing = true)) }
        assertFalse(a.link.remote.on)
        assertEquals("", a.link.kept)

        // (what a Siren of now says when something begins on it)
        phone.hub.send(others.me, LinkWire.HERE, org.json.JSONObject().put("p", LinkWire.json(phone.hub.me.copy(title = "Idol", playing = true))
            .put("source", "ytm").put("began", System.currentTimeMillis() + 1000)))
        others.pump()
        assertTrue(a.link.remote.on && a.link.remote.byItself)
        phone.says(LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)), playing = true, atMs = System.currentTimeMillis()))
        assertEquals("Idol", a.store.value.track!!.title)
        assertEquals("夜に駆ける", a.link.kept)
        assertTrue(a.link.trail.toString(), a.link.trail.any { "follows" in it })
        // (the self test carries it, with no name of a device)
        val said = com.oneuibook.siren.next.selftest.SelfTest.linkLines(a.link).third
        assertTrue(said, "one playback, last" in said && "S20" !in said)

        a.link.ownAgain()
        assertFalse(a.link.remote.on)
        assertEquals("夜に駆ける", a.store.value.track!!.title)
        assertEquals("", a.link.kept)
    }

    /** User's spec 01-02 §13: whose remote this app is outlives the app, until the user ends that. */
    @Test fun whoseRemoteThisIsIsKept() {
        val a = app
        val prefs = a.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        fun kept() = prefs.getString("link_remote", null)
        val tab = OldSirens(a).device("bbbbbbbb2", "탭 S10+", "TABLET")
        assertEquals(null, kept())
        tab.shows(LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)), playing = true, atMs = System.currentTimeMillis()))
        assertTrue(a.link.remote.on)
        assertEquals("bbbbbbbb2", kept()!!.substringAfter(' '))
        a.link.remote.end(false)
        assertEquals(null, kept())
    }

    /**
     * User 01-02 (27.0102.1, screenshot): the tablet played Spotify on its lossless player, which Spotify calls "Speaker"; the phone
     * followed it by Spotify Connect, and a YouTube Music song of a mixed playlist tapped there was refused ("이 기기에서는 Spotify
     * 곡만 재생할 수 있어요") though the tablet plays it ("정작 탭에서는 누르니 재생 잘 됨"). A Siren takes every source's songs: the
     * phone becomes its remote and the play goes there. A real speaker of the same name is left alone.
     */
    @Test fun aSongOfAnotherSourceGoesToTheSirenWhoseSpotifyPlayerHasTheSong() {
        val a = app
        val actions = object : com.oneuibook.siren.next.PlayActions(a) {
            override fun openPlayer() {}
            override fun login() {}
        }
        val others = OldSirens(a)
        val ytm = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        val spot = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, "1f6xYh2HSx8ttCjl4Pckep", "spotify:track:1f6xYh2HSx8ttCjl4Pckep", "Mirror Ball", "A", durationMs = 244_000)
        fun follows(id: String) = a.store.update { it.copy(playback = it.playback.copy(playing = true), output = OutputDevice(id, "Speaker", OutputDevice.Kind.CONNECT, "Speaker")) }
        // a speaker nobody of the user's Sirens owns: nothing goes anywhere over the link
        follows("d000")
        assertEquals(null, a.link.ownerThere())
        assertFalse(a.link.joinOwner())
        assertFalse(a.link.remote.on)
        // the tablet's Siren says that player is its own
        val tab = others.device("bbbbbbbb2", "탭 S10+", "TABLET", title = "Mirror Ball", connect = "Speaker")
        follows("d987")
        assertEquals("탭 S10+", a.link.ownerThere()?.name)
        assertFalse("following by Spotify Connect is not being its remote", a.link.remote.on)
        actions.playSongs(listOf(spot, ytm), 1, "siren:list:x", "섞인 목록", false)
        others.pump()
        assertTrue("the phone is the tablet's remote now", a.link.remote.on)
        assertEquals("탭 S10+", a.link.remote.peer!!.name)
        assertTrue(tab.log.toString(), tab.log.any { it == "watch true" })
        assertEquals(tab.log.toString(), "Idol", tab.lastTake?.current?.title)
        a.link.remote.end(false)
    }

    /**
     * 01-02, the same state: "다음에 재생" with a song of another source was refused ("지금 재생 중인 곳에는 이 곡을 넣을 수 없어요").
     * It goes to the tablet's Siren as the link's `add`. A Siren too old for that word is not sent it, and is named.
     */
    @Test fun aSongPutNextGoesToTheSirenToo_andAnOlderSirenIsNamed() {
        val a = app
        val actions = object : com.oneuibook.siren.next.PlayActions(a) {
            override fun openPlayer() {}
            override fun login() {}
        }
        val others = OldSirens(a)
        val ytm = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        val tab = others.device("bbbbbbbb2", "탭 S10+", "TABLET", title = "Mirror Ball", connect = "Speaker")
        a.store.update { it.copy(playback = it.playback.copy(playing = true), output = OutputDevice("d987", "Speaker", OutputDevice.Kind.CONNECT, "Speaker")) }
        assertFalse(a.link.remote.on)
        tab.log.clear()
        assertEquals(Added.THERE, actions.enqueue(ytm, true))
        others.pump()
        assertTrue("the phone is the tablet's remote now", a.link.remote.on)
        // (this made-up tablet is a Siren of before the word)
        assertEquals(a.getString(com.oneuibook.siren.next.R.string.link_needs_new, "탭 S10+"), org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
        assertEquals("nothing but becoming its remote went there: ${tab.log}", listOf("watch true"), tab.log.filter { !it.startsWith("here") })
        a.link.remote.end(false)
    }

    /**
     * User 01-02 20:33 KST, with the remote up: "플리 재생을 누르면 랜덤노래 나오고", "플리 안을 누르면 ... 조작 기기에서 곡이 나오고".
     * A list of the unified library (통합 보관함) started on a remote went to the other device as the LIKED list from that song
     * when the song was liked, and as that one song alone when it was not (code of 12-22, before the link could carry a list).
     * The list itself goes, from the song picked, whatever is liked; and nothing starts here.
     */
    @Test fun aListStartedOnARemoteIsThatListOverThere() {
        val a = app
        val actions = object : com.oneuibook.siren.next.PlayActions(a) {
            override fun openPlayer() {}
            override fun login() {}
        }
        val others = OldSirens(a)
        val ytm = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        fun spot(n: Int, title: String) = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, "${n}f6xYh2HSx8ttCjl4Pckep", "spotify:track:${n}f6xYh2HSx8ttCjl4Pckep", title, "A", durationMs = 244_000)
        // the likes: other songs around one of the list's, in another order
        val likes = listOf(spot(7, "Liked before"), spot(2, "Second"), spot(8, "Liked after"), spot(9, "Liked last"))
        a.playlists.liked(true)
        a.playlists.importLiked(likes)
        assertEquals(likes.map { it.title }.toSet(), a.playlists.get(UnifiedPlaylists.LIKED_ID)!!.tracks.map { it.title }.toSet())
        val list = listOf(spot(1, "First"), spot(2, "Second"), ytm, spot(3, "Third"))
        val tab = others.device("bbbbbbbb2", "탭 S10+", "TABLET", title = "Mirror Ball")
        tab.shows(LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "bbcdefghijk", "Mirror Ball", "A", durationMs = 213_000)), playing = true, atMs = System.currentTimeMillis()))
        assertTrue(a.link.remote.on)
        fun went(what: String, index: Int, shuffle: Boolean = false) {
            tab.lastTake = null
            actions.playSongs(list, index, "siren:list:x", "섞인 목록", shuffle)
            others.pump()
            val s = tab.lastTake ?: error("$what: nothing went to the tablet: ${tab.log}")
            assertEquals("$what: the song picked", list[index].title, s.current.title)
            assertEquals("$what: the list's songs and no others", list.map { it.title }.toSet(), s.songs.map { it.title }.toSet())
            if (!shuffle) assertEquals("$what: in its order", list.map { it.title }, s.songs.map { it.title })
            assertTrue("$what: still its remote", a.link.remote.on)
            assertFalse("$what: no queue of this device's own", a.mixed.isActive)
            assertEquals("$what: shown as playing there", "탭 S10+", a.store.value.output.name)
        }
        went("the play button", 0)
        went("a liked song of it", 1)
        went("a song of another source", 2)
        went("a song that is not liked", 3)
        went("shuffle", 1, shuffle = true)
        a.link.remote.end(false)
    }

    /**
     * The rule (01-02): while this device is a remote, every way of starting a song at the tap layer plays on the device it
     * controls and never here: a shared playlist's play button, shuffle and a row (also a row whose file is on that device and
     * not on this one), a YouTube Music song, its radio. What goes is the song picked.
     */
    @Test fun everyWayOfStartingOnARemoteStartsOverThere() {
        val a = app
        val actions = object : com.oneuibook.siren.next.PlayActions(a) {
            override fun openPlayer() {}
            override fun login() {}
        }
        val others = OldSirens(a)
        val tab = others.device("bbbbbbbb2", "탭 S10+", "TABLET", title = "Mirror Ball")
        tab.shows(LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "bbcdefghijk", "Mirror Ball", "A", durationMs = 213_000)), playing = true, atMs = System.currentTimeMillis()))
        assertTrue(a.link.remote.on)
        val pl = a.playlists.create("괴수의 꽃노래", "")!!
        val rows = listOf(
            UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000),
            UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, "1f6xYh2HSx8ttCjl4Pckep", "spotify:track:1f6xYh2HSx8ttCjl4Pckep", "First", "A", durationMs = 244_000),
            // (a file of the tablet's: this phone has no such file)
            UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_LOCAL, "net.link.bbbbbbbb2.41", "net:link.bbbbbbbb2.41", "탭의 파일", "B", durationMs = 200_000, dev = "bbbbbbbb2"))
        assertEquals(3, a.playlists.addEntries(pl.id, rows))
        fun went(what: String, title: String?, play: () -> Unit) {
            tab.lastTake = null
            play()
            others.pump()
            val s = tab.lastTake ?: error("$what: nothing went to the tablet: ${tab.log}")
            if (title != null) assertEquals("$what: the song picked", title, s.current.title)
            assertTrue("$what: still its remote", a.link.remote.on)
            assertFalse("$what: no queue of this device's own", a.mixed.isActive)
            assertEquals("$what: shown as playing there", "탭 S10+", a.store.value.output.name)
        }
        went("the play button", "Idol") { actions.playShared(pl.id, 0, false) }
        went("a row", "First") { actions.playShared(pl.id, 1, false) }
        went("a row whose file is over there", "탭의 파일") { actions.playShared(pl.id, 2, false) }
        went("shuffle", null) { actions.playShared(pl.id, 1, true) }
        assertEquals("the whole list went", rows.map { it.title }.toSet(), tab.lastTake!!.songs.map { it.title }.toSet())
        val song = com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.SONG, "cbcdefghijk", "群青", artist = "YOASOBI")
        went("a YouTube Music song", "群青") { actions.playYtm(listOf(song), 0, null, null) }
        went("its radio", "群青") { actions.ytmRadio(song, "群青 라디오") }
        a.link.remote.end(false)
    }

    /**
     * The same report, in the queue: the phone's own queue of mixed songs already runs on the tablet's Spotify player, and a row
     * of another source is tapped in 이어서 재생. It was refused with the same words; the tablet's Siren takes the queue from it.
     */
    @Test fun aRowOfAnotherSourceInTheQueueGoesToTheSirenToo() {
        val a = app
        val others = OldSirens(a)
        val ytm = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        fun spot(id: String, title: String) = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, id, "spotify:track:$id", title, "A", durationMs = 244_000)
        val songs = listOf(spot("1f6xYh2HSx8ttCjl4Pckep", "Mirror Ball"), spot("2f6xYh2HSx8ttCjl4Pckep", "Second"), ytm)
        val pl = UnifiedPlaylists.Playlist("p1", "섞인 목록", tracks = songs)
        assertTrue(a.mixed.restore(listOf("1", "p1", "0", "0", "0", songs[0].uri).joinToString("\n"), pl))
        val tab = others.device("bbbbbbbb2", "탭 S10+", "TABLET", title = "Mirror Ball", connect = "Speaker")
        a.store.update { it.copy(playback = it.playback.copy(playing = true), output = OutputDevice("d987", "Speaker", OutputDevice.Kind.CONNECT, "Speaker")) }
        assertTrue(a.mixed.isActive)
        // a Spotify row stays Spotify Connect's matter
        a.playFromQueue(0)
        others.pump()
        assertFalse(a.link.remote.on)
        assertEquals("it went on to the Spotify row", 1, a.mixed.index)
        // (the YouTube Music song is the first row now)
        a.playFromQueue(0)
        others.pump()
        assertTrue("the phone is the tablet's remote now", a.link.remote.on)
        assertEquals(tab.log.toString(), "Idol", tab.lastTake?.current?.title)
        assertEquals(tab.log.toString(), 3, tab.lastTake?.songs?.size)
        a.link.remote.end(false)
    }
}
