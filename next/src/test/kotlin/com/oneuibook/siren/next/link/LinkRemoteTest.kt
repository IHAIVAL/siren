package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Added
import com.oneuibook.siren.next.core.ffi.Far
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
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
        assertEquals(Added.NO, a.play.enqueue(UnifiedPlaylists.Entry.fromTrack(ytm.track())!!, true))
        assertEquals(listOf("toggle 0", "next 0", "prev 0", "seek 42000", "shuffle 0", "repeat 0",
            "spotify spotify:album:x 2 1", "spotify null 1 0", "device 2 1 Mix", "radio abcdefghijk Idol 라디오", "list 3 2 괴꽃"), f.log)
        // (nothing started here)
        assertEquals(before.track, a.store.value.track)
        assertFalse(a.store.value.playback.playing)
        // off: the router is its own again
        f.on = false
        a.play.seek(1)
        assertEquals(11, f.log.size)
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
}
